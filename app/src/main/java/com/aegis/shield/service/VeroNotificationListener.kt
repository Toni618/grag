package com.aegis.shield.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.aegis.shield.billing.License
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.engine.Category
import com.aegis.shield.engine.ContentGuard
import com.aegis.shield.engine.GuardActions
import com.aegis.shield.engine.Source

/** Scans incoming messages (links, sextortion, grooming patterns) locally. Message text is never stored. */
class VeroNotificationListener : NotificationListenerService() {
    private val seen = HashMap<String, Long>()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val role = Prefs.get(this).role
        if (role != Role.CHILD && role != Role.CITIZEN) return
        if (!License.active(this)) return
        val ex = sbn.notification?.extras ?: return
        val textParts = mutableListOf<String>()
        listOf(
            Notification.EXTRA_TITLE,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_SUMMARY_TEXT
        ).forEach { key -> ex.getCharSequence(key)?.toString()?.takeIf { it.isNotBlank() }?.let(textParts::add) }
        ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { line ->
            line?.toString()?.takeIf { it.isNotBlank() }?.let(textParts::add)
        }
        val text = textParts.distinct().joinToString(" ").take(2400)
        if (text.isBlank()) return

        val v = ContentGuard.evaluate(text, Source.MESSAGE)
        if (v.category == Category.NONE || v.score < 60) return
        if (!GuardActions.shouldAct(role, v.category)) return

        val now = System.currentTimeMillis()
        val key = sbn.key ?: (sbn.packageName + sbn.id)
        val t = seen[key]
        if (t != null && now - t < 60_000) return
        seen[key] = now
        if (seen.size > 200) {
            val cutoff = now - 10 * 60_000L
            seen.entries.removeAll { it.value < cutoff }
        }

        GuardActions.handle(this, v, GuardActions.appLabel(this, sbn.packageName), false)
        GuardActions.advise(this, v, role == Role.CHILD)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        GuardActions.tamper(this, "نگهبان پیام‌ها خاموش شد")
    }
}
