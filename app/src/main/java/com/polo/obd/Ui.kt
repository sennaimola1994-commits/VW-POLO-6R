package com.polo.obd

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class Kind { CARBON, METAL, DARK, ORANGE, GREEN, BLUE, STEALTH, PURPLE }

enum class AppSkin(val title: String, val accent: Int, val background: Int, val card: Kind) {
    RED("Red Sport", 0xFFFF3B30.toInt(), 0xFF090A0D.toInt(), Kind.CARBON),
    BLUE("Blue Tech", 0xFF19BFFF.toInt(), 0xFF050B13.toInt(), Kind.BLUE),
    STEALTH("Stealth Black", 0xFFE6E9ED.toInt(), 0xFF080A0C.toInt(), Kind.STEALTH),
    CARBON("Carbon Orange", 0xFFFFA323.toInt(), 0xFF0B0B0C.toInt(), Kind.ORANGE),
    PURPLE("Purple Neon", 0xFFD34CFF.toInt(), 0xFF0A0712.toInt(), Kind.PURPLE)
}

/** Фон карточек и кнопок: карбон с красным свечением, металл, оранжевый градиент и т.д. */
class SkinDrawable(
    private val d: Float,
    private val kind: Kind,
    private val radiusDp: Float = 20f,
    private val strong: Boolean = false
) : Drawable() {

    companion object {
        fun glows(k: Kind) = k != Kind.METAL && k != Kind.DARK && k != Kind.STEALTH
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val carbon = BitmapShader(
        Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).also { b ->
            for (y in 0 until 4) for (x in 0 until 4)
                b.setPixel(x, y, if ((x + y) % 4 < 2) 0x14FFFFFF else 0)
        }, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT
    )

    override fun draw(c: Canvas) {
        val inset = if (glows(kind)) 6 * d else 0f
        val r = RectF(bounds).apply { inset(inset, inset) }
        val rad = radiusDp * d

        val glow = when (kind) {
            Kind.CARBON -> 0xFFFF3B30.toInt()
            Kind.ORANGE -> 0xFFFF8A2B.toInt()
            Kind.GREEN -> 0xFF4ADE80.toInt()
            Kind.BLUE -> 0xFF12BFFF.toInt()
            Kind.PURPLE -> 0xFFD34CFF.toInt()
            Kind.STEALTH -> 0xFF77818B.toInt()
            else -> 0
        }
        if (glows(kind)) {
            p.style = Paint.Style.STROKE
            for (i in 3 downTo 1) {
                p.strokeWidth = (1.5f + i * 2.2f) * d
                p.color = (glow and 0x00FFFFFF) or ((if (strong) 0x30 else 0x1C) shl 24)
                c.drawRoundRect(r, rad, rad, p)
            }
        }

        p.style = Paint.Style.FILL
        p.shader = when (kind) {
            Kind.METAL -> LinearGradient(0f, r.top, 0f, r.bottom, 0xFF353A40.toInt(), 0xFF1A1D21.toInt(), Shader.TileMode.CLAMP)
            Kind.ORANGE -> LinearGradient(0f, r.top, 0f, r.bottom, 0xFFFFB066.toInt(), 0xFFFF8A2B.toInt(), Shader.TileMode.CLAMP)
            Kind.BLUE -> LinearGradient(0f, r.top, 0f, r.bottom, 0xFF102B43.toInt(), 0xFF071521.toInt(), Shader.TileMode.CLAMP)
            Kind.PURPLE -> LinearGradient(0f, r.top, 0f, r.bottom, 0xFF28103B.toInt(), 0xFF10091B.toInt(), Shader.TileMode.CLAMP)
            Kind.STEALTH -> LinearGradient(0f, r.top, 0f, r.bottom, 0xFF22262B.toInt(), 0xFF101316.toInt(), Shader.TileMode.CLAMP)
            else -> null
        }
        if (p.shader == null) {
            p.color = when (kind) {
                Kind.CARBON -> 0xFF12151A.toInt()
                Kind.DARK -> 0xFF14171B.toInt()
                Kind.BLUE -> 0xFF071521.toInt()
                Kind.PURPLE -> 0xFF10091B.toInt()
                Kind.STEALTH -> 0xFF15191D.toInt()
                else -> 0xFF0F1A14.toInt()
            }
        }
        c.drawRoundRect(r, rad, rad, p)
        p.shader = null

        if (kind == Kind.CARBON) {
            p.shader = carbon
            c.drawRoundRect(r, rad, rad, p)
            p.shader = null
        }

        p.style = Paint.Style.STROKE
        p.strokeWidth = (if (strong) 2f else 1f) * d
        p.color = when (kind) {
            Kind.CARBON -> if (strong) 0xFFFF3B30.toInt() else 0x99FF3B30.toInt()
            Kind.METAL -> 0xFF4A5058.toInt()
            Kind.DARK -> 0xFF2A2F36.toInt()
            Kind.ORANGE -> 0xFFFFC48A.toInt()
            Kind.GREEN -> 0xFF2E8F5A.toInt()
            Kind.BLUE -> 0xFF138AC4.toInt()
            Kind.PURPLE -> 0xFF9235C2.toInt()
            Kind.STEALTH -> 0xFF59616A.toInt()
        }
        c.drawRoundRect(r, rad, rad, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Спидометр температуры масла: серебристый обод, красное свечение, шкала 40–140 °C. */
class GaugeView(ctx: Context) : View(ctx) {
    var accentColor: Int = 0xFFFF3B30.toInt()
        set(v) { field = v; invalidate() }
    var value: Int? = null
        set(v) { field = v; invalidate() }

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) } // нужно для свечения (BlurMaskFilter)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arcBox = RectF(20f, 20f, 220f, 220f)
    private val bezel = SweepGradient(
        120f, 120f,
        intArrayOf(0xFFEDEFF2.toInt(), 0xFF747B83.toInt(), 0xFFDADDE2.toInt(), 0xFF626870.toInt(), 0xFFEDEFF2.toInt()),
        null
    )
    private val face = RadialGradient(
        120f, 120f, 108f, 0xFF1B1E22.toInt(), 0xFF090A0C.toInt(), Shader.TileMode.CLAMP
    )
    private val hub = RadialGradient(
        120f, 120f, 46f, 0xFF1D2025.toInt(), 0xFF0C0D0F.toInt(), Shader.TileMode.CLAMP
    )

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, s)
    }

    private fun ang(v: Int) = Math.toRadians(135.0 + (v - 40) * 2.7)
    private fun px(v: Int, r: Float) = (120 + r * cos(ang(v))).toFloat()
    private fun py(v: Int, r: Float) = (120 + r * sin(ang(v))).toFloat()

    override fun onDraw(c: Canvas) {
        val k = width / 260f
        c.save()
        c.scale(k, k)
        c.translate(10f, 10f) // поле 10 единиц под свечение; сам циферблат 240×240

        // внешнее красное свечение
        p.style = Paint.Style.STROKE
        p.strokeWidth = 8f
        p.color = (accentColor and 0x00FFFFFF) or 0xA0000000.toInt()
        p.maskFilter = BlurMaskFilter(6f * k, BlurMaskFilter.Blur.NORMAL)
        c.drawCircle(120f, 120f, 110f, p)
        p.maskFilter = null

        // обод и циферблат
        p.shader = bezel
        p.strokeWidth = 6f
        c.drawCircle(120f, 120f, 111f, p)
        p.shader = face
        p.style = Paint.Style.FILL
        c.drawCircle(120f, 120f, 108f, p)
        p.shader = null

        // внутреннее красное кольцо
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = accentColor
        p.maskFilter = BlurMaskFilter(3f * k, BlurMaskFilter.Blur.NORMAL)
        c.drawCircle(120f, 120f, 105f, p)
        p.maskFilter = null

        // деления
        for (v in 40..140 step 5) {
            val major = v % 10 == 0
            val red = v >= 120
            p.strokeWidth = if (major) 2f else 1f
            p.color = if (red) 0xFFFF3B30.toInt() else if (major) 0xFFE6E8EB.toInt() else 0xFF7C838C.toInt()
            c.drawLine(px(v, 98f), py(v, 98f), px(v, if (major) 90f else 94f), py(v, if (major) 90f else 94f), p)
        }

        // подписи каждые 10
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT
        p.textSize = 11f
        p.color = 0xFFC4C9CF.toInt()
        for (v in 40..140 step 10) c.drawText(v.toString(), px(v, 77f), py(v, 77f) + 4f, p)

        // красная зона 120–140
        p.style = Paint.Style.STROKE
        p.strokeWidth = 6f
        p.color = accentColor
        c.drawArc(arcBox, 351f, 54f, false, p)

        // стрелка
        val v = value
        if (v != null) {
            val cv = v.coerceIn(40, 140)
            p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = 5f
            p.color = 0x80FF3B30.toInt()
            p.maskFilter = BlurMaskFilter(3f * k, BlurMaskFilter.Blur.NORMAL)
            c.drawLine(px(cv, 46f), py(cv, 46f), px(cv, 100f), py(cv, 100f), p)
            p.maskFilter = null
            p.strokeWidth = 2.5f
            p.color = accentColor
            c.drawLine(px(cv, 46f), py(cv, 46f), px(cv, 100f), py(cv, 100f), p)
            p.strokeCap = Paint.Cap.BUTT
        }

        // центр со значением
        p.style = Paint.Style.FILL
        p.shader = hub
        c.drawCircle(120f, 120f, 46f, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = 0xFF3A4048.toInt()
        c.drawCircle(120f, 120f, 46f, p)

        p.style = Paint.Style.FILL
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = 48f
        p.color = 0xFFF4F5F6.toInt()
        c.drawText(v?.toString() ?: "--", 120f, 132f, p)
        p.typeface = Typeface.DEFAULT
        p.textSize = 15f
        p.color = 0xFF9AA3AD.toInt()
        c.drawText("°C", 120f, 153f, p)

        c.restore()
    }
}

/** Красная шкала с бегунком. fraction = null → только дорожка. */
class BarView(ctx: Context) : View(ctx) {
    var accentColor: Int = 0xFFFF5A3D.toInt()
        set(v) { field = v; invalidate() }
    var fraction: Float? = null
        set(v) { field = v?.coerceIn(0f, 1f); invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density
        val h = 6 * d
        val y = height / 2f
        val w = width.toFloat()
        p.shader = null
        p.color = 0xFF2A2E34.toInt()
        c.drawRoundRect(0f, y - h / 2, w, y + h / 2, h / 2, h / 2, p)
        val f = fraction ?: return
        val fw = max(w * f, h)
        p.shader = LinearGradient(0f, 0f, fw, 0f, (accentColor and 0x00FFFFFF) or 0xFF000000.toInt(), accentColor, Shader.TileMode.CLAMP)
        c.drawRoundRect(0f, y - h / 2, fw, y + h / 2, h / 2, h / 2, p)
        p.shader = null
        p.color = 0xFFFFB27A.toInt()
        c.drawCircle(fw.coerceIn(5 * d, w - 5 * d), y, 5 * d, p)
    }
}

/** Простые значки: питание, звено цепи, Bluetooth, галочка в круге. */
class IconView(ctx: Context, private val kind: Int, private val color: Int) : View(ctx) {
    companion object { const val POWER = 0; const val LINK = 1; const val BT = 2; const val CHECK = 3 }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(c: Canvas) {
        c.save()
        c.scale(width / 24f, height / 24f)
        p.color = color
        when (kind) {
            POWER -> {
                c.drawArc(RectF(5f, 5f, 19f, 19f), 305f, 290f, false, p)
                c.drawLine(12f, 3f, 12f, 12f, p)
            }
            LINK -> {
                c.rotate(-45f, 12f, 12f)
                c.drawRoundRect(RectF(1.5f, 8.5f, 13.5f, 15.5f), 3.5f, 3.5f, p)
                c.drawRoundRect(RectF(10.5f, 8.5f, 22.5f, 15.5f), 3.5f, 3.5f, p)
            }
            BT -> {
                val path = Path().apply {
                    moveTo(7f, 7f); lineTo(17f, 17f); lineTo(12f, 21f); lineTo(12f, 3f)
                    lineTo(17f, 7f); lineTo(7f, 17f)
                }
                c.drawPath(path, p)
            }
            CHECK -> {
                p.style = Paint.Style.FILL
                c.drawCircle(12f, 12f, 11f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2.4f
                p.color = 0xFF1A0F05.toInt()
                val path = Path().apply { moveTo(7f, 12.5f); lineTo(10.2f, 15.7f); lineTo(17f, 9f) }
                c.drawPath(path, p)
            }
        }
        c.restore()
    }
}
