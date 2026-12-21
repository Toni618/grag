package com.aegis.shield.link

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.billing.License
import com.aegis.shield.engine.Category
import com.aegis.shield.engine.ContentGuard
import com.aegis.shield.engine.GuardActions
import com.aegis.shield.engine.Source
import com.aegis.shield.service.AlertNotifier

/** Parent phone: receives signed alerts from linked child phones. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val p = Prefs.get(ctx)
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val body = msgs.joinToString("") { it.messageBody ?: "" }.take(2400)
        if (body.isBlank()) return

        // On child/citizen devices, inspect received SMS locally. Android delivers
        // the SMS normally; GRAG can warn but cannot prevent carrier delivery.
        if (p.role == Role.CHILD || p.role == Role.CITIZEN) {
            if (!License.active(ctx)) return
            val verdict = ContentGuard.evaluate(body, Source.MESSAGE)
            if (verdict.category != Category.NONE && verdict.score >= 60 && GuardActions.shouldAct(p.role, verdict.category)) {
                val sender = msgs.firstOrNull()?.originatingAddress.orEmpty().take(80)
                GuardActions.handle(ctx, verdict, if (sender.isBlank()) "پیامک" else "پیامک از $sender", false)
                GuardActions.advise(ctx, verdict, p.role == Role.CHILD)
            }
            return
        }

        // Parent-device branch: accept only signed GRAG child alerts.
        if (p.role != Role.PARENT || p.secrets.isEmpty() || !body.startsWith("VERO1|")) return
        val ev = ParentLink.decode(p.secrets, body) ?: return
        p.addEvent(ev)
        AlertNotifier.ensureChannels(ctx)
        val cat = try { Category.valueOf(ev.category) } catch (e: Exception) { Category.NONE }
        if (cat == Category.LINKED) {
            AlertNotifier.alert(ctx, 3000, "«${ev.who}» به شما وصل شد", "از این پس هشدارهای ایمنی او این‌جا می‌رسد.")
        } else if (cat == Category.REPORT) {
            AlertNotifier.alert(ctx, 3100, "گزارش شبانه‌ی «${ev.who}»", ev.detail.replace("؛", "\n"))
        } else if (cat == Category.TAMPER) {
            AlertNotifier.alert(ctx, (ev.time % 100000).toInt() + 4000, "⚠️ «${ev.who}» — تلاش برای غیرفعال‌سازی", ev.detail)
        } else {
            val what = if (ev.blocked) "مسدود شد" else "هشدار داده شد"
            AlertNotifier.alert(
                ctx, (ev.time % 100000).toInt() + 4000,
                "«${ev.who}» — ${cat.fa}",
                "${ev.app}${if (ev.detail.isNotBlank()) " · " + ev.detail else ""} · $what"
            )
        }
    }
}
