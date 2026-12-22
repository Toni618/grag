package com.aegis.shield.engine

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.aegis.shield.BlockActivity
import com.aegis.shield.HelpActivity
import com.aegis.shield.data.GuardEvent
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.link.ParentLink
import com.aegis.shield.service.AlertNotifier
import com.aegis.shield.service.GuardAccessibilityService
import com.aegis.shield.service.GuardDeviceAdmin
import com.aegis.shield.service.ReportBuilder

/** What the app does once something unsafe is detected. */
object GuardActions {
    private val lastSent = HashMap<String, Long>()
    private val lastHelp = HashMap<String, Long>()
    private val smsStamps = ArrayList<Long>()
    private val tamperStamps = ArrayList<Long>()

    private val HELP_CATS = setOf(
        Category.SEXTORTION, Category.EXTORTION, Category.GROOMING, Category.WELLBEING, Category.THREAT
    )

    /** The score from which a verdict is acted on. Children get the stricter, more sensitive setting. */
    fun shouldAct(role: String, v: GuardVerdict): Boolean {
        val c = v.category
        if (c == Category.NONE || c == Category.LINKED || c == Category.REPORT || c == Category.APPWATCH) return false
        return when (role) {
            Role.CHILD -> v.score >= 55
            Role.CITIZEN -> when (c) {
                Category.ADULT, Category.GAMBLING -> v.score >= 85
                Category.BULLYING, Category.DRUGS -> v.score >= 80
                Category.TAMPER -> false
                else -> v.score >= 70
            }
            else -> false
        }
    }

    /** Block only when sure. Otherwise the guardian speaks up. */
    fun shouldBlock(role: String, v: GuardVerdict): Boolean {
        val c = v.category
        return when (role) {
            Role.CHILD -> ((c == Category.ADULT || c == Category.GAMBLING) && v.score >= 70) ||
                (c == Category.DRUGS && v.score >= 75) ||
                ((c == Category.PHISHING || c == Category.SCAM) && v.score >= 85)
            Role.CITIZEN -> (c == Category.PHISHING || c == Category.SCAM) && v.score >= 90 && v.host != null
            else -> false
        }
    }

    /** Full-screen calm help page with steps and one-tap call buttons. */
    fun shouldShowHelp(role: String, v: GuardVerdict): Boolean {
        if (!HELP_CATS.contains(v.category)) return false
        return when (role) {
            Role.CHILD -> v.score >= 60
            Role.CITIZEN -> if (v.category == Category.WELLBEING) v.score >= 80 else v.score >= 75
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

    private fun tellParent(ctx: Context, p: Prefs, text: String) {
        if (p.role == Role.CHILD && p.childActive && p.parentPhone.isNotBlank() && p.pairSecret.isNotBlank()) {
            ParentLink.send(ctx, p.parentPhone, text)
        }
    }

    private fun smsBudgetOk(sev: Int, now: Long): Boolean {
        synchronized(smsStamps) {
            smsStamps.removeAll { now - it > 3_600_000L }
            val cap = if (sev >= 4) 24 else 8
            if (smsStamps.size >= cap) return false
            smsStamps.add(now)
            return true
        }
    }

    /** Log locally and, on a child phone, tell the parent. */
    fun handle(ctx: Context, v: GuardVerdict, app: String, blocked: Boolean) {
        val p = Prefs.get(ctx)
        val now = System.currentTimeMillis()
        val shown = if (v.evidence.isNotBlank()) v.evidence else (v.host ?: v.reasons.firstOrNull() ?: "")
        p.addEvent(GuardEvent(now, whoAmI(p), v.category.name, shown.take(80), app, blocked))
        if (p.role != Role.CHILD) return
        val sev = v.category.severity
        val key = v.category.name + ":" + (v.host ?: v.evidence.take(24)) + ":" + app
        val gap = if (sev >= 4) 3 * 60_000L else 15 * 60_000L
        val last = lastSent[key]
        if (last != null && now - last < gap) return
        lastSent[key] = now
        if (!smsBudgetOk(sev, now)) return
        val text = ParentLink.encodeAlert(
            p.pairSecret, whoAmI(p), v.category, v.evidence,
            v.reasons.firstOrNull() ?: "", app, blocked, now
        )
        tellParent(ctx, p, text)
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
        val text = ParentLink.encodeAlert(p.pairSecret, whoAmI(p), Category.TAMPER, "", detail, "سیستم", false, now)
        tellParent(ctx, p, text)
        escalate(ctx, now)
    }

    /** Three tamper attempts within a minute lock the screen (needs the device-admin permission). */
    private fun escalate(ctx: Context, now: Long) {
        val n: Int
        synchronized(tamperStamps) {
            tamperStamps.removeAll { now - it > 60_000L }
            tamperStamps.add(now)
            n = tamperStamps.size
        }
        if (n >= 3) {
            try {
                val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                if (dpm.isAdminActive(ComponentName(ctx, GuardDeviceAdmin::class.java))) dpm.lockNow()
            } catch (e: Exception) {
            }
        }
    }

    /** A new app appeared on the child phone. Risky ones go to the parent at once, others wait for the report. */
    fun newApp(ctx: Context, label: String, risky: Boolean) {
        val p = Prefs.get(ctx)
        if (p.role != Role.CHILD || !p.childActive) return
        val now = System.currentTimeMillis()
        p.addEvent(GuardEvent(now, whoAmI(p), "APPWATCH", label.take(40), "نصب برنامه", false))
        if (risky && smsBudgetOk(3, now)) {
            val text = ParentLink.encodeAlert(
                p.pairSecret, whoAmI(p), Category.RISKY_APP, "", "برنامه‌ی تازه و پرخطر: " + label.take(30),
                "نصب برنامه", false, now
            )
            tellParent(ctx, p, text)
        }
    }

    fun hello(ctx: Context) {
        val p = Prefs.get(ctx)
        if (p.pairSecret.isBlank()) return
        tellParent(ctx, p, ParentLink.encodeHello(p.pairSecret, whoAmI(p), System.currentTimeMillis()))
    }

    fun sendReport(ctx: Context) {
        val p = Prefs.get(ctx)
        if (p.role != Role.CHILD || !p.childActive) return
        val now = System.currentTimeMillis()
        val text = ReportBuilder.build(ctx)
        p.addEvent(GuardEvent(now, whoAmI(p), "REPORT", text, "گزارش", false))
        tellParent(ctx, p, ParentLink.encodeReport(p.pairSecret, whoAmI(p), text, now))
    }

    fun showBlock(ctx: Context, v: GuardVerdict) {
        val i = Intent(ctx, BlockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("cat", v.category.name)
            .putExtra("host", v.host ?: "")
        ctx.startActivity(i)
    }

    fun showHelp(ctx: Context, v: GuardVerdict) {
        val now = System.currentTimeMillis()
        val last = lastHelp[v.category.name]
        if (last != null && now - last < 3 * 60_000L) return
        lastHelp[v.category.name] = now
        val i = Intent(ctx, HelpActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("cat", v.category.name)
        try { ctx.startActivity(i) } catch (e: Exception) { }
    }

    /** The guardian speaks on screen; falls back to a notification. */
    fun advise(ctx: Context, v: GuardVerdict, child: Boolean) {
        val m = Copy.forRole(child, v.category)
        val inst = GuardAccessibilityService.instance
        val body = if (m.body.length > 190) m.body.substring(0, 187) + "…" else m.body
        if (inst != null) inst.advise(Msg(m.emoji, m.title, body))
        else AlertNotifier.alert(ctx, (System.currentTimeMillis() % 100000).toInt() + 1000, m.emoji + " " + m.title, m.body)
    }

    /** Acts on the strongest verdicts of one scan: block, help page or short advice. Returns true when it blocked. */
    fun respond(ctx: Context, role: String, verdicts: List<GuardVerdict>, app: String, goHome: () -> Unit): Boolean {
        var blocked = false
        var spoke = 0
        for (v in verdicts) {
            if (!shouldAct(role, v)) continue
            if (spoke >= 2) break
            spoke++
            val child = role == Role.CHILD
            val block = shouldBlock(role, v)
            handle(ctx, v, app, block)
            if (block && !blocked) {
                blocked = true
                goHome()
                showBlock(ctx, v)
            } else if (shouldShowHelp(role, v)) {
                showHelp(ctx, v)
            } else if (!blocked) {
                advise(ctx, v, child)
            }
        }
        return blocked
    }
}
