package com.khader.noirlauncher

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View

/** The view leans towards the finger and springs back, without consuming clicks. */
@SuppressLint("ClickableViewAccessibility")
fun View.tilt3d() {
    val k = floatArrayOf(0f, 1f, 1.6f)[Store.int("d3", 1)]
    cameraDistance = 8000 * resources.displayMetrics.density
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val x = (e.x / v.width - .5f).coerceIn(-.5f, .5f)
                val y = (e.y / v.height - .5f).coerceIn(-.5f, .5f)
                v.animate().rotationY(x * 30 * k).rotationX(-y * 30 * k).scaleX(.93f).scaleY(.93f).setStartDelay(0).setDuration(80).start()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().rotationX(0f).rotationY(0f).scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(220).start()
        }
        false
    }
}
