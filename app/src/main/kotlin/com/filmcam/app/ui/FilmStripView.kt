package com.filmcam.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.filmcam.app.recipe.RecipePresets

class FilmStripView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : HorizontalScrollView(context, attrs, defStyleAttr) {

    private val container = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(8), dp(16), dp(8))
    }

    private val pills = mutableListOf<TextView>()
    private var selectedIndex = 0

    var onRecipeSelected: ((Int) -> Unit)? = null

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        addView(container)
        buildPills()
    }

    private fun buildPills() {
        container.removeAllViews()
        pills.clear()

        RecipePresets.presetNames.forEachIndexed { index, name ->
            val pill = TextView(context).apply {
                text = name
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(8), dp(16), dp(8))
                setOnClickListener {
                    select(index)
                    onRecipeSelected?.invoke(index)
                }
            }
            pills.add(pill)

            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
            container.addView(pill, params)
        }

        updateStyles()
    }

    fun select(index: Int) {
        selectedIndex = index
        updateStyles()
        scrollToSelected()
    }

    private fun updateStyles() {
        pills.forEachIndexed { i, pill ->
            if (i == selectedIndex) {
                pill.setTextColor(Color.parseColor("#FF0D0D0D"))
                val bg = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(Color.parseColor("#FFFFB300"))
                }
                pill.background = bg
            } else {
                pill.setTextColor(Color.parseColor("#FF808080"))
                pill.background = null
            }
        }
    }

    private fun scrollToSelected() {
        val pill = pills.getOrNull(selectedIndex) ?: return
        pill.post {
            val scrollX = pill.left - (width / 2) + (pill.width / 2)
            smoothScrollTo(scrollX.coerceAtLeast(0), 0)
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
        ).toInt()
    }
}
