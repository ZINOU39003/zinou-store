package com.zinou.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** تشغيل تلقائي عند إقلاع السيارة / تشغيل المحرك / بعد التحديث */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        try {
            KeepAliveJob.schedule(ctx)
            ZinouApp.autoStart(ctx)
        } catch (e: Exception) { }
    }
}
