package com.filmcam.app.ui

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.filmcam.app.util.HapticHelper
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

open class DialView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // Dial configuration
    var labels: List<String> = emptyList()
        set(value) {
            field = value
            detentCount = value.size
            invalidate()
        }

    var detentCount: Int = 10
        private set

    var currentPosition: Int = 0
        set(value) {
            val old = field
            field = value.coerceIn(0, (detentCount - 1).coerceAtLeast(0))
            if (old != field) {
                onDialChanged?.invoke(field)
                hapticHelper?.tick()
                invalidate()
            }
        }

    var onDialChanged: ((Int) -> Unit)? = null

    private var hapticHelper: HapticHelper? = null

    // Drawing
    private val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 28f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }
    private val indicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFB300")  // Amber accent
        strokeWidth = 4f
        style = Paint.Style.STROKE
    }
    private val selectedLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFB300")
        textSize = 32f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }

    private var centerX = 0f
    private var centerY = 0f
    private var radius = 0f
    private var lastAngle = 0f
    private var isDragging = false

    // Metallic gradient for the dial body
    private var dialGradient: Shader? = null

    fun init(haptic: HapticHelper) {
        hapticHelper = haptic
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        centerX = w / 2f
        centerY = h / 2f
        radius = min(w, h) / 2f - 16f

        // Brushed metal gradient
        dialGradient = LinearGradient(
            0f, centerY - radius, 0f, centerY + radius,
            intArrayOf(
                Color.parseColor("#FF808080"),
                Color.parseColor("#FFC0C0C0"),
                Color.parseColor("#FF909090"),
                Color.parseColor("#FFD0D0D0"),
                Color.parseColor("#FF707070")
            ),
            floatArrayOf(0f, 0.3f, 0.5f, 0.7f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Draw dial body with metallic gradient
        dialPaint.shader = dialGradient
        dialPaint.style = Paint.Style.FILL
        canvas.drawCircle(centerX, centerY, radius, dialPaint)

        // Draw border ring
        dialPaint.shader = null
        dialPaint.style = Paint.Style.STROKE
        dialPaint.strokeWidth = 3f
        dialPaint.color = Color.parseColor("#FF404040")
        canvas.drawCircle(centerX, centerY, radius, dialPaint)

        // Draw inner shadow circle
        dialPaint.color = Color.parseColor("#FF505050")
        dialPaint.strokeWidth = 1f
        canvas.drawCircle(centerX, centerY, radius - 8f, dialPaint)

        if (detentCount == 0) return

        // Draw tick marks and labels
        val angleStep = 360f / detentCount
        val tickRadius = radius - 12f
        val labelRadius = radius - 40f

        for (i in 0 until detentCount) {
            val angle = Math.toRadians((i * angleStep - 90.0))  // Start from top
            val isSelected = i == currentPosition

            // Tick mark
            val tickInner = tickRadius - if (isSelected) 20f else 14f
            val tickOuter = tickRadius
            val paint = if (isSelected) indicatorPaint else tickPaint

            canvas.drawLine(
                centerX + (tickInner * cos(angle)).toFloat(),
                centerY + (tickInner * sin(angle)).toFloat(),
                centerX + (tickOuter * cos(angle)).toFloat(),
                centerY + (tickOuter * sin(angle)).toFloat(),
                paint
            )

            // Label
            if (labels.isNotEmpty() && i < labels.size) {
                val lx = centerX + (labelRadius * cos(angle)).toFloat()
                val ly = centerY + (labelRadius * sin(angle)).toFloat()

                canvas.save()
                canvas.translate(lx, ly)
                canvas.rotate((i * angleStep).toFloat())

                val p = if (isSelected) selectedLabelPaint else labelPaint
                canvas.drawText(labels[i], 0f, p.textSize / 3f, p)
                canvas.restore()
            }
        }

        // Draw center knob
        dialPaint.style = Paint.Style.FILL
        dialPaint.shader = RadialGradient(
            centerX, centerY, radius * 0.25f,
            Color.parseColor("#FF909090"),
            Color.parseColor("#FF606060"),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(centerX, centerY, radius * 0.2f, dialPaint)
        dialPaint.shader = null

        // Draw indicator dot at current position
        val indicatorAngle = Math.toRadians((currentPosition * angleStep - 90.0))
        val dotRadius = radius - 6f
        indicatorPaint.style = Paint.Style.FILL
        canvas.drawCircle(
            centerX + (dotRadius * cos(indicatorAngle)).toFloat(),
            centerY + (dotRadius * sin(indicatorAngle)).toFloat(),
            5f,
            indicatorPaint
        )
        indicatorPaint.style = Paint.Style.STROKE
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (detentCount == 0) return false

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                lastAngle = getAngle(event.x, event.y)
                isDragging = true
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isDragging) {
                    val angle = getAngle(event.x, event.y)
                    val delta = angleDelta(lastAngle, angle)
                    val angleStep = 360f / detentCount

                    if (Math.abs(delta) > angleStep / 2) {
                        val steps = (delta / angleStep).toInt()
                        if (steps != 0) {
                            currentPosition = (currentPosition + steps + detentCount) % detentCount
                            lastAngle = angle
                        }
                    }
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun getAngle(x: Float, y: Float): Float {
        val dx = x - centerX
        val dy = y - centerY
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }

    private fun angleDelta(from: Float, to: Float): Float {
        var delta = to - from
        while (delta > 180) delta -= 360
        while (delta < -180) delta += 360
        return delta
    }
}
