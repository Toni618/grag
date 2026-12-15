package com.aegis.shield.service

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.engine.Category
import com.aegis.shield.engine.ContentGuard
import com.aegis.shield.engine.GuardActions
import com.aegis.shield.engine.Source

/**
 * Watches the address bars and search boxes of every app, on this phone only.
 * It reads only short text from URL / search / editable fields.
 */
class GuardAccessibilityService : AccessibilityService() {
    private val recent = HashMap<String, Long>()
    private var lastRun = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") return
        val role = Prefs.get(this).role
        if (role != Role.CHILD && role != Role.CITIZEN) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastRun < 600) return
        lastRun = now

        val root = rootInActiveWindow ?: return
        val cands = ArrayList<String>()
        collect(root, cands, 0, IntArray(1))

        for (c in cands) {
            val v = ContentGuard.evaluate(c, Source.SCREEN)
            if (v.category == Category.NONE || v.score < 60) continue
            if (!GuardActions.shouldAct(role, v.category)) continue
            val key = v.category.name + ":" + (v.host ?: c.take(40))
            val t = recent[key]
            if (t != null && now - t < 15_000) return
            recent[key] = now

            val block = GuardActions.shouldBlock(role, v.category)
            GuardActions.handle(this, v, GuardActions.appLabel(this, pkg), block)
            if (block) {
                performGlobalAction(GLOBAL_ACTION_HOME)
                GuardActions.showBlock(this, v)
            }
            return
        }
    }

    private fun collect(n: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int, count: IntArray) {
        if (n == null || depth > 25 || count[0] > 400) return
        count[0]++
        val id = n.viewIdResourceName ?: ""
        val cls = n.className?.toString() ?: ""
        val txt = n.text?.toString()
        if (!txt.isNullOrBlank() && txt.length < 300 &&
            (n.isEditable || cls.endsWith("EditText") || id.contains("url", true) ||
                id.contains("omnibox", true) || id.contains("search", true) || id.contains("address", true))
        ) {
            out.add(txt)
        }
        for (i in 0 until n.childCount) collect(n.getChild(i), out, depth + 1, count)
    }

    override fun onInterrupt() {}
}
