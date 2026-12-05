package com.zinou.voice

import android.os.Handler
import android.os.Looper

/** حالة المساعد تُرسل للواجهة والزر العائم */
enum class VState { OFF, LOADING, WAKE, CONNECTING, LISTENING, SPEAKING, ERROR }

object Bus {
    var state = VState.OFF; private set
    var message = ""; private set
    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<(VState, String) -> Unit>()
    private val transcriptListeners = mutableSetOf<(Boolean, String) -> Unit>()

    fun set(s: VState, msg: String = "") = main.post {
        state = s; message = msg
        listeners.toList().forEach { it(s, msg) }
    }

    fun transcript(user: Boolean, text: String) = main.post {
        transcriptListeners.toList().forEach { it(user, text) }
    }

    private val keyListeners = mutableSetOf<() -> Unit>()
    fun keySaved() = main.post { keyListeners.toList().forEach { it() } }
    fun listenKey(l: () -> Unit) { keyListeners += l }
    fun unlistenKey(l: () -> Unit) { keyListeners -= l }

    fun listen(l: (VState, String) -> Unit) { listeners += l; l(state, message) }
    fun unlisten(l: (VState, String) -> Unit) { listeners -= l }
    fun listenTranscript(l: (Boolean, String) -> Unit) { transcriptListeners += l }
    fun unlistenTranscript(l: (Boolean, String) -> Unit) { transcriptListeners -= l }
}
