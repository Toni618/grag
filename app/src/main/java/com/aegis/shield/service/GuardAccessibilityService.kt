package com.aegis.shield.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.aegis.shield.R
import com.aegis.shield.TamperLockActivity
import com.aegis.shield.billing.License
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.engine.Category
import com.aegis.shield.engine.ContentGuard
import com.aegis.shield.engine.GuardActions
import com.aegis.shield.engine.Msg
import com.aegis.shield.engine.Source
import com.aegis.shield.ui.MascotMood
import com.aegis.shield.ui.MascotOverlay

/**
 * Watches address bars, search boxes and payment screens of every app, on this phone only.
 * On a child phone it also guards this app's own settings pages behind the parent code.
 */
class GuardAccessibilityService : AccessibilityService() {
    private val recent = HashMap<String, Long>()
    private var lastRun = 0L
    private var overlay: MascotOverlay? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        overlay = MascotOverlay(this)
        val role = Prefs.get(this).role
        if ((role == Role.CHILD || role == Role.CITIZEN) && License.active(this)) {
            overlay?.show("سلام! من GRAG هستم؛ همراه و مراقب هوشمند تو.", MascotMood.HAPPY, 0L)
        }
    }

    fun advise(m: Msg) {
        overlay?.show(m.emoji + " " + m.title + "\n" + m.body, MascotMood.STOP, 9500L)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") return
        val prefs = Prefs.get(this)
        val role = prefs.role
        if (role != Role.CHILD && role != Role.CITIZEN) return
        if (!License.active(this)) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastRun < 600) return
        lastRun = now

        val root = rootInActiveWindow ?: return
        val urlLike = ArrayList<String>()
        val all = ArrayList<String>()
        collect(root, urlLike, all, 0, IntArray(1))

        // 1) the child tries to reach this app's settings, uninstall or permissions
        if (role == Role.CHILD && prefs.childActive && isSettings(pkg) &&
            System.currentTimeMillis() > prefs.unlockUntil && looksDangerous(all)
        ) {
            val t = recent["tamper"]
            if (t == null || now - t > 4000) {
                recent["tamper"] = now
                GuardActions.tamper(this, "تلاش برای باز کردن تنظیمات یا حذف برنامه")
                performGlobalAction(GLOBAL_ACTION_HOME)
                startActivity(
                    Intent(this, TamperLockActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            }
            return
        }

        // 2) addresses and searches
        for (c in urlLike) {
            val v = ContentGuard.evaluate(c, Source.SCREEN)
            if (v.category == Category.NONE || v.score < 60) continue
            if (!GuardActions.shouldAct(role, v.category)) continue
            val key = v.category.name + ":" + (v.host ?: c.take(40))
            val t = recent[key]
            if (t != null && now - t < 15_000) return
            recent[key] = now

            val block = GuardActions.shouldBlock(role, v)
            GuardActions.handle(this, v, GuardActions.appLabel(this, pkg), block)
            if (block) {
                performGlobalAction(GLOBAL_ACTION_HOME)
                GuardActions.showBlock(this, v)
            } else {
                GuardActions.advise(this, v, role == Role.CHILD)
            }
            return
        }

        // 3) payment confirmation screens
        val pv = ContentGuard.evaluatePayment(all)
        if (pv.category == Category.PAYMENT) {
            val t = recent["pay"]
            if (t == null || now - t > 60_000) {
                recent["pay"] = now
                GuardActions.handle(this, pv, GuardActions.appLabel(this, pkg), false)
                GuardActions.advise(this, pv, role == Role.CHILD)
            }
        }
    }

    private fun isSettings(pkg: String): Boolean =
        pkg == "com.android.settings" || pkg.contains("packageinstaller") || pkg.endsWith(".settings")

    private fun looksDangerous(all: List<String>): Boolean {
        val label = getString(R.string.app_name).lowercase()
        val joined = all.joinToString(" ").lowercase()
        if (!joined.contains(label)) return false
        return DANGER.any { joined.contains(it) }
    }

    private fun collect(
        n: AccessibilityNodeInfo?, urlLike: MutableList<String>, all: MutableList<String>,
        depth: Int, count: IntArray
    ) {
        if (n == null || depth > 25 || count[0] > 400) return
        count[0]++
        val id = n.viewIdResourceName ?: ""
        val cls = n.className?.toString() ?: ""
        val txt = n.text?.toString()
        if (!txt.isNullOrBlank()) {
            if (txt.length < 300 &&
                (n.isEditable || cls.endsWith("EditText") || id.contains("url", true) ||
                    id.contains("omnibox", true) || id.contains("search", true) || id.contains("address", true))
            ) urlLike.add(txt)
            if (txt.length < 80 && all.size < 150) all.add(txt)
        }
        for (i in 0 until n.childCount) collect(n.getChild(i), urlLike, all, depth + 1, count)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        overlay?.remove()
        GuardActions.tamper(this, "نگهبان لینک و جستجو خاموش شد")
        return super.onUnbind(intent)
    }

    override fun onInterrupt() {}

    companion object {
        @Volatile var instance: GuardAccessibilityService? = null

        private val DANGER = listOf(
            "uninstall", "force stop", "clear data", "clear storage", "deactivate", "permissions",
            "accessibility", "notification access", "usage access", "device admin",
            "حذف", "توقف اجباری", "پاک کردن", "غیرفعال", "غیر فعال", "مجوز", "دسترسی",
            "مدیر دستگاه", "آمار مصرف"
        )
    }
}
