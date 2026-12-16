package com.aegis.shield.ui

import com.aegis.shield.engine.DecisionSupport

import android.accessibilityservice.AccessibilityService
import android.content.Context
import org.json.JSONArray
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import android.app.SearchManager
import android.widget.EditText
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.sin


enum class MascotMood {
    HAPPY, STOP, THINKING, SURPRISED, WORRIED, LAUGH, ANGRY
}

/** Original GRAG robot mascot: dark armor, orange details and a small hat. */
class MascotView(ctx: Context) : View(ctx) {
    var mood: MascotMood = MascotMood.HAPPY
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private fun color(hex: String) = Color.parseColor(hex)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = minOf(width, height).toFloat()
        if (side <= 0f) return

        val save = canvas.save()
        val scale = side / 160f
        canvas.translate((width - side) / 2f, (height - side) / 2f)
        canvas.scale(scale, scale)

        val time = SystemClock.uptimeMillis()
        val bob = sin(time / 260.0).toFloat() * 2.2f
        val bounce = if (mood == MascotMood.LAUGH) absBounce(time) else 0f
        canvas.translate(0f, bob - bounce)

        // Small hat, not an animal silhouette.
        paint.style = Paint.Style.FILL
        paint.color = color("#17191E")
        canvas.drawRoundRect(RectF(53f, 9f, 107f, 38f), 12f, 12f, paint)
        paint.color = color("#FF8A24")
        canvas.drawRoundRect(RectF(48f, 31f, 112f, 38f), 4f, 4f, paint)
        paint.color = color("#252932")
        canvas.drawRoundRect(RectF(29f, 36f, 131f, 46f), 5f, 5f, paint)

        // Head and orange outline.
        paint.color = color("#171A20")
        canvas.drawRoundRect(RectF(28f, 42f, 132f, 119f), 25f, 25f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = color("#FF8A24")
        canvas.drawRoundRect(RectF(28f, 42f, 132f, 119f), 25f, 25f, paint)
        paint.style = Paint.Style.FILL

        // Dark face visor.
        paint.color = color("#090B10")
        canvas.drawRoundRect(RectF(39f, 56f, 121f, 103f), 17f, 17f, paint)

        val surprised = mood == MascotMood.SURPRISED
        val worried = mood == MascotMood.WORRIED || mood == MascotMood.STOP
        val angry = mood == MascotMood.ANGRY || mood == MascotMood.STOP
        val eyeY = if (surprised) 76f else 78f

        paint.color = color("#FF9A38")
        if (mood == MascotMood.THINKING) {
            canvas.drawCircle(67f, eyeY, 5f, paint)
            canvas.drawCircle(94f, eyeY, 5f, paint)
        } else {
            canvas.drawRoundRect(RectF(58f, eyeY - 5f, 69f, eyeY + 5f),
                5f, 5f, paint)
            canvas.drawRoundRect(RectF(91f, eyeY - 5f, 102f, eyeY + 5f),
                5f, 5f, paint)
        }

        // Expression.
        paint.color = color("#FFF1DE")
        paint.strokeWidth = 3.5f
        paint.strokeCap = Paint.Cap.ROUND
        paint.style = Paint.Style.STROKE
        if (surprised) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(80f, 94f, 4.5f, paint)
        } else if (worried) {
            canvas.drawArc(RectF(69f, 91f, 91f, 106f), 200f, 140f, false, paint)
        } else if (mood == MascotMood.LAUGH || mood == MascotMood.HAPPY) {
            canvas.drawArc(RectF(67f, 82f, 93f, 103f), 15f, 150f, false, paint)
        } else {
            canvas.drawLine(71f, 96f, 89f, 96f, paint)
        }
        paint.style = Paint.Style.FILL

        // Compact robot body and arms.
        paint.color = color("#242832")
        canvas.drawRoundRect(RectF(48f, 119f, 112f, 153f), 13f, 13f, paint)
        paint.color = color("#FF8A24")
        canvas.drawRoundRect(RectF(72f, 127f, 88f, 133f), 3f, 3f, paint)
        paint.color = color("#252932")
        canvas.drawRoundRect(RectF(34f, 121f, 47f, 143f), 6f, 6f, paint)
        canvas.drawRoundRect(RectF(113f, 121f, 126f, 143f), 6f, 6f, paint)
        paint.color = color("#FF8A24")
        canvas.drawCircle(40f, 145f, 5f, paint)
        canvas.drawCircle(120f, 145f, 5f, paint)

        canvas.restoreToCount(save)
        postInvalidateOnAnimation()
    }

    private fun absBounce(t: Long): Float =
        (sin(t / 100.0).toFloat() + 1f) * 2.2f
}

/**
 * Persistent draggable accessibility overlay.
 * Timed messages disappear, while the robot itself remains available.
 */

class MascotOverlay(private val svc: AccessibilityService) {
    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var root: LinearLayout? = null
    private var robot: MascotView? = null
    private var bubble: TextView? = null
    private var miniPanel: LinearLayout? = null
    private var input: EditText? = null
    private var answer: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var attached = false

    private fun dp(value: Int): Int =
        (value * svc.resources.displayMetrics.density).toInt()

    private fun closeMini() {
        miniPanel?.visibility = View.GONE
        val edit = input ?: return
        val imm = svc.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(edit.windowToken, 0)
        params?.let {
            it.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            try { root?.let { view -> wm.updateViewLayout(view, it) } } catch (_: Exception) {}
        }
    }

    private fun openMini() {
        val panel = miniPanel ?: return
        val edit = input ?: return
        val lp = params ?: return

        if (panel.visibility == View.VISIBLE) {
            closeMini()
            return
        }

        panel.visibility = View.VISIBLE
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        try {
            root?.let { wm.updateViewLayout(it, lp) }
            edit.requestFocus()
            edit.postDelayed({
                val imm = svc.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
            }, 180)
        } catch (_: Exception) {}
    }

    private fun answerQuestion(question: String): String {
        val q = question.trim()
        if (q.isBlank()) return "سؤالت را بنویس تا کمکت کنم."

        val prefs = svc.getSharedPreferences("grag_daily", Context.MODE_PRIVATE)

        if (q.startsWith("ثبت کار") || q.startsWith("یادداشت")) {
            val task = q.substringAfter(":").trim().ifBlank {
                q.removePrefix("ثبت کار").removePrefix("یادداشت").trim()
            }
            if (task.isBlank()) return "بعد از «ثبت کار:» عنوان کارت را بنویس."
            val list = try {
                JSONArray(prefs.getString("tasks", "[]"))
            } catch (_: Exception) {
                JSONArray()
            }
            list.put(task)
            prefs.edit().putString("tasks", list.toString()).apply()
            return "کار ثبت شد: $task"
        }

        if (q.contains("کارهای من") || q.contains("لیست کار") || q.contains("وظایف")) {
            val list = try {
                JSONArray(prefs.getString("tasks", "[]"))
            } catch (_: Exception) {
                JSONArray()
            }
            if (list.length() == 0) return "هنوز کاری ثبت نکرده‌ای."
            return buildString {
                append("کارهای ثبت‌شده تو:\n")
                for (i in 0 until list.length()) {
                    append("${i + 1}. ${list.optString(i)}\n")
                }
            }
        }

        if (q.contains("ساعت") || q.contains("زمان")) {
            return "ساعت دستگاه: " +
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        }

        if (q.contains("تاریخ") || q.contains("امروز")) {
            return "امروز: " +
                SimpleDateFormat("EEEE، yyyy/MM/dd", Locale.getDefault()).format(Date())
        }

        val regex = Regex("""(-?\d+(?:\.\d+)?)\s*([+\-*/])\s*(-?\d+(?:\.\d+)?)""")
        val match = regex.find(q)
        if (match != null) {
            val a = match.groupValues[1].toDouble()
            val b = match.groupValues[3].toDouble()
            return when (match.groupValues[2]) {
                "+" -> "نتیجه: ${a + b}"
                "-" -> "نتیجه: ${a - b}"
                "*" -> "نتیجه: ${a * b}"
                "/" -> if (b == 0.0) "تقسیم بر صفر ممکن نیست." else "نتیجه: ${a / b}"
                else -> "این محاسبه را متوجه نشدم."
            }
        }

        return DecisionSupport.answer(q)
    }

    private fun searchOnline() {
        val q = input?.text?.toString()?.trim().orEmpty()
        if (q.isBlank()) {
            answer?.text = "اول عبارت جست‌وجو را بنویس."
            return
        }
        try {
            val intent = Intent(Intent.ACTION_WEB_SEARCH)
                .putExtra(SearchManager.QUERY, q)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            svc.startActivity(intent)
        } catch (_: Exception) {
            try {
                val url = "https://www.google.com/search?q=" +
                    java.net.URLEncoder.encode(q, "UTF-8")
                svc.startActivity(
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
                answer?.text = "مرورگر در دسترس نیست."
            }
        }
    }

    private fun ensureOverlay() {
        if (attached) return

        val container = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }

        val top = LinearLayout(svc).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val mascot = MascotView(svc)
        top.addView(mascot, LinearLayout.LayoutParams(dp(72), dp(72)))

        val message = TextView(svc).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            maxWidth = dp(205)
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 27, 40))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(2), Color.rgb(255, 138, 36))
            }
            visibility = View.GONE
        }
        val bubbleParams = LinearLayout.LayoutParams(-2, -2)
        bubbleParams.marginStart = dp(5)
        top.addView(message, bubbleParams)
        container.addView(top)

        val panel = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(31, 39, 68), Color.rgb(15, 25, 48))
            ).apply {
                cornerRadius = dp(21).toFloat()
                setStroke(dp(1), Color.rgb(95, 116, 170))
            }
            visibility = View.GONE
        }

        val heading = TextView(svc).apply {
            text = "GRAG  ✦  تصمیم‌یار"
            textSize = 16f
            setTextColor(Color.rgb(69, 227, 200))
            setPadding(0, 0, 0, dp(8))
        }
        panel.addView(heading)

        val reply = TextView(svc).apply {
            text = "برای بررسی یک تصمیم، موضوعت را همین‌جا بنویس."
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = GradientDrawable().apply {
                setColor(Color.rgb(11, 18, 38))
                cornerRadius = dp(13).toFloat()
            }
        }
        panel.addView(reply)

        val edit = EditText(svc).apply {
            hint = "اینجا بنویس..."
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(11), dp(9), dp(11), dp(9))
            background = GradientDrawable().apply {
                setColor(Color.rgb(11, 18, 38))
                cornerRadius = dp(13).toFloat()
                setStroke(dp(1), Color.rgb(75, 96, 145))
            }
        }
        panel.addView(edit, LinearLayout.LayoutParams(-1, dp(48)).apply {
            topMargin = dp(9)
        })

        val actions = LinearLayout(svc).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        fun miniButton(title: String, color: Int, action: () -> Unit) {
            val button = TextView(svc).apply {
                text = title
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(color)
                setPadding(dp(9), dp(11), dp(9), dp(11))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(37, 49, 78))
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(1), color)
                }
                setOnClickListener { action() }
            }
            actions.addView(button, LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
        }

        miniButton("ارسال", Color.rgb(69, 227, 200)) {
            val q = edit.text.toString()
            reply.text = answerQuestion(q)
            edit.text.clear()
            val imm = svc.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(edit.windowToken, 0)
        }
        miniButton("جست‌وجو", Color.rgb(154, 140, 255)) {
            searchOnline()
        }
        miniButton("بستن", Color.LTGRAY) {
            closeMini()
        }
        panel.addView(actions, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
        })

        edit.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                reply.text = answerQuestion(edit.text.toString())
                edit.text.clear()
                true
            } else false
        }

        container.addView(panel, LinearLayout.LayoutParams(dp(292), -2).apply {
            topMargin = dp(5)
        })

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            x = dp(8)
            y = 0
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false

        mascot.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (kotlin.math.abs(dx) > dp(5) || kotlin.math.abs(dy) > dp(5))
                        dragged = true
                    if (dragged) {
                        lp.x = (startX - dx).toInt().coerceAtLeast(0)
                        lp.y = (startY + dy).toInt()
                        try { wm.updateViewLayout(container, lp) } catch (_: Exception) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        if (panel.visibility == View.VISIBLE) closeMini()
                        else openMini()
                    }
                    true
                }
                else -> true
            }
        }

        try {
            wm.addView(container, lp)
            root = container
            robot = mascot
            bubble = message
            miniPanel = panel
            input = edit
            answer = reply
            params = lp
            attached = true
        } catch (_: Exception) {
            attached = false
        }
    }

    fun show(text: String, mood: MascotMood, durationMs: Long = 9000L) {
        handler.post {
            ensureOverlay()
            robot?.mood = mood
            bubble?.text = text
            bubble?.visibility = View.VISIBLE
            handler.removeCallbacks(hideMessage)
            val safeDuration = if (durationMs <= 0L) 5000L
                else durationMs.coerceAtMost(15000L)
            handler.postDelayed(hideMessage, safeDuration)
        }
    }

    private val hideMessage = Runnable {
        bubble?.visibility = View.GONE
        robot?.mood = MascotMood.HAPPY
    }

    fun remove() {
        handler.post {
            handler.removeCallbacks(hideMessage)
            closeMini()
            if (attached) {
                try { root?.let { wm.removeView(it) } } catch (_: Exception) {}
            }
            root = null
            robot = null
            bubble = null
            miniPanel = null
            input = null
            answer = null
            params = null
            attached = false
        }
    }
}
