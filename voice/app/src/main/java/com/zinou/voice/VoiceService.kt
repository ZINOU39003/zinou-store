package com.zinou.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager

/** الخدمة الدائمة: تستمع لـ «Zinou» ثم تفتح محادثة Gemini */
class VoiceService : Service() {

    companion object {
        const val ACTION_TALK = "com.zinou.voice.TALK"
        const val ACTION_STOP = "com.zinou.voice.STOP"
        const val ACTION_RELOAD = "com.zinou.voice.RELOAD"
        @Volatile var running = false; private set
        private const val CH = "zinou_voice"

        fun start(ctx: Context, action: String? = null) {
            // لا يعمل المساعد قبل تفعيل السيارة
            if (!Activation.isActivated(ctx)) {
                if (action == ACTION_TALK) ctx.startActivity(Intent(ctx, ActivateActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            }
            val i = Intent(ctx, VoiceService::class.java).setAction(action)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var wake: WakeWord
    private var live: GeminiLive? = null
    private var overlay: Overlay? = null
    private var lock: PowerManager.WakeLock? = null
    private var stoppedByUser = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        startFg()
        wake = WakeWord(this) { main.post { beginConversation() } }
        lock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zinou:voice").apply { setReferenceCounted(false); acquire() }
        Bus.set(VState.LOADING, "تحميل نموذج كلمة التنبيه…")
        wake.init { ok, err ->
            main.post {
                if (ok) idle() else Bus.set(VState.ERROR, "فشل تحميل نموذج الصوت: $err")
            }
        }
        if (Prefs.overlay(this)) overlay = Overlay(this).also { it.show() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TALK -> main.post { if (live != null) live?.stop() else beginConversation() }
            ACTION_STOP -> { stoppedByUser = true; stopSelf(); return START_NOT_STICKY }
            ACTION_RELOAD -> main.post {
                overlay?.hide(); overlay = null
                if (Prefs.overlay(this)) overlay = Overlay(this).also { it.show() }
                if (live == null) idle()
            }
        }
        return START_STICKY
    }

    private fun idle() {
        if (live != null) return
        if (Prefs.enabled(this) && wake.ready) {
            wake.start()
            Bus.set(VState.WAKE, "قل «Zinou»…")
        } else {
            wake.stop()
            Bus.set(VState.OFF, if (!wake.ready) "تحميل…" else "اضغط «تكلّم» للبدء")
        }
    }

    private fun beginConversation() {
        if (live != null) return
        if (Prefs.apiKey(this).isEmpty()) {
            Bus.set(VState.ERROR, "أدخل مفتاح Gemini في التطبيق أولاً")
            return
        }
        wake.stop()
        try { ToneGenerator(AudioManager.STREAM_MUSIC, 70).startTone(ToneGenerator.TONE_PROP_BEEP2, 150) } catch (e: Exception) {}
        live = GeminiLive(this) { err ->
            main.post {
                live = null
                if (err.isNotEmpty()) {
                    Bus.set(VState.ERROR, err)
                    main.postDelayed({ if (live == null) idle() }, 4000)
                } else idle()
            }
        }.also { it.start() }
    }

    private fun startFg() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CH, "Zinou Voice", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val talk = PendingIntent.getService(this, 1, Intent(this, VoiceService::class.java).setAction(ACTION_TALK), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CH) else Notification.Builder(this))
            .setContentTitle("Zinou Voice")
            .setContentText("قل «Zinou» للتحدث")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_launcher_foreground), "تكلّم", talk).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(7, n)
    }

    /** إذا أُغلق التطبيق من قائمة التطبيقات الأخيرة: نعيد تشغيل المساعد بعد ثانيتين */
    override fun onTaskRemoved(rootIntent: Intent?) {
        scheduleRestart()
        super.onTaskRemoved(rootIntent)
    }

    private fun scheduleRestart() {
        if (!ZinouApp.canRun(this)) return
        val pi = android.app.PendingIntent.getBroadcast(this, 9,
            Intent(this, BootReceiver::class.java).setAction("com.zinou.voice.RESTART"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val am = getSystemService(ALARM_SERVICE) as android.app.AlarmManager
        try {
            am.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
                android.os.SystemClock.elapsedRealtime() + 2000, pi)
        } catch (e: Exception) { }
    }

    override fun onDestroy() {
        running = false
        if (!stoppedByUser) scheduleRestart()
        live?.stop(); live = null
        wake.release()
        overlay?.hide()
        lock?.release()
        Bus.set(VState.OFF, "متوقف")
        super.onDestroy()
    }
}
