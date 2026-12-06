package com.zinou.voice

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * تفعيل Zinou Voice: كل سيارة تحتاج كود من 10 أرقام مرتبط برقم الهيكل (VIN).
 * المفتاح لا يوجد في الكود المصدري: يُحقن وقت البناء من سرّ GitHub (ACTIVATION_KEY).
 */
object Activation {
    private const val INFO_VIN = 0x11100100
    private val VIN_RE = Regex("^[A-HJ-NPR-Z0-9]{17}$")
    private val VIN_PROPS = listOf(
        "ro.vin", "ro.boot.vin", "persist.vin", "persist.sys.vin", "sys.vin", "vendor.vin",
        "ro.vendor.vin", "persist.vendor.vin", "persist.vehicle.vin", "ro.vehicle.vin",
        "persist.sys.car.vin", "persist.car.vin", "ro.car.vin", "persist.geely.vin", "ro.geely.vin",
    )

    @Volatile private var cached: Boolean? = null

    private fun sp(c: Context) = c.getSharedPreferences("zinou_act", Context.MODE_PRIVATE)

    private fun key(): ByteArray {
        val a = hex(BuildConfig.ACT_A); val b = hex(BuildConfig.ACT_B)
        return ByteArray(a.size) { (a[it].toInt() xor b[it].toInt()).toByte() }
    }

    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    fun normalize(id: String) = id.uppercase().filter { it.isLetterOrDigit() }

    /** الكود = HMAC-SHA256(المفتاح, "ZV1|" + المعرّف) ← 10 أرقام */
    fun codeFor(id: String): String? {
        val k = key(); if (k.isEmpty()) return null
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(k, "HmacSHA256")) }
            .doFinal(("ZV1|" + normalize(id)).toByteArray(Charsets.US_ASCII))
        var n = 0L
        for (i in 0 until 8) n = (n shl 8) or (mac[i].toLong() and 0xFF)
        return java.lang.Long.remainderUnsigned(n, 10_000_000_000L).toString().padStart(10, '0')
    }

    private fun valid(id: String, code: String): Boolean {
        val good = codeFor(id) ?: return false
        return java.security.MessageDigest.isEqual(good.toByteArray(), code.filter { it.isDigit() }.toByteArray())
    }

    /** رقم الهيكل من نظام السيارة، أو null إن لم يُقرأ */
    fun readVin(c: Context): String? {
        try {
            val car = CarBridge(c)
            if (car.connect()) (car.get(INFO_VIN) as? String)?.let(::normalize)?.takeIf { VIN_RE.matches(it) }?.let { return it }
        } catch (e: Throwable) { }
        try {
            @SuppressLint("PrivateApi")
            val get = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
            for (p in VIN_PROPS) {
                val v = normalize(get.invoke(null, p) as? String ?: "")
                if (VIN_RE.matches(v)) return v
            }
        } catch (e: Throwable) { }
        return null
    }

    /** بديل عند تعذر قراءة VIN: معرّف ثابت لهذه الشاشة */
    @SuppressLint("HardwareIds")
    fun deviceId(c: Context): String =
        "ID" + (Settings.Secure.getString(c.contentResolver, Settings.Secure.ANDROID_ID) ?: "0").uppercase()

    /** المعرّف الذي يُدخَل في تطبيق التفعيل */
    fun carId(c: Context) = readVin(c) ?: deviceId(c)

    fun isActivated(c: Context): Boolean {
        cached?.let { return it }
        val sp = sp(c)
        val id = sp.getString("id", null); val code = sp.getString("code", null)
        val ok = id != null && code != null && valid(id, code) && run {
            if (id == deviceId(c)) return@run true
            val vin = readVin(c)
            // VIN لم يُقرأ مؤقتاً (مثلاً أثناء الإقلاع): نثق بالتفعيل المحفوظ إن كان لـ VIN
            if (vin == null) VIN_RE.matches(id) else vin == id
        }
        if (ok) cached = true
        return ok
    }

    /** يحاول التفعيل بالكود؛ يرجع true عند النجاح */
    fun activate(c: Context, id: String, code: String): Boolean {
        val nid = normalize(id)
        if (!valid(nid, code)) return false
        sp(c).edit().putString("id", nid).putString("code", code.filter { it.isDigit() })
            .putInt("fails", 0).putLong("lock_until", 0).commit()
        cached = true
        return true
    }

    // حماية بسيطة من التخمين: انتظار متزايد بعد كل محاولة خاطئة
    fun waitSeconds(c: Context): Long {
        val until = sp(c).getLong("lock_until", 0)
        return ((until - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
    }

    fun recordFailure(c: Context) {
        val sp = sp(c); val n = sp.getInt("fails", 0) + 1
        val delay = if (n < 3) 0L else (5L shl (n - 3).coerceAtMost(8)) * 1000
        sp.edit().putInt("fails", n).putLong("lock_until", System.currentTimeMillis() + delay).apply()
    }
}
