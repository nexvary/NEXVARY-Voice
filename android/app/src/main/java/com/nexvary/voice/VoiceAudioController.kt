package com.nexvary.voice

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

class VoiceAudioController(private val activity: Activity) {
    var message by mutableStateOf("جاهز للاستماع")
    var recognized by mutableStateOf("")
        private set
    var captureId by mutableIntStateOf(0)
        private set
    var listening by mutableStateOf(false)
        private set
    private var recognizer: SpeechRecognizer? = null
    private var captureGeneration = 0
    private var ttsReady = false
    private val tts = TextToSpeech(activity) { code ->
        ttsReady = code == TextToSpeech.SUCCESS
        if (!ttsReady) message = "محرك النطق غير متاح على الجهاز."
    }

    fun listen(language: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            message = "التعرف الصوتي غير متاح على الجهاز. أدخل النص يدويًا."
            return
        }
        stop()
        val generation = captureGeneration
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(activity)
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (generation == captureGeneration) message = "تحدث الآن…"
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    if (generation == captureGeneration) message = "تحويل الكلام إلى نص…"
                }
                override fun onError(error: Int) {
                    if (generation != captureGeneration) return
                    listening = false
                    message = when (error) {
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "تعذر اتصال خدمة التعرف بالشبكة. يمكنك إدخال النص يدويًا."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "يلزم إذن الميكروفون أو يمكنك كتابة النص يدويًا."
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                            "لغة التعرف الصوتي غير متاحة. يمكنك إدخال النص يدويًا."
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "لم يُلتقط كلام واضح."
                        else -> "تعذر التعرف على الصوت. يمكنك إدخال النص يدويًا."
                    }
                }
                override fun onResults(results: Bundle?) {
                    if (generation != captureGeneration) return
                    listening = false
                    val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (words.isNullOrBlank()) {
                        message = "لم يُلتقط كلام واضح."
                    } else {
                        recognized = words
                        captureId++
                        message = "تم التقاط الكلام. يمكنك تعديل النص قبل الترجمة."
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    // Partial recognition remains local; the user reviews the final text.
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            listening = true
            recognizer?.startListening(intent)
        } catch (_: RuntimeException) {
            stop()
            message = "تعذر بدء التعرف الصوتي. يمكنك إدخال النص يدويًا."
        }
    }

    fun stop() {
        captureGeneration++
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        listening = false
    }

    fun speak(text: String, code: String) {
        if (!ttsReady) { message = "الترجمة جاهزة، لكن نطق الجهاز غير متاح."; return }
        val voice = Languages.choices.firstOrNull { it.code == code } ?: return
        val locale = Locale.forLanguageTag(voice.tag)
        if (tts.isLanguageAvailable(locale) < TextToSpeech.LANG_AVAILABLE) {
            message = "صوت اللغة " + voice.title + " غير مثبت على الجهاز."
            return
        }
        if (tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE ||
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nexvary-voice") == TextToSpeech.ERROR) {
            message = "الترجمة جاهزة، لكن تعذر تشغيل النطق."
        } else {
            message = ""
        }
    }

    fun stopPlayback() {
        tts.stop()
    }

    fun release() {
        stop()
        stopPlayback()
        tts.shutdown()
    }
}
