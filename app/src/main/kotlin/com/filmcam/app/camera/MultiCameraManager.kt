package com.filmcam.app.camera

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Log

data class LensInfo(
    val cameraId: String,
    val physicalCameraId: String?,  // non-null if this is a physical camera behind a logical one
    val logicalCameraId: String?,   // the logical camera ID if physicalCameraId is set
    val focalLength: Float,
    val label: String,
    val multiplier: String
)

class MultiCameraManager(context: Context) {

    companion object {
        private const val TAG = "MultiCameraManager"
    }

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val availableLenses: List<LensInfo>
    var debugInfo: String = ""
        private set

    init {
        availableLenses = detectLenses()
        Log.d(TAG, "Found ${availableLenses.size} rear lenses: ${availableLenses.map { "${it.label}(${it.cameraId}/${it.physicalCameraId})" }}")
    }

    private fun detectLenses(): List<LensInfo> {
        val lenses = mutableListOf<LensInfo>()
        val debugLines = mutableListOf<String>()

        debugLines.add("Camera IDs: ${cameraManager.cameraIdList.toList()}")

        for (cameraId in cameraManager.cameraIdList) {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            val facing = characteristics.get(CameraCharacteristics.LENS_FACING)

            if (facing != CameraCharacteristics.LENS_FACING_BACK) {
                debugLines.add("  $cameraId: front/external, skip")
                continue
            }

            val focalLengths = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val maxZoom = characteristics.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1.0f

            debugLines.add("  $cameraId: rear, focal=${focalLengths?.toList()}, maxZoom=$maxZoom")

            // Check if this is a logical multi-camera (API 28+)
            val physicalIds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                characteristics.physicalCameraIds
            } else {
                emptySet()
            }

            if (physicalIds.isNotEmpty()) {
                debugLines.add("  $cameraId: logical multi-camera, physicalIds=$physicalIds")

                for (physicalId in physicalIds) {
                    try {
                        val physChars = cameraManager.getCameraCharacteristics(physicalId)
                        val physFocals = physChars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)

                        debugLines.add("    physical $physicalId: focal=${physFocals?.toList()}")

                        if (physFocals == null || physFocals.isEmpty()) continue
                        val focal = physFocals[0]
                        val (label, multiplier) = classifyLens(focal)
                        lenses.add(LensInfo(
                            cameraId = physicalId,
                            physicalCameraId = physicalId,
                            logicalCameraId = cameraId,
                            focalLength = focal,
                            label = label,
                            multiplier = multiplier
                        ))
                    } catch (e: Exception) {
                        debugLines.add("    physical $physicalId: ERROR ${e.message}")
                    }
                }
            } else {
                // Standalone camera
                if (focalLengths == null || focalLengths.isEmpty()) continue
                val focal = focalLengths[0]
                val (label, multiplier) = classifyLens(focal)
                lenses.add(LensInfo(
                    cameraId = cameraId,
                    physicalCameraId = null,
                    logicalCameraId = null,
                    focalLength = focal,
                    label = label,
                    multiplier = multiplier
                ))
            }
        }

        // Deduplicate: if we found physical cameras, remove the logical camera entry
        // (which would have the main lens focal length)
        val hasPhysical = lenses.any { it.physicalCameraId != null }
        val result = if (hasPhysical) {
            lenses.filter { it.physicalCameraId != null }
        } else {
            lenses
        }

        // Sort by focal length (ultrawide → wide → tele)
        val sorted = result.sortedBy { it.focalLength }

        debugLines.add("Result: ${sorted.map { "${it.multiplier}=${it.label}(f=${it.focalLength},cam=${it.cameraId},phys=${it.physicalCameraId})" }}")
        debugInfo = debugLines.joinToString("\n")
        Log.d(TAG, debugInfo)

        return sorted
    }

    private fun classifyLens(focalLength: Float): Pair<String, String> {
        return when {
            focalLength < 3.0f -> "15mm UW" to "0.6x"
            focalLength < 8.0f -> "23mm" to "1x"
            focalLength < 15.0f -> "50mm" to "2x"
            else -> "70mm" to "3x"
        }
    }

    fun getDefaultCamera(): LensInfo? {
        return availableLenses.find { it.multiplier == "1x" }
            ?: availableLenses.firstOrNull()
    }

    fun getLensById(cameraId: String): LensInfo? {
        return availableLenses.find { it.cameraId == cameraId }
    }

    fun getLensByMultiplier(multiplier: String): LensInfo? {
        return availableLenses.find { it.multiplier == multiplier }
    }

    fun getMainCamera(): LensInfo? = getLensByMultiplier("1x")
    fun getTelephotoCamera(): LensInfo? = getLensByMultiplier("3x")
    fun getUltrawideCamera(): LensInfo? = getLensByMultiplier("0.6x")
}
