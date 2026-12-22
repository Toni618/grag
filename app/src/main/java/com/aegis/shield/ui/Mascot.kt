package com.aegis.shield.ui

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.aegis.shield.HelperActivity
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class MascotMood { HAPPY, STOP, THINKING, SURPRISED, WORRIED, LAUGH, ANGRY }

/**
 * «سروش»: the app's guardian. A kind Iranian elder with a white beard, a lapis cap with a gold star band,
 * a turquoise robe and a small flame of light (فروغ) above the cap. Drawn entirely in code.
 */
class MascotView(ctx: Context) : View(ctx) {
    var mood: MascotMood = MascotMood.HAPPY
        set(value) { field = value; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private fun fill(c: Int) { p.style = Paint.Style.FILL; p.color = c }
    private fun line(c: Int, w: Float) {
        p.style = Paint.Style.STROKE; p.color = c; p.strokeWidth = w
        p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
    }

    private fun star(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val path = Path()
        for (i in 0 until 16) {
            val a = Math.PI * i / 8.0 - Math.PI / 2
            val rr = if (i % 2 == 0) r else r * 0.62f
            val x = cx + (rr * cos(a)).toFloat()
            val y = cy + (rr * sin(a)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        fill(color)
        c.drawPath(path, p)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = minOf(width, height).toFloat()
        if (side <= 0f) return
        val save = canvas.save()
        canvas.translate((width - side) / 2f, (height - side) / 2f)
        canvas.scale(side / 160f, side / 160f)

        // halo
        fill(0x33E2B659)
        canvas.drawCircle(80f, 84f, 70f, p)

        // robe
        fill(0xFF1F9C8F.toInt())
        rect.set(26f, 120f, 134f, 190f)
        canvas.drawRoundRect(rect, 40f, 40f, p)
        fill(0xFFE2B659.toInt())
        rect.set(66f, 122f, 94f, 160f)
        canvas.drawRoundRect(rect, 8f, 8f, p)
        star(canvas, 80f, 139f, 7f, 0xFF0F2552.toInt())

        // ears and head
        fill(0xFFD9A577.toInt())
        canvas.drawCircle(46f, 82f, 6f, p)
        canvas.drawCircle(114f, 82f, 6f, p)
        fill(0xFFEBBE91.toInt())
        canvas.drawCircle(80f, 80f, 35f, p)

        // beard
        fill(0xFFF6F1E7.toInt())
        val beard = Path()
        beard.moveTo(47f, 86f)
        beard.cubicTo(44f, 130f, 66f, 140f, 80f, 142f)
        beard.cubicTo(94f, 140f, 116f, 130f, 113f, 86f)
        beard.cubicTo(106f, 98f, 94f, 98f, 80f, 98f)
        beard.cubicTo(66f, 98f, 54f, 98f, 47f, 86f)
        beard.close()
        canvas.drawPath(beard, p)
        // moustache
        rect.set(58f, 90f, 81f, 104f); canvas.drawOval(rect, p)
        rect.set(79f, 90f, 102f, 104f); canvas.drawOval(rect, p)

        // cap: lapis dome with a gold band and a star
        fill(0xFF1B3E8A.toInt())
        val cap = Path()
        cap.moveTo(44f, 62f)
        cap.cubicTo(44f, 28f, 116f, 28f, 116f, 62f)
        cap.close()
        canvas.drawPath(cap, p)
        fill(0xFFE2B659.toInt())
        rect.set(42f, 56f, 118f, 66f)
        canvas.drawRoundRect(rect, 5f, 5f, p)
        star(canvas, 80f, 47f, 8f, 0xFFE2B659.toInt())

        // the small flame of light
        val flame = Path()
        flame.moveTo(80f, 8f)
        flame.cubicTo(92f, 20f, 90f, 30f, 80f, 31f)
        flame.cubicTo(70f, 30f, 68f, 20f, 80f, 8f)
        fill(0xFFF59A3D.toInt()); canvas.drawPath(flame, p)
        val inner = Path()
        inner.moveTo(80f, 17f)
        inner.cubicTo(86f, 23f, 85f, 28f, 80f, 29f)
        inner.cubicTo(75f, 28f, 74f, 23f, 80f, 17f)
        fill(0xFFF8E2A0.toInt()); canvas.drawPath(inner, p)

        // eyebrows and eyes by mood
        val brow = 0xFFEDE6D6.toInt()
        val ink = 0xFF2A2230.toInt()
        val lift = when (mood) {
            MascotMood.SURPRISED -> -5f
            MascotMood.WORRIED -> -2f
            else -> 0f
        }
        line(brow, 3.4f)
        when (mood) {
            MascotMood.STOP, MascotMood.ANGRY -> {
                canvas.drawLine(60f, 70f, 74f, 73f, p)
                canvas.drawLine(100f, 70f, 86f, 73f, p)
            }
            MascotMood.WORRIED -> {
                canvas.drawLine(60f, 73f, 74f, 68f, p)
                canvas.drawLine(100f, 73f, 86f, 68f, p)
            }
            else -> {
                canvas.drawLine(60f, 71f + lift, 74f, 69f + lift, p)
                canvas.drawLine(100f, 71f + lift, 86f, 69f + lift, p)
            }
        }
        fill(ink)
        if (mood == MascotMood.LAUGH) {
            line(ink, 3f)
            canvas.drawArc(RectF(62f, 74f, 74f, 84f), 200f, 140f, false, p)
            canvas.drawArc(RectF(86f, 74f, 98f, 84f), 200f, 140f, false, p)
        } else {
            val r = if (mood == MascotMood.SURPRISED) 4.2f else 3.3f
            canvas.drawCircle(68f, 78f, r, p)
            canvas.drawCircle(92f, 78f, r, p)
            fill(Color.WHITE)
            canvas.drawCircle(69.2f, 76.8f, 1.1f, p)
            canvas.drawCircle(93.2f, 76.8f, 1.1f, p)
        }
        // mouth (on the beard)
        line(0xFF8A4B3C.toInt(), 3f)
        when (mood) {
            MascotMood.HAPPY, MascotMood.LAUGH -> canvas.drawArc(RectF(70f, 100f, 90f, 114f), 20f, 140f, false, p)
            MascotMood.SURPRISED -> { fill(0xFF8A4B3C.toInt()); canvas.drawOval(RectF(75f, 104f, 85f, 114f), p) }
            MascotMood.WORRIED -> canvas.drawArc(RectF(72f, 108f, 88f, 118f), 200f, 140f, false, p)
            MascotMood.THINKING -> canvas.drawLine(72f, 108f, 86f, 106f, p)
            else -> canvas.drawLine(72f, 108f, 88f, 108f, p)
        }
        canvas.restoreToCount(save)
    }
}

/** Soroush floating over other apps: speaks short advice in a bubble; a tap opens the helper. */
class MascotOverlay(private val svc: AccessibilityService) {
    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var root: LinearLayout? = null
    private var face: MascotView? = null
    private var bubble: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var attached = false
    private val hideBubble = Runnable { bubble?.visibility = View.GONE; face?.mood = MascotMood.HAPPY }

    private fun dp(v: Int): Int = (v * svc.resources.displayMetrics.density).toInt()

    private fun ensure() {
        if (attached) return
        val box = LinearLayout(svc).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        val b = TextView(svc).apply {
            setTextColor(Color.parseColor("#F6EFDD"))
            textSize = 14f
            setLineSpacing(0f, 1.25f)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            textDirection = View.TEXT_DIRECTION_RTL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            maxWidth = dp(270)
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F00F2552"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#E2B659"))
            }
        }
        val f = MascotView(svc)
        box.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(f, LinearLayout.LayoutParams(dp(78), dp(78)))
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = dp(6); y = dp(180) }

        var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
        f.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (sx - e.rawX).toInt(); val dy = (e.rawY - sy).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    if (moved) {
                        lp.x = ox + dx; lp.y = oy + dy
                        try { wm.updateViewLayout(box, lp) } catch (ex: Exception) {}
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) {
                    try {
                        svc.startActivity(Intent(svc, HelperActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (ex: Exception) {}
                }
            }
            true
        }
        try { wm.addView(box, lp); attached = true } catch (ex: Exception) { return }
        root = box; face = f; bubble = b; params = lp
    }

    fun show(text: String, mood: MascotMood, durationMs: Long = 9000L) {
        ensure()
        val b = bubble ?: return
        b.text = text
        b.visibility = View.VISIBLE
        face?.mood = mood
        handler.removeCallbacks(hideBubble)
        handler.postDelayed(hideBubble, durationMs)
    }

    fun remove() {
        handler.removeCallbacks(hideBubble)
        try { root?.let { wm.removeView(it) } } catch (ex: Exception) {}
        attached = false; root = null
    }
}
