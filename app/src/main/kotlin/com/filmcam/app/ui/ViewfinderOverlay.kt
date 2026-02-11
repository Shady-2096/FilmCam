package com.filmcam.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

class ViewfinderOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var showGrid: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(80, 255, 255, 255)
        strokeWidth = 1f
        style = Paint.Style.STROKE
    }

    private val focusIndicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFB300")
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }

    var focusX: Float = 0.5f
    var focusY: Float = 0.5f
    var showFocusIndicator: Boolean = false

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (showGrid) {
            drawRuleOfThirds(canvas)
        }

        if (showFocusIndicator) {
            drawFocusIndicator(canvas)
        }
    }

    private fun drawRuleOfThirds(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()

        // Vertical lines
        canvas.drawLine(w / 3f, 0f, w / 3f, h, gridPaint)
        canvas.drawLine(2f * w / 3f, 0f, 2f * w / 3f, h, gridPaint)

        // Horizontal lines
        canvas.drawLine(0f, h / 3f, w, h / 3f, gridPaint)
        canvas.drawLine(0f, 2f * h / 3f, w, 2f * h / 3f, gridPaint)
    }

    private fun drawFocusIndicator(canvas: Canvas) {
        val cx = focusX * width
        val cy = focusY * height
        val size = 60f

        canvas.drawRect(cx - size, cy - size, cx + size, cy + size, focusIndicatorPaint)
    }

    fun showFocusAt(x: Float, y: Float) {
        focusX = x / width
        focusY = y / height
        showFocusIndicator = true
        invalidate()

        postDelayed({
            showFocusIndicator = false
            invalidate()
        }, 1500)
    }
}
