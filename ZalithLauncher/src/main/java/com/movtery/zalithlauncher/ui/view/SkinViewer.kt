package com.movtery.zalithlauncher.ui.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * A player model that can be turned by dragging.
 * Every box face is a textured parallelogram, drawn back to front.
 */
class SkinViewer @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private class Face(val texture: Bitmap, val corners: Array<FloatArray>, val shade: Int)

    private val faces = mutableListOf<Face>()
    private var yaw = 0.4f
    private var pitch = 0.1f
    private var lastX = 0f
    private var lastY = 0f
    private val paint = Paint().apply { isFilterBitmap = false }
    private val matrix = Matrix()

    fun setSkin(skin: Bitmap, cape: Bitmap?, slim: Boolean) {
        faces.clear()
        val scale = skin.width / 64f
        val modern = skin.height == skin.width
        val arm = if (slim) 3f else 4f

        // x to the viewer's right, y up, z towards the viewer
        box(skin, scale, 0, 0, 8f, 8f, 8f, -4f, 8f, -4f)
        box(skin, scale, 32, 0, 8f, 8f, 8f, -4f, 8f, -4f, 0.5f)
        box(skin, scale, 16, 16, 8f, 12f, 4f, -4f, -4f, -2f)
        box(skin, scale, 40, 16, arm, 12f, 4f, -4f - arm, -4f, -2f)
        box(skin, scale, 0, 16, 4f, 12f, 4f, -4f, -16f, -2f)
        if (modern) {
            box(skin, scale, 32, 48, arm, 12f, 4f, 4f, -4f, -2f)
            box(skin, scale, 16, 48, 4f, 12f, 4f, 0f, -16f, -2f)
            box(skin, scale, 16, 32, 8f, 12f, 4f, -4f, -4f, -2f, 0.25f)
            box(skin, scale, 40, 32, arm, 12f, 4f, -4f - arm, -4f, -2f, 0.25f)
            box(skin, scale, 48, 48, arm, 12f, 4f, 4f, -4f, -2f, 0.25f)
            box(skin, scale, 0, 32, 4f, 12f, 4f, -4f, -16f, -2f, 0.25f)
            box(skin, scale, 0, 48, 4f, 12f, 4f, 0f, -16f, -2f, 0.25f)
        } else {
            // Old skins reuse the right limbs on the left
            box(skin, scale, 40, 16, arm, 12f, 4f, 4f, -4f, -2f)
            box(skin, scale, 0, 16, 4f, 12f, 4f, 0f, -16f, -2f)
        }
        cape?.let {
            // The cape's outer side faces backwards
            box(it, it.width / 64f, 0, 0, 10f, 16f, 1f, -5f, -8f, -3.6f, swapFrontBack = true)
        }
        invalidate()
    }

    private fun box(
        texture: Bitmap, scale: Float, u: Int, v: Int, w: Float, h: Float, d: Float,
        x: Float, y: Float, z: Float, inflate: Float = 0f, swapFrontBack: Boolean = false
    ) {
        val x0 = x - inflate
        val x1 = x + w + inflate
        val y0 = y - inflate
        val y1 = y + h + inflate
        val z0 = z - inflate
        val z1 = z + d + inflate
        fun face(fu: Float, fv: Float, fw: Float, fh: Float, shade: Int, vararg c: FloatArray) {
            val left = (fu * scale).toInt()
            val top = (fv * scale).toInt()
            val width = (fw * scale).toInt()
            val height = (fh * scale).toInt()
            if (width <= 0 || height <= 0 || left + width > texture.width || top + height > texture.height) return
            faces.add(Face(Bitmap.createBitmap(texture, left, top, width, height), arrayOf(*c), shade))
        }
        fun p(px: Float, py: Float, pz: Float) = floatArrayOf(px, py, pz)

        val frontU = u + d
        val backU = u + 2 * d + w
        face(if (swapFrontBack) backU else frontU, v + d, w, h, 0, p(x0, y1, z1), p(x1, y1, z1), p(x0, y0, z1))
        face(if (swapFrontBack) frontU else backU, v + d, w, h, 40, p(x1, y1, z0), p(x0, y1, z0), p(x1, y0, z0))
        face(u.toFloat(), v + d, d, h, 60, p(x0, y1, z0), p(x0, y1, z1), p(x0, y0, z0))
        face(u + d + w, v + d, d, h, 60, p(x1, y1, z1), p(x1, y1, z0), p(x1, y0, z1))
        face(u + d, v.toFloat(), w, d, 0, p(x0, y1, z0), p(x1, y1, z0), p(x0, y1, z1))
        face(u + d + w, v.toFloat(), w, d, 90, p(x0, y0, z1), p(x1, y0, z1), p(x0, y0, z0))
    }

    override fun onDraw(canvas: Canvas) {
        val unit = minOf(width / 22f, height / 36f)
        val cy = cos(yaw)
        val sy = sin(yaw)
        val cp = cos(pitch)
        val sp = sin(pitch)
        fun project(c: FloatArray): FloatArray {
            val x = c[0] * cy + c[2] * sy
            val z = -c[0] * sy + c[2] * cy
            val y = c[1] * cp - z * sp
            val depth = c[1] * sp + z * cp
            return floatArrayOf(width / 2f + x * unit, height / 2f - y * unit, depth)
        }

        faces.map { face -> face to face.corners.map { project(it) } }
            // Faces turned away from the viewer are skipped
            .filter { (_, p) -> (p[1][0] - p[0][0]) * (p[2][1] - p[0][1]) - (p[1][1] - p[0][1]) * (p[2][0] - p[0][0]) > 0 }
            .sortedBy { (_, p) -> p[1][2] + p[2][2] }
            .forEach { (face, p) ->
                val w = face.texture.width.toFloat()
                val h = face.texture.height.toFloat()
                matrix.setPolyToPoly(
                    floatArrayOf(0f, 0f, w, 0f, 0f, h), 0,
                    floatArrayOf(p[0][0], p[0][1], p[1][0], p[1][1], p[2][0], p[2][1]), 0, 3
                )
                paint.colorFilter = if (face.shade == 0) null
                else PorterDuffColorFilter(Color.argb(face.shade, 0, 0, 0), PorterDuff.Mode.SRC_ATOP)
                canvas.drawBitmap(face.texture, matrix, paint)
            }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_MOVE -> {
                yaw += (event.x - lastX) * 0.012f
                pitch = (pitch + (event.y - lastY) * 0.006f).coerceIn(-0.5f, 0.5f)
                invalidate()
            }
        }
        lastX = event.x
        lastY = event.y
        return true
    }
}
