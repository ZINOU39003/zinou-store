package com.zinou.voice

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder

/** صفحة ويب صغيرة لإدخال مفتاح Gemini من الهاتف (نفس شبكة Wi-Fi) */
class KeyServer(private val ctx: Context, private val onSaved: () -> Unit) {

    companion object { const val PORT = 8765 }
    /** رمز سري صغير حتى لا يرسل أحد آخر في نفس الشبكة مفتاحاً */
    val token: String = (100000..999999).random().toString()
    fun url(): String? = ip()?.let { "http://$it:$PORT/?t=$token" }
    private var server: ServerSocket? = null

    fun ip(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address }?.hostAddress
    } catch (e: Exception) { null }

    fun start() {
        if (server != null) return
        Thread({
            try {
                val s = ServerSocket(PORT); server = s
                while (!s.isClosed) {
                    val c = try { s.accept() } catch (e: Exception) { break }
                    Thread { handle(c) }.start()
                }
            } catch (e: Exception) { }
        }, "zinou-key").start()
    }

    fun stop() { try { server?.close() } catch (e: Exception) {}; server = null }

    private fun page(body: String) = """<!DOCTYPE html><html dir="rtl"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>Zinou Voice</title>
<style>body{margin:0;background:#0A0D1A;color:#EEF1FA;font-family:sans-serif}.c{max-width:460px;margin:0 auto;padding:28px 20px}
h1{background:linear-gradient(135deg,#7B3FF2,#1F8FE8);-webkit-background-clip:text;color:transparent;font-size:28px}
input{width:100%;box-sizing:border-box;padding:14px;font-size:16px;border-radius:14px;border:1px solid #7B5CFF;background:#141A2E;color:#fff;margin:10px 0;direction:ltr}
button{width:100%;padding:14px;font-size:17px;border:0;border-radius:24px;background:linear-gradient(135deg,#7B3FF2,#1F8FE8);color:#fff;font-weight:bold}
a{color:#2FA8FF}.s{color:#8D96B5;font-size:14px}.ok{color:#3DDC97;font-size:18px}</style></head>
<body><div class="c"><h1>Zinou Voice</h1>$body</div></body></html>"""

    private fun handle(c: Socket) {
        c.use { sock ->
            val r = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val first = r.readLine() ?: return
            var len = 0
            while (true) {
                val l = r.readLine() ?: break
                if (l.isEmpty()) break
                if (l.lowercase().startsWith("content-length:")) len = l.substringAfter(":").trim().toIntOrNull() ?: 0
            }
            val html = if (first.startsWith("POST")) {
                val buf = CharArray(len); var read = 0
                while (read < len) { val n = r.read(buf, read, len - read); if (n < 0) break; read += n }
                val form = String(buf, 0, read).split("&").map { it.split("=", limit = 2) }
                    .associate { it[0] to URLDecoder.decode(it.getOrElse(1) { "" }, "UTF-8").trim() }
                val key = form["key"].orEmpty()
                if (form["t"] != token) page("<p>انتهت صلاحية الرابط. امسح رمز QR من جديد على شاشة السيارة.</p>")
                else if (key.length > 20) {
                    Prefs.setApiKey(ctx, key); onSaved()
                    page("<p class='ok'>✅ تم حفظ المفتاح في السيارة. يمكنك إغلاق هذه الصفحة.</p>")
                } else page("<p>المفتاح غير صحيح.</p><a href='/'>رجوع</a>")
            } else {
                page("""<p>الصق مفتاح Gemini هنا وسيُرسل إلى شاشة السيارة.</p>
<form method="post"><input type="hidden" name="t" value="${first.substringAfter("t=", "").substringBefore(" ").substringBefore("&")}">
<input name="key" placeholder="AIza..." autocomplete="off"><button>إرسال إلى السيارة</button></form>
<p class="s">احصل على مفتاح مجاني من <a href="https://aistudio.google.com/apikey">aistudio.google.com/apikey</a></p>""")
            }
            val bytes = html.toByteArray(Charsets.UTF_8)
            val out = sock.getOutputStream()
            out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
            out.write(bytes); out.flush()
        }
    }
}
