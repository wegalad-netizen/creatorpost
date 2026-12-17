package com.creatorpost

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** Tiny line chart for follower history. */
class LineChartView(context: Context) : View(context) {

    private var points = FloatArray(0)

    fun setValues(values: List<Long>) {
        points = values.map { it.toFloat() }.toFloatArray()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (points.size < 2) return
        val min = points.min()
        val max = points.max()
        val range = (max - min).takeIf { it > 0f } ?: 1f
        val w = width.toFloat()
        val h = height.toFloat()
        val pad = 10f

        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 4f
            color = 0xFFFE2C55.toInt()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF25F4EE.toInt() }

        val path = Path()
        var lastX = pad
        var lastY = h / 2
        points.forEachIndexed { i, v ->
            val x = pad + i * (w - 2 * pad) / (points.size - 1)
            val y = h - pad - (v - min) / range * (h - 2 * pad)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            lastX = x
            lastY = y
        }
        canvas.drawPath(path, line)
        canvas.drawCircle(lastX, lastY, 6f, dot)
    }
}
