package com.aegis.shield.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (Prefs.get(ctx).role != Role.NONE) GuardForegroundService.start(ctx)
    }
}
