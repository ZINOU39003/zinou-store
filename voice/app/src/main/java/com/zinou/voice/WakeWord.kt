package com.zinou.voice

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

/** الاستماع لكلمة التنبيه «Zinou» بدون إنترنت (Vosk) */
class WakeWord(private val ctx: Context, private val onWake: () -> Unit) {

    private var model: Model? = null
    private var service: SpeechService? = null
    @Volatile private var fired = false

    fun init(done: (Boolean, String?) -> Unit) {
        if (model != null) { done(true, null); return }
        StorageService.unpack(ctx, "model-fr", "model",
            { m -> model = m; done(true, null) },
            { e -> Log.e("Zinou", "vosk", e); done(false, e.message) })
    }

    val ready get() = model != null

    fun start() {
        val m = model ?: return
        stop()
        fired = false
        val words = Prefs.wakeWords(ctx)
        val grammar = JSONArray().apply { words.forEach { put(it) }; put("[unk]") }.toString()
        try {
            val rec = Recognizer(m, 16000f, grammar)
            service = SpeechService(rec, 16000f).also { it.startListening(listener) }
        } catch (e: Exception) {
            Log.e("Zinou", "wake start", e)
            Bus.set(VState.ERROR, "الميكروفون غير متاح: ${e.message}")
        }
    }

    fun stop() {
        service?.let { try { it.stop(); it.shutdown() } catch (e: Exception) {} }
        service = null
    }

    private fun check(json: String, key: String) {
        if (fired) return
        val raw = try { JSONObject(json).optString(key) } catch (e: Exception) { "" }
        val text = raw.lowercase().trim()
        if (text.isEmpty() || text == "[unk]") return
        val words = Prefs.wakeWords(ctx)
        if (words.any { w -> text == w || text.endsWith(" $w") || text.startsWith("$w ") || text.contains(" $w ") }) {
            fired = true
            Log.i("Zinou", "wake: $text")
            stop()
            onWake()
        }
    }

    private val listener = object : RecognitionListener {
        override fun onPartialResult(hypothesis: String?) { hypothesis?.let { check(it, "partial") } }
        override fun onResult(hypothesis: String?) { hypothesis?.let { check(it, "text") } }
        override fun onFinalResult(hypothesis: String?) { hypothesis?.let { check(it, "text") } }
        override fun onError(exception: Exception?) {
            Log.e("Zinou", "vosk error", exception)
            Bus.set(VState.ERROR, exception?.message ?: "خطأ في التعرف على الصوت")
        }
        override fun onTimeout() {}
    }

    fun release() { stop(); model?.close(); model = null }
}
