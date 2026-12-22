package com.aegis.shield.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role

/** After a restart or an update, the guard and its watchdog come back by themselves. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val p = Prefs.get(ctx)
        if (p.role == Role.NONE) return
        GuardForegroundService.start(ctx)
        Watchdog.schedule(ctx)
        if (p.role == Role.CHILD && p.childActive) ReportScheduler.schedule(ctx)
    }
}
