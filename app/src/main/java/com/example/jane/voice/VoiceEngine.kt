package com.example.jane.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

/**
 * Hands-free continuous speech recognition (Burmese-first) + TTS with barge-in support.
 * Uses Android's built-in SpeechRecognizer and TextToSpeech APIs so no audio API keys are needed in the APK.
 */
class VoiceEngine(
    private val context: Context,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onSpeakingStarted: () -> Unit,
    private val onSpeakingFinished: () -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onStatusNotice: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentLocale: Locale = Locale.forLanguageTag("my-MM")
    private var continuousMode = true
    private var isListening = false
    private var isSpeaking = false
    private var muted = false

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                applyLocale(currentLocale)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isSpeaking = true
                        mainHandler.post { onSpeakingStarted() }
                    }

                    override fun onDone(utteranceId: String?) {
                        isSpeaking = false
                        mainHandler.post {
                            onSpeakingFinished()
                            if (continuousMode && !muted) {
                                scheduleRestartListening(280L)
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                        mainHandler.post { onSpeakingFinished() }
                    }
                })
            } else {
                onStatusNotice("စက်ပေါ်တွင် Text-to-Speech အင်ဂျင် အဆင်သင့်မဖြစ်သေးပါ။")
            }
        }
    }

    fun updateConfig(localeTag: String, continuous: Boolean, isMuted: Boolean) {
        currentLocale = Locale.forLanguageTag(localeTag)
        continuousMode = continuous
        muted = isMuted
        if (ttsReady) applyLocale(currentLocale)
        if (muted && isSpeaking) stopSpeaking()
    }

    private fun applyLocale(locale: Locale) {
        val result = tts?.setLanguage(locale) ?: TextToSpeech.LANG_NOT_SUPPORTED
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            onStatusNotice("ဤဖုန်းတွင် ${locale.toLanguageTag()} TTS အသံဖိုင် မရှိသေးပါ။ System Settings မှ ဒေါင်းလုဒ်လုပ်နိုင်ပါသည်။")
        }
    }

    fun startListening() {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onStatusNotice("ဤဖုန်းတွင် Speech Recognition ဝန်ဆောင်မှု မရနိုင်သေးပါ။")
                return@post
            }
            if (isSpeaking) {
                // Barge-in: immediately interrupt Jane's voice when user takes the mic
                stopSpeaking()
            }
            destroyRecognizer()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(listener)
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLocale.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, currentLocale.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            isListening = true
            onListeningChanged(true)
            try {
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                isListening = false
                onListeningChanged(false)
                onStatusNotice("မိုက်ခရိုဖုန်း စတင်၍ မရနိုင်ပါ: ${e.localizedMessage}")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            isListening = false
            onListeningChanged(false)
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (_: Exception) {}
        }
    }

    fun speak(text: String) {
        if (muted || !ttsReady || text.isBlank()) {
            if (continuousMode && !muted) scheduleRestartListening(300L)
            return
        }
        mainHandler.post {
            stopListening()
            val utteranceId = UUID.randomUUID().toString()
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
    }

    /**
     * Immediate barge-in interruption while Jane is speaking.
     */
    fun interruptAndListen() {
        stopSpeaking()
        scheduleRestartListening(120L)
    }

    fun stopSpeaking() {
        isSpeaking = false
        try {
            tts?.stop()
        } catch (_: Exception) {}
        mainHandler.post { onSpeakingFinished() }
    }

    private fun scheduleRestartListening(delayMs: Long) {
        mainHandler.postDelayed({
            if (continuousMode && !isSpeaking && !muted) {
                startListening()
            }
        }, delayMs)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {
            if (isSpeaking) stopSpeaking()
        }
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            isListening = false
            onListeningChanged(false)
        }

        override fun onError(error: Int) {
            isListening = false
            onListeningChanged(false)
            if (continuousMode && !isSpeaking && !muted &&
                error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
            ) {
                scheduleRestartListening(650L)
            }
        }

        override fun onResults(results: Bundle?) {
            isListening = false
            onListeningChanged(false)
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (text.isNotEmpty()) {
                onFinalText(text)
            } else if (continuousMode && !isSpeaking && !muted) {
                scheduleRestartListening(450L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (partial.isNotBlank()) onPartialText(partial)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
    }

    fun release() {
        stopListening()
        stopSpeaking()
        destroyRecognizer()
        try {
            tts?.shutdown()
        } catch (_: Exception) {}
        tts = null
    }
}
