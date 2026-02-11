package com.filmcam.app

import android.content.ContentUris
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView

class PhotoAdapter(
    private val photos: List<PhotoItem>,
    private val onPhotoClick: (PhotoItem) -> Unit
) : RecyclerView.Adapter<PhotoAdapter.PhotoViewHolder>() {

    data class PhotoItem(val id: Long, val uri: Uri)

    class PhotoViewHolder(val imageView: ImageView) : RecyclerView.ViewHolder(imageView)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PhotoViewHolder {
        val size = parent.width / 3
        val imageView = ImageView(parent.context).apply {
            layoutParams = ViewGroup.LayoutParams(size, size)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setPadding(2, 2, 2, 2)
        }
        return PhotoViewHolder(imageView)
    }

    override fun onBindViewHolder(holder: PhotoViewHolder, position: Int) {
        val photo = photos[position]
        try {
            val thumbnail = holder.imageView.context.contentResolver
                .loadThumbnail(photo.uri, Size(256, 256), null)
            holder.imageView.setImageBitmap(thumbnail)
        } catch (e: Exception) {
            holder.imageView.setBackgroundColor(Color.parseColor("#FF1A1A1A"))
        }
        holder.imageView.setOnClickListener { onPhotoClick(photo) }
    }

    override fun getItemCount() = photos.size
}
