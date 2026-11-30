package com.cocwar.next.core.platform.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View
import com.cocwar.next.R

/** 悬浮球本体：品牌绿渐变、细环与简化战报图标；按压时缩放。 */
internal class FloatingBallView(context: Context, private val sizePx: Int) : View(context) {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, sizePx.toFloat(), sizePx.toFloat(),
            intArrayOf(0xFF4C8068.toInt(), 0xFF244B3D.toInt()),
            null, Shader.TileMode.CLAMP,
        )
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = sizePx * 0.018f
        color = 0x55FFFFFF
    }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = sizePx * 0.065f
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
    }

    init {
        contentDescription = context.getString(R.string.floating_ball_description)
    }

    override fun onDraw(canvas: Canvas) {
        val s = width.toFloat()
        val cx = s / 2f
        val cy = s / 2f
        canvas.save()
        val scale = if (isPressed) 0.94f else 1f
        canvas.scale(scale, scale, cx, cy)
        val radius = s * 0.46f
        canvas.drawCircle(cx, cy, radius, fill)
        canvas.drawCircle(cx, cy, radius, ring)
        val left = cx - s * 0.16f
        val right = cx + s * 0.16f
        val top = cy - s * 0.18f
        val bottom = cy + s * 0.18f
        val path = Path().apply {
            moveTo(left, top + s * 0.05f)
            lineTo(right, top)
            lineTo(right, bottom - s * 0.05f)
            lineTo(left, bottom)
            close()
        }
        canvas.drawPath(path, glyph)
        canvas.drawLine(cx - s * 0.09f, cy - s * 0.045f, cx + s * 0.09f, cy - s * 0.045f, glyph)
        canvas.drawLine(cx - s * 0.09f, cy + s * 0.025f, cx + s * 0.07f, cy + s * 0.025f, glyph)
        canvas.restore()
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        invalidate()
    }
}
