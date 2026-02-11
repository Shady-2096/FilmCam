package com.filmcam.app.recipe

import android.content.Context
import android.content.SharedPreferences

class RecipeManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("filmcam_recipes", Context.MODE_PRIVATE)

    var currentRecipeIndex: Int
        get() = prefs.getInt("current_recipe_index", 0)
        set(value) = prefs.edit().putInt("current_recipe_index", value).apply()

    val currentRecipe: Recipe
        get() = RecipePresets.getByIndex(currentRecipeIndex)

    fun nextRecipe(): Recipe {
        currentRecipeIndex = (currentRecipeIndex + 1) % RecipePresets.presets.size
        return currentRecipe
    }

    fun previousRecipe(): Recipe {
        val size = RecipePresets.presets.size
        currentRecipeIndex = (currentRecipeIndex - 1 + size) % size
        return currentRecipe
    }

    fun setRecipe(index: Int): Recipe {
        currentRecipeIndex = index
        return currentRecipe
    }
}
