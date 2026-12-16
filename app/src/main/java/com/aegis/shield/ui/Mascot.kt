package com.aegis.shield.ui

import android.accessibilityservice.AccessibilityService
import android.content.Context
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
    private var params: WindowManager.LayoutParams? = null
    private var attached = false

    private fun dp(value: Int): Int =
        (value * svc.resources.displayMetrics.density).toInt()

    private fun ensureOverlay() {
        if (attached) return

        val container = LinearLayout(svc).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }

        val mascot = MascotView(svc)
        container.addView(mascot, LinearLayout.LayoutParams(dp(76), dp(76)))

        val message = TextView(svc).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            maxWidth = dp(220)
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 27, 33))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(2), Color.rgb(255, 138, 36))
            }
            visibility = View.GONE
        }
        val bubbleParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        bubbleParams.marginStart = dp(5)
        container.addView(message, bubbleParams)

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
                        message.visibility =
                            if (message.visibility == View.VISIBLE) View.GONE else View.VISIBLE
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
            if (durationMs > 0L) handler.postDelayed(hideMessage, durationMs)
        }
    }

    private val hideMessage = Runnable {
        bubble?.visibility = View.GONE
        robot?.mood = MascotMood.HAPPY
    }

    fun remove() {
        handler.post {
            handler.removeCallbacks(hideMessage)
            if (attached) {
                try { root?.let { wm.removeView(it) } } catch (_: Exception) {}
            }
            root = null
            robot = null
            bubble = null
            params = null
            attached = false
        }
    }
}
