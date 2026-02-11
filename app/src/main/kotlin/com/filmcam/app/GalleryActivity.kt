package com.filmcam.app

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class GalleryActivity : AppCompatActivity() {

    private lateinit var photoGrid: RecyclerView
    private lateinit var fullImageView: ImageView
    private lateinit var photoCount: TextView

    private val photos = mutableListOf<PhotoAdapter.PhotoItem>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_gallery)

        photoGrid = findViewById(R.id.photoGrid)
        fullImageView = findViewById(R.id.fullImageView)
        photoCount = findViewById(R.id.photoCount)

        findViewById<ImageButton>(R.id.backButton).setOnClickListener { onBackPressedDispatcher.onBackPressed() }

        fullImageView.setOnClickListener {
            fullImageView.visibility = View.GONE
        }

        loadPhotos()

        photoGrid.layoutManager = GridLayoutManager(this, 3)
        photoGrid.adapter = PhotoAdapter(photos) { photo ->
            showFullImage(photo.uri)
        }

        photoCount.text = "${photos.size} photos"

        // Immersive mode
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        )
    }

    private fun loadPhotos() {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_ADDED
        )
        val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%FilmCam%")
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection, selection, selectionArgs, sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                photos.add(PhotoAdapter.PhotoItem(id, uri))
            }
        }
    }

    private fun showFullImage(uri: Uri) {
        try {
            contentResolver.openInputStream(uri)?.use { stream ->
                val bitmap = BitmapFactory.decodeStream(stream)
                fullImageView.setImageBitmap(bitmap)
                fullImageView.visibility = View.VISIBLE
            }
        } catch (e: Exception) {
            // ignore
        }
    }
}
