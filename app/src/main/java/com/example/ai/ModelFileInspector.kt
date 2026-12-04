package com.example.ai

import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile

enum class DetectedModelFormat(val displayName: String) {
    LITERT_LM("LiteRT-LM (.litertlm)"),
    MEDIAPIPE_TASK("MediaPipe (.task/.bin)")
}

sealed class ModelInspectionResult {
    data class Valid(
        val format: DetectedModelFormat,
        val sizeBytes: Long
    ) : ModelInspectionResult()

    data class Invalid(
        val reason: String
    ) : ModelInspectionResult()
}

/**
 * Validates on-device LLM model files before handing them to native C++ runtimes.
 * Prevents opaque native RET_CHECK failures (such as `model_data.cc:424 Error building tflite model`)
 * caused by format mismatches (.litertlm vs .task vs .gguf), Git LFS pointers, HTML error pages,
 * or truncated downloads.
 */
object ModelFileInspector {

    const val DEFAULT_MIN_MODEL_BYTES: Long = 10L * 1024L * 1024L // 10 MB

    fun inspectFile(
        file: File,
        expectedFileName: String = file.name,
        minSizeBytes: Long = DEFAULT_MIN_MODEL_BYTES
    ): ModelInspectionResult {
        if (!file.exists() || !file.isFile) {
            return ModelInspectionResult.Invalid(
                "Model file not found on disk. Please import or download a .litertlm or .task model."
            )
        }
        val size = file.length()
        if (size <= 0L) {
            return ModelInspectionResult.Invalid(
                "Model file is empty (0 bytes). Please re-download a valid .litertlm or .task model."
            )
        }

        val header = ByteArray(minOf(size, 128L).toInt())
        FileInputStream(file).use { input ->
            var offset = 0
            while (offset < header.size) {
                val read = input.read(header, offset, header.size - offset)
                if (read <= 0) break
                offset += read
            }
        }

        val result = inspectHeader(
            fileName = expectedFileName,
            sizeBytes = size,
            headerBytes = header,
            minSizeBytes = minSizeBytes
        )

        // Additional ZIP end-of-central-directory check for ZIP-headed .task archives to catch truncated downloads
        if (result is ModelInspectionResult.Valid &&
            result.format == DetectedModelFormat.MEDIAPIPE_TASK &&
            isZipMagic(header) &&
            size >= 22L
        ) {
            if (!hasZipEndOfCentralDirectory(file)) {
                return ModelInspectionResult.Invalid(
                    "The .task model archive appears truncated or incomplete (${formatSize(size)}). " +
                        "Please delete and re-download the full file from Hugging Face."
                )
            }
        }

        return result
    }

    fun inspectHeader(
        fileName: String,
        sizeBytes: Long,
        headerBytes: ByteArray,
        minSizeBytes: Long = DEFAULT_MIN_MODEL_BYTES
    ): ModelInspectionResult {
        // Strip temporary transfer suffixes (.part / .tmp / .download) before inspecting extension
        val cleanName = stripTempSuffixes(fileName)
        val lowerName = cleanName.lowercase()
        val asciiPrefix = String(headerBytes, Charsets.US_ASCII)
        val trimmedPrefix = asciiPrefix.trimStart()

        // 1. Detect HTML / JSON / Hugging Face text error pages or Git LFS pointer stubs
        if (trimmedPrefix.startsWith("<!DOCTYPE", ignoreCase = true) ||
            trimmedPrefix.startsWith("<html", ignoreCase = true) ||
            trimmedPrefix.startsWith("<head", ignoreCase = true) ||
            trimmedPrefix.startsWith("<?xml", ignoreCase = true)
        ) {
            return ModelInspectionResult.Invalid(
                "This file is an HTML web page instead of a model binary (often caused by downloading a Hugging Face /blob/ link or gated model without login). Use a /resolve/main/ link or open the Hugging Face catalog."
            )
        }
        if (trimmedPrefix.startsWith("version https://git-lfs.github.com/spec/v1")) {
            return ModelInspectionResult.Invalid(
                "This file is only a tiny Git LFS pointer stub, not the actual model weights. Download the full binary file from Hugging Face."
            )
        }
        if (trimmedPrefix.startsWith("{") ||
            trimmedPrefix.startsWith("Entry not found", ignoreCase = true) ||
            trimmedPrefix.startsWith("Invalid username", ignoreCase = true) ||
            trimmedPrefix.startsWith("Access to model", ignoreCase = true) ||
            trimmedPrefix.startsWith("Repository not found", ignoreCase = true)
        ) {
            return ModelInspectionResult.Invalid(
                "This file contains a server error message instead of model weights (HTTP 401/403/404 from Hugging Face). Please check the model URL or license."
            )
        }

        // 2. Detect GGUF (llama.cpp) format which is incompatible with LiteRT-LM / MediaPipe
        if (asciiPrefix.startsWith("GGUF") || lowerName.endsWith(".gguf")) {
            return ModelInspectionResult.Invalid(
                "GGUF (llama.cpp) models are not supported by Android LiteRT-LM/MediaPipe. Please download a .litertlm or .task model from litert-community on Hugging Face."
            )
        }

        // 3. Detect safetensors / PyTorch pickle / ONNX / regular ZIP or APK files
        if (lowerName.endsWith(".zip") || lowerName.endsWith(".apk") || lowerName.endsWith(".aab")) {
            return ModelInspectionResult.Invalid(
                "This file ($cleanName) is a regular ZIP/APK archive, not an LLM model. Please select a .litertlm or .task model file."
            )
        }
        if (lowerName.endsWith(".safetensors") || lowerName.endsWith(".pt") || lowerName.endsWith(".pth") || lowerName.endsWith(".onnx")) {
            return ModelInspectionResult.Invalid(
                "Unsupported desktop model format ($cleanName). Android requires a mobile-quantized .litertlm or .task model from litert-community."
            )
        }

        // 4. Reject obviously truncated/tiny downloads
        if (sizeBytes < minSizeBytes) {
            return ModelInspectionResult.Invalid(
                "Model file is too small (${formatSize(sizeBytes)}) and looks incomplete or corrupted. Re-download the complete .litertlm or .task file."
            )
        }

        // 5. Identify LiteRT-LM format by magic bytes ("LITERTLM") or extension
        if (asciiPrefix.startsWith("LITERTLM") || lowerName.endsWith(".litertlm")) {
            return ModelInspectionResult.Valid(
                format = DetectedModelFormat.LITERT_LM,
                sizeBytes = sizeBytes
            )
        }

        // 6. Identify MediaPipe .task (ZIP or FlatBuffer-first bundle) or .bin / .tflite FlatBuffer
        val hasTfl3Magic = headerBytes.size >= 8 &&
            headerBytes[4] == 'T'.code.toByte() &&
            headerBytes[5] == 'F'.code.toByte() &&
            headerBytes[6] == 'L'.code.toByte() &&
            headerBytes[7] == '3'.code.toByte()

        if (isZipMagic(headerBytes) ||
            hasTfl3Magic ||
            lowerName.endsWith(".task") ||
            lowerName.endsWith(".bin") ||
            lowerName.endsWith(".tflite")
        ) {
            return ModelInspectionResult.Valid(
                format = DetectedModelFormat.MEDIAPIPE_TASK,
                sizeBytes = sizeBytes
            )
        }

        val hexPreview = headerBytes.take(8).joinToString(" ") { String.format("%02X", it) }
        return ModelInspectionResult.Invalid(
            "Unrecognized model file format ($cleanName, header: $hexPreview). Supported formats are LiteRT-LM (.litertlm) and MediaPipe (.task / .bin)."
        )
    }

    private fun stripTempSuffixes(name: String): String {
        var result = name
        while (true) {
            val lower = result.lowercase()
            result = when {
                lower.endsWith(".part") -> result.dropLast(5)
                lower.endsWith(".tmp") -> result.dropLast(4)
                lower.endsWith(".download") -> result.dropLast(9)
                else -> return result
            }
        }
    }

    private fun isZipMagic(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() && // 'P'
            bytes[1] == 0x4B.toByte() && // 'K'
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()
    }

    /**
     * Checks the tail of a ZIP archive (last 65 KB max) for the End-of-Central-Directory signature
     * (0x50 0x4B 0x05 0x06) without reading the multi-gigabyte file into RAM.
     */
    private fun hasZipEndOfCentralDirectory(file: File): Boolean {
        return runCatching {
            val length = file.length()
            val tailLen = minOf(length, 65_557L).toInt()
            val tail = ByteArray(tailLen)
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(length - tailLen)
                raf.readFully(tail)
            }
            for (i in tail.size - 22 downTo 0) {
                if (tail[i] == 0x50.toByte() &&
                    tail[i + 1] == 0x4B.toByte() &&
                    tail[i + 2] == 0x05.toByte() &&
                    tail[i + 3] == 0x06.toByte()
                ) {
                    return@runCatching true
                }
            }
            false
        }.getOrDefault(true)
    }

    private fun formatSize(bytes: Long): String {
        return when {
            bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> String.format("%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
