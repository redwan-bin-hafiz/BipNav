package com.example.navreader

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NavListener : NotificationListenerService() {
    private val maps = "com.google.android.apps.maps"
    private var last = ""
    private var navKey: String? = null

    override fun onListenerConnected() {
        NavStore.connected = true
        LocalServer.start()
        NavStore.onChange?.invoke()
        activeNotifications?.forEach { onNotificationPosted(it) }
    }

    override fun onListenerDisconnected() {
        NavStore.connected = false
        NavStore.onChange?.invoke()
        requestRebind(ComponentName(this, NavListener::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != maps) return
        val n = sbn.notification
        if (n.category != Notification.CATEGORY_NAVIGATION) return
        val e = n.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val sub = e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        val short = e.getCharSequence("android.shortCriticalText")?.toString().orEmpty()
        val progress = e.getInt("android.progress")
        val max = e.getInt("android.progressMax")
        navKey = sbn.key

        NavStore.update(this, MapsParser.parse(title, short, sub, progress, max))

        // Log only when the instruction changes, not on every one-second refresh.
        val signature = "$title|$short|$max"
        if (signature == last) {
            return
        }
        last = signature
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        NavStore.add("$time title=$title | short=$short | sub=$sub | progress=$progress/$max")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.key != navKey) return
        navKey = null
        last = ""
        NavStore.update(this, null)
        NavStore.add("--- removed ---")
    }
}
