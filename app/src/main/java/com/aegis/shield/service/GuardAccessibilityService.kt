package com.aegis.shield.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.aegis.shield.TamperLockActivity
import com.aegis.shield.billing.License
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.engine.Category
import com.aegis.shield.engine.ContentGuard
import com.aegis.shield.engine.GuardActions
import com.aegis.shield.engine.GuardVerdict
import com.aegis.shield.engine.Msg
import com.aegis.shield.engine.Source
import com.aegis.shield.ui.MascotMood
import com.aegis.shield.ui.MascotOverlay
import java.util.concurrent.Executors

/**
 * Reads everything shown on screen (all text, descriptions, hints, typed text and address bars) of every app,
 * on this phone only, and judges it with the on-device engine. On a child phone it also keeps this app's own
 * settings, uninstall and permission pages behind the parent PIN.
 */
class GuardAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val recent = HashMap<String, Long>()
    private val lastRun = HashMap<String, Long>()
    private val lastHash = HashMap<String, Int>()
    private var overlay: MascotOverlay? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        overlay = MascotOverlay(this)
        Prefs.get(this).lastGuardOkAt = System.currentTimeMillis()
        val role = Prefs.get(this).role
        if ((role == Role.CHILD || role == Role.CITIZEN) && License.active(this)) {
            overlay?.show("درود! سروش هستم؛ مواظبتم.", MascotMood.HAPPY, 4000L)
        }
        GuardForegroundService.start(this)
    }

    fun advise(m: Msg) {
        main.post { overlay?.show(m.emoji + " " + m.title + "\n" + m.body, MascotMood.STOP, 10000L) }
    }

    private class Snap(val all: StringBuilder, val urls: ArrayList<String>, val typed: ArrayList<String>) {
        var nodes = 0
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
        val typedEvent = event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        val gap = if (typedEvent) 900L else 650L
        val lr = lastRun[pkg]
        if (lr != null && now - lr < gap) return
        lastRun[pkg] = now
        prefs.lastGuardOkAt = System.currentTimeMillis()

        val root = rootInActiveWindow ?: return
        val snap = Snap(StringBuilder(4096), ArrayList(), ArrayList())
        try {
            collect(root, snap, 0)
        } catch (e: Exception) {
        }
        val screen = snap.all.toString()
        if (screen.isBlank()) return

        // 1) the child tries to reach this app's settings, uninstall or permission pages
        if (role == Role.CHILD && prefs.childActive && isSystemUi(pkg) &&
            System.currentTimeMillis() > prefs.unlockUntil && looksDangerous(screen)
        ) {
            val t = recent["tamper"]
            if (t == null || now - t > 3500) {
                recent["tamper"] = now
                GuardActions.tamper(this, "تلاش برای باز کردن تنظیمات، حذف یا غیرفعال‌کردن برنامه")
                performGlobalAction(GLOBAL_ACTION_HOME)
                startActivity(
                    Intent(this, TamperLockActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            }
            return
        }

        // identical screen again: nothing new to judge
        val h = screen.hashCode() * 31 + snap.typed.hashCode()
        val prev = lastHash[pkg]
        lastHash[pkg] = h
        if (prev != null && prev == h) return

        val child = role == Role.CHILD
        val urls = ArrayList(snap.urls)
        val typed = ArrayList(snap.typed)
        worker.execute {
            try {
                val out = ArrayList<GuardVerdict>()
                for (u in urls) out.addAll(ContentGuard.evaluateAll(u, Source.URLBAR, pkg, child))
                for (t in typed) out.addAll(ContentGuard.evaluateAll(t, Source.TYPED, pkg, child))
                out.addAll(ContentGuard.evaluateAll(screen, Source.SCREEN, pkg, child))
                val pay = ContentGuard.evaluatePayment(listOf(screen))
                val best = LinkedHashMap<Category, GuardVerdict>()
                for (v in out.sortedByDescending { it.score * (1 + it.category.severity / 10.0) }) {
                    if (!best.containsKey(v.category)) best[v.category] = v
                }
                val list = best.values.toList()
                main.post { act(role, pkg, list, pay) }
            } catch (e: Exception) {
            }
        }
    }

    private fun act(role: String, pkg: String, list: List<GuardVerdict>, pay: GuardVerdict) {
        val now = SystemClock.elapsedRealtime()
        val label = GuardActions.appLabel(this, pkg)
        val fresh = ArrayList<GuardVerdict>()
        for (v in list) {
            if (!GuardActions.shouldAct(role, v)) continue
            val key = v.category.name + ":" + (v.host ?: v.evidence.take(30)) + ":" + pkg
            val t = recent[key]
            if (t != null && now - t < 20_000) continue
            recent[key] = now
            fresh.add(v)
        }
        if (fresh.isNotEmpty()) {
            GuardActions.respond(this, role, fresh, label) { performGlobalAction(GLOBAL_ACTION_HOME) }
            return
        }
        if (pay.category == Category.PAYMENT) {
            val t = recent["pay"]
            if (t == null || now - t > 60_000) {
                recent["pay"] = now
                GuardActions.handle(this, pay, label, false)
                GuardActions.advise(this, pay, role == Role.CHILD)
            }
        }
    }

    private fun isSystemUi(pkg: String): Boolean =
        pkg == "com.android.settings" || pkg.contains("packageinstaller") || pkg.contains("permissioncontroller") ||
            pkg.endsWith(".settings") || pkg.contains("settings") || pkg == "com.google.android.gms" ||
            pkg == "com.android.vending" || pkg == "ir.mservices.market" || pkg.contains("securitycenter") ||
            pkg.contains("devicecare") || pkg.contains("miui") || pkg.contains("oppo") || pkg.contains("vivo")

    private fun looksDangerous(screen: String): Boolean {
        val joined = screen.lowercase()
        if (NAMES.none { joined.contains(it) }) return false
        return DANGER.any { joined.contains(it) }
    }

    private fun collect(n: AccessibilityNodeInfo?, s: Snap, depth: Int) {
        if (n == null || depth > 40 || s.nodes > 1400 || s.all.length > 24000) return
        s.nodes++
        val id = n.viewIdResourceName ?: ""
        val cls = n.className?.toString() ?: ""
        val txt = n.text?.toString()
        val cd = n.contentDescription?.toString()
        val hint = if (android.os.Build.VERSION.SDK_INT >= 26) n.hintText?.toString() else null
        val editable = n.isEditable || cls.endsWith("EditText")
        val urlish = id.contains("url", true) || id.contains("omnibox", true) || id.contains("address", true) ||
            id.contains("search", true) || id.contains("location_bar", true)
        if (!txt.isNullOrBlank()) {
            val t = if (txt.length > 1500) txt.substring(0, 1500) else txt
            if (n.isPassword) {
                // never read passwords
            } else {
                s.all.append(t).append('\n')
                if (editable) s.typed.add(t) else if (urlish && t.length < 400) s.urls.add(t)
                if (editable && urlish && t.length < 400) s.urls.add(t)
            }
        }
        if (!cd.isNullOrBlank() && cd != txt && cd.length < 400) s.all.append(cd).append('\n')
        if (!hint.isNullOrBlank() && txt.isNullOrBlank() && hint.length < 200) s.all.append(hint).append('\n')
        for (i in 0 until n.childCount) {
            val c = n.getChild(i)
            collect(c, s, depth + 1)
            if (android.os.Build.VERSION.SDK_INT < 33) {
                @Suppress("DEPRECATION") c?.recycle()
            }
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        overlay?.remove()
        GuardActions.tamper(this, "نگهبان صفحه خاموش شد (دسترسی دسترس‌پذیری برداشته شد)")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    override fun onInterrupt() {}

    companion object {
        @Volatile var instance: GuardAccessibilityService? = null

        private val NAMES = listOf("گراگ", "grag")

        private val DANGER = listOf(
            "uninstall", "force stop", "clear data", "clear storage", "clear cache", "storage", "deactivate",
            "disable", "turn off", "permissions", "accessibility", "notification access", "usage access",
            "device admin", "factory reset", "developer options", "app info", "remove",
            "حذف", "توقف اجباری", "پاک کردن", "پاک‌کردن", "غیرفعال", "غیر فعال", "خاموش", "مجوز", "دسترسی",
            "مدیر دستگاه", "آمار مصرف", "حافظه", "فضای ذخیره", "اطلاعات برنامه", "نصب‌زدایی", "برداشتن"
        )
    }
}
