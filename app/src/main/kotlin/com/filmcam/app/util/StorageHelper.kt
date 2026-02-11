package com.filmcam.app.util

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class StorageHelper(private val context: Context) {

    companion object {
        private const val TAG = "StorageHelper"
        private const val DIRECTORY = "FilmCam"
    }

    fun saveJpeg(bytes: ByteArray): String? {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "FC_$timestamp.jpg"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(bytes, fileName)
        } else {
            saveToExternalStorage(bytes, fileName)
        }
    }

    private fun saveWithMediaStore(bytes: ByteArray, fileName: String): String? {
        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$DIRECTORY")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            ?: return null

        return try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            contentValues.clear()
            contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, contentValues, null, null)
            Log.d(TAG, "Photo saved: $uri")
            uri.toString()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save photo", e)
            resolver.delete(uri, null, null)
            null
        }
    }

    private fun saveToExternalStorage(bytes: ByteArray, fileName: String): String? {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
            DIRECTORY
        )
        if (!dir.exists()) dir.mkdirs()

        val file = File(dir, fileName)
        return try {
            FileOutputStream(file).use { it.write(bytes) }
            Log.d(TAG, "Photo saved: ${file.absolutePath}")
            file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save photo", e)
            null
        }
    }
}
