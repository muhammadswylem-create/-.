package com.example.ime

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.example.data.SpeechDialect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class SpeechStatus {
    IDLE,
    LISTENING,
    PROCESSING,
    ERROR
}

data class SpeechUiState(
    val status: SpeechStatus = SpeechStatus.IDLE,
    val liveText: String = "",
    val errorMessage: String = "",
    val rmsDb: Float = 0f,
    val usingOnDevice: Boolean = false
)

/**
 * Single-session SpeechRecognizer controller tuned for Palestinian Arabic & TalkBack:
 * - Uses extended silence timeouts (10s complete / 8s possibly complete / 60s min session).
 * - Tracks real mid-utterance pauses (pauseAnchors) so ArabicTextRefiner places commas naturally.
 * - Prefers on-device recognizer when available on Android 12+, falling back once to online.
 * - Profanity masking is PERMANENTLY DISABLED (EXTRA_MASK_OFFENSIVE_WORDS = false).
 */
class SpeechController(
    private val context: Context,
    private val onFinalTranscript: (raw: String, pauseAnchors: List<String>) -> Unit,
    private val onAnnouncement: (String) -> Unit = {}
) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false

    private var activeDialect: SpeechDialect = SpeechDialect.PALESTINIAN
    private var sessionActive: Boolean = false
    private var userRequestedStop: Boolean = false
    private var usingOnDeviceActive: Boolean = false
    private var triedOnlineFallback: Boolean = false
    private var hasHeardSpeech: Boolean = false
    private var currentPartial: String = ""
    private var lastPartialWords: List<String> = emptyList()
    private var lastPartialChangeMs: Long = 0L
    private val pauseAnchors = mutableListOf<String>()

    private val _state = MutableStateFlow(SpeechUiState())
    val state: StateFlow<SpeechUiState> = _state.asStateFlow()

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!sessionActive) return
            _state.value = _state.value.copy(
                status = SpeechStatus.LISTENING,
                errorMessage = ""
            )
            onAnnouncement("جاري الاستماع")
        }

        override fun onBeginningOfSpeech() {
            if (!sessionActive) return
            hasHeardSpeech = true
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (!sessionActive) return
            _state.value = _state.value.copy(rmsDb = rmsdB.coerceIn(0f, 12f))
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            if (!sessionActive) return
            _state.value = _state.value.copy(status = SpeechStatus.PROCESSING)
        }

        override fun onError(error: Int) {
            if (!sessionActive) return

            // Fall back once to online if on-device recognition isn't available for this dialect
            if (usingOnDeviceActive && !triedOnlineFallback && !hasHeardSpeech && !userRequestedStop && (
                    error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                        error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                    )
            ) {
                triedOnlineFallback = true
                destroyRecognizer()
                startRecognizerPass(preferOnDevice = false)
                return
            }

            val partialToKeep = currentPartial.trim()
            val anchorsToSend = pauseAnchors.toList()
            val wasUserStop = userRequestedStop
            finishSession(clearError = true)

            if (partialToKeep.isNotEmpty()) {
                onFinalTranscript(partialToKeep, anchorsToSend)
                return
            }

            if (wasUserStop) {
                onAnnouncement("تم إيقاف الميكروفون")
                return
            }

            val message = errorMessageFor(error)
            if (message.isNotEmpty()) {
                _state.value = SpeechUiState(
                    status = SpeechStatus.ERROR,
                    errorMessage = message,
                    usingOnDevice = usingOnDeviceActive
                )
                onAnnouncement(message)
            }
        }

        override fun onResults(results: Bundle?) {
            if (!sessionActive && !userRequestedStop) return
            val best = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            val fallback = currentPartial.trim()
            val finalText = best.ifEmpty { fallback }
            val anchorsToSend = pauseAnchors.toList()

            finishSession(clearError = true)

            if (finalText.isNotEmpty()) {
                onFinalTranscript(finalText, anchorsToSend)
            } else {
                onAnnouncement("لم أسمع شيئًا")
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!sessionActive && !userRequestedStop) return
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                hasHeardSpeech = true
                val words = partial.split(Regex("\\s+")).filter { it.isNotBlank() }
                val now = System.currentTimeMillis()
                // Detect natural short mid-sentence pauses to suggest Arabic commas (،)
                if (lastPartialWords.isNotEmpty() &&
                    words.size > lastPartialWords.size &&
                    lastPartialChangeMs > 0L &&
                    (now - lastPartialChangeMs) >= PAUSE_COMMA_MS
                ) {
                    val anchor = lastPartialWords.takeLast(2).joinToString(" ")
                    if (anchor.isNotBlank() && pauseAnchors.lastOrNull() != anchor) {
                        pauseAnchors.add(anchor)
                    }
                }
                if (words.size != lastPartialWords.size || partial != currentPartial) {
                    lastPartialWords = words
                    lastPartialChangeMs = now
                }
                currentPartial = partial
                _state.value = _state.value.copy(
                    status = SpeechStatus.LISTENING,
                    liveText = partial
                )
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (_: Exception) {
            ttsReady = false
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("ar", "PS"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale("ar"))
            }
            ttsReady = true
        }
    }

    fun isListening(): Boolean = sessionActive

    fun toggleListening(dialect: SpeechDialect) {
        mainHandler.post {
            if (sessionActive) {
                stopAndFinalize()
            } else {
                startSession(dialect)
            }
        }
    }

    fun startSession(dialect: SpeechDialect) {
        mainHandler.post {
            if (sessionActive) return@post
            activeDialect = dialect
            userRequestedStop = false
            hasHeardSpeech = false
            triedOnlineFallback = false
            resetPartialTracking()

            val canOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

            if (!SpeechRecognizer.isRecognitionAvailable(context) && !canOnDevice) {
                val msg = "خدمة التعرف على الصوت غير متاحة على هذا الجهاز"
                _state.value = SpeechUiState(
                    status = SpeechStatus.ERROR,
                    errorMessage = msg,
                    usingOnDevice = false
                )
                onAnnouncement(msg)
                return@post
            }

            sessionActive = true
            _state.value = SpeechUiState(
                status = SpeechStatus.LISTENING,
                liveText = "",
                errorMessage = "",
                usingOnDevice = canOnDevice
            )
            startRecognizerPass(preferOnDevice = canOnDevice)
        }
    }

    private fun startRecognizerPass(preferOnDevice: Boolean) {
        try {
            destroyRecognizer()
            if (preferOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            ) {
                recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).apply {
                    setRecognitionListener(recognitionListener)
                }
                usingOnDeviceActive = true
            } else {
                recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(recognitionListener)
                }
                usingOnDeviceActive = false
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeDialect.code)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeDialect.code)
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                // Profanity masking permanently disabled
                putExtra(EXTRA_MASK_OFFENSIVE_WORDS, false)
                // Generous silence timeouts for natural Palestinian speech pauses
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, COMPLETE_SILENCE_MS)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, POSSIBLY_COMPLETE_SILENCE_MS)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, MIN_SESSION_LENGTH_MS)
                if (usingOnDeviceActive) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
            recognizer?.startListening(intent)
            _state.value = _state.value.copy(usingOnDevice = usingOnDeviceActive)
        } catch (_: SecurityException) {
            finishSession(clearError = false)
            val msg = "يرجى منح إذن الميكروفون من التطبيق"
            _state.value = SpeechUiState(status = SpeechStatus.ERROR, errorMessage = msg)
            onAnnouncement(msg)
        } catch (_: Exception) {
            if (preferOnDevice && !triedOnlineFallback) {
                triedOnlineFallback = true
                startRecognizerPass(preferOnDevice = false)
            } else {
                finishSession(clearError = false)
                val msg = "تعذر تشغيل الميكروفون"
                _state.value = SpeechUiState(status = SpeechStatus.ERROR, errorMessage = msg)
                onAnnouncement(msg)
            }
        }
    }

    private fun stopAndFinalize() {
        userRequestedStop = true
        _state.value = _state.value.copy(status = SpeechStatus.PROCESSING)
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
            val partial = currentPartial.trim()
            val anchors = pauseAnchors.toList()
            finishSession(clearError = true)
            if (partial.isNotEmpty()) {
                onFinalTranscript(partial, anchors)
            }
        }
    }

    private fun finishSession(clearError: Boolean) {
        sessionActive = false
        userRequestedStop = false
        hasHeardSpeech = false
        resetPartialTracking()
        destroyRecognizer()
        _state.value = SpeechUiState(
            status = SpeechStatus.IDLE,
            liveText = "",
            errorMessage = if (clearError) "" else _state.value.errorMessage,
            rmsDb = 0f,
            usingOnDevice = usingOnDeviceActive
        )
    }

    private fun resetPartialTracking() {
        currentPartial = ""
        lastPartialWords = emptyList()
        lastPartialChangeMs = 0L
        pauseAnchors.clear()
    }

    fun cancel() {
        mainHandler.post {
            if (sessionActive) {
                val trailing = currentPartial.trim()
                val anchors = pauseAnchors.toList()
                try {
                    recognizer?.cancel()
                } catch (_: Exception) {
                }
                finishSession(clearError = true)
                if (trailing.isNotEmpty()) {
                    onFinalTranscript(trailing, anchors)
                }
            } else {
                destroyRecognizer()
                _state.value = SpeechUiState(status = SpeechStatus.IDLE, usingOnDevice = usingOnDeviceActive)
            }
        }
    }

    fun speakArabic(text: String) {
        if (text.isBlank()) return
        if (ttsReady) {
            try {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "faseeh_readback")
            } catch (_: Exception) {
            }
        }
    }

    private fun destroyRecognizer() {
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    fun release() {
        mainHandler.post {
            sessionActive = false
            userRequestedStop = false
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
            }
            destroyRecognizer()
        }
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }

    private fun errorMessageFor(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "مشكلة في التقاط الصوت"
        SpeechRecognizer.ERROR_CLIENT -> ""
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "يرجى منح إذن الميكروفون"
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "لا يوجد اتصال بالإنترنت للتعرف على الصوت"
        SpeechRecognizer.ERROR_NO_MATCH -> "لم أتمكن من فهم الكلام"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "خدمة الصوت مشغولة، حاول مرة أخرى"
        SpeechRecognizer.ERROR_SERVER,
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "انقطع الاتصال بخدمة التعرف على الصوت"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "لم أسمع شيئًا"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "هذه اللهجة غير متاحة حاليًا"
        else -> "حدث خطأ في الإملاء الصوتي"
    }

    companion object {
        private const val EXTRA_MASK_OFFENSIVE_WORDS = "android.speech.extra.MASK_OFFENSIVE_WORDS"
        private const val COMPLETE_SILENCE_MS = 10_000L
        private const val POSSIBLY_COMPLETE_SILENCE_MS = 8_000L
        private const val MIN_SESSION_LENGTH_MS = 60_000L
        private const val PAUSE_COMMA_MS = 900L
    }
}
