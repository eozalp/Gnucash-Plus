package com.example.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.model.Account
import com.example.model.PendingAiProposal
import com.example.model.VoiceMemo
import com.example.ui.i18n.AppLanguage
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext

enum class LlmBackendChoice(val label: String) {
    CPU("CPU"),
    GPU("GPU")
}

data class ImportedModelInfo(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long
) {
    val sizeReadable: String
        get() {
            val mb = sizeBytes / (1024.0 * 1024.0)
            return if (mb >= 1024.0) {
                String.format("%.2f GB", mb / 1024.0)
            } else {
                String.format("%.1f MB", mb)
            }
        }
}

sealed class LlmEngineState {
    data object NoModel : LlmEngineState()
    data class Importing(val fileName: String, val progress: Float) : LlmEngineState()
    data object Sleeping : LlmEngineState()
    data object WakingUp : LlmEngineState()
    data class Processing(
        val currentIndex: Int,
        val totalCount: Int,
        val currentMemoText: String
    ) : LlmEngineState()
    data class Error(val message: String) : LlmEngineState()
}

/**
 * Real on-device Local LLM engine powered by MediaPipe Tasks GenAI (LlmInference).
 * - Imports a model file (.task / .bin / .litertlm) ONCE from the user's filesystem via SAF.
 * - Keeps the model completely unloaded (SLEEPING, 0 MB RAM) during normal app usage.
 * - Wakes up ONLY when batch processing voice memos, processes them one by one with isolated
 *   sessions, and immediately closes native resources (goes back to SLEEP) in a finally block.
 */
class LocalLlmEngine(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val modelsDir = File(appContext.filesDir, "llm_models").apply { mkdirs() }
    private val engineMutex = Mutex()

    private var llmInference: LlmInference? = null

    private val _modelInfo = MutableStateFlow<ImportedModelInfo?>(null)
    val modelInfo: StateFlow<ImportedModelInfo?> = _modelInfo.asStateFlow()

    private val _backend = MutableStateFlow(LlmBackendChoice.CPU)
    val backend: StateFlow<LlmBackendChoice> = _backend.asStateFlow()

    private val _state = MutableStateFlow<LlmEngineState>(LlmEngineState.NoModel)
    val state: StateFlow<LlmEngineState> = _state.asStateFlow()

    init {
        val savedBackend = prefs.getString(KEY_BACKEND, LlmBackendChoice.CPU.name)
        _backend.value = runCatching { LlmBackendChoice.valueOf(savedBackend ?: "CPU") }
            .getOrDefault(LlmBackendChoice.CPU)
        refreshImportedModel()
    }

    fun refreshImportedModel() {
        val savedPath = prefs.getString(KEY_MODEL_PATH, null)
        val file = savedPath?.let { File(it) }
        if (file != null && file.exists() && file.length() > 0L) {
            _modelInfo.value = ImportedModelInfo(
                fileName = file.name,
                absolutePath = file.absolutePath,
                sizeBytes = file.length()
            )
            if (_state.value is LlmEngineState.NoModel) {
                _state.value = LlmEngineState.Sleeping
            }
        } else {
            _modelInfo.value = null
            _state.value = LlmEngineState.NoModel
        }
    }

    fun setBackend(choice: LlmBackendChoice) {
        _backend.value = choice
        prefs.edit().putString(KEY_BACKEND, choice.name).apply()
    }

    /**
     * Copies a user-selected LLM model file from SAF [uri] once into app-private storage.
     */
    suspend fun importModelFromUri(uri: Uri): Result<ImportedModelInfo> = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            sleepInternal()
            try {
                val (displayName, expectedSize) = queryUriMetadata(uri)
                val safeName = displayName
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .ifBlank { "local_llm_model.task" }

                _state.value = LlmEngineState.Importing(safeName, 0f)

                // Clean previous models so we don't waste gigabytes of device storage
                modelsDir.listFiles()?.forEach { oldFile ->
                    if (oldFile.name != safeName) oldFile.delete()
                }

                val targetFile = File(modelsDir, safeName)
                val tempFile = File(modelsDir, "$safeName.part")

                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(1024 * 256) // 256 KB chunks
                        var totalRead = 0L
                        var bytesRead = input.read(buffer)
                        while (bytesRead >= 0) {
                            coroutineContext.ensureActive()
                            output.write(buffer, 0, bytesRead)
                            totalRead += bytesRead
                            val progress = if (expectedSize > 0L) {
                                (totalRead.toFloat() / expectedSize.toFloat()).coerceIn(0f, 0.99f)
                            } else {
                                0.5f
                            }
                            _state.value = LlmEngineState.Importing(safeName, progress)
                            bytesRead = input.read(buffer)
                        }
                        output.flush()
                    }
                } ?: throw IllegalStateException("Cannot open selected model file.")

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                val info = ImportedModelInfo(
                    fileName = targetFile.name,
                    absolutePath = targetFile.absolutePath,
                    sizeBytes = targetFile.length()
                )
                prefs.edit().putString(KEY_MODEL_PATH, info.absolutePath).apply()
                _modelInfo.value = info
                _state.value = LlmEngineState.Sleeping
                Result.success(info)
            } catch (ce: CancellationException) {
                refreshImportedModel()
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Failed to import model", e)
                _state.value = LlmEngineState.Error(e.localizedMessage ?: "Failed to import model file")
                Result.failure(e)
            }
        }
    }

    /**
     * Downloads a MediaPipe .task/.bin model directly from a Hugging Face resolve URL
     * into app-private storage, properly following cross-host CDN redirects.
     */
    suspend fun downloadModelFromUrl(
        downloadUrl: String,
        targetFileName: String,
        hfToken: String? = null
    ): Result<ImportedModelInfo> = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            sleepInternal()
            val safeName = targetFileName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "hf_model.task" }
            val tempFile = File(modelsDir, "$safeName.part")
            try {
                _state.value = LlmEngineState.Importing(safeName, 0f)

                var currentUrl = downloadUrl.trim()
                var redirects = 0
                var connection: java.net.HttpURLConnection? = null
                val initialHost = java.net.URL(currentUrl).host

                while (redirects < 10) {
                    val url = java.net.URL(currentUrl)
                    val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000
                        readTimeout = 60_000
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "GnuCashPocket-Android/3.0")
                        if (!hfToken.isNullOrBlank() && url.host.equals(initialHost, ignoreCase = true)) {
                            setRequestProperty("Authorization", "Bearer ${hfToken.trim()}")
                        }
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location")
                        conn.disconnect()
                        if (location.isNullOrBlank()) {
                            throw IllegalStateException("Redirect missing Location header (HTTP $code)")
                        }
                        currentUrl = java.net.URL(url, location).toString()
                        redirects++
                    } else {
                        connection = conn
                        break
                    }
                }

                val activeConn = connection ?: throw IllegalStateException("Too many redirects while downloading model.")
                try {
                    val code = activeConn.responseCode
                    if (code == 401 || code == 403) {
                        throw IllegalStateException(
                            "HTTP $code: This Hugging Face model is gated. Accept its license on huggingface.co and provide your HF Access Token, or download via browser and import from storage."
                        )
                    }
                    if (code !in 200..299) {
                        throw IllegalStateException("Download failed with HTTP $code.")
                    }

                    val expectedSize = activeConn.contentLengthLong
                    modelsDir.listFiles()?.forEach { oldFile ->
                        if (oldFile.name != safeName && oldFile.name != tempFile.name) oldFile.delete()
                    }

                    activeConn.inputStream.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(1024 * 256)
                            var totalRead = 0L
                            var lastEmittedPct = -1
                            var bytesRead = input.read(buffer)
                            while (bytesRead >= 0) {
                                coroutineContext.ensureActive()
                                output.write(buffer, 0, bytesRead)
                                totalRead += bytesRead
                                val progress = if (expectedSize > 0L) {
                                    (totalRead.toFloat() / expectedSize.toFloat()).coerceIn(0f, 0.99f)
                                } else {
                                    0.5f
                                }
                                val pct = (progress * 100).toInt()
                                if (pct != lastEmittedPct) {
                                    lastEmittedPct = pct
                                    _state.value = LlmEngineState.Importing(safeName, progress)
                                }
                                bytesRead = input.read(buffer)
                            }
                            output.flush()
                        }
                    }
                } finally {
                    activeConn.disconnect()
                }

                val targetFile = File(modelsDir, safeName)
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                val info = ImportedModelInfo(
                    fileName = targetFile.name,
                    absolutePath = targetFile.absolutePath,
                    sizeBytes = targetFile.length()
                )
                prefs.edit().putString(KEY_MODEL_PATH, info.absolutePath).apply()
                _modelInfo.value = info
                _state.value = LlmEngineState.Sleeping
                Result.success(info)
            } catch (ce: CancellationException) {
                runCatching { tempFile.delete() }
                refreshImportedModel()
                throw ce
            } catch (e: Exception) {
                runCatching { tempFile.delete() }
                Log.e(TAG, "Failed to download model from Hugging Face", e)
                _state.value = LlmEngineState.Error(e.localizedMessage ?: "Failed to download model")
                Result.failure(e)
            }
        }
    }

    suspend fun removeImportedModel() = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            sleepInternal()
            modelsDir.listFiles()?.forEach { it.delete() }
            prefs.edit().remove(KEY_MODEL_PATH).apply()
            _modelInfo.value = null
            _state.value = LlmEngineState.NoModel
        }
    }

    /**
     * Wakes up the local LLM from disk, processes all [memos] one by one against the
     * [accounts] Chart of Accounts, invokes [onMemoProcessed] for each memo's generated
     * Confirm Widgets, and AUTOMATICALLY puts the LLM back to sleep when finished.
     */
    suspend fun wakeProcessAndSleep(
        memos: List<VoiceMemo>,
        accounts: List<Account>,
        language: AppLanguage,
        defaultCurrency: String,
        onMemoProcessed: suspend (VoiceMemo, List<PendingAiProposal>) -> Unit,
        onMemoFailed: suspend (VoiceMemo, String) -> Unit
    ) = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            val info = _modelInfo.value
            if (info == null || !File(info.absolutePath).exists()) {
                _state.value = LlmEngineState.NoModel
                return@withLock
            }
            if (memos.isEmpty()) {
                _state.value = LlmEngineState.Sleeping
                return@withLock
            }

            try {
                // 1. WAKE UP local LLM engine
                _state.value = LlmEngineState.WakingUp
                val preferredBackend = when (_backend.value) {
                    LlmBackendChoice.GPU -> LlmInference.Backend.GPU
                    LlmBackendChoice.CPU -> LlmInference.Backend.CPU
                }
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(info.absolutePath)
                    .setMaxTokens(1024)
                    .setPreferredBackend(preferredBackend)
                    .build()

                val engine = LlmInference.createFromOptions(appContext, options)
                llmInference = engine

                // 2. PROCESS ONE BY ONE with fresh session per voice memo
                memos.forEachIndexed { index, memo ->
                    coroutineContext.ensureActive()
                    _state.value = LlmEngineState.Processing(
                        currentIndex = index + 1,
                        totalCount = memos.size,
                        currentMemoText = memo.text
                    )

                    val prompt = LlmPromptAndParser.buildPrompt(
                        memoText = memo.text,
                        accounts = accounts,
                        language = language,
                        defaultCurrency = defaultCurrency
                    )

                    var session: LlmInferenceSession? = null
                    try {
                        val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                            .setTemperature(0.15f)
                            .setTopK(20)
                            .setTopP(0.9f)
                            .build()
                        session = LlmInferenceSession.createFromOptions(engine, sessionOptions)
                        session.addQueryChunk(prompt)
                        val rawResponse = session.generateResponse()

                        val proposals = LlmPromptAndParser.parseProposals(
                            rawLlmOutput = rawResponse,
                            sourceMemoId = memo.id,
                            sourceText = memo.text,
                            accounts = accounts,
                            defaultCurrency = defaultCurrency
                        )
                        if (proposals.isNotEmpty()) {
                            onMemoProcessed(memo, proposals)
                        } else {
                            onMemoFailed(memo, "Model response could not be parsed as transaction JSON.")
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (itemError: Exception) {
                        Log.e(TAG, "Error processing memo ${memo.id}", itemError)
                        onMemoFailed(memo, itemError.localizedMessage ?: "Inference error")
                    } finally {
                        runCatching { session?.close() }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Failed to wake up local LLM", e)
                _state.value = LlmEngineState.Error(
                    e.localizedMessage ?: "Unable to load local LLM model. Verify it is a valid MediaPipe .task or .bin model."
                )
                return@withLock
            } finally {
                // 3. ALWAYS GO BACK TO SLEEP when batch finishes or fails
                sleepInternal()
                if (_state.value !is LlmEngineState.Error && _modelInfo.value != null) {
                    _state.value = LlmEngineState.Sleeping
                }
            }
        }
    }

    suspend fun sleepNow() = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            sleepInternal()
            _state.value = if (_modelInfo.value != null) {
                LlmEngineState.Sleeping
            } else {
                LlmEngineState.NoModel
            }
        }
    }

    fun releaseOnDestroy() {
        sleepInternal()
    }

    private fun sleepInternal() {
        runCatching { llmInference?.close() }
        llmInference = null
    }

    private fun queryUriMetadata(uri: Uri): Pair<String, Long> {
        var name = "local_llm.task"
        var size = -1L
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) {
                    cursor.getString(nameIndex)?.let { name = it }
                }
                if (sizeIndex >= 0) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }
        return name to size
    }

    companion object {
        private const val TAG = "LocalLlmEngine"
        private const val PREFS_NAME = "gnucash_local_llm"
        private const val KEY_MODEL_PATH = "imported_model_path"
        private const val KEY_BACKEND = "llm_backend"
    }
}
