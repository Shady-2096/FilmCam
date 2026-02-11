package com.filmcam.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.filmcam.app.camera.LensInfo

class LensSwitcherView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val buttons = mutableListOf<TextView>()
    private var selectedIndex = 0
    var onLensSelected: ((LensInfo) -> Unit)? = null
    private var lenses: List<LensInfo> = emptyList()

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(6), dp(8), dp(6))
    }

    fun setLenses(lensInfos: List<LensInfo>, defaultIndex: Int = 0) {
        lenses = lensInfos
        removeAllViews()
        buttons.clear()

        lensInfos.forEachIndexed { index, lens ->
            val btn = TextView(context).apply {
                text = lens.multiplier
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                minWidth = dp(48)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener {
                    selectLens(index)
                    onLensSelected?.invoke(lens)
                }
            }
            buttons.add(btn)

            val params = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
            addView(btn, params)
        }

        selectLens(defaultIndex)
    }

    fun selectLens(index: Int) {
        selectedIndex = index
        buttons.forEachIndexed { i, btn ->
            if (i == index) {
                btn.setTextColor(Color.WHITE)
                val bg = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#44FFFFFF"))
                }
                btn.background = bg
            } else {
                btn.setTextColor(Color.parseColor("#FF808080"))
                btn.background = null
            }
        }
    }

    fun updateZoomLabel(effectiveZoom: Float) {
        // Update the label of the currently selected button to show zoom level
        if (selectedIndex < buttons.size) {
            val label = if (effectiveZoom == effectiveZoom.toInt().toFloat() && effectiveZoom >= 1f) {
                "${effectiveZoom.toInt()}x"
            } else {
                "${"%.1f".format(effectiveZoom)}x"
            }
            buttons[selectedIndex].text = label
        }
    }

    fun resetLabels() {
        // Reset all buttons to their original lens labels
        lenses.forEachIndexed { index, lens ->
            if (index < buttons.size) {
                buttons[index].text = lens.multiplier
            }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
        ).toInt()
    }
}
