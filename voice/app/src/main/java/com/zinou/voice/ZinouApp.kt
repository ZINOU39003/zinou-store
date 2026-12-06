package com.zinou.voice

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager

/** يُشغّل المساعد تلقائياً كلما بدأ التطبيق (إقلاع السيارة، تحديث، إعادة تشغيل بعد إيقافه) */
class ZinouApp : Application() {
    override fun onCreate() {
        super.onCreate()
        KeepAliveJob.schedule(this)
        KeyServer.start(this)
        // عند وصول مفتاح جديد من الهاتف: نعيد تحميل المساعد
        Bus.listenKey { autoStart(this); if (VoiceService.running) VoiceService.start(this, VoiceService.ACTION_RELOAD) }
        autoStart(this)
    }

    companion object {
        fun canRun(c: Context) = Prefs.enabled(c) && Prefs.apiKey(c).isNotEmpty() && Activation.isActivated(c) &&
            c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        fun autoStart(c: Context) {
            if (!canRun(c)) return
            try { VoiceService.start(c) } catch (e: Exception) { }
        }
    }
}
