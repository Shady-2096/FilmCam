package com.filmcam.app.ui

import android.content.Context
import android.util.AttributeSet
import com.filmcam.app.recipe.RecipePresets

class FilmDialView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : DialView(context, attrs, defStyleAttr) {

    init {
        labels = RecipePresets.presetNames
    }

    val selectedRecipeName: String
        get() = RecipePresets.presetNames.getOrElse(currentPosition) { "Unknown" }
}
