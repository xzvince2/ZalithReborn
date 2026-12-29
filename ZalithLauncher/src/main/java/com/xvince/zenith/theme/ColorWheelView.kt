package com.xvince.zenith.theme

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Hue around the circle, saturation from the center out */
class ColorWheelView(context: Context) : View(context) {
    var onPick: ((hue: Float, saturation: Float) -> Unit)? = null
    private var hue = 0f
    private var saturation = 0f
    private val wheel = Paint(Paint.ANTI_ALIAS_FLAG)
    private val white = Paint(Paint.ANTI_ALIAS_FLAG)
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val radius get() = min(width, height) / 2f * 0.92f

    fun set(hue: Float, saturation: Float) {
        this.hue = hue
        this.saturation = saturation
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val colors = IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f % 360f, 1f, 1f)) }
        wheel.shader = SweepGradient(w / 2f, h / 2f, colors, null)
        white.shader = RadialGradient(w / 2f, h / 2f, radius.coerceAtLeast(1f), Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        canvas.drawCircle(x, y, radius, wheel)
        canvas.drawCircle(x, y, radius, white)
        val angle = Math.toRadians(hue.toDouble())
        val markerX = x + (cos(angle) * saturation * radius).toFloat()
        val markerY = y + (sin(angle) * saturation * radius).toFloat()
        val density = resources.displayMetrics.density
        marker.strokeWidth = 4 * density
        marker.color = Color.BLACK
        canvas.drawCircle(markerX, markerY, 9 * density, marker)
        marker.strokeWidth = 2 * density
        marker.color = Color.WHITE
        canvas.drawCircle(markerX, markerY, 9 * density, marker)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        val dx = event.x - width / 2f
        val dy = event.y - height / 2f
        hue = (Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 360f) % 360f
        saturation = (hypot(dx, dy) / radius).coerceIn(0f, 1f)
        invalidate()
        onPick?.invoke(hue, saturation)
        return true
    }
}
