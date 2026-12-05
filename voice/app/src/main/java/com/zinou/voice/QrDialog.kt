package com.zinou.voice

import android.app.Activity
import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** نافذة «ربط مفتاح Gemini»: رمزا QR + خطوات + حالة الاستلام مباشرة */
class QrDialog(private val a: Activity) {

    private val dlg = Dialog(a)
    private val d = a.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    private val bg = Color.parseColor("#141A2E")
    private val card = Color.parseColor("#1C2440")
    private val line = Color.parseColor("#2A3458")
    private val text = Color.parseColor("#EEF1FA")
    private val soft = Color.parseColor("#8D96B5")
    private val green = Color.parseColor("#3DDC97")

    private lateinit var statusText: TextView
    private lateinit var statusSpin: ProgressBar
    private lateinit var statusIcon: TextView
    private val onKey: () -> Unit = { received() }

    private fun round(color: Int, r: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat(); stroke?.let { setStroke(dp(1), it) }
    }
    private fun gradient(r: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor("#7B3FF2"), Color.parseColor("#1F8FE8"))).apply { cornerRadius = dp(r).toFloat() }

    private fun tv(s: String, size: Float, color: Int = text, bold: Boolean = false) = TextView(a).apply {
        this.text = s; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun qr(content: String, size: Int): Bitmap {
        val m = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 0))
        val dark = Color.parseColor("#0A0D1A")
        val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) dark else Color.WHITE }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun badge(n: String) = TextView(a).apply {
        this.text = n; textSize = 14f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER; background = gradient(14)
        layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
    }

    private fun tile(n: String, title: String, fr: String, url: String?, caption: String) = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = round(card, 20, line)
        setPadding(dp(16), dp(16), dp(16), dp(16))
        addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(badge(n))
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0)
                addView(tv(title, 15f, bold = true))
                addView(tv(fr, 12f, soft))
            })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(FrameLayout(a).apply {
            background = round(Color.WHITE, 16)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            addView(if (url != null) ImageView(a).apply { setImageBitmap(qr(url, 480)) }
                    else tv("⚠️\nWi-Fi", 16f, Color.parseColor("#FF5C6A"), true).apply { gravity = Gravity.CENTER })
        }, LinearLayout.LayoutParams(dp(168), dp(168)).apply { topMargin = dp(14) })
        addView(tv(caption, 11.5f, soft).apply { gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_LTR },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
    }

    fun show(carUrl: String?) {
        val wide = a.resources.configuration.screenWidthDp >= 600

        val root = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = round(bg, 26, line)
            setPadding(dp(22), dp(20), dp(22), dp(18))
        }

        // الترويسة
        root.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(a).apply { setImageResource(R.drawable.ic_logo) }, LinearLayout.LayoutParams(dp(46), dp(46)))
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), 0)
                addView(tv("ربط مفتاح Gemini", 20f, bold = true))
                addView(tv("Obtenir une clé Gemini · مجاني · Gratuit", 12.5f, soft))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(tv("✕", 20f, soft).apply {
                gravity = Gravity.CENTER; background = round(card, 18)
                setOnClickListener { dlg.dismiss() }
            }, LinearLayout.LayoutParams(dp(38), dp(38)))
        })

        // رمزا QR
        val tiles = LinearLayout(a).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val t1 = tile("1", "أنشئ المفتاح", "Créer la clé", "https://aistudio.google.com/apikey",
            "Scannez avec votre téléphone\naistudio.google.com/apikey")
        val t2 = tile("2", "أرسله إلى السيارة", "Envoyer à la voiture", carUrl,
            if (carUrl != null) "Même Wi-Fi que l'autoradio\n$carUrl" else "اربط السيارة بشبكة Wi-Fi\nConnectez l'autoradio au Wi-Fi")
        val lp1 = if (wide) LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12) }
                  else LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val lp2 = if (wide) LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                  else LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
        tiles.addView(t1, lp1); tiles.addView(t2, lp2)
        root.addView(tiles, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(18) })

        // الخطوات
        val steps = listOf(
            "امسح الرمز 1 وسجّل الدخول بحساب Google" to "Scannez le QR 1 et connectez-vous avec Google",
            "اضغط «Create API key» وانسخ المفتاح (يبدأ بـ AIza)" to "Touchez « Create API key » et copiez la clé (AIza…)",
            "امسح الرمز 2، الصق المفتاح واضغط «إرسال»" to "Scannez le QR 2, collez la clé et touchez Envoyer",
        )
        val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = round(card, 18); setPadding(dp(14), dp(12), dp(14), dp(12)) }
        steps.forEachIndexed { i, (ar, fr) ->
            list.addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, if (i == 0) 0 else dp(10), 0, 0)
                addView(badge("${i + 1}"))
                addView(LinearLayout(a).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0)
                    addView(tv(ar, 14f))
                    addView(tv(fr, 12f, soft).apply { textDirection = View.TEXT_DIRECTION_LTR })
                })
            })
        }
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })

        // حالة الاستلام
        statusSpin = ProgressBar(a).apply { isIndeterminate = true }
        statusIcon = tv("✅", 20f).apply { visibility = View.GONE }
        statusText = tv("في انتظار المفتاح من هاتفك…  ·  En attente de la clé…", 13.5f, soft)
        root.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
            addView(statusSpin, LinearLayout.LayoutParams(dp(22), dp(22)))
            addView(statusIcon)
            addView(statusText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
        })
        root.addView(tv("🔒 المفتاح شخصي ومجاني، لا تشاركه · La clé est personnelle", 11.5f, Color.parseColor("#5E6788")).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.setContentView(ScrollView(a).apply { isFillViewport = true; addView(root) })
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val w = (a.resources.displayMetrics.widthPixels * if (wide) 0.82 else 0.94).toInt()
        dlg.setOnDismissListener { Bus.unlistenKey(onKey) }
        Bus.listenKey(onKey)
        dlg.show()
        dlg.window?.setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun received() {
        if (!dlg.isShowing) return
        statusSpin.visibility = View.GONE
        statusIcon.visibility = View.VISIBLE
        statusText.text = "تم استلام المفتاح بنجاح  ·  Clé reçue ✓"
        statusText.setTextColor(green)
        statusText.postDelayed({ if (dlg.isShowing) dlg.dismiss() }, 1500)
    }
}
