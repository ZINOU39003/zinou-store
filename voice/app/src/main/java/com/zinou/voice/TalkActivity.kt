package com.zinou.voice

import android.app.Activity
import android.os.Bundle

/** يبدأ محادثة فوراً — يمكن ربطه بزر الأوامر الصوتية في المقود */
class TalkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VoiceService.start(this, VoiceService.ACTION_TALK)
        finish()
        overridePendingTransition(0, 0)
    }
}
