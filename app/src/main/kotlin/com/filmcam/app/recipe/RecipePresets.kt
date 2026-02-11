package com.filmcam.app.recipe

object RecipePresets {
    val presets: List<Recipe> = listOf(
        Recipe(
            id = "classic_chrome",
            name = "Classic Chrome",
            filmSimulation = "classic_chrome",
            grain = GrainEffect.WEAK_SMALL,
            highlightTone = -1,
            shadowTone = 1,
            color = -2,
            sharpness = 0,
            clarity = 1,
            wbShiftRed = 2,
            wbShiftBlue = -3
        ),
        Recipe(
            id = "velvia",
            name = "Velvia",
            filmSimulation = "velvia",
            grain = GrainEffect.OFF,
            highlightTone = 1,
            shadowTone = 2,
            color = 4,
            sharpness = 2,
            clarity = 3,
            wbShiftRed = 1,
            wbShiftBlue = 0
        ),
        Recipe(
            id = "provia",
            name = "Provia",
            filmSimulation = "provia",
            grain = GrainEffect.OFF,
            highlightTone = 0,
            shadowTone = 0,
            color = 1,
            sharpness = 1,
            clarity = 0
        ),
        Recipe(
            id = "astia",
            name = "Astia",
            filmSimulation = "astia",
            grain = GrainEffect.OFF,
            highlightTone = -1,
            shadowTone = -1,
            color = 1,
            sharpness = -1,
            clarity = 0,
            wbShiftRed = 1,
            wbShiftBlue = 1
        ),
        Recipe(
            id = "acros",
            name = "Acros",
            filmSimulation = "acros",
            grain = GrainEffect.WEAK_SMALL,
            highlightTone = 1,
            shadowTone = 2,
            color = -4,  // B&W = minimum saturation
            sharpness = 1,
            clarity = 2
        ),
        Recipe(
            id = "classic_neg",
            name = "Classic Neg",
            filmSimulation = "classic_neg",
            grain = GrainEffect.WEAK_SMALL,
            highlightTone = 2,
            shadowTone = 2,
            color = -1,
            sharpness = 1,
            clarity = 2,
            wbShiftRed = 3,
            wbShiftBlue = -4
        ),
        Recipe(
            id = "eterna",
            name = "Eterna",
            filmSimulation = "eterna",
            grain = GrainEffect.OFF,
            highlightTone = -2,
            shadowTone = -1,
            color = -3,
            sharpness = 0,
            clarity = -1,
            wbShiftRed = 0,
            wbShiftBlue = 1
        ),
        Recipe(
            id = "nostalgic_neg",
            name = "Nostalgic Neg",
            filmSimulation = "nostalgic_neg",
            grain = GrainEffect.WEAK_LARGE,
            highlightTone = 0,
            shadowTone = 1,
            color = 0,
            sharpness = -1,
            clarity = -2,
            wbShiftRed = 5,
            wbShiftBlue = -2
        ),
        Recipe(
            id = "portra400",
            name = "Portra 400",
            filmSimulation = "portra400",
            grain = GrainEffect.WEAK_SMALL,
            highlightTone = -1,
            shadowTone = 0,
            color = -1,
            sharpness = 0,
            clarity = 0,
            wbShiftRed = 3,
            wbShiftBlue = 2
        ),
        Recipe(
            id = "kodachrome",
            name = "Kodachrome",
            filmSimulation = "kodachrome",
            grain = GrainEffect.WEAK_SMALL,
            highlightTone = 1,
            shadowTone = 1,
            color = 3,
            sharpness = 2,
            clarity = 2,
            wbShiftRed = 4,
            wbShiftBlue = -2
        )
    )

    fun getByIndex(index: Int): Recipe = presets[index % presets.size]

    fun getById(id: String): Recipe? = presets.find { it.id == id }

    val presetNames: List<String> = presets.map { it.name }
}
