package com.zinou.voice

import android.app.Activity
import androidx.appcompat.app.AlertDialog
import android.view.View
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** نافذة «الحصول على مفتاح Gemini»: رمزا QR + الشرح بالعربية والفرنسية */
object QrDialog {

    private fun qr(text: String, size: Int): Bitmap {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
        val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) Color.BLACK else Color.WHITE }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    fun show(a: Activity, carUrl: String?): AlertDialog {
        val d = a.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val cyan = Color.parseColor("#2FA8FF")
        val soft = Color.parseColor("#8D96B5")

        fun column(title: String, url: String?, caption: String) = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(8), 0, dp(8), 0)
            addView(TextView(a).apply { text = title; setTextColor(cyan); textSize = 16f; setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER })
            addView(ImageView(a).apply {
                if (url != null) setImageBitmap(qr(url, 512))
                setBackgroundColor(Color.WHITE)
                setPadding(dp(6), dp(6), dp(6), dp(6))
            }, LinearLayout.LayoutParams(dp(170), dp(170)).apply { topMargin = dp(8) })
            addView(TextView(a).apply {
                text = caption; setTextColor(soft); textSize = 12f; gravity = Gravity.CENTER
                textDirection = View.TEXT_DIRECTION_LTR
            }, LinearLayout.LayoutParams(dp(210), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        }

        val row = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(column("١ · إنشاء المفتاح\n1 · Créer la clé", "https://aistudio.google.com/apikey",
                "Scannez avec votre téléphone\naistudio.google.com/apikey"))
            addView(column("٢ · إرسال المفتاح للسيارة\n2 · Envoyer à la voiture", carUrl,
                if (carUrl != null) "Même Wi-Fi que l'autoradio\n$carUrl" else "⚠️ السيارة غير متصلة بشبكة Wi-Fi"))
        }

        val steps = TextView(a).apply {
            setTextColor(Color.parseColor("#EEF1FA")); textSize = 14f
            setLineSpacing(0f, 1.25f)
            text = """
١. امسح الرمز 1 وسجّل الدخول بحساب Google.
٢. اضغط «Create API key» وانسخ المفتاح (يبدأ بـ AIza).
٣. امسح الرمز 2 (الهاتف على نفس Wi-Fi السيارة)، الصق المفتاح واضغط «إرسال»: يصل وحده إلى السيارة.
المفتاح مجاني وشخصي، لا تشاركه.

1. Scannez le QR 1 et connectez-vous avec votre compte Google.
2. Touchez « Create API key », puis copiez la clé (elle commence par AIza).
3. Scannez le QR 2, collez la clé et touchez Envoyer : elle arrive toute seule.
La clé est gratuite et personnelle : ne la partagez pas.""".trimIndent()
        }

        val content = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
            addView(row)
            addView(steps, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        }

        return com.google.android.material.dialog.MaterialAlertDialogBuilder(a)
            .setTitle("الحصول على مفتاح Gemini (مجاني) · Obtenir une clé Gemini")
            .setView(ScrollView(a).apply { addView(content) })
            .setPositiveButton("إغلاق · Fermer", null)
            .show()
    }
}
