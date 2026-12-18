package com.framed.app.data.gallery

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.framed.app.image.frames.DateStamp
import com.framed.app.image.frames.DateStamps
import com.framed.app.image.frames.FrameLayout
import com.framed.app.image.frames.FrameStyle
import java.time.ZoneId
import kotlin.math.min

/** Draws a frame and an optional date stamp around a bitmap. */
object FrameBitmap {
    /** Returns a new bitmap; [source] is left untouched. */
    fun render(source: Bitmap, frameStyle: FrameStyle, stamp: DateStamp?, zone: ZoneId = ZoneId.systemDefault()): Bitmap {
        val layout = FrameLayout.of(source.width, source.height, frameStyle)
        val out = Bitmap.createBitmap(layout.width, layout.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb((frameStyle.colour shr 16) and 0xFF, (frameStyle.colour shr 8) and 0xFF, frameStyle.colour and 0xFF))
        canvas.drawBitmap(source, layout.photoX.toFloat(), layout.photoY.toFloat(), null)
        if (stamp != null) {
            val side = min(source.width, source.height)
            val text = DateStamps.text(stamp, zone)
            val size = side * DateStamps.TEXT_SIZE
            val rgb = stamp.colour.rgb
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                color = Color.rgb((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)
            }
            // A soft dark outline keeps the date readable on light photos.
            val outline = Paint(fill).apply {
                style = Paint.Style.STROKE
                strokeWidth = size * 0.12f
                color = Color.argb(150, 0, 0, 0)
            }
            val (x, y) = DateStamps.origin(
                stamp.corner, layout.photoX, layout.photoY, source.width, source.height, fill.measureText(text),
            )
            canvas.drawText(text, x, y, outline)
            canvas.drawText(text, x, y, fill)
        }
        return out
    }
}
