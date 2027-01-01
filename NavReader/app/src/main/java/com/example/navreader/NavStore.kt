package com.example.navreader

import android.app.*
import android.content.Context
import android.os.SystemClock
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.*
import java.time.format.DateTimeFormatterBuilder
import java.util.*

object NavStore {
    var connected = false
    @Volatile var nav: Nav? = null
    @Volatile var updated = 0L
    @Volatile var lastPoll = 0L
    @Volatile var battery = -1
    val log = ArrayDeque<String>()
    var onChange: (() -> Unit)? = null
    private var app: Context? = null
    private var alertKey = ""
    private var tripStart = 0L
    private var tripLength = ""
    private var tripRoad = ""

    fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun mode(c: Context) = prefs(c).getString("mode", "Bike")!!
    fun first(c: Context) = prefs(c).getInt("first_" + mode(c), mapOf("Walk" to 100, "Bike" to 200, "Car" to 500)[mode(c)]!!)
    fun flag(c: Context, key: String, default: Boolean = true) = prefs(c).getBoolean(key, default)
    fun watchOpen() = lastPoll > 0 && SystemClock.elapsedRealtime() - lastPoll < 8000
    fun stale() = SystemClock.elapsedRealtime() - updated > 90_000

    fun add(entry: String) {
        log.addFirst(entry)
        while (log.size > 300) log.removeLast()
        onChange?.invoke()
    }

    fun timeLeft(eta: String): String {
        val clean = eta.replace(Regex("[\\u00a0\\u202f]"), " ").trim()
        val time = listOf("h:mm a", "H:mm").firstNotNullOfOrNull { p ->
            runCatching {
                LocalTime.parse(clean, DateTimeFormatterBuilder().parseCaseInsensitive()
                    .appendPattern(p).toFormatter(Locale.US))
            }.getOrNull()
        } ?: return ""
        val m = (Duration.between(LocalTime.now(), time).toMinutes() + 1441) % 1440
        return if (m > 720) "" else if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
    }

    fun json(): String {
        val c = app
        val n = nav
        if (c == null || n == null) return "{\"active\":false}"
        return JSONObject().put("active", true).put("maneuver", n.maneuver).put("distance", n.distance)
            .put("road", n.road).put("eta", n.eta).put("left", timeLeft(n.eta))
            .put("remaining", n.remaining).put("stale", stale())
            .put("first", first(c)).put("second", if (flag(c, "second")) 50 else 0)
            .put("exit", n.exit).put("saver", flag(c, "saver", false))
            .put("sound", flag(c, "sound", false))
            .put("sides", flag(c, "sides")).put("glance", flag(c, "glance", false))
            .put("color", prefs(c).getString("color", "")).toString()
    }

    private fun meters(d: String): Double? {
        val m = Regex("""^([\d.]+)\s*(m|km)$""").find(d) ?: return null
        return m.groupValues[1].toDouble() * if (m.groupValues[2] == "km") 1000 else 1
    }

    fun update(c: Context, n: Nav?, real: Boolean = true) {
        app = c.applicationContext
        nav = n
        updated = SystemClock.elapsedRealtime()
        if (real) trip(c, n)
        alert(c, n)
        onChange?.invoke()
    }

    /** Trip history stays on this phone. */
    private fun trip(c: Context, n: Nav?) {
        if (n != null) {
            if (tripStart == 0L) tripStart = System.currentTimeMillis()
            if (tripLength.isEmpty()) tripLength = n.remaining
            if (n.road != "-" && n.maneuver != "rerouting" && n.maneuver != "unknown") tripRoad = n.road
        } else if (tripStart > 0) {
            val mins = (System.currentTimeMillis() - tripStart) / 60000
            val entry = SimpleDateFormat("d MMM, h:mm a", Locale.US).format(Date(tripStart)) +
                "|$tripLength route, $mins min|$tripRoad"
            val old = prefs(c).getString("trips", "")!!.lines().filter { it.isNotEmpty() }
            prefs(c).edit().putString("trips", (listOf(entry) + old).take(20).joinToString("\n")).apply()
            tripStart = 0; tripLength = ""; tripRoad = ""
        }
    }

    private fun alert(c: Context, n: Nav?) {
        val manager = c.getSystemService(NotificationManager::class.java)
        if (n == null) { alertKey = ""; manager.cancel(1); return }
        if (!flag(c, "alerts") || watchOpen()) return
        if (n.maneuver == "unknown" && n.distance.isEmpty()) return
        val d = meters(n.distance)
        val level = if (d == null) 0 else if (flag(c, "second") && d <= 50) 2 else if (d <= first(c)) 1 else 0
        val key = "${n.maneuver}|${n.road}|$level"
        if (key == alertKey) return
        alertKey = key
        manager.createNotificationChannel(NotificationChannel("turns", "Turn alerts", NotificationManager.IMPORTANCE_HIGH))
        manager.cancel(1)
        manager.notify(1, Notification.Builder(c, "turns").setSmallIcon(R.drawable.ic_fg)
            .setContentTitle("${n.arrow()} ${n.distance}".trim()).setContentText(n.road).build())
    }
}
