package com.aegis.shield.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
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
import com.aegis.shield.engine.ScreenOcrEngine
import com.aegis.shield.ui.MascotMood
import com.aegis.shield.ui.MascotOverlay

/**
 * Reads accessible text and, where Android permits, samples visible screenshots for local OCR.
 * Coverage varies by app; secure/DRM windows and inaccessible surfaces may not be inspected.
 */
class GuardAccessibilityService : AccessibilityService() {
    private val recent = HashMap<String, Long>()
    private var lastRun = 0L
    private var overlay: MascotOverlay? = null
    private val scanHandler = Handler(Looper.getMainLooper())
    private var visualLoopStarted = false
    private var visualLastRequest = 0L

    private val visualScanLoop = object : Runnable {
        override fun run() {
            val p = Prefs.get(this@GuardAccessibilityService)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
                (p.role != Role.CHILD && p.role != Role.CITIZEN) || !License.active(this@GuardAccessibilityService)) {
                visualLoopStarted = false
                return
            }
            val activePackage = rootInActiveWindow?.packageName?.toString()
            if (!activePackage.isNullOrBlank() && activePackage != packageName && activePackage != "com.android.systemui") {
                captureAndScanVisibleText(activePackage)
            }
            scanHandler.postDelayed(this, 5_500L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        overlay = MascotOverlay(this)
        val role = Prefs.get(this).role
        if ((role == Role.CHILD || role == Role.CITIZEN) && License.active(this)) {
            overlay?.show("سلام! من تصمیم‌یار GRAG هستم.", MascotMood.HAPPY, 5000L)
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
        if (now - lastRun < 850) return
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

        // 2) Scan all accessible visible text, not just URL bars and search boxes.
        // This includes many video titles, captions, page labels and message previews.
        // Evaluate individual labels as well as overlapping page chunks. A long feed
        // must not hide a risky title located near the bottom of the visible screen.
        val pageChunks = all.chunked(40).map { chunk -> chunk.joinToString(" ").take(12_000) }
        val candidates = (urlLike.take(10) + pageChunks).distinct()
        val best = candidates.map { ContentGuard.evaluate(it, Source.SCREEN) }
            .filter { it.category != Category.NONE && it.score >= 58 }
            .maxByOrNull { it.score }
        if (best != null && GuardActions.shouldAct(role, best.category)) {
            processVerdict(pkg, best)
        }

        // 3) Payment confirmation is a caution point; a normal checkout is not
        // automatically blocked. Strong fraud signals above can still block it.
        val pv = ContentGuard.evaluatePayment(all)
        if (pv.category == Category.PAYMENT) {
            val t = recent["pay"]
            if (t == null || now - t > 60_000) {
                recent["pay"] = now
                GuardActions.handle(this, pv, GuardActions.appLabel(this, pkg), false)
                GuardActions.advise(this, pv, role == Role.CHILD)
            }
        }

        // 4) Screenshot OCR runs locally every ~5.5 seconds while an external app
        // is active. It can read titles/captions/text baked into a screen or video.
        // Secure/DRM windows may refuse screenshots; no image leaves this device.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !visualLoopStarted) {
            visualLoopStarted = true
            scanHandler.postDelayed(visualScanLoop, 2_500L)
        }
    }

    private fun processVerdict(pkg: String, verdict: com.aegis.shield.engine.GuardVerdict) {
        val role = Prefs.get(this).role
        if (!GuardActions.shouldAct(role, verdict.category)) return
        val now = SystemClock.elapsedRealtime()
        val key = verdict.category.name + ":" + (verdict.host ?: verdict.reasons.joinToString().take(35)) + ":" + pkg
        val previous = recent[key]
        if (previous != null && now - previous < 18_000L) return
        recent[key] = now
        val block = GuardActions.shouldBlock(role, verdict)
        GuardActions.handle(this, verdict, GuardActions.appLabel(this, pkg), block)
        if (block) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            GuardActions.showBlock(this, verdict)
        } else {
            GuardActions.advise(this, verdict, role == Role.CHILD)
        }
    }

    private fun captureAndScanVisibleText(pkg: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - visualLastRequest < 5_000L) return
        visualLastRequest = now
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor,
                object : TakeScreenshotCallback() {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val buffer = screenshot.hardwareBuffer ?: return
                        val bitmap = try {
                            val hardwareBitmap = Bitmap.wrapHardwareBuffer(
                                buffer,
                                screenshot.colorSpace ?: ColorSpace.get(ColorSpace.Named.SRGB)
                            ) ?: return
                            hardwareBitmap.copy(Bitmap.Config.ARGB_8888, false).also { hardwareBitmap.recycle() }
                        } catch (_: Exception) { null } finally { buffer.close() }
                        if (bitmap == null) return
                        ScreenOcrEngine.recognize(this@GuardAccessibilityService, bitmap) { text ->
                            if (text.isNotBlank() && rootInActiveWindow?.packageName?.toString() == pkg) {
                                val verdict = ContentGuard.evaluate(text, Source.SCREEN)
                                if (verdict.category != Category.NONE && verdict.score >= 60) {
                                    processVerdict(pkg, verdict)
                                }
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        // Some apps intentionally use secure surfaces; keep the text watcher active.
                    }
                })
        } catch (_: Exception) {
            // Screenshot capture is best-effort on Android 11+.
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
        val texts = listOfNotNull(
            n.text?.toString(),
            n.contentDescription?.toString(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) n.hintText?.toString() else null
        ).filter { it.isNotBlank() }.distinct()
        for (txt in texts) {
            if (txt.length < 500 &&
                (n.isEditable || cls.endsWith("EditText") || id.contains("url", true) ||
                    id.contains("omnibox", true) || id.contains("search", true) || id.contains("address", true))
            ) urlLike.add(txt)
            if (txt.length < 300 && all.size < 220) all.add(txt)
        }
        for (i in 0 until n.childCount) collect(n.getChild(i), urlLike, all, depth + 1, count)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        overlay?.remove()
        scanHandler.removeCallbacks(visualScanLoop)
        visualLoopStarted = false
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
