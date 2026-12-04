package com.example.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VoiceCaptureState(
    val isAvailable: Boolean = true,
    val isListening: Boolean = false,
    val isFinalizing: Boolean = false,
    val partialText: String = "",
    val rmsDb: Float = 0f,
    val lastSavedText: String? = null,
    val errorMessage: String? = null
)

/**
 * Push-Speak-Release ergonomic SpeechRecognizer controller.
 * - [startListening] starts recording immediately on finger press (or widget launch).
 * - [finishOnRelease] tells Android SpeechRecognizer to stop listening WITHOUT destroying it,
 *   allowing [RecognitionListener.onResults] to deliver the final transcript cleanly.
 *   If Android fires a benign error or times out while partial text exists, it commits the
 *   captured partial text so spoken words are never lost on quick release.
 * - [cancelListening] aborts without saving.
 */
class VoiceCaptureController(
    context: Context,
    private val onFinalTranscript: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var hasDeliveredForCurrentSession = false
    private var latestPartial = ""
    private var releaseFallbackRunnable: Runnable? = null

    private val _state = MutableStateFlow(
        VoiceCaptureState(isAvailable = SpeechRecognizer.isRecognitionAvailable(appContext))
    )
    val state: StateFlow<VoiceCaptureState> = _state.asStateFlow()

    fun startListening(bcp47Locale: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _state.value = _state.value.copy(
                isAvailable = false,
                isListening = false,
                isFinalizing = false,
                errorMessage = "Speech recognition service not available."
            )
            return
        }

        cleanupRecognizer()
        hasDeliveredForCurrentSession = false
        latestPartial = ""

        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = _state.value.copy(
                    isListening = true,
                    isFinalizing = false,
                    partialText = "",
                    errorMessage = null
                )
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                if (_state.value.isListening) {
                    _state.value = _state.value.copy(rmsDb = rmsdB.coerceIn(0f, 12f))
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (!hasDeliveredForCurrentSession) {
                    _state.value = _state.value.copy(
                        isListening = false,
                        isFinalizing = true,
                        rmsDb = 0f
                    )
                }
            }

            override fun onError(error: Int) {
                cancelFallbackTimer()
                // If the user already spoke words captured in partial results, commit them!
                val fallback = latestPartial.trim()
                if (!hasDeliveredForCurrentSession && fallback.isNotEmpty() &&
                    (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_CLIENT)
                ) {
                    commitTranscript(fallback)
                    return
                }

                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech engine network error"
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    SpeechRecognizer.ERROR_CLIENT -> null
                    else -> "Speech recognition error ($error)"
                }
                cleanupRecognizer()
                _state.value = _state.value.copy(
                    isListening = false,
                    isFinalizing = false,
                    partialText = "",
                    rmsDb = 0f,
                    errorMessage = msg
                )
            }

            override fun onResults(results: Bundle?) {
                cancelFallbackTimer()
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val transcript = matches?.firstOrNull()?.trim().orEmpty().ifBlank { latestPartial.trim() }
                if (transcript.isNotEmpty()) {
                    commitTranscript(transcript)
                } else {
                    cleanupRecognizer()
                    _state.value = _state.value.copy(
                        isListening = false,
                        isFinalizing = false,
                        partialText = "",
                        rmsDb = 0f
                    )
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty()) {
                    latestPartial = partial
                    _state.value = _state.value.copy(partialText = partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, bcp47Locale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, bcp47Locale)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Give generous silence tolerance while finger is held down
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }

        _state.value = _state.value.copy(
            isListening = true,
            isFinalizing = false,
            partialText = "",
            errorMessage = null
        )
        recognizer.startListening(intent)
    }

    /**
     * Called when the user releases the Push-to-Talk button (or taps Done).
     * Signals SpeechRecognizer to finalize without destroying it immediately.
     */
    fun finishOnRelease() {
        val active = speechRecognizer ?: return
        if (hasDeliveredForCurrentSession) return

        _state.value = _state.value.copy(
            isListening = false,
            isFinalizing = true,
            rmsDb = 0f
        )
        runCatching { active.stopListening() }

        // Safety net: if Android takes > 2.2s to deliver onResults, commit partial text cleanly
        cancelFallbackTimer()
        val fallback = Runnable {
            if (!hasDeliveredForCurrentSession) {
                val captured = latestPartial.trim()
                if (captured.isNotEmpty()) {
                    commitTranscript(captured)
                } else {
                    cleanupRecognizer()
                    _state.value = _state.value.copy(
                        isListening = false,
                        isFinalizing = false,
                        partialText = "",
                        rmsDb = 0f
                    )
                }
            }
        }
        releaseFallbackRunnable = fallback
        mainHandler.postDelayed(fallback, 2200L)
    }

    fun cancelListening() {
        cancelFallbackTimer()
        hasDeliveredForCurrentSession = true
        latestPartial = ""
        runCatching { speechRecognizer?.cancel() }
        cleanupRecognizer()
        _state.value = _state.value.copy(
            isListening = false,
            isFinalizing = false,
            partialText = "",
            rmsDb = 0f,
            errorMessage = null
        )
    }

    fun clearSavedBanner() {
        _state.value = _state.value.copy(lastSavedText = null)
    }

    fun destroy() {
        cancelListening()
    }

    private fun commitTranscript(text: String) {
        if (hasDeliveredForCurrentSession) return
        hasDeliveredForCurrentSession = true
        latestPartial = ""
        cleanupRecognizer()
        _state.value = _state.value.copy(
            isListening = false,
            isFinalizing = false,
            partialText = "",
            rmsDb = 0f,
            lastSavedText = text,
            errorMessage = null
        )
        onFinalTranscript(text)
    }

    private fun cancelFallbackTimer() {
        releaseFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        releaseFallbackRunnable = null
    }

    private fun cleanupRecognizer() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }
}
