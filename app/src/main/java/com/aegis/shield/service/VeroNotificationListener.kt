package com.aegis.shield.service

import android.app.Notification
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.aegis.shield.billing.License
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.engine.ContentGuard
import com.aegis.shield.engine.GuardActions
import com.aegis.shield.engine.Source
import java.util.concurrent.Executors

/** Reads every incoming message notification (all lines of a conversation) on this phone only. Nothing is stored or sent. */
class VeroNotificationListener : NotificationListenerService() {
    private val seen = HashMap<String, Int>()
    private val worker = Executors.newSingleThreadExecutor()

    override fun onListenerConnected() {
        super.onListenerConnected()
        Prefs.get(this).lastGuardOkAt = System.currentTimeMillis()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val prefs = Prefs.get(this)
        val role = prefs.role
        if (role != Role.CHILD && role != Role.CITIZEN) return
        if (!License.active(this)) return
        val ex = sbn.notification?.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val parts = ArrayList<String>()
        for (k in listOf(Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT, Notification.EXTRA_SUB_TEXT, Notification.EXTRA_SUMMARY_TEXT)) {
            ex.getCharSequence(k)?.toString()?.let { if (it.isNotBlank()) parts.add(it) }
        }
        try {
            ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { parts.add(it.toString()) }
        } catch (e: Exception) {
        }
        try {
            @Suppress("DEPRECATION")
            val arr = ex.getParcelableArray(Notification.EXTRA_MESSAGES)
            arr?.forEach { b ->
                if (b is Bundle) b.getCharSequence("text")?.toString()?.let { parts.add(it) }
            }
        } catch (e: Exception) {
        }
        val text = (listOf(title) + parts.distinct()).joinToString("\n")
        if (text.isBlank()) return
        val key = sbn.key ?: (sbn.packageName + sbn.id)
        val h = text.hashCode()
        if (seen[key] == h) return
        seen[key] = h
        if (seen.size > 400) seen.clear()

        val pkg = sbn.packageName
        val label = GuardActions.appLabel(this, pkg)
        val child = role == Role.CHILD
        // one conversation = app + sender, so patterns across messages are noticed
        val convKey = pkg + "|" + title.take(24)
        worker.execute {
            try {
                val vs = ContentGuard.evaluateAll(text, Source.MESSAGE, convKey, child)
                if (vs.isNotEmpty()) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        GuardActions.respond(this, role, vs, label) { }
                    }
                }
            } catch (e: Exception) {
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        GuardActions.tamper(this, "نگهبان پیام‌ها خاموش شد (دسترسی اعلان‌ها برداشته شد)")
    }
}
