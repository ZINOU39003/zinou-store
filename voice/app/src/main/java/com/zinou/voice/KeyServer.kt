package com.zinou.voice

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder

/**
 * خادم صغير داخل السيارة لاستقبال مفتاح Gemini من الهاتف (نفس شبكة Wi-Fi).
 * يعمل طوال حياة التطبيق — لا يتوقف عند الخروج من الشاشة.
 */
object KeyServer {
    const val PORT = 8765
    @Volatile private var server: ServerSocket? = null
    private lateinit var app: Context

    fun start(c: Context) {
        app = c.applicationContext
        if (server?.isClosed == false) return
        Thread({
            try {
                val s = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(PORT)) }
                server = s
                while (!s.isClosed) {
                    val sock = try { s.accept() } catch (e: Exception) { break }
                    Thread { try { handle(sock) } catch (e: Exception) { Log.w("Zinou", "key http", e) } }.start()
                }
            } catch (e: Exception) {
                Log.e("Zinou", "key server", e); server = null
            }
        }, "zinou-key").start()
    }

    /** عنوان السيارة في شبكة Wi-Fi (نفضّل wlan) */
    fun ip(): String? = try {
        val all = NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
        val sorted = all.sortedBy { i -> val n = i.name.lowercase(); if (n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("swlan")) 0 else if (n.startsWith("eth")) 1 else 2 }
        sorted.flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
            ?: sorted.flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address }?.hostAddress
    } catch (e: Exception) { null }

    fun url(c: Context): String? = ip()?.let { "http://$it:$PORT/?t=${Prefs.pairToken(c)}" }

    private fun handle(sock: Socket) = sock.use {
        sock.soTimeout = 15000
        val r = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
        val first = r.readLine() ?: return@use
        var len = 0
        while (true) {
            val l = r.readLine() ?: break
            if (l.isEmpty()) break
            if (l.lowercase().startsWith("content-length:")) len = l.substringAfter(":").trim().toIntOrNull() ?: 0
        }
        val path = first.split(" ").getOrElse(1) { "/" }
        val out = sock.getOutputStream()
        fun send(type: String, body: String, code: String = "200 OK") {
            val b = body.toByteArray(Charsets.UTF_8)
            out.write(("HTTP/1.1 $code\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${b.size}\r\n" +
                "Cache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray())
            out.write(b); out.flush()
        }
        when {
            first.startsWith("POST") && path.startsWith("/save") -> {
                val buf = CharArray(len.coerceAtMost(10000)); var read = 0
                while (read < buf.size) { val n = r.read(buf, read, buf.size - read); if (n < 0) break; read += n }
                val form = String(buf, 0, read).split("&").filter { it.isNotEmpty() }.map { it.split("=", limit = 2) }
                    .associate { it[0] to URLDecoder.decode(it.getOrElse(1) { "" }, "UTF-8").trim() }
                val key = form["key"].orEmpty()
                val res = when {
                    form["t"] != Prefs.pairToken(app) -> """{"ok":false,"error":"token"}"""
                    !Regex("^[A-Za-z0-9_\\-]{30,}$").matches(key) -> """{"ok":false,"error":"key"}"""
                    else -> {
                        Prefs.setApiKey(app, key)
                        Bus.keySaved()
                        """{"ok":true}"""
                    }
                }
                send("application/json", res)
            }
            path.startsWith("/favicon") -> send("text/plain", "", "404 Not Found")
            else -> send("text/html", WebPage.html(path.substringAfter("t=", "").takeWhile { it.isDigit() }))
        }
    }
}
