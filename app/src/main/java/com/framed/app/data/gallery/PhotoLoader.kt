package com.framed.app.data.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import com.framed.app.image.gallery.sampleSize
import com.framed.app.image.gallery.scaledSize
import java.io.IOException

/** Decodes photos upright at the size needed. All functions block; call them off the main thread. */
object PhotoLoader {
    private val thumbnails = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    /** A small cached preview, or null when the photo cannot be read. */
    fun thumbnail(context: Context, uri: Uri, sizePx: Int): Bitmap? {
        val key = "$uri@$sizePx"
        thumbnails.get(key)?.let { return it }
        return try {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
            } else {
                decode(context, uri, sizePx * 2)
            }
            thumbnails.put(key, bitmap)
            bitmap
        } catch (e: Exception) {
            null
        }
    }

    /** The photo with its long side limited to [maxEdge] (null = full size). Throws when it cannot be read. */
    fun decode(context: Context, uri: Uri, maxEdge: Int?): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder applies the EXIF orientation itself.
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val (w, h) = scaledSize(info.size.width, info.size.height, maxEdge)
                decoder.setTargetSize(w, h)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        return decodeLegacy(context, uri, maxEdge)
    }

    private fun decodeLegacy(context: Context, uri: Uri, maxEdge: Int?): Bitmap {
        fun open() = context.contentResolver.openInputStream(uri) ?: throw IOException("Photo not found.")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = if (maxEdge == null) 1 else sampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
        }
        val decoded = open().use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("This photo cannot be decoded.")
        val degrees = open().use { ExifInterface(it).rotationDegrees }
        val (w, h) = scaledSize(decoded.width, decoded.height, maxEdge)
        val matrix = Matrix().apply {
            postScale(w.toFloat() / decoded.width, h.toFloat() / decoded.height)
            postRotate(degrees.toFloat())
        }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }
}
