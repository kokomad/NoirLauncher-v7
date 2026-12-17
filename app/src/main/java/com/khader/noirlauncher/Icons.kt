package com.khader.noirlauncher

import android.content.Context
import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import java.io.File

val ICON_SHAPES = listOf("الأصلي", "دائري", "مربع ناعم", "مربع", "سداسي", "ماسي")

fun customIconFile(c: Context, pkg: String) = File(c.filesDir, "icon_$pkg.png")

private fun shapePath(shape: Int, s: Float): Path = Path().apply {
    fun poly(vararg p: Float) {
        moveTo(p[0] * s, p[1] * s)
        for (i in 2 until p.size step 2) lineTo(p[i] * s, p[i + 1] * s)
        close()
    }
    when (shape) {
        1 -> addCircle(s / 2, s / 2, s / 2, Path.Direction.CW)
        2 -> addRoundRect(0f, 0f, s, s, s * .3f, s * .3f, Path.Direction.CW)
        4 -> poly(.5f, 0f, .94f, .25f, .94f, .75f, .5f, 1f, .06f, .75f, .06f, .25f)
        5 -> poly(.5f, 0f, 1f, .5f, .5f, 1f, 0f, .5f)
        else -> addRoundRect(0f, 0f, s, s, s * .08f, s * .08f, Path.Direction.CW)
    }
}

/** The app's icon (or the chosen picture) cut to the user's shape, with optional frame. */
fun styledIcon(c: Context, pkg: String, original: Drawable, accent: Int): Drawable {
    val shape = Store.int("ic_shape", 0)
    val frame = Store.bool("ic_frame", false)
    val mono = Store.bool("ic_mono", false)
    val file = customIconFile(c, pkg)
    val custom = if (file.exists()) BitmapFactory.decodeFile(file.path) else null
    if (custom == null && shape == 0 && !frame && !mono) return original.constantState?.newDrawable() ?: original

    val size = 192
    val bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bm)
    val path = shapePath(if (shape == 0 && (custom != null || frame)) 2 else shape, size.toFloat())
    if (shape != 0 || custom != null || frame) cv.clipPath(path)
    fun draw(d: Drawable, extra: Int) {
        val copy = d.constantState?.newDrawable()?.mutate() ?: d
        copy.setBounds(-extra, -extra, size + extra, size + extra); copy.draw(cv)
    }
    when {
        custom != null -> {
            val side = minOf(custom.width, custom.height)
            val x = (custom.width - side) / 2; val y = (custom.height - side) / 2
            cv.drawBitmap(custom, Rect(x, y, x + side, y + side), Rect(0, 0, size, size), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        shape != 0 && original is AdaptiveIconDrawable -> listOfNotNull(original.background, original.foreground).forEach { draw(it, size / 4) }
        else -> draw(original, 0)
    }
    if (frame) cv.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 14f
        shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), metal(accent), null, Shader.TileMode.CLAMP)
    })
    return BitmapDrawable(c.resources, bm).apply {
        if (mono) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
            setSaturation(0f)
            postConcat(ColorMatrix().apply { setScale(Color.red(accent) / 200f, Color.green(accent) / 200f, Color.blue(accent) / 200f, 1f) })
        })
    }
}
