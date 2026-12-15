package com.aegis.shield.engine

import android.content.Context
import android.content.Intent
import com.aegis.shield.BlockActivity
import com.aegis.shield.data.GuardEvent
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.link.ParentLink

/** What Vero does once something unsafe is detected. */
object GuardActions {
    private val lastSent = HashMap<String, Long>()

    fun shouldAct(role: String, c: Category): Boolean = when (role) {
        Role.CHILD -> c != Category.NONE && c != Category.LINKED
        Role.CITIZEN -> c == Category.PHISHING || c == Category.SCAM ||
            c == Category.SEXTORTION || c == Category.GROOMING
        else -> false
    }

    fun shouldBlock(role: String, c: Category): Boolean = when (role) {
        Role.CHILD -> c == Category.ADULT || c == Category.GAMBLING ||
            c == Category.PHISHING || c == Category.SCAM
        Role.CITIZEN -> c == Category.PHISHING || c == Category.SCAM
        else -> false
    }

    fun appLabel(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg.substringAfterLast('.')
    }

    /** Log locally and, on a child phone, tell the parent. Only metadata is shared. */
    fun handle(ctx: Context, v: GuardVerdict, app: String, blocked: Boolean) {
        val p = Prefs.get(ctx)
        val who = if (p.role == Role.CHILD) p.childName.ifBlank { "فرزند" } else "خودم"
        val now = System.currentTimeMillis()
        p.addEvent(GuardEvent(now, who, v.category.name, v.host ?: "", app, blocked))
        if (p.role == Role.CHILD && p.childActive && p.parentPhone.isNotBlank() && p.pairSecret.isNotBlank()) {
            val key = v.category.name + ":" + (v.host ?: "") + ":" + app
            val last = lastSent[key]
            if (last == null || now - last > 5 * 60_000L) {
                lastSent[key] = now
                ParentLink.send(
                    ctx, p.parentPhone,
                    ParentLink.encode(p.pairSecret, "A", who, v.category.name, v.host ?: "", app, blocked, now)
                )
            }
        }
    }

    fun hello(ctx: Context) {
        val p = Prefs.get(ctx)
        if (p.parentPhone.isBlank() || p.pairSecret.isBlank()) return
        val now = System.currentTimeMillis()
        ParentLink.send(
            ctx, p.parentPhone,
            ParentLink.encode(p.pairSecret, "H", p.childName, "LINKED", "", "Vero", false, now)
        )
    }

    fun showBlock(ctx: Context, v: GuardVerdict) {
        val i = Intent(ctx, BlockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("cat", v.category.name)
            .putExtra("host", v.host ?: "")
        ctx.startActivity(i)
    }
}
