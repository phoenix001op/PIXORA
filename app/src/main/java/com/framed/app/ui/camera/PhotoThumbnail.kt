package com.framed.app.ui.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** Loads a small preview of a saved photo for the viewfinder's gallery button. Runs off the main thread. */
object PhotoThumbnail {
    /** Returns null when the photo cannot be read; the button then shows its placeholder icon. */
    fun load(context: Context, uri: Uri, sizePx: Int = 192): ImageBitmap? = try {
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
        } else {
            // Android 8 and 9: plain sampled decode. EXIF rotation is not applied on these versions.
            decodeSampled(context, uri, sizePx)
        }
        bitmap?.asImageBitmap()
    } catch (e: Exception) {
        null
    }

    private fun decodeSampled(context: Context, uri: Uri, target: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= target && bounds.outHeight / (sample * 2) >= target) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }
}
