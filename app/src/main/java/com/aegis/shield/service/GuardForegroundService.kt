package com.aegis.shield.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.aegis.shield.billing.License
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.engine.GuardActions

/** Keeps the guard alive and visible (persistent notification) so protection is always on. */
class GuardForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AlertNotifier.ensureChannels(this)
        val n = AlertNotifier.foreground(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1001, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1001, n)
            }
        } catch (e: Exception) {
            stopSelf()
        }
        val p = Prefs.get(this)
        if (p.role == Role.CHILD && p.childActive) {
            ReportScheduler.schedule(this)
            if (!License.active(this)) GuardActions.tamper(this, "اشتراک به پایان رسید و محافظ متوقف است")
        }
        return START_STICKY
    }

    companion object {
        fun start(ctx: Context) {
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, GuardForegroundService::class.java))
            } catch (e: Exception) {
            }
        }
    }
}
