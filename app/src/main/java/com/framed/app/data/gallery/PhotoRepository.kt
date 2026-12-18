package com.framed.app.data.gallery

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.framed.app.data.camera.formatShutterNanos
import com.framed.app.image.gallery.exportName
import com.framed.app.image.frames.DateStamp
import com.framed.app.image.frames.FrameStyle
import com.framed.app.image.gallery.filmName
import com.framed.app.image.gallery.frameName
import com.framed.app.image.gallery.formatBytes
import com.framed.app.image.processing.FilmLook
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One saved PIXORA photo in the phone's media library. */
data class Photo(
    val id: Long,
    val uri: Uri,
    val name: String,
    val takenMs: Long,
    val sizeBytes: Long,
)

sealed interface DeleteResult {
    data object Done : DeleteResult

    /**
     * Android needs the user's consent for a file this install did not create. After consent the file is
     * already deleted unless [retryAfterConsent] is true.
     */
    data class NeedsConsent(val sender: IntentSender, val retryAfterConsent: Boolean) : DeleteResult

    data object Failed : DeleteResult
}

/** Reads, deletes and exports PIXORA photos through MediaStore. All functions block; call them off main. */
class PhotoRepository(context: Context) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    /**
     * PIXORA photos, newest first. Without photo access Android 10+ only returns photos this install created.
     * @throws SecurityException on Android 8 and 9 without storage access
     * @throws IOException when the media library cannot be queried
     */
    fun load(): List<Photo> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
        )
        var selection = "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ? ESCAPE '\\'"
        val args = mutableListOf("PIXORA\\_%")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            selection += " OR ${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            args += "Pictures/PIXORA/%"
        }
        val cursor = resolver.query(collection, projection, selection, args.toTypedArray(), null)
            ?: throw IOException("The photo library is unavailable.")
        val photos = ArrayList<Photo>()
        cursor.use {
            while (it.moveToNext()) {
                val id = it.getLong(0)
                val taken = it.getLong(2)
                photos += Photo(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    name = it.getString(1) ?: "PIXORA photo",
                    takenMs = if (taken > 0L) taken else it.getLong(3) * 1000L,
                    sizeBytes = it.getLong(4),
                )
            }
        }
        return photos.sortedWith(compareByDescending<Photo> { it.takenMs }.thenByDescending { it.id })
    }

    /** Label / value pairs read from the file itself. Lines the file has no data for are left out. */
    fun details(photo: Photo): List<Pair<String, String>> {
        val lines = mutableListOf(
            "Name" to photo.name,
            "Date" to SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).format(Date(photo.takenMs)),
            "File size" to formatBytes(photo.sizeBytes),
        )
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(photo.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            resolver.openInputStream(photo.uri)?.use { stream ->
                val exif = ExifInterface(stream)
                if (bounds.outWidth > 0) {
                    val turned = exif.rotationDegrees % 180 != 0
                    val w = if (turned) bounds.outHeight else bounds.outWidth
                    val h = if (turned) bounds.outWidth else bounds.outHeight
                    lines += "Dimensions" to "$w × $h"
                }
                exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { lines += "ISO" to it }
                val seconds = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
                if (seconds > 0) lines += "Shutter" to formatShutterNanos((seconds * 1_000_000_000.0).toLong())
                val aperture = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
                if (aperture > 0) lines += "Aperture" to String.format(Locale.US, "f/%.1f", aperture)
                val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
                if (focal > 0) lines += "Focal length" to String.format(Locale.US, "%.1f mm", focal)
            }
        } catch (e: Exception) {
            lines += "Camera data" to "Could not be read"
        }
        return lines
    }

    fun delete(photo: Photo): DeleteResult = try {
        if (resolver.delete(photo.uri, null, null) > 0) DeleteResult.Done else DeleteResult.Failed
    } catch (e: SecurityException) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> DeleteResult.NeedsConsent(
                MediaStore.createDeleteRequest(resolver, listOf(photo.uri)).intentSender,
                retryAfterConsent = false,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException ->
                DeleteResult.NeedsConsent(e.userAction.actionIntent.intentSender, retryAfterConsent = true)
            else -> DeleteResult.Failed
        }
    }

    /**
     * Saves a new JPEG copy of [photo], upright, with its long side limited to [maxEdge] (null = full size).
     * The original is not modified. A partly written copy is removed.
     */
    fun export(photo: Photo, maxEdge: Int?, quality: Int): Uri =
        saveJpeg(photo, PhotoLoader.decode(appContext, photo.uri, maxEdge), exportName(photo.name, maxEdge, quality), quality)

    /**
     * Saves a copy of [photo] with a film look applied, upright, long side limited to [FILM_MAX_EDGE] so it fits
     * in memory on ordinary phones. The original is not modified.
     */
    fun applyLook(photo: Photo, look: FilmLook, intensity: Float, quality: Int = 92): Uri {
        val source = PhotoLoader.decode(appContext, photo.uri, FILM_MAX_EDGE)
        val processed = try {
            FilmBitmap.apply(source, look, intensity)
        } finally {
            source.recycle()
        }
        return saveJpeg(photo, processed, filmName(photo.name, look.id), quality)
    }

    /**
     * Saves a copy of [photo] with [style] and an optional date [stamp], upright, long side limited to
     * [FILM_MAX_EDGE] before framing. The original is not modified.
     */
    fun applyFrame(photo: Photo, style: FrameStyle, stamp: DateStamp?, quality: Int = 92): Uri {
        val source = PhotoLoader.decode(appContext, photo.uri, FILM_MAX_EDGE)
        val framed = try {
            FrameBitmap.render(source, style, stamp)
        } finally {
            source.recycle()
        }
        return saveJpeg(photo, framed, frameName(photo.name, style.id, stamp != null), quality)
    }

    /** Writes [bitmap] (recycled afterwards) as a new gallery JPEG named [name], carrying camera data over. */
    private fun saveJpeg(photo: Photo, bitmap: Bitmap, name: String, quality: Int): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PIXORA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val target = try {
            resolver.insert(collection, values) ?: throw IOException("Could not create the copy.")
        } catch (e: Exception) {
            bitmap.recycle()
            throw e
        }
        var saved = false
        try {
            val output = resolver.openOutputStream(target) ?: throw IOException("Could not write the copy.")
            output.use {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)) {
                    throw IOException("Could not encode the copy.")
                }
            }
            copyCameraData(photo.uri, target)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(
                    target, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null,
                )
            }
            saved = true
            return target
        } finally {
            bitmap.recycle()
            if (!saved) resolver.delete(target, null, null)
        }
    }

    /** Carries capture date and exposure data over to the copy. Location is deliberately not copied. */
    private fun copyCameraData(from: Uri, to: Uri) {
        resolver.openInputStream(from)?.use { input ->
            val source = ExifInterface(input)
            resolver.openFileDescriptor(to, "rw")?.use { file ->
                val copy = ExifInterface(file.fileDescriptor)
                for (tag in COPIED_TAGS) source.getAttribute(tag)?.let { copy.setAttribute(tag, it) }
                // The pixels are already upright.
                copy.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                copy.saveAttributes()
            }
        }
    }

    private companion object {
        const val FILM_MAX_EDGE = 4096

        val COPIED_TAGS = listOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FLASH,
            ExifInterface.TAG_WHITE_BALANCE,
        )
    }
}
