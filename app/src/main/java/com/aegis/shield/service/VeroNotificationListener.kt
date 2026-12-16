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
        val text = listOfNotNull(
            ex.getCharSequence(Notification.EXTRA_TITLE),
            ex.getCharSequence(Notification.EXTRA_TEXT),
            ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
        ).joinToString(" ")
        if (text.isBlank()) return

        val v = ContentGuard.evaluate(text, Source.MESSAGE)
        if (v.category == Category.NONE || v.score < 60) return
        if (!GuardActions.shouldAct(role, v.category)) return

        val now = System.currentTimeMillis()
        val key = sbn.key ?: (sbn.packageName + sbn.id)
        val t = seen[key]
        if (t != null && now - t < 60_000) return
        seen[key] = now

        GuardActions.handle(this, v, GuardActions.appLabel(this, sbn.packageName), false)
        GuardActions.advise(this, v, role == Role.CHILD)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        GuardActions.tamper(this, "نگهبان پیام‌ها خاموش شد")
    }
}
