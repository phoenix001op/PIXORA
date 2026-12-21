package com.framed.app.ui.editor

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.framed.app.data.gallery.PhotoLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class EditState(
    val rotation: Int = 0,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    val crop: String = "Original",
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
)

private const val MAX_EDIT_EDGE = 4096

private val cropOptions = listOf("Original", "1:1", "4:3", "16:9")

/**
 * Non-destructive editor. The selected source is never written to; Save creates a new JPEG in Pictures/PIXORA.
 * Crop is a centred aspect-ratio crop, not a freehand crop tool.
 */
@Composable
fun EditorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var sourceName by remember { mutableStateOf("Photo") }
    var settings by remember { mutableStateOf(EditState()) }
    val undo = remember { mutableStateListOf<EditState>() }
    val redo = remember { mutableStateListOf<EditState>() }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Choose a photo to start editing.") }

    fun change(next: EditState) {
        if (next == settings) return
        undo.add(settings)
        if (undo.size > 30) undo.removeAt(0)
        redo.clear()
        settings = next
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                try {
                    val loaded = withContext(Dispatchers.IO) {
                        PhotoLoader.decode(context, uri, MAX_EDIT_EDGE)
                    }
                    if (loaded == null) message = "This image could not be opened."
                    else {
                        source = loaded
                        sourceName = "Selected photo"
                        settings = EditState()
                        undo.clear()
                        redo.clear()
                        message = "Edits are kept separate from your original photo."
                    }
                } catch (_: OutOfMemoryError) {
                    message = "This photo is too large to open on this device."
                } catch (e: Exception) {
                    message = e.localizedMessage ?: "Could not open this photo."
                } finally {
                    busy = false
                }
            }
        }
    }

    // Crop, rotate and flip are shown on a reduced copy so the preview matches what is saved.
    val shown by produceState<Bitmap?>(null, source, settings.crop, settings.rotation, settings.flipX, settings.flipY) {
        val original = source ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val small = if (maxOf(original.width, original.height) > 1280) {
                val k = 1280f / maxOf(original.width, original.height)
                Bitmap.createScaledBitmap(original, (original.width * k).toInt().coerceAtLeast(1),
                    (original.height * k).toInt().coerceAtLeast(1), true)
            } else original
            val result = applyGeometry(small, settings)
            if (small !== original && result !== small) small.recycle()
            result
        }
    }

    val previewMatrix = remember(settings) {
        val sat = settings.saturation
        val contrast = settings.contrast
        val brightness = settings.brightness * 255f
        val sr = 0.213f * (1f - sat)
        val sg = 0.715f * (1f - sat)
        val sb = 0.072f * (1f - sat)
        ComposeColorMatrix(
            floatArrayOf(
                (sr + sat) * contrast, sg * contrast, sb * contrast, 0f, 128f * (1f - contrast) + brightness,
                sr * contrast, (sg + sat) * contrast, sb * contrast, 0f, 128f * (1f - contrast) + brightness,
                sr * contrast, sg * contrast, (sb + sat) * contrast, 0f, 128f * (1f - contrast) + brightness,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Photo editor", style = MaterialTheme.typography.headlineSmall)
                Text("PIXORA · Edit a copy", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { picker.launch("image/*") }, enabled = !busy) { Text("Choose photo") }
        }

        Box(
            Modifier.fillMaxWidth().height(300.dp)
                .background(Color(0xFF090909), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = shown
            if (bitmap == null) {
                Text("Select a photo to preview your edits.", color = Color.White)
            } else {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Photo editing preview",
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.colorMatrix(previewMatrix),
                )
            }
            if (busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }

        Text(message, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                if (undo.isNotEmpty()) {
                    redo.add(settings)
                    settings = undo.removeAt(undo.lastIndex)
                }
            }, enabled = undo.isNotEmpty() && !busy, modifier = Modifier.weight(1f)) { Text("Undo") }
            OutlinedButton(onClick = {
                if (redo.isNotEmpty()) {
                    undo.add(settings)
                    settings = redo.removeAt(redo.lastIndex)
                }
            }, enabled = redo.isNotEmpty() && !busy, modifier = Modifier.weight(1f)) { Text("Redo") }
            OutlinedButton(onClick = { change(EditState()) }, enabled = source != null && settings != EditState() && !busy,
                modifier = Modifier.weight(1f)) { Text("Reset") }
        }

        Text("Crop ratio", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            cropOptions.forEach { option ->
                val selected = settings.crop == option
                if (selected) Button(onClick = { change(settings.copy(crop = option)) },
                    enabled = source != null, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text(option, maxLines = 1, softWrap = false) }
                else OutlinedButton(onClick = { change(settings.copy(crop = option)) },
                    enabled = source != null, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text(option, maxLines = 1, softWrap = false) }
            }
        }

        Text("Transform", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { change(settings.copy(rotation = (settings.rotation + 90) % 360)) },
                enabled = source != null, modifier = Modifier.weight(1f)) { Text("Rotate") }
            OutlinedButton(onClick = { change(settings.copy(flipX = !settings.flipX)) },
                enabled = source != null, modifier = Modifier.weight(1f)) { Text("Flip H") }
            OutlinedButton(onClick = { change(settings.copy(flipY = !settings.flipY)) },
                enabled = source != null, modifier = Modifier.weight(1f)) { Text("Flip V") }
        }

        Text("Adjust", style = MaterialTheme.typography.titleMedium)
        EditorSlider("Brightness", settings.brightness, -1f..1f, source != null) {
            change(settings.copy(brightness = it))
        }
        EditorSlider("Contrast", settings.contrast, 0f..2f, source != null) {
            change(settings.copy(contrast = it))
        }
        EditorSlider("Saturation", settings.saturation, 0f..2f, source != null) {
            change(settings.copy(saturation = it))
        }

        Spacer(Modifier.height(4.dp))
        fun performSave(original: Bitmap) {
            busy = true
            message = "Saving edited copy…"
            scope.launch {
                try {
                    val output = withContext(Dispatchers.IO) { renderEdited(original, settings) }
                    val saved = withContext(Dispatchers.IO) { saveCopy(output, context) }
                    output.recycle()
                    message = if (saved) "Edited copy saved in Pictures/PIXORA."
                        else "Could not save the edited copy."
                } catch (_: OutOfMemoryError) {
                    message = "Not enough memory to save this edit. Try a smaller photo."
                } catch (e: Exception) {
                    message = e.localizedMessage ?: "Could not save the edited copy."
                } finally {
                    busy = false
                }
            }
        }
        val storagePermissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (granted) source?.let { performSave(it) }
            else message = "Storage permission is needed to save photos on Android 8 and 9."
        }
        Button(
            onClick = {
                val original = source ?: return@Button
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else {
                    performSave(original)
                }
            },
            enabled = source != null && !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save as new photo") }
        Text("The original image is not modified. Saving creates a separate JPEG copy.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun EditorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(String.format(Locale.US, "%.2f", value), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, enabled = enabled)
    }
}

private fun applyGeometry(source: Bitmap, state: EditState): Bitmap {
    var working = source
    val ratio = when (state.crop) {
        "1:1" -> 1f
        "4:3" -> 4f / 3f
        "16:9" -> 16f / 9f
        else -> 0f
    }
    if (ratio > 0f) {
        val currentRatio = working.width.toFloat() / working.height
        val width: Int
        val height: Int
        if (currentRatio > ratio) {
            height = working.height
            width = (height * ratio).toInt().coerceAtLeast(1)
        } else {
            width = working.width
            height = (width / ratio).toInt().coerceAtLeast(1)
        }
        working = Bitmap.createBitmap(working, (source.width - width) / 2, (source.height - height) / 2, width, height)
    }
    if (state.rotation != 0 || state.flipX || state.flipY) {
        val matrix = Matrix().apply {
            postRotate(state.rotation.toFloat())
            postScale(if (state.flipX) -1f else 1f, if (state.flipY) -1f else 1f)
        }
        val rotated = Bitmap.createBitmap(working, 0, 0, working.width, working.height, matrix, true)
        if (working !== source && rotated !== working) working.recycle()
        working = rotated
    }
    return working
}

private fun renderEdited(source: Bitmap, state: EditState): Bitmap {
    val working = applyGeometry(source, state)
    val result = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
    val sat = state.saturation
    val sr = 0.213f * (1f - sat)
    val sg = 0.715f * (1f - sat)
    val sb = 0.072f * (1f - sat)
    val c = state.contrast
    val offset = 128f * (1f - c) + state.brightness * 255f
    val matrix = ColorMatrix(floatArrayOf(
        (sr + sat) * c, sg * c, sb * c, 0f, offset,
        sr * c, (sg + sat) * c, sb * c, 0f, offset,
        sr * c, sg * c, (sb + sat) * c, 0f, offset,
        0f, 0f, 0f, 1f, 0f,
    ))
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) }
    Canvas(result).drawBitmap(working, 0f, 0f, paint)
    if (working !== source) working.recycle()
    return result
}

private fun saveCopy(bitmap: Bitmap, context: android.content.Context): Boolean {
    val name = "PIXORA_EDIT_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PIXORA")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    var complete = false
    try {
        val stream = resolver.openOutputStream(uri) ?: return false
        stream.use {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            resolver.update(uri, ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }, null, null)
        }
        complete = true
        return true
    } finally {
        if (!complete) resolver.delete(uri, null, null)
    }
}
