package com.filmcam.app.processing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.filmcam.app.R
import com.filmcam.app.recipe.Recipe
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class GLPreviewRenderer(private val context: Context) : GLSurfaceView.Renderer {

    companion object {
        private const val TAG = "GLPreviewRenderer"

        private val VERTEX_DATA = floatArrayOf(
            // positions    // texcoords
            -1f, -1f,       0f, 0f,
             1f, -1f,       1f, 0f,
            -1f,  1f,       0f, 1f,
             1f,  1f,       1f, 1f,
        )
    }

    private var shaderProgram: ShaderProgram? = null
    private var vertexBuffer: FloatBuffer? = null
    private var cameraTextureId = 0
    private var lutTextureId = 0
    var surfaceTexture: SurfaceTexture? = null
        private set

    private val mvpMatrix = FloatArray(16)
    private val texMatrix = FloatArray(16)

    private var currentRecipe: Recipe? = null
    private var pendingLutBitmap: Bitmap? = null
    private var frameTime = 0f

    var onSurfaceTextureReady: ((SurfaceTexture) -> Unit)? = null

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)

        // Create shader program
        shaderProgram = ShaderProgram(context, R.raw.vertex_shader, R.raw.fragment_shader)

        // Create vertex buffer
        vertexBuffer = ByteBuffer.allocateDirect(VERTEX_DATA.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(VERTEX_DATA)
            .apply { position(0) }

        // Create camera texture (external OES)
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        cameraTextureId = textures[0]

        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        // Create SurfaceTexture from the OES texture
        surfaceTexture = SurfaceTexture(cameraTextureId).apply {
            setOnFrameAvailableListener { /* GLSurfaceView requestRender handles this */ }
        }

        // Create LUT texture (regular 2D)
        val lutTextures = IntArray(1)
        GLES20.glGenTextures(1, lutTextures, 0)
        lutTextureId = lutTextures[0]

        // Load identity LUT by default
        loadIdentityLUT()

        // Notify that surface texture is ready
        onSurfaceTextureReady?.invoke(surfaceTexture!!)

        Matrix.setIdentityM(mvpMatrix, 0)
        Matrix.setIdentityM(texMatrix, 0)
    }

    private fun loadIdentityLUT() {
        // Generate a 512x512 identity Hald CLUT (64^3)
        val size = 64
        val tileCount = 8
        val totalSize = size * tileCount
        val bitmap = Bitmap.createBitmap(totalSize, totalSize, Bitmap.Config.ARGB_8888)

        for (b in 0 until size) {
            val tileX = b % tileCount
            val tileY = b / tileCount
            for (g in 0 until size) {
                for (r in 0 until size) {
                    val px = tileX * size + r
                    val py = tileY * size + g
                    val red = (r * 255) / (size - 1)
                    val green = (g * 255) / (size - 1)
                    val blue = (b * 255) / (size - 1)
                    bitmap.setPixel(px, py, (0xFF shl 24) or (red shl 16) or (green shl 8) or blue)
                }
            }
        }

        uploadLUT(bitmap)
        bitmap.recycle()
    }

    fun setLUT(bitmap: Bitmap) {
        pendingLutBitmap = bitmap
    }

    private fun uploadLUT(bitmap: Bitmap) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTextureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
    }

    fun setRecipe(recipe: Recipe) {
        currentRecipe = recipe
        // Load the LUT for this recipe from assets
        try {
            val inputStream = context.assets.open("luts/${recipe.filmSimulation}.png")
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            if (bitmap != null) {
                pendingLutBitmap = bitmap
            }
        } catch (e: Exception) {
            Log.w(TAG, "No LUT found for ${recipe.filmSimulation}, using identity")
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val st = surfaceTexture ?: return
        val program = shaderProgram ?: return
        val vb = vertexBuffer ?: return

        // Update camera texture
        try {
            st.updateTexImage()
            st.getTransformMatrix(texMatrix)
        } catch (e: Exception) {
            return
        }

        // Upload pending LUT
        pendingLutBitmap?.let { bitmap ->
            uploadLUT(bitmap)
            bitmap.recycle()
            pendingLutBitmap = null
        }

        frameTime += 0.016f  // ~60fps

        program.use()

        // Set vertex attributes
        val stride = 4 * 4  // 4 floats * 4 bytes
        val posLocation = program.getAttribLocation("aPosition")
        val texLocation = program.getAttribLocation("aTexCoord")

        vb.position(0)
        GLES20.glEnableVertexAttribArray(posLocation)
        GLES20.glVertexAttribPointer(posLocation, 2, GLES20.GL_FLOAT, false, stride, vb)

        vb.position(2)
        GLES20.glEnableVertexAttribArray(texLocation)
        GLES20.glVertexAttribPointer(texLocation, 2, GLES20.GL_FLOAT, false, stride, vb)

        // Set matrices
        program.setUniformMatrix4fv("uMVPMatrix", mvpMatrix)
        program.setUniformMatrix4fv("uTexMatrix", texMatrix)

        // Bind camera texture to unit 0
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextureId)
        program.setUniform1i("uCameraTexture", 0)

        // Bind LUT texture to unit 1
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTextureId)
        program.setUniform1i("uLUTTexture", 1)

        // Set recipe uniforms
        val recipe = currentRecipe
        if (recipe != null) {
            program.setUniform1f("uGrainStrength", recipe.grainStrength)
            program.setUniform1f("uHighlightTone", recipe.highlightToneFloat)
            program.setUniform1f("uShadowTone", recipe.shadowToneFloat)
            program.setUniform1f("uSaturation", recipe.saturationMultiplier)
            program.setUniform1f("uSharpness", recipe.sharpness / 4.0f)
            program.setUniform1f("uClarity", recipe.clarityFloat)
            program.setUniform2f("uWBShift", recipe.wbShiftVec[0], recipe.wbShiftVec[1])
        } else {
            program.setUniform1f("uGrainStrength", 0f)
            program.setUniform1f("uHighlightTone", 0f)
            program.setUniform1f("uShadowTone", 0f)
            program.setUniform1f("uSaturation", 1f)
            program.setUniform1f("uSharpness", 0f)
            program.setUniform1f("uClarity", 0f)
            program.setUniform2f("uWBShift", 0f, 0f)
        }

        program.setUniform1f("uTime", frameTime)

        // Draw
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(posLocation)
        GLES20.glDisableVertexAttribArray(texLocation)
    }

    fun release() {
        shaderProgram?.release()
        surfaceTexture?.release()
        val textures = intArrayOf(cameraTextureId, lutTextureId)
        GLES20.glDeleteTextures(2, textures, 0)
    }
}
