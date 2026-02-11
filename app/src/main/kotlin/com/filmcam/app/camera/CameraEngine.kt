package com.filmcam.app.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.core.content.ContextCompat

class CameraEngine(private val context: Context) {

    companion object {
        private const val TAG = "CameraEngine"
    }

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewRequestBuilder: CaptureRequest.Builder? = null

    private val handlerThread = HandlerThread("CameraBackground").also { it.start() }
    private val backgroundHandler = Handler(handlerThread.looper)

    // Manual control values
    var iso: Int = 200
    var shutterSpeedNs: Long = 8_000_000L
    var focusDistance: Float = 0f
    var exposureCompensation: Int = 0
    var autoExposure: Boolean = true
    var autoFocus: Boolean = true

    var currentCameraId: String? = null
        private set

    private var previewSurface: Surface? = null
    private var imageReaderSurface: Surface? = null

    // Physical camera support
    private var currentPhysicalCameraId: String? = null
    private var currentLogicalCameraId: String? = null

    // Zoom support
    private var sensorArraySize: Rect? = null
    private var currentZoomFactor: Float = 1.0f
    var maxDigitalZoom: Float = 1.0f
        private set

    fun openCamera(
        lensInfo: LensInfo,
        surfaceTexture: SurfaceTexture,
        previewSize: Size,
        imageReader: ImageReader? = null
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Camera permission not granted")
            return
        }

        // Determine which camera to actually open
        val cameraToOpen: String
        if (lensInfo.physicalCameraId != null && lensInfo.logicalCameraId != null) {
            // Physical camera behind a logical camera - open the logical one
            cameraToOpen = lensInfo.logicalCameraId
            currentPhysicalCameraId = lensInfo.physicalCameraId
            currentLogicalCameraId = lensInfo.logicalCameraId
        } else {
            // Standalone camera
            cameraToOpen = lensInfo.cameraId
            currentPhysicalCameraId = null
            currentLogicalCameraId = null
        }

        currentCameraId = lensInfo.cameraId
        surfaceTexture.setDefaultBufferSize(previewSize.width, previewSize.height)
        previewSurface = Surface(surfaceTexture)
        imageReaderSurface = imageReader?.surface

        // Read sensor info for zoom from the camera we're actually opening
        val characteristics = cameraManager.getCameraCharacteristics(cameraToOpen)
        sensorArraySize = characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        maxDigitalZoom = characteristics.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1.0f
        currentZoomFactor = 1.0f

        Log.d(TAG, "Opening camera: open=$cameraToOpen, physical=$currentPhysicalCameraId, maxZoom=$maxDigitalZoom")

        try {
            cameraManager.openCamera(cameraToOpen, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    createPreviewSession()
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    cameraDevice = null
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    cameraDevice = null
                    Log.e(TAG, "Camera error: $error")
                }
            }, backgroundHandler)
        } catch (e: CameraAccessException) {
            Log.e(TAG, "Failed to open camera", e)
        }
    }

    // Legacy overload for standalone cameras
    fun openCamera(
        cameraId: String,
        surfaceTexture: SurfaceTexture,
        previewSize: Size,
        imageReader: ImageReader? = null
    ) {
        openCamera(
            LensInfo(cameraId, null, null, 0f, "", ""),
            surfaceTexture, previewSize, imageReader
        )
    }

    private fun createPreviewSession() {
        val camera = cameraDevice ?: return
        val surface = previewSurface ?: return

        try {
            previewRequestBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(surface)
                applyManualControls(this)
                applyZoom(this)
            }

            val outputSurfaces = mutableListOf(surface)
            imageReaderSurface?.let { outputSurfaces.add(it) }

            // Use physical camera ID if available (API 28+)
            val physicalId = currentPhysicalCameraId
            if (physicalId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val previewConfig = OutputConfiguration(surface).apply {
                    setPhysicalCameraId(physicalId)
                }
                val configs = mutableListOf(previewConfig)
                imageReaderSurface?.let { irSurface ->
                    configs.add(OutputConfiguration(irSurface).apply {
                        setPhysicalCameraId(physicalId)
                    })
                }

                val sessionConfig = SessionConfiguration(
                    SessionConfiguration.SESSION_REGULAR,
                    configs,
                    context.mainExecutor,
                    object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            captureSession = session
                            updatePreview()
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            Log.e(TAG, "Failed to configure capture session (physical camera)")
                            // Fallback: try without physical camera ID
                            currentPhysicalCameraId = null
                            createPreviewSessionLegacy(camera, outputSurfaces)
                        }
                    }
                )
                camera.createCaptureSession(sessionConfig)
            } else {
                createPreviewSessionLegacy(camera, outputSurfaces)
            }
        } catch (e: CameraAccessException) {
            Log.e(TAG, "Failed to create preview session", e)
        }
    }

    private fun createPreviewSessionLegacy(camera: CameraDevice, outputSurfaces: List<Surface>) {
        camera.createCaptureSession(
            outputSurfaces,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    updatePreview()
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    Log.e(TAG, "Failed to configure capture session")
                }
            },
            backgroundHandler
        )
    }

    private fun applyManualControls(builder: CaptureRequest.Builder) {
        if (autoExposure) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, exposureCompensation)
        } else {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, iso)
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, shutterSpeedNs)
        }

        if (autoFocus) {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
        } else {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, focusDistance)
        }
    }

    private fun applyZoom(builder: CaptureRequest.Builder) {
        if (currentZoomFactor <= 1.0f) return

        // Prefer CONTROL_ZOOM_RATIO on API 30+ (handles lens switching in HAL)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, currentZoomFactor)
                return
            } catch (e: Exception) {
                Log.w(TAG, "CONTROL_ZOOM_RATIO not supported, falling back to crop region")
            }
        }

        // Fallback: SCALER_CROP_REGION
        val sensor = sensorArraySize ?: return
        val zoomClamped = currentZoomFactor.coerceIn(1.0f, maxDigitalZoom)
        val cropWidth = (sensor.width() / zoomClamped).toInt()
        val cropHeight = (sensor.height() / zoomClamped).toInt()
        val cropLeft = (sensor.width() - cropWidth) / 2
        val cropTop = (sensor.height() - cropHeight) / 2

        builder.set(CaptureRequest.SCALER_CROP_REGION,
            Rect(cropLeft, cropTop, cropLeft + cropWidth, cropTop + cropHeight))
    }

    fun setZoom(factor: Float) {
        currentZoomFactor = factor.coerceIn(1.0f, maxDigitalZoom)
        updatePreview()
    }

    fun getZoom(): Float = currentZoomFactor

    fun updatePreview() {
        val builder = previewRequestBuilder ?: return
        val session = captureSession ?: return

        applyManualControls(builder)
        applyZoom(builder)

        try {
            session.setRepeatingRequest(builder.build(), null, backgroundHandler)
        } catch (e: CameraAccessException) {
            Log.e(TAG, "Failed to update preview", e)
        }
    }

    fun captureStillPicture(captureEngine: CaptureEngine) {
        val session = captureSession ?: return
        val camera = cameraDevice ?: return

        val cid = currentCameraId
        if (cid != null) {
            captureEngine.sensorOrientation = getSensorOrientation(cid)
        }

        captureEngine.captureStillPicture(session, camera)
    }

    fun getSensorOrientation(cameraId: String): Int {
        return try {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get sensor orientation", e)
            0
        }
    }

    fun applyISO(value: Int) {
        iso = value
        autoExposure = false
        updatePreview()
    }

    fun applyShutterSpeed(nanoseconds: Long) {
        shutterSpeedNs = nanoseconds
        autoExposure = false
        updatePreview()
    }

    fun applyEV(compensation: Int) {
        exposureCompensation = compensation
        autoExposure = true
        updatePreview()
    }

    fun applyManualFocus(diopters: Float) {
        focusDistance = diopters
        autoFocus = false
        updatePreview()
    }

    fun applyAutoFocus() {
        autoFocus = true
        updatePreview()
    }

    fun getPreviewSize(cameraId: String): Size {
        val characteristics = cameraManager.getCameraCharacteristics(cameraId)
        val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(SurfaceTexture::class.java) ?: return Size(1920, 1080)

        return sizes.filter { it.width.toFloat() / it.height.toFloat() in 1.7f..1.8f }
            .filter { it.width <= 1920 }
            .maxByOrNull { it.width * it.height }
            ?: sizes.first()
    }

    fun getPreviewSize(lensInfo: LensInfo): Size {
        // For physical cameras, get sizes from the logical camera
        val cameraId = lensInfo.logicalCameraId ?: lensInfo.cameraId
        return getPreviewSize(cameraId)
    }

    fun getCaptureSize(cameraId: String): Size {
        val characteristics = cameraManager.getCameraCharacteristics(cameraId)
        val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(ImageFormat.JPEG) ?: return Size(4000, 3000)

        return sizes.maxByOrNull { it.width * it.height } ?: sizes.first()
    }

    fun getCaptureSize(lensInfo: LensInfo): Size {
        val cameraId = lensInfo.logicalCameraId ?: lensInfo.cameraId
        return getCaptureSize(cameraId)
    }

    fun close() {
        try {
            captureSession?.close()
            cameraDevice?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing camera", e)
        }
        captureSession = null
        cameraDevice = null
        previewSurface = null
        imageReaderSurface = null
        currentZoomFactor = 1.0f
    }

    fun release() {
        close()
        handlerThread.quitSafely()
    }
}
