package com.aegis.shield.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.aegis.shield.engine.GuardActions

/** While active, the app cannot be uninstalled. Turning it off alerts the parent. */
class GuardDeviceAdmin : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        GuardActions.tamper(context, "درخواست غیرفعال‌کردن مدیر دستگاه")
        return "اگر ادامه بدهی، والدینت فوراً باخبر می‌شوند."
    }

    override fun onDisabled(context: Context, intent: Intent) {
        GuardActions.tamper(context, "مدیر دستگاه غیرفعال شد؛ حذف برنامه ممکن است")
    }
}
