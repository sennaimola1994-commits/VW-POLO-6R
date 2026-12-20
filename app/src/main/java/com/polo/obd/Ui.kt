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

enum class Kind { CARBON, METAL, DARK, ORANGE, GREEN, BLUE, CYAN, STEALTH, PURPLE }

enum class AppSkin(val title: String, val accent: Int, val background: Int, val card: Kind) {
    RED("Красный спорт", 0xFFFF3B30.toInt(), 0xFF090A0D.toInt(), Kind.CARBON),
    BLUE("Синий Volkswagen", 0xFF16BFFF.toInt(), 0xFF050B13.toInt(), Kind.BLUE),
    CYAN("Ледяной голубой", 0xFF00C8FF.toInt(), 0xFF040B12.toInt(), Kind.CYAN),
    CARBON("Янтарный карбон", 0xFFFFA323.toInt(), 0xFF0B0B0C.toInt(), Kind.ORANGE),
    PURPLE("Фиолетовый неон", 0xFFD34CFF.toInt(), 0xFF0A0712.toInt(), Kind.PURPLE)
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
    private fun accent() = when (kind) {
        Kind.CARBON -> 0xFFFF343D.toInt()
        Kind.ORANGE -> 0xFFFFA323.toInt()
        Kind.GREEN -> 0xFF22E58A.toInt()
        Kind.BLUE -> 0xFF12BFFF.toInt()
        Kind.CYAN -> 0xFF00E5FF.toInt()
        Kind.PURPLE -> 0xFFD04BFF.toInt()
        Kind.STEALTH -> 0xFF8A929B.toInt()
        else -> 0xFF68727D.toInt()
    }
    override fun draw(c: Canvas) {
        val inset = if (glows(kind)) 7f * d else 0f
        val r = RectF(bounds).apply { inset(inset, inset) }
        val rad = radiusDp * d
        val a = accent()
        if (glows(kind)) {
            p.style = Paint.Style.STROKE
            p.color = (a and 0x00FFFFFF) or ((if (strong) 0x48 else 0x25) shl 24)
            p.strokeWidth = (if (strong) 9f else 6f) * d
            p.maskFilter = BlurMaskFilter((if (strong) 11f else 7f) * d, BlurMaskFilter.Blur.NORMAL)
            c.drawRoundRect(r, rad, rad, p)
            p.maskFilter = null
        }
        p.style = Paint.Style.FILL
        val top = when (kind) {
            Kind.CARBON -> 0xFF202329.toInt()
            Kind.BLUE -> 0xFF102C48.toInt()
            Kind.CYAN -> 0xFF0B3540.toInt()
            Kind.ORANGE -> 0xFF332316.toInt()
            Kind.PURPLE -> 0xFF28133B.toInt()
            Kind.GREEN -> 0xFF102B24.toInt()
            Kind.STEALTH -> 0xFF252A30.toInt()
            Kind.METAL -> 0xFF3B4148.toInt()
            else -> 0xFF171B20.toInt()
        }
        val bottom = when (kind) {
            Kind.CARBON -> 0xFF080A0D.toInt()
            Kind.BLUE -> 0xFF050D18.toInt()
            Kind.CYAN -> 0xFF041016.toInt()
            Kind.ORANGE -> 0xFF100D0A.toInt()
            Kind.PURPLE -> 0xFF0B0712.toInt()
            Kind.GREEN -> 0xFF07130F.toInt()
            Kind.STEALTH -> 0xFF101316.toInt()
            Kind.METAL -> 0xFF171A1E.toInt()
            else -> 0xFF0C1015.toInt()
        }
        p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, top, bottom, Shader.TileMode.CLAMP)
        c.drawRoundRect(r, rad, rad, p)
        p.shader = null

        // Subtle brushed-metal / carbon texture, clipped to the panel.
        c.save()
        val clip = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
        c.clipPath(clip)
        if (kind == Kind.CARBON || kind == Kind.METAL || kind == Kind.STEALTH) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 0.7f * d
            p.color = 0x12FFFFFF
            var y = r.top
            while (y < r.bottom) {
                c.drawLine(r.left, y, r.right, y - (r.right-r.left)*0.10f, p)
                y += 5f*d
            }
        } else {
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(r.right, r.top, r.width()*0.9f,
                intArrayOf((a and 0x00FFFFFF) or 0x2A000000, 0x00000000), null, Shader.TileMode.CLAMP)
            c.drawRect(r, p)
            p.shader = null
        }
        // Thin upper glass reflection.
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1f*d
        p.color = 0x35FFFFFF
        c.drawRoundRect(RectF(r.left+1*d,r.top+1*d,r.right-1*d,r.bottom-1*d),rad,rad,p)
        c.restore()

        p.style = Paint.Style.STROKE
        p.strokeWidth = (if (strong) 1.8f else 1f) * d
        p.color = when (kind) {
            Kind.CARBON -> 0xFFFF5158.toInt()
            Kind.ORANGE -> 0xFFFFB94F.toInt()
            Kind.GREEN -> 0xFF19D987.toInt()
            Kind.BLUE -> 0xFF1AADEB.toInt()
            Kind.CYAN -> 0xFF00DDF5.toInt()
            Kind.PURPLE -> 0xFFB44BEB.toInt()
            Kind.STEALTH -> 0xFF59616A.toInt()
            Kind.METAL -> 0xFF525B64.toInt()
            else -> 0xFF2A3038.toInt()
        }
        c.drawRoundRect(r, rad, rad, p)
        if (glows(kind)) {
            p.strokeWidth = 0.7f*d
            p.color = 0x70FFFFFF
            c.drawRoundRect(RectF(r.left+3*d,r.top+3*d,r.right-3*d,r.bottom-3*d),rad-2*d,rad-2*d,p)
        }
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
    var styleKind: Kind = Kind.CARBON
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
        val faceTop = when (styleKind) {
            Kind.BLUE -> 0xFF142A3D.toInt()
            Kind.CYAN -> 0xFF12313A.toInt()
            Kind.ORANGE -> 0xFF292016.toInt()
            Kind.PURPLE -> 0xFF25152F.toInt()
            else -> 0xFF1B1E22.toInt()
        }
        val faceBottom = when (styleKind) {
            Kind.BLUE -> 0xFF050B12.toInt()
            Kind.CYAN -> 0xFF050D12.toInt()
            Kind.ORANGE -> 0xFF090A0C.toInt()
            Kind.PURPLE -> 0xFF090610.toInt()
            else -> 0xFF090A0C.toInt()
        }
        p.shader = RadialGradient(120f, 120f, 108f, faceTop, faceBottom, Shader.TileMode.CLAMP)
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
            p.color = if (red) accentColor else if (major) 0xFFE6E8EB.toInt() else 0xFF7C838C.toInt()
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
