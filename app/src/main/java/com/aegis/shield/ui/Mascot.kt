package com.aegis.shield.ui

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.sin

enum class MascotMood { HAPPY, STOP }

/** A tiny cute creature drawn by hand. HAPPY bobs along, STOP raises its paws and shakes its head. */
class MascotView(ctx: Context) : View(ctx) {
    var mood: MascotMood = MascotMood.HAPPY

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val top = Color.parseColor("#9A8CFF")
    private val bottom = Color.parseColor("#6C5CE7")
    private val dark = Color.parseColor("#5B4BD6")
    private val belly = Color.parseColor("#EDE9FF")
    private val pink = Color.parseColor("#FF8FB1")
    private val ink = Color.parseColor("#1A1636")
    private val cheek = Color.argb(110, 255, 143, 177)

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val s = minOf(width, height) / 100f
        if (s <= 0f) return
        val ms = SystemClock.uptimeMillis()
        val t = ms / 1000f
        val stop = mood == MascotMood.STOP
        val speed = if (stop) 7f else 3f
        val bounce = abs(sin(t * speed))
        val wave = sin(t * speed * 2.2f)
        val bp = ms % 3200L
        val eye = if (bp in 3000L..3120L) 0.1f else 1f

        p.shader = null
        p.style = Paint.Style.FILL
        p.color = Color.argb(50, 0, 0, 0)
        c.drawOval(RectF((24f + bounce * 4f) * s, 90f * s, (76f - bounce * 4f) * s, 96f * s), p)

        c.save()
        c.translate(0f, -bounce * (if (stop) 9f else 5f) * s)

        // tail
        p.style = Paint.Style.STROKE
        p.strokeWidth = 9f * s
        p.strokeCap = Paint.Cap.ROUND
        p.color = dark
        path.reset()
        path.moveTo(78f * s, 74f * s)
        path.quadTo((98f + 8f * wave) * s, 72f * s, (94f + 4f * wave) * s, 50f * s)
        c.drawPath(path, p)

        // ears
        p.style = Paint.Style.FILL
        p.color = dark
        path.reset(); path.moveTo(22f * s, 36f * s); path.lineTo(28f * s, 8f * s); path.lineTo(48f * s, 26f * s); path.close()
        c.drawPath(path, p)
        path.reset(); path.moveTo(78f * s, 36f * s); path.lineTo(72f * s, 8f * s); path.lineTo(52f * s, 26f * s); path.close()
        c.drawPath(path, p)
        p.color = pink
        path.reset(); path.moveTo(28f * s, 30f * s); path.lineTo(31f * s, 15f * s); path.lineTo(41f * s, 25f * s); path.close()
        c.drawPath(path, p)
        path.reset(); path.moveTo(72f * s, 30f * s); path.lineTo(69f * s, 15f * s); path.lineTo(59f * s, 25f * s); path.close()
        c.drawPath(path, p)

        // body + belly
        p.shader = LinearGradient(0f, 22f * s, 0f, 88f * s, top, bottom, Shader.TileMode.CLAMP)
        c.drawOval(RectF(16f * s, 22f * s, 84f * s, 88f * s), p)
        p.shader = null
        p.color = belly
        c.drawOval(RectF(33f * s, 56f * s, 67f * s, 84f * s), p)

        // paws
        if (stop) {
            p.color = top
            c.drawCircle(13f * s, (40f + wave * 5f) * s, 9f * s, p)
            c.drawCircle(87f * s, (40f - wave * 5f) * s, 9f * s, p)
            p.color = pink
            c.drawCircle(13f * s, (41f + wave * 5f) * s, 4f * s, p)
            c.drawCircle(87f * s, (41f - wave * 5f) * s, 4f * s, p)
        } else {
            p.color = top
            c.drawCircle(20f * s, (74f + wave * 2f) * s, 7f * s, p)
            c.drawCircle(80f * s, (74f - wave * 2f) * s, 7f * s, p)
        }

        // eyes
        val look = if (stop) wave * 2f else 0f
        for (cx in floatArrayOf(38f, 62f)) {
            p.color = Color.WHITE
            c.drawOval(RectF((cx - 8f) * s, (50f - 8f * eye) * s, (cx + 8f) * s, (50f + 8f * eye) * s), p)
            if (eye > 0.5f) {
                p.color = ink
                c.drawCircle((cx + look) * s, 50f * s, 4.6f * s, p)
                p.color = Color.WHITE
                c.drawCircle((cx + look + 1.4f) * s, 48.4f * s, 1.5f * s, p)
            }
        }

        // brows (worried when stopping)
        if (stop) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.4f * s
            p.color = ink
            c.drawLine(30f * s, 40f * s, 44f * s, 35f * s, p)
            c.drawLine(56f * s, 35f * s, 70f * s, 40f * s, p)
            p.style = Paint.Style.FILL
        }

        // cheeks + nose
        p.color = cheek
        c.drawCircle(28f * s, 62f * s, 5f * s, p)
        c.drawCircle(72f * s, 62f * s, 5f * s, p)
        p.color = ink
        c.drawCircle(50f * s, 57f * s, 1.7f * s, p)

        // mouth
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.2f * s
        p.strokeCap = Paint.Cap.ROUND
        p.color = ink
        if (stop) c.drawOval(RectF(46f * s, 62f * s, 54f * s, 70f * s), p)
        else c.drawArc(RectF(43f * s, 56f * s, 57f * s, 68f * s), 20f, 140f, false, p)

        c.restore()
        p.style = Paint.Style.FILL
        postInvalidateOnAnimation()
    }
}

/** Floating mascot with a speech bubble, drawn over any app by the accessibility service. */
class MascotOverlay(private val svc: AccessibilityService) {
    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var root: LinearLayout? = null
    private val hider = Runnable { remove() }

    fun show(text: String, mood: MascotMood, durationMs: Long = 9000L) {
        handler.post {
            remove()
            val d = svc.resources.displayMetrics.density
            val box = LinearLayout(svc)
            box.orientation = LinearLayout.VERTICAL
            box.gravity = Gravity.END

            val bubble = TextView(svc)
            bubble.text = text
            bubble.setTextColor(Color.WHITE)
            bubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            bubble.setLineSpacing(0f, 1.25f)
            bubble.setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
            bubble.maxWidth = (250 * d).toInt()
            bubble.layoutDirection = View.LAYOUT_DIRECTION_RTL
            val bg = GradientDrawable()
            bg.setColor(Color.parseColor("#F2141A38"))
            bg.cornerRadius = 22 * d
            bg.setStroke(maxOf(1, d.toInt()), Color.parseColor("#66FFFFFF"))
            bubble.background = bg
            box.addView(bubble, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val mascot = MascotView(svc)
            mascot.mood = mood
            box.addView(mascot, LinearLayout.LayoutParams((96 * d).toInt(), (96 * d).toInt()))
            box.setOnClickListener { remove() }

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.BOTTOM or Gravity.END
            lp.x = (10 * d).toInt()
            lp.y = (96 * d).toInt()
            try {
                wm.addView(box, lp)
            } catch (e: Exception) {
                return@post
            }
            root = box
            box.translationY = 320f * d
            box.animate().translationY(0f).setDuration(480).setInterpolator(OvershootInterpolator(1.7f)).start()
            handler.postDelayed(hider, durationMs)
        }
    }

    fun remove() {
        handler.removeCallbacks(hider)
        root?.let {
            try { wm.removeView(it) } catch (e: Exception) { }
        }
        root = null
    }
}
