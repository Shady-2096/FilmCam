package com.filmcam.app.processing

import android.content.Context
import android.graphics.*
import android.util.Log
import com.filmcam.app.recipe.Recipe
import java.io.ByteArrayOutputStream
import kotlin.math.*

class PhotoProcessor(private val context: Context) {

    companion object {
        private const val TAG = "PhotoProcessor"
        private const val LUT_SIZE = 64
        private const val TILE_COUNT = 8
        private const val TOTAL_SIZE = LUT_SIZE * TILE_COUNT // 512
    }

    private var currentLutBitmap: Bitmap? = null
    private var currentRecipe: Recipe? = null

    fun setRecipe(recipe: Recipe) {
        currentRecipe = recipe
        try {
            val inputStream = context.assets.open("luts/${recipe.filmSimulation}.png")
            currentLutBitmap?.recycle()
            currentLutBitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
        } catch (e: Exception) {
            Log.w(TAG, "No LUT found for ${recipe.filmSimulation}, using no LUT")
            currentLutBitmap?.recycle()
            currentLutBitmap = null
        }
    }

    fun processPhoto(jpegBytes: ByteArray, rotationDegrees: Int): ByteArray {
        var bitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
            ?: return jpegBytes

        // Rotate if needed
        if (rotationDegrees != 0) {
            val matrix = Matrix()
            matrix.postRotate(rotationDegrees.toFloat())
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            bitmap = rotated
        }

        // Apply recipe effects
        val recipe = currentRecipe
        if (recipe != null) {
            bitmap = applyRecipe(bitmap, recipe)
        }

        // Re-encode to JPEG
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)
        bitmap.recycle()
        return output.toByteArray()
    }

    private fun applyRecipe(source: Bitmap, recipe: Recipe): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val lutPixels = loadLutPixels()

        val wbShift = recipe.wbShiftVec
        val shiftScale = 0.02f
        val highlights = recipe.highlightToneFloat
        val shadows = recipe.shadowToneFloat
        val highlightStr = highlights * 0.1f
        val shadowStr = shadows * 0.1f
        val sat = recipe.saturationMultiplier
        val clarityVal = recipe.clarityFloat
        val grainStr = recipe.grainStrength

        for (i in pixels.indices) {
            val pixel = pixels[i]
            var r = Color.red(pixel) / 255f
            var g = Color.green(pixel) / 255f
            var b = Color.blue(pixel) / 255f

            // White balance shift
            if (wbShift[0] != 0f || wbShift[1] != 0f) {
                r += wbShift[0] * shiftScale
                b -= wbShift[0] * shiftScale
                r += wbShift[1] * shiftScale * 0.5f
                g += wbShift[1] * shiftScale * 0.5f
                b -= wbShift[1] * shiftScale
                r = r.coerceIn(0f, 1f)
                g = g.coerceIn(0f, 1f)
                b = b.coerceIn(0f, 1f)
            }

            // LUT lookup (film simulation)
            if (lutPixels != null) {
                val lut = lutLookup(r, g, b, lutPixels)
                r = lut[0]; g = lut[1]; b = lut[2]
            }

            // Tone curve
            if (shadowStr != 0f || highlightStr != 0f) {
                r = (r + shadowStr * (1f - r) * (1f - r) + highlightStr * r * r).coerceIn(0f, 1f)
                g = (g + shadowStr * (1f - g) * (1f - g) + highlightStr * g * g).coerceIn(0f, 1f)
                b = (b + shadowStr * (1f - b) * (1f - b) + highlightStr * b * b).coerceIn(0f, 1f)
            }

            // Saturation
            if (sat != 1f) {
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                r = (lum + sat * (r - lum)).coerceIn(0f, 1f)
                g = (lum + sat * (g - lum)).coerceIn(0f, 1f)
                b = (lum + sat * (b - lum)).coerceIn(0f, 1f)
            }

            // Clarity
            if (abs(clarityVal) > 0.01f) {
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val midtone = smoothstep(0f, 0.5f, lum) * smoothstep(1f, 0.5f, lum)
                r = (r + clarityVal * 0.2f * midtone * (r - lum)).coerceIn(0f, 1f)
                g = (g + clarityVal * 0.2f * midtone * (g - lum)).coerceIn(0f, 1f)
                b = (b + clarityVal * 0.2f * midtone * (b - lum)).coerceIn(0f, 1f)
            }

            // Film grain
            if (grainStr > 0f) {
                val grain = (Math.random().toFloat() - 0.5f) * grainStr * 0.15f
                r = (r + grain).coerceIn(0f, 1f)
                g = (g + grain).coerceIn(0f, 1f)
                b = (b + grain).coerceIn(0f, 1f)
            }

            pixels[i] = Color.rgb((r * 255f + 0.5f).toInt().coerceIn(0, 255),
                                  (g * 255f + 0.5f).toInt().coerceIn(0, 255),
                                  (b * 255f + 0.5f).toInt().coerceIn(0, 255))
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, width, 0, 0, width, height)
        source.recycle()
        return result
    }

    private fun loadLutPixels(): IntArray? {
        val lut = currentLutBitmap ?: return null
        val pixels = IntArray(lut.width * lut.height)
        lut.getPixels(pixels, 0, lut.width, 0, 0, lut.width, lut.height)
        return pixels
    }

    private fun lutLookup(r: Float, g: Float, b: Float, lutPixels: IntArray): FloatArray {
        val lutSizeF = LUT_SIZE.toFloat()

        val blueIndex = b * (lutSizeF - 1f)
        val blueLow = floor(blueIndex).toInt().coerceIn(0, LUT_SIZE - 1)
        val blueHigh = ceil(blueIndex).toInt().coerceIn(0, LUT_SIZE - 1)
        val blueFrac = blueIndex - blueLow

        val rIndex = (r * (lutSizeF - 1f)).toInt().coerceIn(0, LUT_SIZE - 1)
        val gIndex = (g * (lutSizeF - 1f)).toInt().coerceIn(0, LUT_SIZE - 1)

        // Sample low blue tile
        val tileXLow = blueLow % TILE_COUNT
        val tileYLow = blueLow / TILE_COUNT
        val pxLow = tileXLow * LUT_SIZE + rIndex
        val pyLow = tileYLow * LUT_SIZE + gIndex
        val pixelLow = lutPixels[pyLow * TOTAL_SIZE + pxLow]

        // Sample high blue tile
        val tileXHigh = blueHigh % TILE_COUNT
        val tileYHigh = blueHigh / TILE_COUNT
        val pxHigh = tileXHigh * LUT_SIZE + rIndex
        val pyHigh = tileYHigh * LUT_SIZE + gIndex
        val pixelHigh = lutPixels[pyHigh * TOTAL_SIZE + pxHigh]

        // Interpolate
        val rLow = Color.red(pixelLow) / 255f
        val gLow = Color.green(pixelLow) / 255f
        val bLow = Color.blue(pixelLow) / 255f
        val rHigh = Color.red(pixelHigh) / 255f
        val gHigh = Color.green(pixelHigh) / 255f
        val bHigh = Color.blue(pixelHigh) / 255f

        return floatArrayOf(
            rLow + blueFrac * (rHigh - rLow),
            gLow + blueFrac * (gHigh - gLow),
            bLow + blueFrac * (bHigh - bLow)
        )
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun release() {
        currentLutBitmap?.recycle()
        currentLutBitmap = null
    }
}
