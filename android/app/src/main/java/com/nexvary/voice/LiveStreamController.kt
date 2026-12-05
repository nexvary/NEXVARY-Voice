package com.nexvary.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.AudioAttributes
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Foreground-only, one-direction speech turns, 3.2-second microphone chunks. */
class LiveStreamController(private val context: Context) {
    var active by mutableStateOf(false)
        private set
    var state by mutableStateOf("متوقف")
        private set
    var original by mutableStateOf("")
        private set
    var translated by mutableStateOf("")
        private set

    private val running = AtomicBoolean(false)
    private val playing = AtomicBoolean(false)
    private var client: OkHttpClient? = null
    @Volatile private var socket: WebSocket? = null
    private val main = Handler(Looper.getMainLooper())
    private var capture: AudioRecord? = null
    private var speaker: AudioTrack? = null
    private var thread: Thread? = null


    fun start(url: String, token: String, source: String, target: String) {
        if (running.get()) return
        if (source == target) { state = "اختر لغتين مختلفتين."; return }
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED) {
            state = "يلزم إذن الميكروفون."
            return
        }
        val raw: String
        val connectionClient: OkHttpClient
        val request: Request
        try {
            raw = EngineEndpoint.normalize(url)
            connectionClient = ComputerPairing.client(raw)
                .readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(20, TimeUnit.SECONDS).build()
            request = Request.Builder().url(raw + "/v1/live/audio").apply {
                if (token.isNotBlank()) addHeader("Authorization", "Bearer " + token.trim())
            }.build()
        } catch (error: IllegalArgumentException) {
            state = error.message.orEmpty()
            return
        } catch (error: IllegalStateException) {
            state = error.message.orEmpty()
            return
        }

        val minIn = AudioRecord.getMinBufferSize(16000,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val minOut = AudioTrack.getMinBufferSize(16000,
            AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minIn <= 0 || minOut <= 0) { state = "الجهاز لا يدعم صوت PCM16 المطلوب."; return }
        try {
            capture = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                16000, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(4096, minIn * 2))
            if (capture?.state != AudioRecord.STATE_INITIALIZED) {
                stop(); state = "تعذر تهيئة الميكروفون."; return
            }
            speaker = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(maxOf(minOut * 2, 4096))
                .build()
            speaker?.play()
        } catch (error: Exception) {
            stop()
            state = "تعذر تهيئة الصوت: " + (error.message ?: "خطأ")
            return
        }
        running.set(true)
        active = true
        state = "جارٍ الاتصال بالمترجم الصوتي…"
        client?.dispatcher?.executorService?.shutdown()
        client?.connectionPool?.evictAll()
        client = connectionClient
        socket = connectionClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val hello = JSONObject()
                    .put("source_language", source).put("target_language", target)
                    .put("format", "pcm_s16le").put("sample_rate", 16000)
                update(webSocket) {
                    if (!webSocket.send(hello.toString())) {
                        stop()
                        state = "تعذر بدء جلسة الصوت. أعد الاتصال."
                        return@update
                    }
                    state = "المترجم يستمع؛ تُعالج الجمل في مقاطع كل 3.2 ثوانٍ."
                    startCapture(webSocket)
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) = update(webSocket) {
                try {
                    val data = JSONObject(text)
                    if (data.optString("type") == "translated") {
                        original = data.optString("original_text")
                        translated = data.optString("translated_text")
                        state = "وصلت الترجمة. زمن المعالجة: " + data.optDouble("processing_seconds",0.0) + " ثانية، إضافة إلى المقطع الصوتي."
                    } else if (data.optString("type") == "error") {
                        state = "عطل في الترجمة: " + data.optString("message")
                    }
                } catch (_: Exception) { state = "رد غير مفهوم من الخادم." }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (socket !== webSocket) return
                val output = speaker ?: return
                // Mute mic forwarding during playback to prevent translated-audio feedback.
                playing.set(true)
                try {
                    val samples = bytes.toByteArray()
                    output.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
                } finally {
                    if (socket === webSocket) playing.set(false)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = update(webSocket) {
                stop()
                state = if (response?.code in listOf(401, 403)) {
                    "رفض الخادم المصادقة. تحقق من مفتاح الخادم أو أعد مسح QR."
                } else {
                    "انقطع اتصال البث. تحقق من اتصال الشبكة ثم أعد المحاولة."
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) = update(webSocket) {
                val previous = state
                stop()
                state = when {
                    code == 1008 -> "انتهت جلسة الاقتران أو أُلغيت. أعد مسح QR."
                    previous.startsWith("عطل") -> previous
                    else -> "انتهى الاتصال الصوتي. يمكنك إعادة الاتصال."
                }
            }
        })
    }

    private fun update(webSocket: WebSocket, action: () -> Unit) {
        main.post { if (socket === webSocket) action() }
    }

    private fun startCapture(webSocket: WebSocket) {
        val recorder = capture ?: return
        thread = Thread {
            try {
                recorder.startRecording()
                val pcm = ByteArray(3200) // 100 ms at 16 kHz x 16 bit.
                while (running.get() && socket === webSocket) {
                    val count = recorder.read(pcm, 0, pcm.size, AudioRecord.READ_BLOCKING)
                    check(count >= 0)
                    if (count > 0 && !playing.get() && socket === webSocket) {
                        check(webSocket.queueSize() < 102400 && webSocket.send(pcm.toByteString(0, count)))
                    }
                }
            } catch (error: Exception) {
                update(webSocket) {
                    stop()
                    state = "تعذر استمرار إرسال الصوت. تحقق من الميكروفون والاتصال ثم أعد المحاولة."
                }
            }
        }.also { it.name = "NEXVARY-Voice-Microphone"; it.start() }
    }

    fun stop() {
        val wasActive = running.getAndSet(false)
        active = false
        val oldSocket = socket
        socket = null
        playing.set(false)
        try { oldSocket?.cancel() } catch (_: Exception) { }
        try { capture?.stop() } catch (_: Exception) { }
        try { capture?.release() } catch (_: Exception) { }
        capture = null
        try { speaker?.pause(); speaker?.flush(); speaker?.release() } catch (_: Exception) { }
        speaker = null
        thread?.interrupt()
        thread = null
        if (wasActive) state = "تم إيقاف الاستماع."
    }

    fun stateMessage(text: String) { state = text }

    fun release() {
        stop()
        client?.dispatcher?.executorService?.shutdown()
        client?.connectionPool?.evictAll()
        client = null
    }
}
