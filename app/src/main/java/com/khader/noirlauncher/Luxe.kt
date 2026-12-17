package com.khader.noirlauncher

import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import kotlin.random.Random

private fun mix(a: Int, b: Int, t: Float) = Color.rgb(
    (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
    (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
    (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())

/** Metallic sweep derived from the user's accent colour. */
fun metal(c: Int) = intArrayOf(mix(c, Color.BLACK, .45f), mix(c, Color.WHITE, .5f), c, mix(c, Color.BLACK, .4f), mix(c, Color.WHITE, .25f))

/** Frosted glass surface with a soft accent edge and a shadow that gives depth. */
fun rimmed(rim: Int, radius: Float, width: Int, oval: Boolean = false): LayerDrawable {
    fun shape(colors: IntArray) = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
        if (oval) shape = GradientDrawable.OVAL else cornerRadius = radius
    }
    val edge = Color.argb(120, Color.red(rim), Color.green(rim), Color.blue(rim))
    val face = shape(intArrayOf(0x40FFFFFF, 0x14FFFFFF, 0x26FFFFFF)).apply { setStroke(width, edge) }
    return LayerDrawable(arrayOf(shape(intArrayOf(0x55000000, 0x55000000)), face)).apply {
        setLayerInset(0, width, width * 3, width, 0)
        setLayerInset(1, 0, 0, 0, width * 2)
    }
}

/** Header card: lacquer, inner hairline and a flowing metal ribbon. */
class CardDrawable(private val c: Int, private val d: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(cv: Canvas) {
        val r = RectF(bounds); val w = r.width(); val h = r.height()
        val clip = Path().apply { addRoundRect(r, 26 * d, 26 * d, Path.Direction.CW) }
        cv.save(); cv.clipPath(clip)
        cv.drawColor(0x730A0A0C.toInt())
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, h, w * .5f, h * .4f, metal(c), null, Shader.TileMode.CLAMP)
        cv.drawPath(Path().apply {
            moveTo(0f, h * .68f); cubicTo(w * .14f, h * .70f, w * .12f, h * .96f, w * .36f, h); lineTo(0f, h); close()
        }, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * d
        cv.drawPath(Path().apply { moveTo(0f, h * .54f); cubicTo(w * .22f, h * .58f, w * .18f, h * .94f, w * .50f, h) }, p)
        cv.restore()
        r.inset(d, d); p.strokeWidth = 1.6f * d
        cv.drawRoundRect(r, 25 * d, 25 * d, p)
        p.shader = null
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Procedural black marble with metal veins (fixed seed, so it never changes). */
class MarbleDrawable(private val c: Int, private val d: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    override fun draw(cv: Canvas) {
        val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
        cv.drawColor(0xFF0B0B0D.toInt())
        val rnd = Random(7)
        repeat(9) { i ->
            val path = Path(); var x = rnd.nextFloat() * w; var y = h * i / 9f
            path.moveTo(x, y)
            repeat(14) {
                val nx = x + (rnd.nextFloat() - .35f) * w * .16f; val ny = y + (rnd.nextFloat() - .4f) * h * .07f
                path.quadTo(x + (rnd.nextFloat() - .5f) * 30 * d, y, nx, ny); x = nx; y = ny
            }
            p.strokeWidth = (18 + rnd.nextInt(40)) * d; p.color = Color.argb(12, 255, 255, 255); cv.drawPath(path, p)
            p.strokeWidth = (if (i % 3 == 0) 1.6f else .6f) * d; p.color = c; p.alpha = if (i % 3 == 0) 150 else 75
            cv.drawPath(path, p)
        }
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
}
