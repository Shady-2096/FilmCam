package com.filmcam.app.recipe

enum class GrainEffect(val strength: Float, val size: Float) {
    OFF(0f, 0f),
    WEAK_SMALL(0.3f, 0.5f),
    WEAK_LARGE(0.3f, 1.0f),
    STRONG_SMALL(0.7f, 0.5f),
    STRONG_LARGE(0.7f, 1.0f)
}

enum class Strength { OFF, WEAK, STRONG }

enum class WhiteBalance(val displayName: String) {
    AUTO("Auto"),
    DAYLIGHT("Daylight"),
    SHADE("Shade"),
    FLUORESCENT("Fluorescent"),
    TUNGSTEN("Tungsten"),
    UNDERWATER("Underwater"),
    CUSTOM("Custom")
}

data class Recipe(
    val id: String,
    val name: String,
    val filmSimulation: String,
    val grain: GrainEffect = GrainEffect.OFF,
    val colorChromeEffect: Strength = Strength.OFF,
    val colorChromeFXBlue: Strength = Strength.OFF,
    val whiteBalance: WhiteBalance = WhiteBalance.AUTO,
    val wbShiftRed: Int = 0,       // -9 to +9
    val wbShiftBlue: Int = 0,      // -9 to +9
    val dynamicRange: Int = 100,   // 100, 200, 400
    val highlightTone: Int = 0,    // -2 to +4
    val shadowTone: Int = 0,       // -2 to +4
    val color: Int = 0,            // -4 to +4 (saturation)
    val sharpness: Int = 0,        // -4 to +4
    val noiseReduction: Int = 0,   // -4 to +4
    val clarity: Int = 0,          // -5 to +5
    val exposureComp: Float = 0f   // -3.0 to +3.0 EV
) {
    // Convert recipe parameters to shader uniforms
    val grainStrength: Float get() = grain.strength
    val saturationMultiplier: Float get() = 1.0f + color * 0.125f  // maps -4..+4 to 0.5..1.5
    val highlightToneFloat: Float get() = highlightTone.toFloat()
    val shadowToneFloat: Float get() = shadowTone.toFloat()
    val clarityFloat: Float get() = clarity / 5.0f  // maps -5..+5 to -1..+1
    val wbShiftVec: FloatArray get() = floatArrayOf(wbShiftRed.toFloat(), wbShiftBlue.toFloat())
}
