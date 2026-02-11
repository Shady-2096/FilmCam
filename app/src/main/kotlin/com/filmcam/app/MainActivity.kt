package com.filmcam.app

import android.Manifest
import android.animation.ObjectAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.filmcam.app.camera.CameraEngine
import com.filmcam.app.camera.CaptureEngine
import com.filmcam.app.camera.LensInfo
import com.filmcam.app.camera.MultiCameraManager
import com.filmcam.app.processing.GLPreviewRenderer
import com.filmcam.app.processing.PhotoProcessor
import com.filmcam.app.recipe.RecipeManager
import com.filmcam.app.ui.ControlBar
import com.filmcam.app.ui.FilmStripView
import com.filmcam.app.ui.LensSwitcherView
import com.filmcam.app.ui.ViewfinderOverlay
import com.filmcam.app.util.HapticHelper

class MainActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "FilmCam"
        private const val CAMERA_PERMISSION_REQUEST = 100
    }

    private lateinit var glSurfaceView: GLSurfaceView
    private lateinit var renderer: GLPreviewRenderer
    private lateinit var cameraEngine: CameraEngine
    private lateinit var captureEngine: CaptureEngine
    private lateinit var multiCameraManager: MultiCameraManager
    private lateinit var recipeManager: RecipeManager
    private lateinit var photoProcessor: PhotoProcessor
    private lateinit var hapticHelper: HapticHelper

    // UI
    private lateinit var filmNameLabel: TextView
    private lateinit var filmStrip: FilmStripView
    private lateinit var lensSwitcher: LensSwitcherView
    private lateinit var controlBar: ControlBar
    private lateinit var viewfinderOverlay: ViewfinderOverlay
    private lateinit var shutterButton: View
    private lateinit var shutterButtonOuter: View
    private lateinit var gridButton: ImageButton
    private lateinit var galleryThumbnail: ImageView

    private var gridEnabled = false

    // Zoom state
    private lateinit var scaleGestureDetector: ScaleGestureDetector
    private var effectiveZoom: Float = 1.0f
    private var currentActiveLens: LensInfo? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        // Initialize components
        hapticHelper = HapticHelper(this)
        cameraEngine = CameraEngine(this)
        captureEngine = CaptureEngine(this)
        multiCameraManager = MultiCameraManager(this)
        recipeManager = RecipeManager(this)
        photoProcessor = PhotoProcessor(this)

        // Wire photo processor into capture engine
        captureEngine.photoProcessor = photoProcessor

        // Show debug info about detected cameras
        Log.d(TAG, "Camera debug:\n${multiCameraManager.debugInfo}")
        Toast.makeText(this,
            "Lenses: ${multiCameraManager.availableLenses.map { "${it.multiplier}(f=${it.focalLength},id=${it.cameraId},phys=${it.physicalCameraId})" }}",
            Toast.LENGTH_LONG).show()

        // Bind views
        glSurfaceView = findViewById(R.id.glSurfaceView)
        filmNameLabel = findViewById(R.id.filmNameLabel)
        filmStrip = findViewById(R.id.filmStrip)
        lensSwitcher = findViewById(R.id.lensSwitcher)
        controlBar = findViewById(R.id.controlBar)
        viewfinderOverlay = findViewById(R.id.viewfinderOverlay)
        shutterButton = findViewById(R.id.shutterButton)
        shutterButtonOuter = findViewById(R.id.shutterButtonOuter)
        gridButton = findViewById(R.id.gridButton)
        galleryThumbnail = findViewById(R.id.galleryThumbnail)

        setupGLSurface()
        setupFilmStrip()
        setupLensSwitcher()
        setupShutterButton()
        setupGridButton()
        setupControlBar()
        setupGalleryThumbnail()
        setupPinchToZoom()

        // Setup capture listener
        captureEngine.captureListener = object : CaptureEngine.CaptureListener {
            override fun onPhotoSaved(uri: String) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Saved", Toast.LENGTH_SHORT).show()
                    loadLastThumbnail()
                }
            }

            override fun onCaptureFailed(error: String) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Capture failed: $error", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Apply initial recipe
        applyRecipe(recipeManager.currentRecipeIndex)

        // Request camera permission
        if (hasCameraPermission()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA),
                CAMERA_PERMISSION_REQUEST
            )
        }
    }

    private fun setupGLSurface() {
        renderer = GLPreviewRenderer(this)
        glSurfaceView.setEGLContextClientVersion(2)
        glSurfaceView.setRenderer(renderer)
        glSurfaceView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY

        renderer.onSurfaceTextureReady = { surfaceTexture ->
            runOnUiThread {
                if (hasCameraPermission()) {
                    openCameraWithTexture(surfaceTexture)
                }
            }
        }
    }

    private fun setupFilmStrip() {
        filmStrip.select(recipeManager.currentRecipeIndex)
        filmStrip.onRecipeSelected = { index ->
            hapticHelper.tick()
            applyRecipe(index)
        }
    }

    private fun setupLensSwitcher() {
        val lenses = multiCameraManager.availableLenses
        if (lenses.isNotEmpty()) {
            val defaultIdx = lenses.indexOfFirst { it.multiplier == "1x" }.coerceAtLeast(0)
            lensSwitcher.setLenses(lenses, defaultIdx)
            currentActiveLens = lenses.getOrNull(defaultIdx)
            lensSwitcher.onLensSelected = { lens ->
                hapticHelper.click()
                handleLensTap(lens)
            }
        }
    }

    private fun handleLensTap(lens: LensInfo) {
        // Reset effective zoom to the lens's native zoom level
        effectiveZoom = when (lens.multiplier) {
            "0.6x" -> 0.6f
            "1x" -> 1.0f
            "2x" -> 2.0f
            "3x" -> 3.0f
            else -> 1.0f
        }
        currentActiveLens = lens
        lensSwitcher.resetLabels()
        switchToLens(lens, 1.0f)  // No digital zoom on top
    }

    private fun setupPinchToZoom() {
        scaleGestureDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val scaleFactor = detector.scaleFactor
                val newZoom = effectiveZoom * scaleFactor
                applyZoomLevel(newZoom)
                return true
            }
        })

        glSurfaceView.setOnTouchListener { _, event ->
            scaleGestureDetector.onTouchEvent(event)
            // Must return true for ACTION_DOWN so Android keeps sending us touch events
            true
        }
    }

    private fun applyZoomLevel(requestedZoom: Float) {
        val lenses = multiCameraManager.availableLenses
        val mainLens = multiCameraManager.getMainCamera()
        val teleLens = multiCameraManager.getTelephotoCamera()
        val uwLens = multiCameraManager.getUltrawideCamera()

        // Clamp zoom range
        val minZoom = if (uwLens != null) 0.6f else 1.0f
        val maxZoom = 30f  // Will be clamped by maxDigitalZoom anyway
        val newZoom = requestedZoom.coerceIn(minZoom, maxZoom)

        // Find the best lens for this zoom level and calculate digital zoom on that lens
        val targetLens: LensInfo?
        val lensBaseZoom: Float
        val digitalZoom: Float

        when {
            // Below 1x: prefer ultrawide
            newZoom < 1.0f && uwLens != null -> {
                targetLens = uwLens
                lensBaseZoom = 0.6f
                digitalZoom = newZoom / 0.6f
            }
            // 1x to threshold before tele: use main
            newZoom < 3.0f || teleLens == null -> {
                // If no telephoto exists, main lens handles all zoom
                targetLens = mainLens
                lensBaseZoom = 1.0f
                digitalZoom = newZoom / 1.0f
            }
            // 3x+: use telephoto
            else -> {
                targetLens = teleLens
                lensBaseZoom = 3.0f
                digitalZoom = newZoom / 3.0f
            }
        }

        if (targetLens == null) return

        effectiveZoom = newZoom

        // Switch lens if needed
        val needsSwitch = currentActiveLens?.cameraId != targetLens.cameraId
        if (needsSwitch) {
            currentActiveLens = targetLens
            switchToLens(targetLens, digitalZoom)
        } else {
            cameraEngine.setZoom(digitalZoom)
        }

        updateZoomUI()
    }

    private fun updateZoomUI() {
        val lenses = multiCameraManager.availableLenses
        val activeIndex = lenses.indexOfFirst { it.cameraId == currentActiveLens?.cameraId }
        if (activeIndex >= 0) {
            lensSwitcher.resetLabels()
            lensSwitcher.selectLens(activeIndex)
            lensSwitcher.updateZoomLabel(effectiveZoom)
        }
    }

    private fun setupShutterButton() {
        val outerDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setStroke(3, Color.WHITE)
            setColor(Color.TRANSPARENT)
        }
        shutterButtonOuter.background = outerDrawable

        val innerDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        shutterButton.background = innerDrawable

        shutterButton.setOnClickListener {
            hapticHelper.heavyClick()
            animateShutter()
            capturePhoto()
        }
    }

    private fun animateShutter() {
        val scaleDown = ObjectAnimator.ofFloat(shutterButton, "scaleX", 1f, 0.85f, 1f).apply {
            duration = 200
            interpolator = OvershootInterpolator()
        }
        val scaleDownY = ObjectAnimator.ofFloat(shutterButton, "scaleY", 1f, 0.85f, 1f).apply {
            duration = 200
            interpolator = OvershootInterpolator()
        }
        scaleDown.start()
        scaleDownY.start()
    }

    private fun setupGridButton() {
        gridButton.setOnClickListener {
            gridEnabled = !gridEnabled
            viewfinderOverlay.showGrid = gridEnabled
            hapticHelper.tick()
        }
    }

    private fun setupControlBar() {
        controlBar.updateISO(0, true)
        controlBar.updateShutterSpeed(0, true)
        controlBar.updateWB("AUTO")
        controlBar.updateEV(0f)
    }

    private fun setupGalleryThumbnail() {
        val bg = GradientDrawable().apply {
            cornerRadius = 10f
            setColor(Color.parseColor("#33FFFFFF"))
        }
        galleryThumbnail.background = bg
        galleryThumbnail.clipToOutline = true
        galleryThumbnail.setOnClickListener {
            startActivity(Intent(this, GalleryActivity::class.java))
        }
        loadLastThumbnail()
    }

    private fun loadLastThumbnail() {
        try {
            val projection = arrayOf(MediaStore.Images.Media._ID)
            val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            val selectionArgs = arrayOf("%FilmCam%")
            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection, selection, selectionArgs, sortOrder
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID))
                    val uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                    val thumb = contentResolver.loadThumbnail(uri, android.util.Size(128, 128), null)
                    galleryThumbnail.setImageBitmap(thumb)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not load gallery thumbnail", e)
        }
    }

    private fun applyRecipe(index: Int) {
        recipeManager.setRecipe(index)
        val recipe = recipeManager.currentRecipe
        filmNameLabel.text = recipe.name
        filmStrip.select(index)
        renderer.setRecipe(recipe)
        photoProcessor.setRecipe(recipe)
        glSurfaceView.requestRender()
    }

    private fun startCamera() {
        val defaultLens = multiCameraManager.getDefaultCamera()
        if (defaultLens != null) {
            currentActiveLens = defaultLens
            effectiveZoom = 1.0f
            val st = renderer.surfaceTexture
            if (st != null) {
                openCameraWithTexture(st)
            }
        } else {
            Toast.makeText(this, "No camera found", Toast.LENGTH_LONG).show()
        }
    }

    private fun openCameraWithTexture(surfaceTexture: SurfaceTexture) {
        val lens = multiCameraManager.getDefaultCamera() ?: return
        currentActiveLens = lens
        val previewSize = cameraEngine.getPreviewSize(lens)
        val captureSize = cameraEngine.getCaptureSize(lens)
        val imageReader = captureEngine.setupImageReader(captureSize)
        cameraEngine.openCamera(lens, surfaceTexture, previewSize, imageReader)
    }

    private fun switchToLens(lens: LensInfo, digitalZoom: Float) {
        cameraEngine.close()
        val st = renderer.surfaceTexture ?: return
        val previewSize = cameraEngine.getPreviewSize(lens)
        val captureSize = cameraEngine.getCaptureSize(lens)
        val imageReader = captureEngine.setupImageReader(captureSize)
        cameraEngine.openCamera(lens, st, previewSize, imageReader)
        if (digitalZoom > 1.0f) {
            cameraEngine.setZoom(digitalZoom)
        }
    }

    private fun capturePhoto() {
        cameraEngine.captureStillPicture(captureEngine)
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera()
            } else {
                Toast.makeText(this, "Camera permission required", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        glSurfaceView.onResume()
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        )
        loadLastThumbnail()
    }

    override fun onPause() {
        glSurfaceView.onPause()
        cameraEngine.close()
        super.onPause()
    }

    override fun onDestroy() {
        cameraEngine.release()
        captureEngine.release()
        photoProcessor.release()
        super.onDestroy()
    }
}
