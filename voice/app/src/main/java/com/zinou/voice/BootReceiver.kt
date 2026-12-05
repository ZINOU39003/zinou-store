package com.zinou.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (Prefs.enabled(ctx) && Prefs.apiKey(ctx).isNotEmpty()) {
            try { VoiceService.start(ctx) } catch (e: Exception) { }
        }
    }
}
