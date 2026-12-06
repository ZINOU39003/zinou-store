package com.zinou.voice

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var status: TextView
    private lateinit var transcript: TextView
    private lateinit var modelText: TextView
    private lateinit var carStatus: TextView
    private lateinit var phoneHint: TextView
    private val io = Executors.newSingleThreadExecutor()
    private val onKey: () -> Unit = { keySaved() }

    private val stateL: (VState, String) -> Unit = { s, msg ->
        val icon = when (s) {
            VState.WAKE -> "🟣"; VState.LISTENING -> "🔵"; VState.SPEAKING -> "🟢"
            VState.CONNECTING, VState.LOADING -> "🟡"; VState.ERROR -> "🔴"; else -> "⚪"
        }
        status.text = "$icon $msg"
    }
    private val transcriptL: (Boolean, String) -> Unit = { user, t ->
        val prefix = if (user) "🗣 " else "🤖 "
        val cur = transcript.text.toString()
        transcript.text = if (cur.startsWith(prefix)) cur + t else prefix + t
    }

    private val carPerms = listOf(
        "android.car.permission.CAR_INFO", "android.car.permission.CAR_SPEED", "android.car.permission.CAR_ENERGY",
        "android.car.permission.CAR_MILEAGE", "android.car.permission.CAR_TIRES", "android.car.permission.CAR_POWERTRAIN",
        "android.car.permission.CAR_EXTERIOR_ENVIRONMENT", "android.car.permission.CONTROL_CAR_CLIMATE",
        "android.car.permission.CONTROL_CAR_WINDOWS", "android.car.permission.CAR_ENGINE_DETAILED")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Activation.isActivated(this)) {
            startActivity(Intent(this, ActivateActivity::class.java)); finish(); return
        }
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.status)
        transcript = findViewById(R.id.transcript)
        modelText = findViewById(R.id.modelText)
        carStatus = findViewById(R.id.carStatus)
        phoneHint = findViewById(R.id.phoneHint)

        val keyInput = findViewById<EditText>(R.id.keyInput)
        if (Prefs.apiKey(this).isNotEmpty()) keyInput.hint = "✅ المفتاح محفوظ (أدخل مفتاحاً جديداً لتغييره)"
        findViewById<MaterialButton>(R.id.btnSaveKey).setOnClickListener {
            val k = keyInput.text.toString().trim()
            if (k.length < 20) { toast("المفتاح غير صحيح"); return@setOnClickListener }
            Prefs.setApiKey(this, k); keyInput.setText(""); keySaved()
        }

        findViewById<MaterialButton>(R.id.btnQr).setOnClickListener {
            KeyServer.start(this)
            QrDialog(this).show(KeyServer.url(this))
        }

        // اختيار اللهجة — يُحفظ فوراً ويُطبّق في المحادثة التالية
        val group = findViewById<ChipGroup>(R.id.dialects)
        Prefs.DIALECTS.forEachIndexed { i, code ->
            group.addView(Chip(this).apply {
                id = 1000 + i
                text = Prefs.DIALECT_NAMES[i]
                isCheckable = true
                isChecked = Prefs.dialect(this@MainActivity) == code
                setOnClickListener { Prefs.setDialect(this@MainActivity, code); toast("✅ " + Prefs.DIALECT_NAMES[i]) }
            })
        }

        val swEnabled = findViewById<MaterialSwitch>(R.id.swEnabled).apply { isChecked = Prefs.enabled(this@MainActivity) }
        val swInterrupt = findViewById<MaterialSwitch>(R.id.swInterrupt).apply { isChecked = Prefs.interrupt(this@MainActivity) }
        val spVoice = findViewById<Spinner>(R.id.spVoice)
        spVoice.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, Prefs.VOICES)
        spVoice.setSelection(Prefs.VOICES.indexOf(Prefs.voice(this)).coerceAtLeast(0))
        val wakeInput = findViewById<EditText>(R.id.wakeInput).apply { setText(Prefs.wakeText(this@MainActivity)) }

        findViewById<MaterialButton>(R.id.btnSaveSettings).setOnClickListener {
            Prefs.setEnabled(this, swEnabled.isChecked)
            Prefs.setInterrupt(this, swInterrupt.isChecked)
            Prefs.setVoice(this, spVoice.selectedItem as String)
            Prefs.setWake(this, wakeInput.text.toString().ifBlank { Prefs.DEFAULT_WAKE })
            VoiceService.start(this, VoiceService.ACTION_RELOAD)
            toast("✅ تم الحفظ")
        }
        findViewById<MaterialButton>(R.id.btnOverlay).setOnClickListener {
            if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                Prefs.setOverlay(this, !Prefs.overlay(this))
                VoiceService.start(this, VoiceService.ACTION_RELOAD)
                toast(if (Prefs.overlay(this)) "الزر العائم مفعّل" else "الزر العائم مخفي")
            }
        }
        findViewById<MaterialButton>(R.id.btnTalk).setOnClickListener {
            if (!hasMic()) { askPerms(true); return@setOnClickListener }
            VoiceService.start(this, VoiceService.ACTION_TALK)
        }
        modelText.setOnClickListener { chooseModel() }
        findViewById<MaterialButton>(R.id.btnCarTest).setOnClickListener { carTest() }
        findViewById<TextView>(R.id.version).text = "Zinou Voice ${packageManager.getPackageInfo(packageName, 0).versionName} — صنع ZINOU"

        if (!Prefs.permsAsked(this)) { askPerms(); Prefs.setPermsAsked(this) }
        refreshCar()
        refreshModel()
    }

    override fun onResume() {
        super.onResume()
        Bus.listen(stateL); Bus.listenTranscript(transcriptL)
        KeyServer.start(this)
        Bus.listenKey(onKey)
        phoneHint.text = KeyServer.url(this)?.let { "أو افتح من هاتفك (نفس الـ Wi-Fi): $it" } ?: ""
        if (hasMic()) VoiceService.start(this)
    }

    override fun onPause() {
        super.onPause()
        Bus.unlisten(stateL); Bus.unlistenTranscript(transcriptL)
        Bus.unlistenKey(onKey)
    }

    private fun hasMic() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun askPerms(micOnly: Boolean = false) {
        val need = (listOf(Manifest.permission.RECORD_AUDIO) + if (micOnly) emptyList() else carPerms).filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (hasMic()) VoiceService.start(this)
        refreshCar()
    }

    private fun keySaved() {
        toast("✅ تم حفظ المفتاح")
        findViewById<EditText>(R.id.keyInput).hint = "✅ المفتاح محفوظ"
        refreshModel()
        if (hasMic()) VoiceService.start(this, VoiceService.ACTION_RELOAD)
    }

    private fun refreshModel() {
        val key = Prefs.apiKey(this)
        if (key.isEmpty()) { modelText.text = "— أدخل المفتاح أولاً —"; return }
        val m = Prefs.model(this)
        if (m.isNotEmpty()) { modelText.text = m.removePrefix("models/") + "  (اضغط للتغيير)"; return }
        modelText.text = "جاري البحث عن أفضل نموذج…"
        io.execute {
            val txt = try {
                val (best, _) = GeminiLive.pickModel(key)
                best?.let { Prefs.setModel(this, it); it.removePrefix("models/") + "  (اضغط للتغيير)" } ?: "لا يوجد نموذج صوتي متاح"
            } catch (e: Exception) { "❌ ${e.message}" }
            runOnUiThread { modelText.text = txt }
        }
    }

    private fun chooseModel() {
        val key = Prefs.apiKey(this); if (key.isEmpty()) return
        io.execute {
            val list = try { GeminiLive.pickModel(key).second } catch (e: Exception) { emptyList() }
            runOnUiThread {
                if (list.isEmpty()) { toast("تعذر جلب النماذج"); return@runOnUiThread }
                val names = list.map { it.removePrefix("models/") }.toTypedArray()
                MaterialAlertDialogBuilder(this).setTitle("اختر النموذج")
                    .setItems(names) { _, i -> Prefs.setModel(this, list[i]); refreshModel() }.show()
            }
        }
    }

    private fun refreshCar() {
        io.execute {
            val car = CarBridge(this)
            val txt = if (car.connect()) "✅ متصل بنظام السيارة" else "⚠️ ${car.lastError}"
            runOnUiThread { carStatus.text = txt }
        }
    }

    private fun carTest() {
        io.execute {
            val car = CarBridge(this)
            val report = car.diagnostics() + "\n\n— معلومات —\n" + car.info().toString(2)
            runOnUiThread {
                MaterialAlertDialogBuilder(this).setTitle("فحص السيارة").setMessage(report)
                    .setPositiveButton("نسخ") { _, _ ->
                        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(ClipData.newPlainText("car", report)); toast("تم النسخ")
                    }.setNegativeButton("إغلاق", null).show()
            }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
