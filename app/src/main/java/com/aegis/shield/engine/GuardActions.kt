package com.aegis.shield.engine

import android.content.Context
import android.content.Intent
import com.aegis.shield.BlockActivity
import com.aegis.shield.data.GuardEvent
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.link.ParentLink
import com.aegis.shield.service.AlertNotifier
import com.aegis.shield.service.GuardAccessibilityService
import com.aegis.shield.service.ReportBuilder

/** What the app does once something unsafe is detected. */
object GuardActions {
    private val lastSent = HashMap<String, Long>()

    fun shouldAct(role: String, c: Category): Boolean = when (role) {
        Role.CHILD -> c != Category.NONE && c != Category.LINKED && c != Category.REPORT && c != Category.TAMPER
        Role.CITIZEN -> c == Category.PHISHING || c == Category.SCAM || c == Category.SEXTORTION ||
            c == Category.GROOMING || c == Category.ADULT || c == Category.GAMBLING ||
            c == Category.MALWARE || c == Category.INVESTMENT ||
            c == Category.WELLBEING || c == Category.PAYMENT
        else -> false
    }

    /** Block only when sure. Otherwise the mascot warns. */
    fun shouldBlock(role: String, v: GuardVerdict): Boolean {
        val c = v.category
        return when (role) {
            Role.CHILD -> ((c == Category.ADULT || c == Category.GAMBLING) && v.score >= 70) ||
                ((c == Category.PHISHING || c == Category.SCAM || c == Category.MALWARE ||
                    c == Category.INVESTMENT || c == Category.SEXTORTION) && v.score >= 84) ||
                (c == Category.GROOMING && v.score >= 88)
            // In citizen mode, block only high-confidence digital/financial abuse.
            // Notification-only detections can be warned about but cannot cancel another app's action.
            Role.CITIZEN -> when (c) {
                Category.PHISHING, Category.SCAM, Category.MALWARE -> v.score >= 88
                Category.SEXTORTION -> v.score >= 86
                Category.GROOMING -> v.score >= 88
                Category.INVESTMENT -> v.score >= 90
                Category.GAMBLING, Category.ADULT -> v.score >= 94
                else -> false
            }
            else -> false
        }
    }

    fun appLabel(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg.substringAfterLast('.')
    }

    private fun whoAmI(p: Prefs): String =
        if (p.role == Role.CHILD) p.childName.ifBlank { "فرزند" } else "خودم"

    private fun tellParent(ctx: Context, p: Prefs, type: String, cat: String, detail: String, app: String, blocked: Boolean, now: Long, max: Int = 60) {
        if (p.role == Role.CHILD && p.childActive && p.parentPhone.isNotBlank() && p.pairSecret.isNotBlank()) {
            ParentLink.send(
                ctx, p.parentPhone,
                ParentLink.encode(p.pairSecret, type, whoAmI(p), cat, detail, app, blocked, now, max)
            )
        }
    }

    /** Log locally and, on a child phone, tell the parent. Only metadata is shared. */
    fun handle(ctx: Context, v: GuardVerdict, app: String, blocked: Boolean) {
        val p = Prefs.get(ctx)
        val now = System.currentTimeMillis()
        val detail = v.host ?: v.reasons.joinToString("، ").take(180)
        p.addEvent(GuardEvent(now, whoAmI(p), v.category.name, detail, app, blocked))
        val key = v.category.name + ":" + (v.host ?: "") + ":" + app
        val last = lastSent[key]
        if (last == null || now - last > 5 * 60_000L) {
            lastSent[key] = now
            tellParent(ctx, p, "A", v.category.name, detail, app, blocked, now)
        }
    }

    /** Someone tried to switch the guard off. The parent hears about it however possible. */
    fun tamper(ctx: Context, detail: String) {
        val p = Prefs.get(ctx)
        if (p.role != Role.CHILD || !p.childActive) return
        val now = System.currentTimeMillis()
        val key = "TAMPER:" + detail
        val last = lastSent[key]
        if (last != null && now - last < 2 * 60_000L) return
        lastSent[key] = now
        p.addEvent(GuardEvent(now, whoAmI(p), "TAMPER", detail, "سیستم", false))
        tellParent(ctx, p, "A", "TAMPER", detail, "System", false, now)
    }

    fun hello(ctx: Context) {
        val p = Prefs.get(ctx)
        val now = System.currentTimeMillis()
        tellParent(ctx, p, "H", "LINKED", "", "App", false, now)
    }

    fun sendReport(ctx: Context) {
        val p = Prefs.get(ctx)
        if (p.role != Role.CHILD || !p.childActive) return
        val now = System.currentTimeMillis()
        val text = ReportBuilder.build(ctx)
        p.addEvent(GuardEvent(now, whoAmI(p), "REPORT", text, "گزارش", false))
        tellParent(ctx, p, "R", "REPORT", text, "Report", false, now, 240)
    }

    fun showBlock(ctx: Context, v: GuardVerdict) {
        val i = Intent(ctx, BlockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("cat", v.category.name)
            .putExtra("host", v.host ?: "")
        ctx.startActivity(i)
    }

    /** The cute mascot gives advice on screen; falls back to a notification. */
    fun advise(ctx: Context, v: GuardVerdict, child: Boolean) {
        val m = Copy.forRole(child, v.category)
        val inst = GuardAccessibilityService.instance
        if (inst != null) inst.advise(m)
        else AlertNotifier.alert(ctx, (System.currentTimeMillis() % 100000).toInt() + 1000, m.emoji + " " + m.title, m.body)
    }
}
