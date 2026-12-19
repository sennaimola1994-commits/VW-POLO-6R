package com.polo.obd

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Спидометр температуры масла (шкала 40–140 °C, красная зона 120–140). */
class GaugeView(ctx: Context) : View(ctx) {
    var value: Int? = null
        set(v) { field = v; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arcBox = RectF(20f, 20f, 220f, 220f)

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, s)
    }

    private fun ang(v: Int) = Math.toRadians(135.0 + (v - 40) * 2.7)

    override fun onDraw(c: Canvas) {
        val k = width / 240f
        c.save()
        c.scale(k, k) // рисуем в условных единицах 240×240

        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f; p.color = 0xFFB9BEC6.toInt()
        c.drawCircle(120f, 120f, 114f, p)
        p.style = Paint.Style.FILL; p.color = 0xFF0D0F12.toInt()
        c.drawCircle(120f, 120f, 109f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f; p.color = 0xFF3A4048.toInt()
        c.drawCircle(120f, 120f, 109f, p)

        for (v in 40..140 step 5) {
            val major = v % 10 == 0
            val a = ang(v)
            val r2 = if (major) 90f else 94f
            p.strokeWidth = if (major) 2f else 1f
            p.color = if (major) 0xFFE6E8EB.toInt() else 0xFF7C838C.toInt()
            c.drawLine(
                (120 + 98 * cos(a)).toFloat(), (120 + 98 * sin(a)).toFloat(),
                (120 + r2 * cos(a)).toFloat(), (120 + r2 * sin(a)).toFloat(), p
            )
        }

        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.textSize = 12f; p.color = 0xFFC4C9CF.toInt(); p.typeface = Typeface.DEFAULT
        for (v in 40..140 step 20) {
            val a = ang(v)
            c.drawText(v.toString(), (120 + 76 * cos(a)).toFloat(), (120 + 76 * sin(a) + 4).toFloat(), p)
        }

        // красная зона 120–140 (начало: 135 + 80·2.7 = 351°, размах 54°)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 5f; p.color = 0xFFFF3B30.toInt()
        c.drawArc(arcBox, 351f, 54f, false, p)

        val v = value
        if (v != null) {
            val a = ang(v.coerceIn(40, 140))
            p.strokeWidth = 3f; p.strokeCap = Paint.Cap.ROUND
            c.drawLine(
                (120 + 46 * cos(a)).toFloat(), (120 + 46 * sin(a)).toFloat(),
                (120 + 96 * cos(a)).toFloat(), (120 + 96 * sin(a)).toFloat(), p
            )
            p.strokeCap = Paint.Cap.BUTT
        }

        p.style = Paint.Style.FILL; p.color = 0xFF101215.toInt()
        c.drawCircle(120f, 120f, 44f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = 0xFF2B3037.toInt()
        c.drawCircle(120f, 120f, 44f, p)

        p.style = Paint.Style.FILL
        p.typeface = Typeface.DEFAULT_BOLD; p.textSize = 46f; p.color = 0xFFF4F5F6.toInt()
        c.drawText(v?.toString() ?: "--", 120f, 130f, p)
        p.typeface = Typeface.DEFAULT; p.textSize = 14f; p.color = 0xFF9AA3AD.toInt()
        c.drawText("°C", 120f, 150f, p)

        c.restore()
    }
}

/** Контур хэтчбека сбоку. */
class CarView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val body = Path().apply {
        moveTo(20f, 72f); lineTo(20f, 58f); quadTo(22f, 52f, 40f, 50f)
        lineTo(88f, 44f); lineTo(112f, 22f); lineTo(196f, 20f); lineTo(266f, 46f)
        lineTo(282f, 52f); quadTo(286f, 58f, 286f, 72f); lineTo(254f, 72f)
        arcTo(RectF(210f, 50f, 254f, 94f), 0f, -180f)
        lineTo(92f, 72f)
        arcTo(RectF(48f, 50f, 92f, 94f), 0f, -180f)
        close()
    }
    private val windows = Path().apply {
        moveTo(98f, 44f); lineTo(116f, 27f); lineTo(150f, 26f); lineTo(150f, 44f); close()
        moveTo(156f, 26f); lineTo(194f, 25f); lineTo(232f, 44f); lineTo(156f, 44f); close()
    }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        setMeasuredDimension(width, (width * 100f / 306f).toInt())
    }

    override fun onDraw(c: Canvas) {
        val k = width / 306f
        c.save(); c.scale(k, k)
        p.color = 0xFF2A3A4A.toInt()
        c.drawLine(4f, 90f, 302f, 90f, p)
        p.color = 0xFF5BB8FF.toInt()
        c.drawPath(body, p)
        c.drawPath(windows, p)
        for (x in floatArrayOf(70f, 232f)) {
            c.drawCircle(x, 72f, 17f, p)
            c.drawCircle(x, 72f, 8f, p)
        }
        c.restore()
    }
}

/** Тонкая шкала с бегунком. fraction = null → пусто. */
class BarView(ctx: Context) : View(ctx) {
    var fraction: Float? = null
        set(v) { field = v?.coerceIn(0f, 1f); invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density
        val h = 6 * d
        val y = height / 2f
        val w = width.toFloat()
        p.color = 0xFF2A2E34.toInt()
        c.drawRoundRect(0f, y - h / 2, w, y + h / 2, h / 2, h / 2, p)
        val f = fraction ?: return
        val fw = w * f
        p.color = 0xFFFF4A3D.toInt()
        c.drawRoundRect(0f, y - h / 2, max(fw, h), y + h / 2, h / 2, h / 2, p)
        p.color = 0xFFFFB27A.toInt()
        c.drawCircle(fw.coerceIn(5 * d, w - 5 * d), y, 5 * d, p)
    }
}
