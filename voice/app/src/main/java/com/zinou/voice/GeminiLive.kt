package com.zinou.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * محادثة صوتية مباشرة مع Gemini Live API عبر WebSocket:
 * الميكروفون (PCM 16kHz) → Gemini → صوت (PCM 24kHz) + استدعاء الوظائف.
 */
class GeminiLive(private val ctx: Context, private val onFinished: (String) -> Unit) {

    companion object {
        private const val WS = "wss://generativelanguage.googleapis.com/ws/" +
            "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key="
        private const val IN_RATE = 16000
        private const val OUT_RATE = 24000
        private const val IDLE_MS = 15000L

        val http: OkHttpClient = OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .connectTimeout(15, TimeUnit.SECONDS)
            .build()

        /** يختار تلقائياً أحدث نموذج يدعم المحادثة الصوتية المباشرة */
        fun pickModel(key: String): Pair<String?, List<String>> {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000&key=$key").build()
            http.newCall(req).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) {
                    val msg = try { JSONObject(body).getJSONObject("error").getString("message") } catch (e: Exception) { "HTTP ${r.code}" }
                    throw IllegalStateException(msg)
                }
                val arr = JSONObject(body).optJSONArray("models") ?: JSONArray()
                val live = (0 until arr.length()).map { arr.getJSONObject(it) }.filter { m ->
                    val methods = m.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                    (0 until methods.length()).any { methods.getString(it) == "bidiGenerateContent" }
                }.map { it.getString("name") }
                fun score(n: String): Int {
                    var s = 0
                    if ("native-audio" in n) s += 100
                    if ("live" in n) s += 40
                    if ("flash" in n) s += 20
                    if ("preview" in n) s -= 5
                    if ("exp" in n) s -= 10
                    if ("lite" in n) s -= 15
                    if ("thinking" in n || "dialog" in n) s -= 3
                    Regex("(\\d+)\\.(\\d+)").find(n)?.let { s += it.groupValues[1].toInt() * 10 + it.groupValues[2].toInt() }
                    return s
                }
                val sorted = live.sortedByDescending { score(it) }
                return sorted.firstOrNull() to sorted
            }
        }
    }

    private val tools = Tools(ctx) { endRequested = true; turnComplete = false; endAt = System.currentTimeMillis() + 6000 }
    private val exec = Executors.newSingleThreadExecutor()
    private var ws: WebSocket? = null
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private val playQueue = LinkedBlockingQueue<ByteArray>()
    private var focus: AudioFocusRequest? = null

    @Volatile private var running = false
    @Volatile private var setupDone = false
    @Volatile private var speakingUntil = 0L
    @Volatile private var lastActivity = 0L
    @Volatile private var endRequested = false
    @Volatile private var endAt = 0L
    @Volatile private var turnComplete = false
    private var withSearch = true
    private var retried = false
    private var model = ""

    private val speaking get() = System.currentTimeMillis() < speakingUntil + 300

    fun start() {
        running = true
        Bus.set(VState.CONNECTING, "جاري الاتصال…")
        exec.execute {
            try {
                val key = Prefs.apiKey(ctx)
                if (key.isEmpty()) { finish("أدخل مفتاح Gemini أولاً"); return@execute }
                model = Prefs.model(ctx)
                if (model.isEmpty()) {
                    val (best, _) = pickModel(key)
                    model = best ?: run { finish("لا يوجد نموذج صوتي متاح لهذا المفتاح"); return@execute }
                    Prefs.setModel(ctx, model)
                }
                connect(key)
            } catch (e: Exception) {
                finish("خطأ في الاتصال: ${e.message}")
            }
        }
    }

    private fun connect(key: String) {
        setupDone = false
        val req = Request.Builder().url(WS + key).build()
        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(setupMessage().toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) = handle(text)
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = handle(bytes.utf8())
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.w("Zinou", "ws closing $code $reason")
                webSocket.close(1000, null)
                onClosed(code, reason)
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e("Zinou", "ws failure", t)
                onClosed(-1, t.message ?: "network")
            }
        })
    }

    private fun onClosed(code: Int, reason: String) {
        if (!running) return
        if (!setupDone && !retried) {
            // ربما النموذج أو أداة البحث غير مدعومة: نعيد المحاولة مرة واحدة
            retried = true
            withSearch = false
            if (reason.contains("model", true) || code == 1008) Prefs.setModel(ctx, "")
            if (exec.isShutdown) return
            exec.execute {
                try {
                    val key = Prefs.apiKey(ctx)
                    if (Prefs.model(ctx).isEmpty()) {
                        model = pickModel(key).first ?: ""
                        Prefs.setModel(ctx, model)
                    }
                    connect(key)
                } catch (e: Exception) { finish("خطأ: ${e.message}") }
            }
            return
        }
        finish(if (setupDone) "" else "رفض Gemini الاتصال: $reason")
    }

    private fun setupMessage(): JSONObject {
        val toolsArr = JSONArray().put(JSONObject().put("functionDeclarations", Tools.declarations()))
        if (withSearch) toolsArr.put(JSONObject().put("googleSearch", JSONObject()))
        val setup = JSONObject()
            .put("model", if (model.startsWith("models/")) model else "models/$model")
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject()
                    .put("prebuiltVoiceConfig", JSONObject().put("voiceName", Prefs.voice(ctx))))))
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", Prompt.system(ctx)))))
            .put("tools", toolsArr)
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())
        return JSONObject().put("setup", setup)
    }

    private fun handle(text: String) {
        val msg = try { JSONObject(text) } catch (e: Exception) { return }
        if (msg.has("setupComplete")) {
            setupDone = true
            lastActivity = System.currentTimeMillis()
            startAudio()
            Bus.set(VState.LISTENING, "أنا أسمعك…")
            return
        }
        msg.optJSONObject("serverContent")?.let { sc ->
            sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                lastActivity = System.currentTimeMillis(); Bus.transcript(true, it)
            }
            sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                Bus.transcript(false, it)
            }
            if (sc.optBoolean("interrupted")) {
                playQueue.clear()
                track?.let { try { it.pause(); it.flush(); it.play() } catch (e: Exception) {} }
                speakingUntil = 0
            }
            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                turnComplete = false
                for (i in 0 until parts.length()) {
                    val data = parts.getJSONObject(i).optJSONObject("inlineData") ?: continue
                    if (!data.optString("mimeType").startsWith("audio")) continue
                    val pcm = Base64.decode(data.getString("data"), Base64.DEFAULT)
                    val ms = pcm.size / 2 * 1000L / OUT_RATE
                    val now = System.currentTimeMillis()
                    speakingUntil = maxOf(speakingUntil, now) + ms
                    lastActivity = now
                    playQueue.offer(pcm)
                    Bus.set(VState.SPEAKING, "")
                }
            }
            if (sc.optBoolean("turnComplete")) turnComplete = true
        }
        msg.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { calls ->
            lastActivity = System.currentTimeMillis()
            if (!running) return
            try { exec.execute {
                val responses = JSONArray()
                for (i in 0 until calls.length()) {
                    val c = calls.getJSONObject(i)
                    val name = c.optString("name")
                    val res = tools.run(name, c.optJSONObject("args") ?: JSONObject())
                    Log.i("Zinou", "tool $name → $res")
                    responses.put(JSONObject().put("id", c.optString("id")).put("name", name).put("response", res))
                }
                ws?.send(JSONObject().put("toolResponse", JSONObject().put("functionResponses", responses)).toString())
            } } catch (e: Exception) { Log.w("Zinou", "tool exec", e) }
        }
        if (msg.has("goAway")) Log.w("Zinou", "goAway")
    }

    @SuppressLint("MissingPermission")
    private fun startAudio() {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs).build().also { am.requestAudioFocus(it) }

        val outBuf = AudioTrack.getMinBufferSize(OUT_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(OUT_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(outBuf * 4)
            .setTransferMode(AudioTrack.MODE_STREAM).build().also { it.play() }

        Thread({
            while (running) {
                val chunk = try { playQueue.poll(200, TimeUnit.MILLISECONDS) } catch (e: InterruptedException) { null } ?: continue
                try { track?.write(chunk, 0, chunk.size) } catch (e: Exception) {}
            }
        }, "zinou-play").start()

        val inBuf = maxOf(AudioRecord.getMinBufferSize(IN_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), 3200)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, IN_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, inBuf * 2)
        } catch (e: Exception) { finish("الميكروفون غير متاح"); return }
        record = rec
        if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(rec.audioSessionId)?.setEnabled(true)
        if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(rec.audioSessionId)?.setEnabled(true)
        rec.startRecording()

        Thread({
            val buf = ByteArray(3200)          // 100ms
            val silence = ByteArray(3200)
            val allowInterrupt = Prefs.interrupt(ctx)
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) continue
                val data = if (!allowInterrupt && speaking) silence else buf
                val b64 = Base64.encodeToString(data, 0, n, Base64.NO_WRAP)
                ws?.send("{\"realtimeInput\":{\"audio\":{\"data\":\"$b64\",\"mimeType\":\"audio/pcm;rate=16000\"}}}")
            }
        }, "zinou-mic").start()

        // مراقبة: إنهاء المحادثة عند السكوت أو عند طلب الإنهاء
        Thread({
            var shownListening = true
            while (running) {
                Thread.sleep(250)
                val now = System.currentTimeMillis()
                if (!speaking && !shownListening) { Bus.set(VState.LISTENING, "أنا أسمعك…"); shownListening = true }
                if (speaking) shownListening = false
                if (endRequested && !speaking && (turnComplete || now > endAt)) { finish(""); break }
                if (!speaking && now - lastActivity > IDLE_MS) { finish(""); break }
            }
        }, "zinou-watch").start()
    }

    @Synchronized
    fun finish(error: String) {
        if (!running) return
        running = false
        try { ws?.close(1000, "bye") } catch (e: Exception) {}
        ws = null
        try { record?.stop(); record?.release() } catch (e: Exception) {}
        record = null
        try { track?.stop(); track?.release() } catch (e: Exception) {}
        track = null
        playQueue.clear()
        focus?.let { (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).abandonAudioFocusRequest(it) }
        exec.shutdown()
        onFinished(error)
    }

    fun stop() = finish("")
}
