package com.framed.app.data.gallery

import android.graphics.Bitmap
import android.graphics.Canvas
import com.framed.app.image.processing.FilmLook
import com.framed.app.image.processing.FilmProcessor
import kotlin.math.max
import kotlin.math.min

/** Applies a film look to a bitmap in bands, so only a small pixel buffer is needed beside the two bitmaps. */
object FilmBitmap {
    private const val BAND_PIXELS = 262_144

    /** Returns a new bitmap with [look] applied at [intensity] (0..1). [source] is left untouched. */
    fun apply(source: Bitmap, look: FilmLook, intensity: Float, seed: Int = 7): Bitmap {
        val width = source.width
        val height = source.height
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (look.isIdentity || intensity <= 0f) {
            Canvas(out).drawBitmap(source, 0f, 0f, null)
            return out
        }
        val bandRows = max(1, BAND_PIXELS / width)
        val buffer = IntArray(width * min(bandRows, height))
        var y = 0
        while (y < height) {
            val rows = min(bandRows, height - y)
            source.getPixels(buffer, 0, width, 0, y, width, rows)
            FilmProcessor.apply(buffer, width, rows, y, height, look, intensity, seed)
            out.setPixels(buffer, 0, width, 0, y, width, rows)
            y += rows
        }
        return out
    }
}
