package com.zinou.voice

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import org.json.JSONObject
import java.text.Normalizer
import kotlin.math.roundToInt

/** فتح وإغلاق التطبيقات، البحث، والصوت */
class AppControl(private val ctx: Context) {

    private data class App(val label: String, val pkg: String, val norm: String)

    private val aliases = mapOf(
        "navigation" to listOf("com.waze", "com.google.android.apps.maps", "com.autonavi", "com.baidu.BaiduMap", "navi", "map", "nav"),
        "waze" to listOf("com.waze"),
        "maps" to listOf("com.google.android.apps.maps", "com.waze", "map", "navi"),
        "youtube" to listOf("com.google.android.youtube", "youtube"),
        "music" to listOf("music", "musique", "spotify", "deezer", "anghami", "player", "media"),
        "radio" to listOf("radio", "fm"),
        "phone" to listOf("dialer", "phone", "bluetooth", "call", "contacts"),
        "camera" to listOf("camera", "360", "dvr", "surround"),
    )
    private val words = mapOf(
        "navigation" to listOf("navigation", "navi", "gps", "خريطة", "خرائط", "الملاحة", "carte", "plan", "nav"),
        "maps" to listOf("maps", "google maps", "خرائط جوجل"),
        "youtube" to listOf("youtube", "يوتيوب", "يوتوب"),
        "music" to listOf("music", "musique", "موسيقى", "الموسيقى", "ميزيكا", "أغاني", "aghani"),
        "radio" to listOf("radio", "راديو", "الراديو"),
        "phone" to listOf("phone", "téléphone", "هاتف", "الهاتف", "تيليفون", "appel"),
        "camera" to listOf("camera", "caméra", "كاميرا", "360"),
        "settings" to listOf("settings", "paramètres", "réglages", "إعدادات", "الإعدادات", "parametres"),
        "waze" to listOf("waze", "ويز"),
    )

    private fun norm(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun apps(): List<App> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0).map {
            val label = it.loadLabel(pm).toString()
            App(label, it.activityInfo.packageName, norm(label))
        }.filter { it.pkg != ctx.packageName }.distinctBy { it.pkg }
    }

    private fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val t = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return d[b.length]
    }

    private fun find(name: String): App? {
        val n = norm(name)
        val list = apps()
        val key = words.entries.firstOrNull { (_, ws) -> ws.any { w -> norm(w) == n || n.contains(norm(w)) } }?.key
        if (key == "settings") return null
        if (key != null) {
            for (hint in aliases[key].orEmpty()) {
                list.firstOrNull { it.pkg == hint }?.let { return it }
                list.firstOrNull { it.pkg.contains(hint, true) || it.norm.contains(hint) }?.let { return it }
            }
        }
        list.firstOrNull { it.norm == n }?.let { return it }
        list.firstOrNull { it.norm.contains(n) || n.contains(it.norm) && it.norm.length > 2 }?.let { return it }
        return list.minByOrNull { lev(it.norm, n) }?.takeIf { lev(it.norm, n) <= maxOf(2, n.length / 3) }
    }

    private fun ok(msg: String) = JSONObject().put("ok", true).put("result", msg)
    private fun fail(msg: String) = JSONObject().put("ok", false).put("error", msg)

    private fun start(i: Intent): Boolean = try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (e: Exception) { false }

    fun open(name: String): JSONObject {
        val n = norm(name)
        if (words["settings"]!!.any { n.contains(norm(it)) }) {
            return if (start(Intent(Settings.ACTION_SETTINGS))) ok("settings opened") else fail("cannot open settings")
        }
        val app = find(name) ?: return fail("لم أجد تطبيقاً باسم \"$name\"")
        val i = ctx.packageManager.getLaunchIntentForPackage(app.pkg) ?: return fail("cannot launch ${app.label}")
        return if (start(i)) ok("opened ${app.label}") else fail("cannot open ${app.label}")
    }

    fun close(name: String): JSONObject {
        if (name.isBlank() || norm(name) in setOf("current", "this", "l application", "التطبيق")) {
            home(); return ok("went home")
        }
        val app = find(name) ?: return fail("لم أجد تطبيقاً باسم \"$name\"")
        home()
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        try {   // يعمل فقط إذا كانت لدينا صلاحية النظام
            am.javaClass.getMethod("forceStopPackage", String::class.java).invoke(am, app.pkg)
        } catch (e: Throwable) { }
        try { am.killBackgroundProcesses(app.pkg) } catch (e: Throwable) { }
        return ok("closed ${app.label}")
    }

    fun home(): JSONObject {
        start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        return ok("home")
    }

    fun youtube(q: String): JSONObject {
        val yt = "com.google.android.youtube"
        val installed = try { ctx.packageManager.getPackageInfo(yt, 0); true } catch (e: PackageManager.NameNotFoundException) { false }
        if (installed && start(Intent(Intent.ACTION_SEARCH).setPackage(yt).putExtra("query", q))) return ok("youtube search: $q")
        val url = "https://www.youtube.com/results?search_query=" + Uri.encode(q)
        return if (start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))) ok("youtube search: $q") else fail("YouTube غير متوفر")
    }

    fun maps(q: String): JSONObject {
        if (start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q))))) return ok("map search: $q")
        val url = "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(q)
        return if (start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))) ok("map search: $q") else fail("لا يوجد تطبيق خرائط")
    }

    fun volume(percent: Int): JSONObject {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val v = (percent.coerceIn(0, 100) * max / 100.0).roundToInt()
        return try {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, AudioManager.FLAG_SHOW_UI); ok("volume $percent%")
        } catch (e: Exception) { fail(e.message ?: "volume error") }
    }
}
