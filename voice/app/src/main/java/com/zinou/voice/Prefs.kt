package com.zinou.voice

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("zinou_voice", Context.MODE_PRIVATE)

    const val DEFAULT_WAKE = "zinou, zino, zinnou, si nous, zi nou"
    val VOICES = listOf("Puck", "Charon", "Kore", "Fenrir", "Aoede", "Orus", "Zephyr", "Leda")

    fun apiKey(c: Context) = sp(c).getString("key", "")!!.trim()
    fun setApiKey(c: Context, v: String) = sp(c).edit().putString("key", v.trim()).putString("model", "").apply()

    fun model(c: Context) = sp(c).getString("model", "")!!
    fun setModel(c: Context, v: String) = sp(c).edit().putString("model", v).apply()

    fun voice(c: Context) = sp(c).getString("voice", "Puck")!!
    fun setVoice(c: Context, v: String) = sp(c).edit().putString("voice", v).apply()

    fun wakeWords(c: Context): List<String> =
        (sp(c).getString("wake", DEFAULT_WAKE) ?: DEFAULT_WAKE)
            .split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    fun wakeText(c: Context) = sp(c).getString("wake", DEFAULT_WAKE)!!
    fun setWake(c: Context, v: String) = sp(c).edit().putString("wake", v).apply()

    fun enabled(c: Context) = sp(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    fun interrupt(c: Context) = sp(c).getBoolean("interrupt", false)
    fun setInterrupt(c: Context, v: Boolean) = sp(c).edit().putBoolean("interrupt", v).apply()

    /** اللهجة: darija / fusha / souf / auto */
    val DIALECTS = listOf("darija", "fusha", "souf", "auto")
    val DIALECT_NAMES = listOf("الدارجة الجزائرية", "العربية الفصحى", "اللهجة السوفية (الوادي)", "تلقائي (حسب المتكلم)")
    fun dialect(c: Context) = sp(c).getString("dialect", "darija")!!
    fun setDialect(c: Context, v: String) = sp(c).edit().putString("dialect", v).apply()

    fun pairToken(c: Context): String = sp(c).getString("pair", null) ?: (100000..999999).random().toString()
        .also { sp(c).edit().putString("pair", it).apply() }

    fun permsAsked(c: Context) = sp(c).getBoolean("perms_asked", false)
    fun setPermsAsked(c: Context) = sp(c).edit().putBoolean("perms_asked", true).apply()

    fun overlay(c: Context) = sp(c).getBoolean("overlay", true)
    fun setOverlay(c: Context, v: Boolean) = sp(c).edit().putBoolean("overlay", v).apply()
}
