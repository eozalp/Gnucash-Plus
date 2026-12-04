package com.example.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persistent on-device diagnostic logger for debugging Local LLM imports,
 * Hugging Face downloads, LiteRT-LM / MediaPipe initialization, and inference.
 * Never logs secrets or API keys.
 */
object AppDebugLog {

    private const val TAG = "GnuCashDebugLog"
    private const val MAX_LINES = 400
    private const val LOG_FILE_NAME = "gnucash_debug.log"

    private val lock = Any()
    private val lines = ArrayDeque<String>(MAX_LINES + 16)
    private var logFile: File? = null
    private var appContextRef: Context? = null

    private val _entriesCount = MutableStateFlow(0)
    val entriesCount: StateFlow<Int> = _entriesCount.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            if (appContextRef != null) return
            val appCtx = context.applicationContext
            appContextRef = appCtx
            val file = File(appCtx.filesDir, LOG_FILE_NAME)
            logFile = file
            if (file.exists()) {
                runCatching {
                    val saved = file.readLines().takeLast(MAX_LINES)
                    lines.clear()
                    lines.addAll(saved)
                    _entriesCount.value = lines.size
                }
            }
        }
        i("APP", "Session started (SDK ${Build.VERSION.SDK_INT}, ${Build.MANUFACTURER} ${Build.MODEL})")
    }

    fun i(category: String, message: String) = append("INFO", category, message, null)
    fun w(category: String, message: String, throwable: Throwable? = null) = append("WARN", category, message, throwable)
    fun e(category: String, message: String, throwable: Throwable? = null) = append("ERR ", category, message, throwable)

    private fun append(level: String, category: String, message: String, throwable: Throwable?) {
        val ts = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val baseLine = "[$ts][$level][$category] $message"
        val extra = if (throwable != null) {
            val sb = StringBuilder()
            var curr: Throwable? = throwable
            var depth = 0
            while (curr != null && depth < 4) {
                val prefix = if (depth == 0) "  Exception: " else "  Caused by: "
                sb.append("\n").append(prefix)
                    .append(curr.javaClass.name).append(": ")
                    .append(curr.message ?: "(no message)")
                curr = curr.cause
                depth++
            }
            val topFrames = throwable.stackTrace.take(5)
            for (frame in topFrames) {
                sb.append("\n    at ").append(frame.toString())
            }
            sb.toString()
        } else {
            ""
        }
        val entry = baseLine + extra

        runCatching {
            when (level) {
                "ERR " -> Log.e(TAG, entry)
                "WARN" -> Log.w(TAG, entry)
                else -> Log.i(TAG, entry)
            }
        }

        synchronized(lock) {
            lines.addLast(entry)
            while (lines.size > MAX_LINES) {
                lines.removeFirst()
            }
            _entriesCount.value = lines.size
            persistLocked()
        }
    }

    fun clear() {
        synchronized(lock) {
            lines.clear()
            _entriesCount.value = 0
            runCatching { logFile?.delete() }
        }
        i("APP", "Debug log cleared by user")
    }

    fun buildFullReport(
        context: Context,
        importedModel: ImportedModelInfo?,
        llmBackend: LlmBackendChoice,
        llmStateLabel: String,
        hasHfToken: Boolean
    ): String {
        val sb = StringBuilder()
        sb.appendLine("=== GnuCash Pocket Diagnostic Log ===")
        sb.appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())}")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        sb.appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        sb.appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")

        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val mi = ActivityManager.MemoryInfo()
                am.getMemoryInfo(mi)
                val totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
                val availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0)
                sb.appendLine(
                    String.format(
                        Locale.US,
                        "RAM: %.2f GB available / %.2f GB total (lowMemory=%s)",
                        availGb,
                        totalGb,
                        mi.lowMemory
                    )
                )
            }
        }

        runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
            sb.appendLine(String.format(Locale.US, "App Storage Free: %.2f GB", freeGb))
        }

        sb.appendLine("--- Local LLM Snapshot ---")
        sb.appendLine("State: $llmStateLabel")
        sb.appendLine("Backend Preference: ${llmBackend.label}")
        sb.appendLine("HF API Key Saved: $hasHfToken")
        if (importedModel != null) {
            val f = File(importedModel.absolutePath)
            sb.appendLine("Model File: ${importedModel.fileName}")
            sb.appendLine("Model Size: ${importedModel.sizeBytes} bytes (${importedModel.sizeReadable})")
            sb.appendLine("Model Exists: ${f.exists()} (canRead=${f.canRead()})")
            if (f.exists() && f.length() > 0L) {
                val preview = readHeaderDiagnostics(f)
                sb.appendLine("Header Hex (16B): ${preview.first}")
                sb.appendLine("Header ASCII: ${preview.second}")
                val inspection = ModelFileInspector.inspectFile(f, expectedFileName = importedModel.fileName)
                sb.appendLine("Inspector Check: $inspection")
            }
        } else {
            sb.appendLine("Model File: (none)")
        }

        sb.appendLine("--- Event Log ---")
        synchronized(lock) {
            if (lines.isEmpty()) {
                sb.appendLine("(no events recorded yet)")
            } else {
                lines.forEach { sb.appendLine(it) }
            }
        }
        sb.appendLine("=== End of Diagnostic Log ===")
        return sb.toString()
    }

    private fun readHeaderDiagnostics(file: File): Pair<String, String> {
        return runCatching {
            val buf = ByteArray(16)
            val read = FileInputStream(file).use { it.read(buf) }.coerceAtLeast(0)
            val slice = buf.copyOf(read)
            val hex = slice.joinToString(" ") { String.format("%02X", it) }
            val ascii = slice.map { b ->
                val c = b.toInt() and 0xFF
                if (c in 32..126) c.toChar() else '.'
            }.joinToString("")
            hex to ascii
        }.getOrDefault("err" to "err")
    }

    private fun persistLocked() {
        val file = logFile ?: return
        runCatching {
            file.writeText(lines.joinToString("\n"))
        }
    }
}
