package com.aegis.shield.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.aegis.shield.MainActivity
import com.aegis.shield.R
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role

object AlertNotifier {
    const val CH_GUARD = "vero_guard"
    const val CH_ALERT = "vero_alert"

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val g = NotificationChannel(CH_GUARD, "نگهبان همیشگی گراگ", NotificationManager.IMPORTANCE_LOW)
        g.description = "نشان می‌دهد گراگ فعال است"
        g.setShowBadge(false)
        nm.createNotificationChannel(g)
        val a = NotificationChannel(CH_ALERT, "هشدارهای گراگ", NotificationManager.IMPORTANCE_HIGH)
        a.description = "هشدار لینک‌ها و پیام‌های خطرناک"
        nm.createNotificationChannel(a)
    }

    private fun open(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun foreground(ctx: Context): Notification {
        val text = when (Prefs.get(ctx).role) {
            Role.CHILD -> "سروش مراقب توست؛ گراگ فعال است"
            Role.PARENT -> "پیوند والدین فعال است و هشدارها را می‌گیرد"
            else -> "سروش مراقب شماست؛ گراگ فعال است"
        }
        return NotificationCompat.Builder(ctx, CH_GUARD)
            .setSmallIcon(R.drawable.ic_stat_vero)
            .setContentTitle("گراگ")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open(ctx))
            .build()
    }

    fun alert(ctx: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannels(ctx)
        val n = NotificationCompat.Builder(ctx, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat_vero)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open(ctx))
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (e: SecurityException) {
        }
    }
}
