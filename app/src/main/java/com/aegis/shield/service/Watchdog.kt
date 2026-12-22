package com.aegis.shield.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aegis.shield.billing.License
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.engine.GuardActions
import com.aegis.shield.link.ParentLink
import com.aegis.shield.util.Perms

object Watchdog {
    private const val EVERY = 15 * 60_000L
    private val RISKY = listOf(
        "vpn", "proxy", "tor", "orbot", "tunnel", "hide", "vault", "calculator", "private", "dating", "omegle",
        "chatroulette", "bet", "casino", "poker", "wink", "tinder", "badoo", "bumble", "azar", "bigo", "yubo",
        "filter", "psiphon", "lantern", "v2ray", "nekobox", "hiddify", "shadowsocks"
    )

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            ctx, 78, Intent(ctx, WatchdogReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + EVERY, pi)
        } catch (e: Exception) {
        }
    }

    fun run(ctx: Context) {
        val p = Prefs.get(ctx)
        if (p.role == Role.NONE) return
        GuardForegroundService.start(ctx)
        ParentLink.flushOutbox(ctx)
        when (p.role) {
            Role.CHILD -> if (p.childActive) childCheck(ctx, p)
            Role.PARENT -> parentCheck(ctx, p)
            else -> {}
        }
    }

    private fun childCheck(ctx: Context, p: Prefs) {
        val now = System.currentTimeMillis()
        val missing = ArrayList<String>()
        if (!Perms.accessibility(ctx)) missing.add("دسترسی صفحه")
        if (!Perms.listener(ctx)) missing.add("دسترسی اعلان‌ها")
        if (!Perms.deviceAdmin(ctx)) missing.add("مدیر دستگاه")
        if (!License.active(ctx)) missing.add("اشتراک تمام شده")
        if (missing.isEmpty()) {
            p.lastNagAt = 0L
        } else if (now - p.lastNagAt > 6 * 3_600_000L) {
            p.lastNagAt = now
            GuardActions.tamper(ctx, "بخشی از محافظ خاموش است: " + missing.joinToString("، "))
        }
        newApps(ctx, p)
    }

    private fun newApps(ctx: Context, p: Prefs) {
        try {
            val pm = ctx.packageManager
            val cur = pm.getInstalledApplications(0)
                .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                .map { it.packageName }.toSet()
            val known = p.knownPkgs
            if (known.isEmpty()) {
                p.knownPkgs = cur
                return
            }
            val fresh = cur - known
            for (pkg in fresh.take(6)) {
                val label = GuardActions.appLabel(ctx, pkg)
                val low = (pkg + " " + label).lowercase()
                GuardActions.newApp(ctx, label, RISKY.any { low.contains(it) })
            }
            p.knownPkgs = cur
        } catch (e: Exception) {
        }
    }

    /** Parent phone: no signed message from a child for more than a day means something may be off. */
    private fun parentCheck(ctx: Context, p: Prefs) {
        val now = System.currentTimeMillis()
        val seenNames = p.events().map { it.who }.filter { it.isNotBlank() && it != "خودم" }.toSet()
        for (name in seenNames) {
            val last = p.lastSeen(name)
            if (last == 0L) continue
            if (now - last > 30 * 3_600_000L && now - p.lastNagAt > 12 * 3_600_000L) {
                p.lastNagAt = now
                AlertNotifier.ensureChannels(ctx)
                AlertNotifier.alert(
                    ctx, 3300, "⚠️ از «$name» خبری نیست",
                    "بیش از یک شبانه‌روز گزارشی نرسیده. ممکن است گوشی خاموش باشد یا محافظ غیرفعال شده باشد؛ با او تماس بگیرید."
                )
            }
        }
    }
}

class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        try { Watchdog.run(ctx) } catch (e: Exception) { }
        Watchdog.schedule(ctx)
    }
}
