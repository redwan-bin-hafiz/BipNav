package com.example.navreader

import android.app.Activity
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.Gravity
import android.view.WindowInsets
import android.widget.*

class MainActivity : Activity() {
    private val green = Color.parseColor("#0A6B45")
    private val ink = Color.parseColor("#14201A")
    private val muted = Color.parseColor("#4F5D55")
    private val pale = Color.parseColor("#E1E6DF")
    private val yellow = Color.parseColor("#FFC629")
    private var tab = 0
    private var step = 0
    private lateinit var page: LinearLayout
    private lateinit var tabs: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { if (tab < 2) render(); handler.postDelayed(this, 2000) }
    }

    private fun tr(en: String, bn: String) = if (NavStore.flag(this, "bn", false)) bn else en
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, r: Int = 14) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun box(horizontal: Boolean = false) = LinearLayout(this).apply {
        orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private fun LinearLayout.gap() = LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(12) }
    private fun LinearLayout.share() = LinearLayout.LayoutParams(0, -2, 1f)
    private fun card() = box().also { it.setPadding(dp(14), dp(12), dp(14), dp(12)); it.background = shape(Color.WHITE); page.addView(it, page.gap()) }
    private fun LinearLayout.text(s: String, size: Float = 14f, color: Int = ink, bold: Boolean = false) =
        TextView(context).also {
            it.text = s; it.textSize = size; it.setTextColor(color)
            if (bold) it.setTypeface(null, 1)
            addView(it)
        }
    private fun button(s: String, on: Boolean = true, action: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; setTextColor(if (on) Color.WHITE else ink)
        background = shape(if (on) green else pale, 10); stateListAnimator = null
        setOnClickListener { action() }
    }
    private fun LinearLayout.choices(labels: List<String>, selected: Int, pick: (Int) -> Unit) {
        val row = box(true)
        labels.forEachIndexed { i, s ->
            row.addView(button(s, i == selected) { pick(i); render() }, row.share().also { it.marginEnd = dp(4) })
        }
        addView(row)
    }
    private fun LinearLayout.toggle(label: String, key: String, default: Boolean = true) = addView(Switch(context).apply {
        text = label; textSize = 15f; setTextColor(ink); minHeight = dp(48)
        isChecked = NavStore.flag(context, key, default)
        setOnCheckedChangeListener { _, on -> NavStore.prefs(context).edit().putBoolean(key, on).apply() }
    })
    private fun save(key: String, value: String) = NavStore.prefs(this).edit().putString(key, value).apply()
    private fun open(intent: Intent) { runCatching { startActivity(intent) }.onFailure { Toast.makeText(this, "Open it manually", Toast.LENGTH_SHORT).show() } }
    private fun appSettings() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    private fun launch(pkg: String) { packageManager.getLaunchIntentForPackage(pkg)?.let { open(it) } ?: Toast.makeText(this, "App not found", Toast.LENGTH_SHORT).show() }
    private fun hasAccess() = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains("$packageName/") == true

    private fun test() {
        val demo = listOf("500 m · Turn left onto Road 5", "40 m · Turn left onto Road 5",
            "150 m · Turn right onto Station Road", "120 m · At the roundabout, take the 2nd exit onto Station Road", "Rerouting...", "You have arrived")
        LocalServer.start()
        NavStore.update(this, MapsParser.parse(demo[step++ % demo.size], "", "Arrive 11:45 PM", 0, 3200), false)
    }

    private fun drive() {
        val n = NavStore.nav
        val sign = card()
        sign.background = shape(green, 18).apply { setStroke(dp(3), Color.WHITE) }
        sign.text("${n?.arrow() ?: "⬆"}  ${n?.distance.orEmpty()}", 48f, Color.WHITE, true)
        sign.text(n?.road ?: tr("Start navigation in Google Maps", "গুগল ম্যাপে নেভিগেশন শুরু করুন"), 18f, Color.WHITE)
        if (n != null) card().text(listOf(NavStore.timeLeft(n.eta), n.remaining, n.eta).filter { it.isNotEmpty() }.joinToString("   "), 18f, ink, true)
        if (n != null && NavStore.stale()) card().text("⚠ No recent update from Maps")
        val modes = listOf("Walk", "Bike", "Car")
        card().choices(modes, modes.indexOf(NavStore.mode(this))) { save("mode", modes[it]) }
        val watch = card()
        watch.text(tr("On your watch", "ঘড়িতে"), 16f, ink, true)
        watch.text(if (!NavStore.watchOpen()) "Nav Watch is closed" else if (n == null) "No navigation" else "${n.arrow()} ${n.distance}  ${n.road}", 20f, green, true)
        if (NavStore.battery >= 0) watch.text("Watch battery ${NavStore.battery}% (last seen)", 13f, muted)
        page.addView(button(tr("Open Google Maps", "গুগল ম্যাপ খুলুন")) { launch("com.google.android.apps.maps") }, page.gap())
    }

    private fun check() {
        fun item(ok: Boolean, title: String, note: String, action: String, run: () -> Unit) {
            val c = card()
            c.text("${if (ok) "✓" else "!"}  $title", 16f, if (ok) green else ink, true)
            c.text(note, 13f, muted)
            if (!ok) c.addView(button(action, false, run))
        }
        item(hasAccess() && NavStore.connected, "Notification access", "Lets the app read Maps. If it stays off, switch it off and on.", "Open") {
            open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        item(Build.VERSION.SDK_INT < 33 || checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED,
            "Turn alerts", "Notifications for your watch face", "Allow") { appSettings() }
        item(getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName),
            "Battery limit", "Set battery use to unrestricted", "Fix") { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        item(NavStore.flag(this, "autostart", false), "Auto-start", "The app cannot check this. Turn it on, then confirm below.", "Open settings") { appSettings() }
        card().toggle("I turned auto-start on", "autostart", false)
        item(NavStore.lastPoll > 0, "Watch app", "Open Nav Watch on your watch", "Open Zepp") { launch("com.huami.watch.hmwatchmanager") }
        item(NavStore.flag(this, "zepp", false), "Zepp alerts", "In Zepp app alerts: Bip Nav on, Maps off.", "Open Zepp") { launch("com.huami.watch.hmwatchmanager") }
        card().toggle("I set up Zepp alerts", "zepp", false)
        page.addView(button("Send a test to my watch") { test() }, page.gap())
    }

    private fun settings() {
        val mode = NavStore.mode(this)
        val distances = listOf(100, 200, 500)
        val a = card()
        a.text("First warning ($mode)", 16f, ink, true)
        a.choices(distances.map { "$it m" }, distances.indexOf(NavStore.first(this))) {
            NavStore.prefs(this).edit().putInt("first_$mode", distances[it]).apply() }
        a.toggle("Warn again at 50 m", "second")
        a.toggle("Left 1 buzz, right 2 buzzes", "sides")
        val colors = listOf("", "y_", "w_")
        val b = card()
        b.text("Watch arrow color", 16f, ink, true)
        b.choices(listOf("Green", "Yellow", "White"), colors.indexOf(NavStore.prefs(this).getString("color", ""))) { save("color", colors[it]) }
        val c = card()
        c.toggle("Watch-face alerts", "alerts")
        c.toggle("Watch sound (vibration stays on)", "sound", false)
        c.toggle("Glance mode (arrow and distance)", "glance", false)
        c.toggle("Battery saver (dim on long straights)", "saver", false)
        val d = card()
        d.text("Language", 16f, ink, true)
        d.choices(listOf("English", "বাংলা"), if (NavStore.flag(this, "bn", false)) 1 else 0) {
            NavStore.prefs(this).edit().putBoolean("bn", it == 1).apply() }
        d.addView(button("Copy debug log", false) {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("log", NavStore.log.joinToString("\n"))) })
    }

    private fun trips() {
        page.text("Saved only on this phone", 14f, muted)
        val list = NavStore.prefs(this).getString("trips", "")!!.lines().filter { it.isNotEmpty() }
        if (list.isEmpty()) card().text("Your trips will appear here after you finish or exit navigation.")
        list.forEach {
            val p = it.split("|")
            val c = card()
            c.text(p[0], 17f, ink, true); c.text(p.getOrElse(1) { "" }, 14f, muted); c.text(p.getOrElse(2) { "" })
        }
        if (list.isNotEmpty()) page.addView(button("Delete all trips", false) { save("trips", ""); render() }, page.gap())
    }

    private fun render() {
        val names = listOf(tr("Drive", "চালনা"), tr("Trips", "যাত্রা"), tr("Check", "যাচাই"), tr("Settings", "সেটিংস"))
        tabs.removeAllViews()
        names.forEachIndexed { i, s -> tabs.addView(button(s, i == tab) { tab = i; render() }, tabs.share()) }
        page.removeAllViews()
        page.text(if (tab == 0) "Bip Nav" else names[tab], 28f, ink, true)
        when (tab) { 0 -> drive(); 1 -> trips(); 2 -> check(); else -> settings() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = box().apply { setPadding(dp(16), dp(16), dp(16), dp(16)) }
        tabs = box(true).apply { setBackgroundColor(Color.WHITE); setPadding(dp(8), dp(8), dp(8), dp(8)) }
        val root = box().apply { setBackgroundColor(Color.parseColor("#EEF1EC")) }
        root.addView(ScrollView(this).apply { addView(page) }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(tabs)
        root.setOnApplyWindowInsetsListener { v, insets ->
            val b = insets.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(0, b.top, 0, b.bottom)
            insets
        }
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
    }

    override fun onResume() {
        super.onResume()
        LocalServer.start()
        NavStore.onChange = { runOnUiThread { if (tab < 2) render() } }
        render()
        handler.postDelayed(tick, 2000)
        handler.postDelayed({
            if (!NavStore.connected && hasAccess()) {
                val name = ComponentName(this, NavListener::class.java)
                listOf(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
                    .forEach { packageManager.setComponentEnabledSetting(name, it, PackageManager.DONT_KILL_APP) }
                NotificationListenerService.requestRebind(name)
            }
        }, 2000)
    }

    override fun onPause() {
        NavStore.onChange = null
        handler.removeCallbacksAndMessages(null)
        super.onPause()
    }
}
