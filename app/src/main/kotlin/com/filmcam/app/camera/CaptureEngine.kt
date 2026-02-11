package com.filmcam.app.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Size
import com.filmcam.app.processing.PhotoProcessor
import com.filmcam.app.util.StorageHelper

class CaptureEngine(private val context: Context) {

    companion object {
        private const val TAG = "CaptureEngine"
        private const val MAX_IMAGES = 2
    }

    private var imageReader: ImageReader? = null
    private val handlerThread = HandlerThread("CaptureThread").also { it.start() }
    private val backgroundHandler = Handler(handlerThread.looper)
    private val storageHelper = StorageHelper(context)

    var photoProcessor: PhotoProcessor? = null
    var sensorOrientation: Int = 0

    interface CaptureListener {
        fun onPhotoSaved(uri: String)
        fun onCaptureFailed(error: String)
    }

    var captureListener: CaptureListener? = null

    fun setupImageReader(size: Size): ImageReader {
        imageReader?.close()
        imageReader = ImageReader.newInstance(
            size.width, size.height,
            ImageFormat.JPEG, MAX_IMAGES
        ).apply {
            setOnImageAvailableListener({ reader ->
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val buffer = image.planes[0].buffer
                    var bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)

                    // Process through recipe + fix rotation
                    val processor = photoProcessor
                    if (processor != null) {
                        bytes = processor.processPhoto(bytes, sensorOrientation)
                    }

                    val uri = storageHelper.saveJpeg(bytes)
                    if (uri != null) {
                        captureListener?.onPhotoSaved(uri)
                    } else {
                        captureListener?.onCaptureFailed("Failed to save photo")
                    }
                } finally {
                    image.close()
                }
            }, backgroundHandler)
        }
        return imageReader!!
    }

    fun captureStillPicture(session: CameraCaptureSession, cameraDevice: CameraDevice) {
        val reader = imageReader ?: return

        try {
            val captureBuilder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(reader.surface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.JPEG_QUALITY, 95.toByte())
            }

            session.capture(captureBuilder.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: TotalCaptureResult
                ) {
                    Log.d(TAG, "Capture completed")
                }

                override fun onCaptureFailed(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    failure: CaptureFailure
                ) {
                    captureListener?.onCaptureFailed("Capture failed: ${failure.reason}")
                }
            }, backgroundHandler)
        } catch (e: CameraAccessException) {
            Log.e(TAG, "Failed to capture", e)
            captureListener?.onCaptureFailed("Camera error: ${e.message}")
        }
    }

    fun release() {
        imageReader?.close()
        imageReader = null
        handlerThread.quitSafely()
    }
}
