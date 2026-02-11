package com.filmcam.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class ControlBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val isoLabel: TextView
    private val ssLabel: TextView
    private val wbLabel: TextView
    private val evLabel: TextView

    var onIsoClick: (() -> Unit)? = null
    var onShutterSpeedClick: (() -> Unit)? = null
    var onWbClick: (() -> Unit)? = null
    var onEvClick: (() -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        setBackgroundColor(Color.parseColor("#990D0D0D"))
        val pad = dp(8)
        setPadding(pad, dp(10), pad, dp(10))

        isoLabel = createLabel("ISO AUTO")
        ssLabel = createLabel("SS AUTO")
        wbLabel = createLabel("WB AUTO")
        evLabel = createLabel("EV 0")

        addDot()
        addView(isoLabel, createParams())
        addDot()
        addView(ssLabel, createParams())
        addDot()
        addView(wbLabel, createParams())
        addDot()
        addView(evLabel, createParams())
        addDot()

        isoLabel.setOnClickListener { onIsoClick?.invoke() }
        ssLabel.setOnClickListener { onShutterSpeedClick?.invoke() }
        wbLabel.setOnClickListener { onWbClick?.invoke() }
        evLabel.setOnClickListener { onEvClick?.invoke() }
    }

    private fun createLabel(text: String): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(Color.parseColor("#FFCCCCCC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            letterSpacing = 0.05f
        }
    }

    private fun addDot() {
        val dot = TextView(context).apply {
            text = "\u00B7"
            setTextColor(Color.parseColor("#FF555555"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            setPadding(dp(2), 0, dp(2), 0)
        }
        addView(dot, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    private fun createParams(): LayoutParams {
        return LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
    }

    fun updateISO(iso: Int, isAuto: Boolean) {
        isoLabel.text = if (isAuto) "ISO AUTO" else "ISO $iso"
    }

    fun updateShutterSpeed(nanoseconds: Long, isAuto: Boolean) {
        if (isAuto) {
            ssLabel.text = "SS AUTO"
        } else {
            val fraction = 1_000_000_000L / nanoseconds
            ssLabel.text = "1/${fraction}s"
        }
    }

    fun updateWB(name: String) {
        wbLabel.text = "WB $name"
    }

    fun updateEV(value: Float) {
        val sign = if (value > 0) "+" else ""
        evLabel.text = "EV ${sign}${String.format("%.1f", value)}"
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
        ).toInt()
    }
}
