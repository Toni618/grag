package com.aegis.shield.link

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.aegis.shield.billing.License
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.engine.Category
import com.aegis.shield.engine.ContentGuard
import com.aegis.shield.engine.Copy
import com.aegis.shield.engine.GuardActions
import com.aegis.shield.engine.Source
import com.aegis.shield.service.AlertNotifier
import com.aegis.shield.util.Fa

/**
 * Parent phone: receives signed alerts from linked child phones.
 * Child and citizen phone: every incoming SMS is judged locally (links, blackmail, grooming).
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val p = Prefs.get(ctx)
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val body = msgs.joinToString("") { it.messageBody ?: "" }
        val from = msgs.firstOrNull()?.originatingAddress ?: ""
        when (p.role) {
            Role.PARENT -> parent(ctx, p, body)
            Role.CHILD, Role.CITIZEN -> {
                if (!License.active(ctx)) return
                val child = p.role == Role.CHILD
                val vs = ContentGuard.evaluateAll(body, Source.MESSAGE, "sms|" + from, child)
                if (vs.isNotEmpty()) GuardActions.respond(ctx, p.role, vs, "پیامک") { }
            }
            else -> {}
        }
    }

    private fun parent(ctx: Context, p: Prefs, body: String) {
        if (p.secrets.isEmpty() || !body.contains("#G2|")) return
        val ev = ParentLink.decode(p.secrets, body) ?: return
        p.addEvent(ev)
        p.markSeen(ev.who, System.currentTimeMillis())
        AlertNotifier.ensureChannels(ctx)
        val cat = try { Category.valueOf(ev.category) } catch (e: Exception) { Category.NONE }
        val nid = (ev.time % 100000).toInt() + 4000
        when (cat) {
            Category.LINKED ->
                AlertNotifier.alert(ctx, 3000, "«${ev.who}» به شما وصل شد", "از این پس هشدارهای ایمنی او این‌جا می‌رسد.")
            Category.REPORT ->
                AlertNotifier.alert(ctx, 3100, "گزارش شبانه‌ی «${ev.who}»", ev.detail.replace("؛", "\n"))
            Category.TAMPER ->
                AlertNotifier.alert(ctx, nid, "⚠️ «${ev.who}» — تلاش برای غیرفعال‌سازی", ev.detail.ifBlank { "محافظ دست‌کاری شد" })
            else -> {
                val what = if (ev.blocked) "مسدود شد" else "هشدار داده شد"
                val adv = Copy.parentAdvice(cat)
                AlertNotifier.alert(
                    ctx, nid, "«${ev.who}» — ${cat.fa}",
                    "${ev.app}${if (ev.detail.isNotBlank()) " · " + ev.detail else ""} · $what · ${Fa.time(ev.time)}\n$adv"
                )
            }
        }
    }
}
