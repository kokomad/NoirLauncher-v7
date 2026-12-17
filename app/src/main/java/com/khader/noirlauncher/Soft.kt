package com.khader.noirlauncher

import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable

/** Raised surface in the current theme: soft shadow below, light edge above. */
fun softSurface(radius: Float, d: Float, face: Int = Themes.cur.face): LayerDrawable {
    fun s(c: Int) = GradientDrawable().apply { setColor(c); cornerRadius = radius }
    val o = (3 * d).toInt()
    val shadow = (Themes.cur.main and 0x00FFFFFF) or 0x66000000
    val light = if (Themes.dark) 0x33FFFFFF else 0xF2FFFFFF.toInt()
    return LayerDrawable(arrayOf(s(shadow), s(light), s(face))).apply {
        setLayerInset(0, o, o, 0, 0); setLayerInset(1, 0, 0, o, o); setLayerInset(2, o / 2, o / 2, o / 2, o / 2)
    }
}

/** Seascape for the greeting card, tinted by the theme. */
class DuskDrawable(private val radius: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(cv: Canvas) {
        val t = Themes.cur
        val r = RectF(bounds); val w = r.width(); val h = r.height()
        cv.save(); cv.clipPath(Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) })
        p.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(t.face, t.glow, t.main), null, Shader.TileMode.CLAMP)
        cv.drawRect(r, p); p.shader = null
        p.color = t.main; p.alpha = 150
        cv.drawPath(Path().apply { moveTo(0f, h * .66f); quadTo(w * .18f, h * .42f, w * .42f, h * .66f); lineTo(0f, h * .66f) }, p)
        p.color = t.deep; p.alpha = 90
        cv.drawPath(Path().apply { moveTo(0f, h); lineTo(0f, h * .66f); cubicTo(w * .2f, h * .7f, w * .3f, h * .9f, w * .5f, h) }, p)
        cv.restore()
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

class SunDrawable : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Themes.cur.main }
    override fun draw(cv: Canvas) {
        val x = bounds.exactCenterX(); val y = bounds.exactCenterY(); val r = bounds.width() / 2f
        cv.drawCircle(x, y, r * .55f, p)
        p.strokeWidth = r * .07f
        repeat(16) { i ->
            val a = i * Math.PI / 8
            val c = Math.cos(a).toFloat(); val s = Math.sin(a).toFloat()
            cv.drawLine(x + c * r * .7f, y + s * r * .7f, x + c * r, y + s * r, p)
        }
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
