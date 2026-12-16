package com.aegis.shield.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aegis.shield.billing.License
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.engine.Category
import com.aegis.shield.engine.GuardActions
import com.aegis.shield.util.Perms
import java.util.Calendar

/** Builds the nightly summary: screen time, top apps, risk counts, guard status. No message text, no photos. */
object ReportBuilder {
    private fun fmt(min: Long): String = (min / 60).toString() + "س " + (min % 60).toString() + "د"

    fun build(ctx: Context): String {
        val parts = mutableListOf<String>()
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        val now = System.currentTimeMillis()

        if (Perms.usage(ctx)) {
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val agg = usm.queryAndAggregateUsageStats(start, now)
            val by = HashMap<String, Long>()
            for ((pkg, u) in agg) {
                if (u.totalTimeInForeground > 0 && pkg != ctx.packageName) by[pkg] = u.totalTimeInForeground
            }
            parts.add("صفحه‌نمایش " + fmt(by.values.sum() / 60000))
            val top = by.entries.sortedByDescending { it.value }.take(4)
                .joinToString("، ") { GuardActions.appLabel(ctx, it.key).take(14) + " " + (it.value / 60000) + "د" }
            if (top.isNotEmpty()) parts.add(top)
        } else {
            parts.add("دسترسی آمار مصرف روشن نیست")
        }

        val ev = Prefs.get(ctx).events().filter {
            it.time >= start && it.category != "LINKED" && it.category != "REPORT"
        }
        if (ev.isEmpty()) {
            parts.add("بدون رخداد خطرناک")
        } else {
            val counts = ev.groupBy { it.category }.entries.joinToString("، ") {
                val fa = try { Category.valueOf(it.key).fa } catch (e: Exception) { it.key }
                fa + " " + it.value.size
            }
            parts.add(counts + "؛ مسدود " + ev.count { it.blocked })
        }
        parts.add("نگهبان: " + (if (Perms.accessibility(ctx)) "روشن" else "خاموش"))
        return parts.joinToString("؛ ")
    }
}

object ReportScheduler {
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 21); cal.set(Calendar.MINUTE, 30); cal.set(Calendar.SECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
        val pi = PendingIntent.getBroadcast(
            ctx, 77, Intent(ctx, ReportReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        } catch (e: Exception) {
        }
    }
}

class ReportReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val p = Prefs.get(ctx)
        if (p.role == Role.CHILD && p.childActive && License.active(ctx)) GuardActions.sendReport(ctx)
        ReportScheduler.schedule(ctx)
    }
}
