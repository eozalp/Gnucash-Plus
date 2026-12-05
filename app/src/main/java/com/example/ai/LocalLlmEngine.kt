package com.example.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.local.MerchantRuleEntity
import com.example.model.Account
import com.example.model.PendingAiProposal
import com.example.model.VoiceMemo
import com.example.ui.i18n.AppLanguage
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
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
 * Dual-Engine on-device Local LLM runner supporting BOTH:
 * - Google AI Edge LiteRT-LM (`com.google.ai.edge.litertlm.Engine`) for `.litertlm` models
 * - MediaPipe Tasks GenAI (`LlmInference`) for legacy `.task` / `.bin` models
 *
 * Lifecycle guarantees:
 * - Imports or downloads a model ONCE into app-private storage with pre-flight integrity checks.
 * - Keeps both native runtimes completely closed (SLEEPING, 0 MB RAM) during normal app usage.
 * - Wakes up ONLY during batch processing, processes each voice memo in an isolated session,
 *   and ALWAYS closes native resources in a `finally` block so the LLM returns to sleep.
 */
class LocalLlmEngine(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val modelsDir = File(appContext.filesDir, "llm_models").apply { mkdirs() }
    private val engineMutex = Mutex()

    private var litertEngine: Engine? = null
    private var llmInference: LlmInference? = null

    private val _modelInfo = MutableStateFlow<ImportedModelInfo?>(null)
    val modelInfo: StateFlow<ImportedModelInfo?> = _modelInfo.asStateFlow()

    private val _backend = MutableStateFlow(LlmBackendChoice.CPU)
    val backend: StateFlow<LlmBackendChoice> = _backend.asStateFlow()

    private val _state = MutableStateFlow<LlmEngineState>(LlmEngineState.NoModel)
    val state: StateFlow<LlmEngineState> = _state.asStateFlow()

    private val _savedHfToken = MutableStateFlow(prefs.getString(KEY_HF_TOKEN, "") ?: "")
    val savedHfToken: StateFlow<String> = _savedHfToken.asStateFlow()

    init {
        AppDebugLog.init(appContext)
        val savedBackend = prefs.getString(KEY_BACKEND, LlmBackendChoice.CPU.name)
        _backend.value = runCatching { LlmBackendChoice.valueOf(savedBackend ?: "CPU") }
            .getOrDefault(LlmBackendChoice.CPU)
        refreshImportedModel()
    }

    fun saveHfToken(token: String) {
        val cleaned = token.trim()
        _savedHfToken.value = cleaned
        if (cleaned.isEmpty()) {
            prefs.edit().remove(KEY_HF_TOKEN).apply()
        } else {
            prefs.edit().putString(KEY_HF_TOKEN, cleaned).apply()
        }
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
     * Copies a user-selected LLM model file (.litertlm / .task / .bin) from SAF [uri]
     * once into app-private storage, validating file magic bytes and integrity before saving.
     */
    suspend fun importModelFromUri(uri: Uri): Result<ImportedModelInfo> = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            sleepInternal()
            var tempFile: File? = null
            try {
                val (displayName, expectedSize) = queryUriMetadata(uri)
                val safeName = displayName
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .ifBlank { "local_llm_model.litertlm" }
                AppDebugLog.i("IMPORT", "Starting SAF import: displayName='$displayName', safeName='$safeName', reportedSize=$expectedSize")

                _state.value = LlmEngineState.Importing(safeName, 0f)

                val partFile = File(modelsDir, "$safeName.part")
                tempFile = partFile

                var totalRead = 0L
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(1024 * 256) // 256 KB chunks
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
                } ?: throw IllegalStateException("Cannot open selected model file.")

                AppDebugLog.i("IMPORT", "Copied $totalRead bytes to temp file. Running ModelFileInspector...")
                // Validate header & integrity before committing and deleting any previous working model
                when (val check = ModelFileInspector.inspectFile(partFile, expectedFileName = safeName)) {
                    is ModelInspectionResult.Invalid -> {
                        AppDebugLog.e("IMPORT", "Validation rejected '$safeName': ${check.reason}")
                        partFile.delete()
                        throw IllegalArgumentException(check.reason)
                    }
                    is ModelInspectionResult.Valid -> {
                        AppDebugLog.i("IMPORT", "Validation OK: format=${check.format}, size=${check.sizeBytes}")
                    }
                }

                // Clean previous models so we don't waste gigabytes of device storage
                modelsDir.listFiles()?.forEach { oldFile ->
                    if (oldFile.name != safeName && oldFile.name != partFile.name) oldFile.delete()
                }

                val targetFile = File(modelsDir, safeName)
                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }

                val info = ImportedModelInfo(
                    fileName = targetFile.name,
                    absolutePath = targetFile.absolutePath,
                    sizeBytes = targetFile.length()
                )
                prefs.edit().putString(KEY_MODEL_PATH, info.absolutePath).apply()
                _modelInfo.value = info
                _state.value = LlmEngineState.Sleeping
                AppDebugLog.i("IMPORT", "SAF import complete: ${info.fileName} (${info.sizeReadable})")
                Result.success(info)
            } catch (ce: CancellationException) {
                AppDebugLog.w("IMPORT", "SAF import cancelled by user")
                runCatching { tempFile?.delete() }
                refreshImportedModel()
                throw ce
            } catch (e: Exception) {
                runCatching { tempFile?.delete() }
                Log.e(TAG, "Failed to import model", e)
                AppDebugLog.e("IMPORT", "SAF import failed", e)
                _state.value = LlmEngineState.Error(e.localizedMessage ?: "Failed to import model file")
                Result.failure(e)
            }
        }
    }

    /**
     * Downloads a `.litertlm` or `.task` model directly from a Hugging Face resolve URL
     * into app-private storage, validating content type, full byte length, and file magic header.
     */
    suspend fun downloadModelFromUrl(
        downloadUrl: String,
        targetFileName: String,
        hfToken: String? = null
    ): Result<ImportedModelInfo> = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            sleepInternal()
            val normalizedUrl = normalizeHuggingFaceUrl(downloadUrl)
            val inferredName = targetFileName.ifBlank {
                normalizedUrl.substringAfterLast('/').substringBefore('?').ifBlank { "hf_model.litertlm" }
            }
            val safeName = inferredName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "hf_model.litertlm" }
            val tempFile = File(modelsDir, "$safeName.part")
            val effectiveToken = hfToken?.trim()?.takeIf { it.isNotBlank() }
                ?: _savedHfToken.value.trim().takeIf { it.isNotBlank() }
            if (!hfToken.isNullOrBlank()) {
                saveHfToken(hfToken)
            }
            try {
                _state.value = LlmEngineState.Importing(safeName, 0f)
                AppDebugLog.i("HF_DL", "Starting download: url='$normalizedUrl', target='$safeName', hasToken=${!effectiveToken.isNullOrBlank()}")

                var currentUrl = normalizedUrl
                var redirects = 0
                var connection: java.net.HttpURLConnection? = null
                val initialHost = java.net.URL(currentUrl).host

                while (redirects < 10) {
                    val url = java.net.URL(currentUrl)
                    val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000
                        readTimeout = 90_000
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "GnuCashPocket-Android/3.2")
                        if (!effectiveToken.isNullOrBlank() && url.host.equals(initialHost, ignoreCase = true)) {
                            setRequestProperty("Authorization", "Bearer $effectiveToken")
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
                        AppDebugLog.i("HF_DL", "Redirect #$redirects (HTTP $code) -> host=${java.net.URL(currentUrl).host}")
                    } else {
                        connection = conn
                        break
                    }
                }

                val activeConn = connection ?: throw IllegalStateException("Too many redirects while downloading model.")
                var expectedSize = -1L
                var totalRead = 0L
                try {
                    val code = activeConn.responseCode
                    val contentType = activeConn.contentType.orEmpty().lowercase()
                    expectedSize = activeConn.contentLengthLong
                    AppDebugLog.i("HF_DL", "HTTP $code, contentType='$contentType', contentLength=$expectedSize")

                    if (code == 401 || code == 403) {
                        throw IllegalStateException(
                            "HTTP $code: This Hugging Face model is gated. Accept its license on huggingface.co and provide your HF Access Token, or download via browser and import from storage."
                        )
                    }
                    if (code == 404) {
                        throw IllegalStateException(
                            "HTTP 404: Model file not found at this Hugging Face URL. Open the repo in browser to pick the latest .litertlm or .task file."
                        )
                    }
                    if (code !in 200..299) {
                        throw IllegalStateException("Download failed with HTTP $code.")
                    }

                    if (contentType.startsWith("text/html") || contentType.startsWith("application/json")) {
                        throw IllegalStateException(
                            "Hugging Face returned a web/error page ($contentType) instead of model weights. Check if the model requires license approval or an HF token."
                        )
                    }

                    activeConn.inputStream.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(1024 * 256)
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

                AppDebugLog.i("HF_DL", "Downloaded $totalRead bytes (expected=$expectedSize). Running ModelFileInspector...")
                if (expectedSize > 0L && totalRead != expectedSize) {
                    throw IllegalStateException(
                        "Download interrupted before completion ($totalRead / $expectedSize bytes). Please retry on a stable Wi-Fi connection."
                    )
                }

                when (val check = ModelFileInspector.inspectFile(tempFile, expectedFileName = safeName)) {
                    is ModelInspectionResult.Invalid -> {
                        AppDebugLog.e("HF_DL", "Downloaded file rejected: ${check.reason}")
                        throw IllegalStateException(check.reason)
                    }
                    is ModelInspectionResult.Valid -> {
                        AppDebugLog.i("HF_DL", "Downloaded file valid: format=${check.format}, size=${check.sizeBytes}")
                    }
                }

                modelsDir.listFiles()?.forEach { oldFile ->
                    if (oldFile.name != safeName && oldFile.name != tempFile.name) oldFile.delete()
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
                AppDebugLog.i("HF_DL", "Download complete & ready: ${info.fileName} (${info.sizeReadable})")
                Result.success(info)
            } catch (ce: CancellationException) {
                AppDebugLog.w("HF_DL", "Download cancelled by user")
                runCatching { tempFile.delete() }
                refreshImportedModel()
                throw ce
            } catch (e: Exception) {
                runCatching { tempFile.delete() }
                Log.e(TAG, "Failed to download model from Hugging Face", e)
                AppDebugLog.e("HF_DL", "Download failed", e)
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
     * Wakes up the local LLM from disk (automatically choosing LiteRT-LM for `.litertlm` or
     * MediaPipe Tasks GenAI for `.task`/`.bin`, with GPU->CPU and cross-engine fallbacks),
     * processes all [memos] one by one against [accounts], and AUTOMATICALLY sleeps when done.
     */
    suspend fun wakeProcessAndSleep(
        memos: List<VoiceMemo>,
        accounts: List<Account>,
        language: AppLanguage,
        defaultCurrency: String,
        accountUsageCounts: Map<String, Int> = emptyMap(),
        historicalExamples: List<HistoricalLedgerExample> = emptyList(),
        merchantRules: List<MerchantRuleEntity> = emptyList(),
        accountKeywords: Map<String, List<String>> = emptyMap(),
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap(),
        onMemoProcessed: suspend (VoiceMemo, List<PendingAiProposal>) -> Unit,
        onMemoFailed: suspend (VoiceMemo, String) -> Unit
    ) = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            val info = _modelInfo.value
            val modelFile = info?.let { File(it.absolutePath) }
            if (info == null || modelFile == null || !modelFile.exists()) {
                _state.value = LlmEngineState.NoModel
                return@withLock
            }
            if (memos.isEmpty()) {
                _state.value = LlmEngineState.Sleeping
                return@withLock
            }

            // 0. Pre-flight model validation before touching native C++ libraries
            val detectedFormat = when (val inspection = ModelFileInspector.inspectFile(modelFile, expectedFileName = info.fileName)) {
                is ModelInspectionResult.Invalid -> {
                    AppDebugLog.e("LLM", "Pre-flight check failed for '${info.fileName}': ${inspection.reason}")
                    _state.value = LlmEngineState.Error(inspection.reason)
                    return@withLock
                }
                is ModelInspectionResult.Valid -> {
                    AppDebugLog.i("LLM", "Wake-up start: file='${info.fileName}', size=${info.sizeBytes}, format=${inspection.format}, backend=${_backend.value}, memos=${memos.size}")
                    inspection.format
                }
            }

            try {
                // 1. WAKE UP appropriate native runtime
                _state.value = LlmEngineState.WakingUp
                val t0 = System.currentTimeMillis()
                val activeRunner = initializeRunner(modelFile, detectedFormat, _backend.value)
                AppDebugLog.i("LLM", "Engine awake in ${System.currentTimeMillis() - t0} ms")

                val effectiveMaxTokens = inferSafeMaxTokens(info.fileName, defaultLimit = 2048)
                val accountNameById = accounts.associate { it.id to it.name }

                suspend fun runSinglePass(
                    queryText: String,
                    sourceMemoId: String,
                    displaySourceText: String,
                    label: String,
                    maxRouterPicked: Int
                ): Pair<List<PendingAiProposal>, String> {
                    coroutineContext.ensureActive()
                    val useTwoStageForMemo = LlmPromptAndParser.shouldUseTwoStageRouting(
                        accounts = accounts,
                        defaultCurrency = defaultCurrency,
                        maxModelTokens = effectiveMaxTokens,
                        memoText = queryText,
                        accountFlowRoles = accountFlowRoles
                    )
                    val routedFolders: Set<String> = if (useTwoStageForMemo) {
                        val routerCtx = LlmPromptAndParser.buildBranchRouterContext(
                            memoText = queryText,
                            accounts = accounts,
                            defaultCurrency = defaultCurrency,
                            maxModelTokens = effectiveMaxTokens,
                            accountKeywords = accountKeywords,
                            accountFlowRoles = accountFlowRoles
                        )
                        val rStart = System.currentTimeMillis()
                        val rawBranches = activeRunner.generate(routerCtx.prompt)
                        val picked = LlmPromptAndParser.parseRoutedBranchKeys(
                            rawRouterOutput = rawBranches,
                            branchIdToFolderKey = routerCtx.branchIdToFolderKey,
                            maxPicked = maxRouterPicked
                        )
                        AppDebugLog.i(
                            "LLM",
                            "Stage-1 Router [$label] (${System.currentTimeMillis() - rStart}ms): scope=${routerCtx.actionScope}, pruned=${routerCtx.prunedAccountCount}, branches=${routerCtx.totalBranches}, chars=${routerCtx.prompt.length}, estTokens~${routerCtx.estimatedPromptTokens}/$effectiveMaxTokens, picked=${picked.size} (${picked.joinToString(",")}) | raw=${rawBranches.replace('\n', ' ').take(90)}"
                        )
                        picked
                    } else {
                        emptySet()
                    }

                    val promptCtx = LlmPromptAndParser.buildPromptContext(
                        memoText = queryText,
                        accounts = accounts,
                        language = language,
                        defaultCurrency = defaultCurrency,
                        maxModelTokens = effectiveMaxTokens,
                        accountUsageCounts = accountUsageCounts,
                        historicalExamples = historicalExamples,
                        merchantRules = merchantRules,
                        accountKeywords = accountKeywords,
                        prioritizedFolderKeys = routedFolders,
                        accountFlowRoles = accountFlowRoles
                    )

                    AppDebugLog.i(
                        "LLM",
                        "Prompt ready [$label ${promptCtx.coverageMode}]: scope=${promptCtx.actionScope}, pruned=${promptCtx.prunedAccountCount}/${promptCtx.totalUsableAccounts}, selected=${promptCtx.selectedAccountCount} (${promptCtx.coveragePercent}%), hist=${promptCtx.matchedHistoryCount}, chars=${promptCtx.prompt.length}, estTokens~${promptCtx.estimatedPromptTokens}/$effectiveMaxTokens"
                    )

                    val inferStart = System.currentTimeMillis()
                    val rawResponse = activeRunner.generate(promptCtx.prompt)
                    val inferMs = System.currentTimeMillis() - inferStart
                    val parsed = LlmPromptAndParser.parseProposals(
                        rawLlmOutput = rawResponse,
                        sourceMemoId = sourceMemoId,
                        sourceText = queryText,
                        accounts = accounts,
                        defaultCurrency = defaultCurrency,
                        indexToAccount = promptCtx.indexToAccount,
                        accountFlowRoles = accountFlowRoles
                    ).map { it.copy(sourceText = displaySourceText) }

                    AppDebugLog.i(
                        "LLM",
                        "Pass [$label] finished in ${inferMs}ms (outChars=${rawResponse.length}, proposals=${parsed.size})"
                    )
                    return parsed to rawResponse
                }

                // 2. PROCESS ONE BY ONE with isolated session/conversation per voice memo
                memos.forEachIndexed { index, memo ->
                    coroutineContext.ensureActive()
                    _state.value = LlmEngineState.Processing(
                        currentIndex = index + 1,
                        totalCount = memos.size,
                        currentMemoText = memo.text
                    )

                    try {
                        val multi = LlmPromptAndParser.analyzeMultiItemMemo(memo.text)
                        val memoTag = "${index + 1}/${memos.size}"
                        var finalProposals: List<PendingAiProposal>
                        var lastRaw: String

                        if (!multi.isMultiItem || multi.subMemoClauses.size < 2) {
                            val (singleProps, raw) = runSinglePass(
                                queryText = memo.text,
                                sourceMemoId = memo.id,
                                displaySourceText = memo.text,
                                label = "memo $memoTag",
                                maxRouterPicked = 4
                            )
                            finalProposals = singleProps
                            lastRaw = raw
                        } else {
                            val cappedClauses = multi.subMemoClauses.take(6)
                            AppDebugLog.i(
                                "LLM",
                                "Multi-item memo $memoTag detected: expected=${multi.itemAmounts.size} (${if (multi.isSplitPayment) "split" else if (multi.hasMixedPaymentSources) "mixed-sources" else "items"}), clauses=${cappedClauses.joinToString(" | ")}"
                            )

                            // Mixed payment sources (e.g. nakit + banka) or 4+ items fan out directly per clean clause for maximum accuracy
                            var arrayProps = emptyList<PendingAiProposal>()
                            var arrayRaw = ""
                            val tryArrayFirst = !multi.hasMixedPaymentSources &&
                                (cappedClauses.size <= 3 || effectiveMaxTokens >= 2048)
                            if (tryArrayFirst) {
                                val (p, r) = runSinglePass(
                                    queryText = memo.text,
                                    sourceMemoId = memo.id,
                                    displaySourceText = memo.text,
                                    label = "memo $memoTag array",
                                    maxRouterPicked = 5
                                )
                                arrayProps = p
                                arrayRaw = r
                            }

                            if (arrayProps.size >= multi.itemAmounts.size) {
                                finalProposals = arrayProps
                                lastRaw = arrayRaw
                            } else {
                                // Per-clause execution: each item keeps ONLY its own payment source + focused branch routing
                                AppDebugLog.i(
                                    "LLM",
                                    "Per-clause grounding for memo $memoTag: array=${arrayProps.size}/${multi.itemAmounts.size} — running ${cappedClauses.size} isolated clauses"
                                )
                                val fannedOut = mutableListOf<PendingAiProposal>()
                                var lastClauseRaw = arrayRaw
                                cappedClauses.forEachIndexed { cIdx, clause ->
                                    val (cProps, cRaw) = runSinglePass(
                                        queryText = clause,
                                        sourceMemoId = memo.id,
                                        displaySourceText = clause,
                                        label = "memo $memoTag item ${cIdx + 1}/${cappedClauses.size}",
                                        maxRouterPicked = 4
                                    )
                                    lastClauseRaw = cRaw
                                    val best = cProps.firstOrNull()
                                    if (best != null) {
                                        fannedOut.add(best)
                                    }
                                }
                                finalProposals = if (fannedOut.size >= arrayProps.size && fannedOut.isNotEmpty()) {
                                    fannedOut
                                } else {
                                    arrayProps
                                }
                                lastRaw = lastClauseRaw
                            }
                        }

                        if (finalProposals.isNotEmpty()) {
                            val summary = finalProposals.joinToString(" | ") { p ->
                                val fName = accountNameById[p.fromAccountId] ?: p.fromAccountId
                                val tName = accountNameById[p.toAccountId] ?: p.toAccountId
                                "\"${p.title}\" ${p.amountCents / 100.0} ${p.currencyCode} ($fName -> $tName)"
                            }
                            AppDebugLog.i("LLM", "Grounded OK (${finalProposals.size} widgets): $summary | raw=${lastRaw.replace('\n', ' ').take(180)}")
                            onMemoProcessed(memo, finalProposals)
                        } else {
                            val escapedRaw = lastRaw.replace("\r", "").replace("\n", "\\n")
                            AppDebugLog.w("LLM", "Memo ${index + 1} unparseable RAW (${lastRaw.length} chars): ${escapedRaw.take(700)}")
                            val snippet = lastRaw.trim().replace("\n", " ").take(90).ifBlank { "(boş yanıt)" }
                            val friendlyErr = if (language == AppLanguage.TURKISH) {
                                "Model yanıtı JSON olarak çözümlenemedi. Çıktı: \"$snippet\" (Tam kayıt: Ayarlar > Debug Log)"
                            } else {
                                "Model response could not be parsed as transaction JSON. Output: \"$snippet\" (Full log in Settings > Debug Log)"
                            }
                            onMemoFailed(memo, friendlyErr)
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (itemError: Exception) {
                        Log.e(TAG, "Error processing memo ${memo.id}", itemError)
                        AppDebugLog.e("LLM", "Inference failed for memo ${index + 1}/${memos.size}", itemError)
                        onMemoFailed(memo, itemError.localizedMessage ?: "Inference error")
                    }
                }
            } catch (ce: CancellationException) {
                AppDebugLog.w("LLM", "Batch cancelled by user")
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Failed to wake up local LLM", e)
                AppDebugLog.e("LLM", "Failed to initialize local LLM engine for '${info.fileName}'", e)
                _state.value = LlmEngineState.Error(formatFriendlyInitError(e, info.fileName, language))
                return@withLock
            } finally {
                // 3. ALWAYS GO BACK TO SLEEP when batch finishes or fails (0 MB RAM)
                sleepInternal()
                AppDebugLog.i("LLM", "Engine put back to sleep (0 MB RAM)")
                if (_state.value !is LlmEngineState.Error && _modelInfo.value != null) {
                    _state.value = LlmEngineState.Sleeping
                }
            }
        }
    }

    private fun interface ActivePromptRunner {
        fun generate(prompt: String): String
    }

    private fun initializeRunner(
        modelFile: File,
        detectedFormat: DetectedModelFormat,
        backendChoice: LlmBackendChoice
    ): ActivePromptRunner {
        return when (detectedFormat) {
            DetectedModelFormat.LITERT_LM -> {
                try {
                    AppDebugLog.i("LLM", "Trying primary runtime: LiteRT-LM ($backendChoice)")
                    initLiteRtLmRunner(modelFile, backendChoice)
                } catch (primaryErr: Exception) {
                    Log.w(TAG, "LiteRT-LM init failed, trying MediaPipe fallback: ${primaryErr.message}")
                    AppDebugLog.w("LLM", "LiteRT-LM failed, trying MediaPipe fallback", primaryErr)
                    try {
                        initMediaPipeRunner(modelFile, backendChoice)
                    } catch (fallbackErr: Exception) {
                        AppDebugLog.e("LLM", "MediaPipe fallback also failed", fallbackErr)
                        throw primaryErr
                    }
                }
            }
            DetectedModelFormat.MEDIAPIPE_TASK -> {
                try {
                    AppDebugLog.i("LLM", "Trying primary runtime: MediaPipe Tasks GenAI ($backendChoice)")
                    initMediaPipeRunner(modelFile, backendChoice)
                } catch (primaryErr: Exception) {
                    // MediaPipe throws `model_data.cc:424 Error building tflite model` on newer
                    // LiteRT-LM containers or renamed .litertlm files — automatically try LiteRT-LM!
                    Log.w(TAG, "MediaPipe init failed (${primaryErr.message}), attempting LiteRT-LM runtime...")
                    AppDebugLog.w("LLM", "MediaPipe failed, trying LiteRT-LM fallback", primaryErr)
                    try {
                        initLiteRtLmRunner(modelFile, backendChoice)
                    } catch (fallbackErr: Exception) {
                        AppDebugLog.e("LLM", "LiteRT-LM fallback also failed", fallbackErr)
                        throw primaryErr
                    }
                }
            }
        }
    }

    private fun initLiteRtLmRunner(
        modelFile: File,
        backendChoice: LlmBackendChoice
    ): ActivePromptRunner {
        val preferredBackend: Backend = when (backendChoice) {
            LlmBackendChoice.GPU -> Backend.GPU()
            LlmBackendChoice.CPU -> Backend.CPU()
        }
        val engine = try {
            createAndInitLiteRtEngine(modelFile, preferredBackend)
        } catch (gpuError: Exception) {
            if (backendChoice == LlmBackendChoice.GPU) {
                Log.w(TAG, "LiteRT-LM GPU backend failed, falling back to CPU", gpuError)
                AppDebugLog.w("LLM", "LiteRT-LM GPU failed, falling back to CPU", gpuError)
                createAndInitLiteRtEngine(modelFile, Backend.CPU())
            } else {
                throw gpuError
            }
        }
        litertEngine = engine

        return ActivePromptRunner { prompt ->
            val conversationConfig = ConversationConfig(
                samplerConfig = SamplerConfig(
                    topK = 10,
                    topP = 0.85,
                    temperature = 0.05
                )
            )
            engine.createConversation(conversationConfig).use { conversation ->
                val message = conversation.sendMessage(prompt)
                val extractedText = message.contents.contents
                    .filterIsInstance<Content.Text>()
                    .joinToString("") { it.text }
                extractedText.ifBlank { message.toString() }
            }
        }
    }

    private fun createAndInitLiteRtEngine(modelFile: File, backend: Backend): Engine {
        val cacheDir = File(appContext.cacheDir, "litertlm_cache").apply { mkdirs() }
        val maxTokens = inferSafeMaxTokens(modelFile.name, defaultLimit = 2048)
        AppDebugLog.i("LLM", "LiteRT-LM EngineConfig: maxNumTokens=$maxTokens, backend=$backend, cacheDir=${cacheDir.name}")
        val config = EngineConfig(
            modelPath = modelFile.absolutePath,
            backend = backend,
            maxNumTokens = maxTokens,
            cacheDir = cacheDir.absolutePath
        )
        return Engine(config).apply {
            try {
                initialize()
            } catch (e: Throwable) {
                runCatching { close() }
                throw e
            }
        }
    }

    private fun inferSafeMaxTokens(fileName: String, defaultLimit: Int): Int {
        val ekvMatch = Regex("ekv(\\d+)", RegexOption.IGNORE_CASE).find(fileName)
        val ekv = ekvMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        return if (ekv != null && ekv in 256..8192) {
            minOf(defaultLimit, ekv)
        } else {
            defaultLimit
        }
    }

    private fun initMediaPipeRunner(
        modelFile: File,
        backendChoice: LlmBackendChoice
    ): ActivePromptRunner {
        val preferredBackend = when (backendChoice) {
            LlmBackendChoice.GPU -> LlmInference.Backend.GPU
            LlmBackendChoice.CPU -> LlmInference.Backend.CPU
        }
        val maxTokens = inferSafeMaxTokens(modelFile.name, defaultLimit = 2048)
        AppDebugLog.i("LLM", "MediaPipe LlmInferenceOptions: maxTokens=$maxTokens, backend=$preferredBackend")
        val inference = try {
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelFile.absolutePath)
                .setMaxTokens(maxTokens)
                .setPreferredBackend(preferredBackend)
                .build()
            LlmInference.createFromOptions(appContext, options)
        } catch (gpuError: Exception) {
            if (backendChoice == LlmBackendChoice.GPU) {
                Log.w(TAG, "MediaPipe GPU backend failed, falling back to CPU", gpuError)
                AppDebugLog.w("LLM", "MediaPipe GPU failed, falling back to CPU", gpuError)
                val cpuOptions = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelFile.absolutePath)
                    .setMaxTokens(maxTokens)
                    .setPreferredBackend(LlmInference.Backend.CPU)
                    .build()
                LlmInference.createFromOptions(appContext, cpuOptions)
            } else {
                throw gpuError
            }
        }
        llmInference = inference

        return ActivePromptRunner { prompt ->
            var session: LlmInferenceSession? = null
            try {
                val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                    .setTemperature(0.05f)
                    .setTopK(10)
                    .setTopP(0.85f)
                    .build()
                session = LlmInferenceSession.createFromOptions(inference, sessionOptions)
                session.addQueryChunk(prompt)
                session.generateResponse()
            } finally {
                runCatching { session?.close() }
            }
        }
    }

    private fun formatFriendlyInitError(
        error: Throwable,
        fileName: String,
        language: AppLanguage
    ): String {
        val raw = error.localizedMessage ?: error.message ?: error.javaClass.simpleName
        val isTfliteBuildError = raw.contains("Error building tflite model", ignoreCase = true) ||
            raw.contains("model_data.cc", ignoreCase = true)

        return if (isTfliteBuildError) {
            if (language == AppLanguage.TURKISH) {
                "Model dosyası ($fileName) okunamadı veya bozuk/uyumsuz formatta. Lütfen modeli silip 'Hugging Face Modelleri (TR)' menüsünden güncel bir .litertlm veya .task modeli (örn. Qwen 2.5 1.5B .litertlm) indirin."
            } else {
                "Could not load model ($fileName): the file appears corrupted, truncated, or incompatible with this device. Remove it and download a verified .litertlm or .task model (e.g. Qwen 2.5 1.5B .litertlm) from the Hugging Face catalog."
            }
        } else {
            raw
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
        runCatching { litertEngine?.close() }
        litertEngine = null
        runCatching { llmInference?.close() }
        llmInference = null
    }

    private fun queryUriMetadata(uri: Uri): Pair<String, Long> {
        var name = "local_llm.litertlm"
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
        private const val KEY_HF_TOKEN = "hf_access_token"

        /**
         * Normalizes user-pasted Hugging Face links:
         * - Converts `/blob/` web links to `/resolve/` direct download links
         * - Converts `org/repo/model.litertlm` shorthand into full Hugging Face resolve URL
         */
        fun normalizeHuggingFaceUrl(rawInput: String): String {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return trimmed
            if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                return if (trimmed.contains("huggingface.co/", ignoreCase = true) && trimmed.contains("/blob/")) {
                    trimmed.replaceFirst("/blob/", "/resolve/")
                } else {
                    trimmed
                }
            }
            val parts = trimmed.split('/').filter { it.isNotBlank() }
            return if (parts.size >= 3) {
                val repo = "${parts[0]}/${parts[1]}"
                val filePath = parts.drop(2).joinToString("/")
                "https://huggingface.co/$repo/resolve/main/$filePath"
            } else {
                "https://$trimmed"
            }
        }
    }
}
