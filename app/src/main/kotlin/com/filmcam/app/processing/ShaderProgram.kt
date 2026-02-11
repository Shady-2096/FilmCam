package com.filmcam.app.processing

import android.content.Context
import android.opengl.GLES20
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader

class ShaderProgram(context: Context, vertexResId: Int, fragmentResId: Int) {

    companion object {
        private const val TAG = "ShaderProgram"
    }

    val programId: Int

    init {
        val vertexSource = readRawResource(context, vertexResId)
        val fragmentSource = readRawResource(context, fragmentResId)

        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)

        programId = GLES20.glCreateProgram().also { program ->
            GLES20.glAttachShader(program, vertexShader)
            GLES20.glAttachShader(program, fragmentShader)
            GLES20.glLinkProgram(program)

            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] == 0) {
                val log = GLES20.glGetProgramInfoLog(program)
                Log.e(TAG, "Program link failed: $log")
                GLES20.glDeleteProgram(program)
            }
        }

        // Shaders can be deleted after linking
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)
    }

    fun use() {
        GLES20.glUseProgram(programId)
    }

    fun getAttribLocation(name: String): Int = GLES20.glGetAttribLocation(programId, name)

    fun getUniformLocation(name: String): Int = GLES20.glGetUniformLocation(programId, name)

    fun setUniform1f(name: String, value: Float) {
        GLES20.glUniform1f(getUniformLocation(name), value)
    }

    fun setUniform2f(name: String, x: Float, y: Float) {
        GLES20.glUniform2f(getUniformLocation(name), x, y)
    }

    fun setUniformMatrix4fv(name: String, matrix: FloatArray) {
        GLES20.glUniformMatrix4fv(getUniformLocation(name), 1, false, matrix, 0)
    }

    fun setUniform1i(name: String, value: Int) {
        GLES20.glUniform1i(getUniformLocation(name), value)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)

        val compileStatus = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compileStatus, 0)
        if (compileStatus[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            Log.e(TAG, "Shader compile failed: $log")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun readRawResource(context: Context, resId: Int): String {
        val inputStream = context.resources.openRawResource(resId)
        val reader = BufferedReader(InputStreamReader(inputStream))
        return reader.use { it.readText() }
    }

    fun release() {
        GLES20.glDeleteProgram(programId)
    }
}
