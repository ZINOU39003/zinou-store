package com.zinou.voice

import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import java.util.concurrent.Executors

/** شاشة التفعيل: تظهر أول مرة في كل سيارة جديدة */
class ActivateActivity : AppCompatActivity() {

    private val io = Executors.newSingleThreadExecutor()
    private var carId: String? = null
    private var reload: () -> Unit = {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        fun card(color: Int, r: Int) = GradientDrawable().apply { setColor(ContextCompat.getColor(this@ActivateActivity, color)); cornerRadius = r * dp }
        val textC = ContextCompat.getColor(this, R.color.text)
        val softC = ContextCompat.getColor(this, R.color.soft)

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = card(R.color.card, 22)
            setPadding(px(28), px(28), px(28), px(28))
        }
        fun tv(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
            text = t; textSize = size; setTextColor(color); gravity = Gravity.CENTER
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, px(6), 0, px(6))
        }
        box.addView(tv("🔒 تفعيل Zinou Voice", 26f, textC, true))
        box.addView(tv("هذه السيارة غير مفعّلة. أرسل رقم السيارة أدناه إلى ZINOU للحصول على كود التفعيل.", 16f, softC))

        val idLabel = tv("رقم السيارة (VIN)", 15f, softC)
        val idView = tv("…", 28f, ContextCompat.getColor(this, R.color.blue), true).apply {
            typeface = Typeface.MONOSPACE; setTextIsSelectable(true)
            background = card(R.color.card2, 14); setPadding(px(16), px(14), px(16), px(14))
        }
        box.addView(idLabel); box.addView(idView)

        val input = EditText(this).apply {
            hint = "كود التفعيل (10 أرقام)"
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(10))
            textSize = 28f; gravity = Gravity.CENTER; typeface = Typeface.MONOSPACE
            letterSpacing = 0.15f
            setTextColor(textC); setHintTextColor(softC)
            background = card(R.color.card2, 14); setPadding(px(16), px(16), px(16), px(16))
        }
        val msg = tv("", 16f, ContextCompat.getColor(this, R.color.red))
        val btn = MaterialButton(this).apply { text = "تفعيل"; textSize = 20f; isEnabled = false }

        box.addView(input, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(18) })
        box.addView(btn, LinearLayout.LayoutParams(-1, px(64)).apply { topMargin = px(14) })
        box.addView(msg)

        btn.setOnClickListener {
            val id = carId ?: return@setOnClickListener
            val wait = Activation.waitSeconds(this)
            if (wait > 0) { msg.text = "انتظر $wait ثانية ثم أعد المحاولة"; return@setOnClickListener }
            val code = input.text.toString().filter { it.isDigit() }
            if (code.length != 10) { msg.text = "الكود يتكون من 10 أرقام"; return@setOnClickListener }
            if (Activation.activate(this, id, code)) {
                msg.setTextColor(ContextCompat.getColor(this, R.color.green))
                msg.text = "✅ تم التفعيل"
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
                finish()
            } else {
                Activation.recordFailure(this)
                msg.text = "❌ الكود غير صحيح لهذه السيارة"
            }
        }

        val root = ScrollView(this).apply {
            isFillViewport = true
            addView(LinearLayout(this@ActivateActivity).apply {
                gravity = Gravity.CENTER
                setPadding(px(24), px(24), px(24), px(24))
                addView(box, LinearLayout.LayoutParams(px(620).coerceAtMost(resources.displayMetrics.widthPixels - px(48)), -2))
            })
        }
        setContentView(root)

        // نطلب صلاحية قراءة هوية السيارة إن أمكن، ثم نقرأ VIN
        val perm = "android.car.permission.CAR_IDENTIFICATION"
        if (savedInstanceState == null && checkSelfPermission(perm) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            try { requestPermissions(arrayOf(perm), 5) } catch (e: Exception) { }
        }
        reload = { loadId(idLabel, idView, btn) }
        reload()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        reload()
    }

    private fun loadId(label: TextView, view: TextView, btn: MaterialButton) {
        io.execute {
            val vin = Activation.readVin(this)
            val id = vin ?: Activation.deviceId(this)
            runOnUiThread {
                carId = id
                label.text = if (vin != null) "رقم السيارة (VIN)" else "معرّف الشاشة (تعذّرت قراءة VIN)"
                view.text = id
                btn.isEnabled = true
            }
        }
    }

    override fun onDestroy() { super.onDestroy(); io.shutdown() }
}
