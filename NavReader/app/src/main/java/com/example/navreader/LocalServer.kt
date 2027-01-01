package com.example.navreader

import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Answers only on this phone (127.0.0.1) and only with the right key. */
object LocalServer {
    private var running = false

    @Synchronized
    fun start() {
        if (running) return
        running = true
        thread(isDaemon = true) {
            try {
                ServerSocket(8787, 8, InetAddress.getByName("127.0.0.1")).use { server ->
                    while (true) runCatching {
                        server.accept().use { s ->
                            s.soTimeout = 2000
                            val input = s.getInputStream().bufferedReader()
                            val request = input.readLine().orEmpty()
                            while (!input.readLine().isNullOrEmpty()) { }
                            val ok = "k=bip6nav" in request
                            if (ok) Regex("[?&]b=(\\d+)").find(request)?.let { NavStore.battery = it.groupValues[1].toInt() }
                            if (ok) NavStore.lastPoll = android.os.SystemClock.elapsedRealtime()
                            val body = (if (ok) NavStore.json() else "{}").toByteArray()
                            s.getOutputStream().write(("HTTP/1.1 ${if (ok) "200 OK" else "403 Forbidden"}\r\n" +
                                "Content-Type: application/json; charset=utf-8\r\n" +
                                "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray() + body)
                        }
                    }
                }
            } catch (e: Exception) {
                NavStore.add("Server error: ${e.message}")
            } finally {
                running = false
            }
        }
    }
}
