package com.framed.app.ui.gallery

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.framed.app.data.gallery.DeleteResult
import com.framed.app.data.gallery.Photo
import com.framed.app.data.gallery.PhotoLoader
import com.framed.app.data.gallery.PhotoRepository
import com.framed.app.image.frames.DateStamp
import com.framed.app.image.frames.FrameStyles
import com.framed.app.image.frames.StampColour
import com.framed.app.image.frames.StampCorner
import com.framed.app.image.frames.StampFormat
import com.framed.app.image.processing.FilmLooks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Long side of the image shown in the viewer; enough detail for zooming without decoding full size. */
private const val VIEW_PX = 2560

private enum class ViewerDialog { NONE, DELETE, DETAILS, EXPORT }

/** Full-screen viewer: swipe between photos, pinch to zoom, share, export, details and delete. */
@Composable
internal fun PhotoViewer(
    photos: List<Photo>,
    currentId: Long,
    repository: PhotoRepository,
    onCurrentChange: (Long) -> Unit,
    onClose: () -> Unit,
    onChanged: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = photos.firstOrNull { it.id == currentId } ?: return
    var dialog by rememberSaveable { mutableStateOf(ViewerDialog.NONE) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    // The photo a system prompt is about, kept in case the activity is recreated while it is open.
    var pendingId by rememberSaveable { mutableStateOf(-1L) }
    var retryAfterConsent by rememberSaveable { mutableStateOf(false) }
    // Export choice waiting for the storage permission (Android 8 and 9).
    var pendingEdge by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingQuality by rememberSaveable { mutableStateOf(0) }
    var filmOpen by rememberSaveable { mutableStateOf(false) }
    var pendingLook by rememberSaveable { mutableStateOf(0) }
    var frameOpen by rememberSaveable { mutableStateOf(false) }
    var pendingFrameIndex by rememberSaveable { mutableStateOf(-1) }
    var pendingStampTakenMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingStampCorner by rememberSaveable { mutableStateOf(StampCorner.BOTTOM_RIGHT) }
    var pendingStampFormat by rememberSaveable { mutableStateOf(StampFormat.LONG) }
    var pendingStampColour by rememberSaveable { mutableStateOf(StampColour.AMBER) }
    var pendingStrength by rememberSaveable { mutableStateOf(1f) }

    BackHandler(onBack = onClose)
    LaunchedEffect(message) {
        if (message != null) {
            delay(4_000)
            message = null
        }
    }

    /** Leaves the deleted photo: moves to its neighbour, or back to the grid when it was the last one. */
    fun removed(id: Long) {
        val index = photos.indexOfFirst { it.id == id }
        val next = photos.getOrNull(index + 1) ?: photos.getOrNull(index - 1)
        if (next == null) onClose() else onCurrentChange(next.id)
        onChanged()
    }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val id = pendingId
        val photo = photos.firstOrNull { it.id == id }
        if (retryAfterConsent && photo != null) {
            scope.launch {
                try {
                    val outcome = withContext(Dispatchers.IO) { repository.delete(photo) }
                    if (outcome == DeleteResult.Done) removed(id) else message = "Could not delete this photo."
                } catch (_: Exception) {
                    message = "Could not delete this photo."
                }
            }
        } else {
            removed(id)
        }
    }

    fun delete(photo: Photo) {
        scope.launch {
            try {
                when (val outcome = withContext(Dispatchers.IO) { repository.delete(photo) }) {
                    DeleteResult.Done -> removed(photo.id)
                    DeleteResult.Failed -> message = "Could not delete this photo."
                    is DeleteResult.NeedsConsent -> {
                        pendingId = photo.id
                        retryAfterConsent = outcome.retryAfterConsent
                        consentLauncher.launch(IntentSenderRequest.Builder(outcome.sender).build())
                    }
                }
            } catch (e: Exception) {
                message = "Could not delete this photo."
            }
        }
    }

    fun export(photo: Photo, maxEdge: Int?, quality: Int) {
        if (busy) return
        busy = true
        scope.launch {
            message = try {
                withContext(Dispatchers.IO) { repository.export(photo, maxEdge, quality) }
                onChanged()
                "Copy saved to Pictures/PIXORA"
            } catch (e: OutOfMemoryError) {
                "Not enough memory for this size. Try a smaller one."
            } catch (e: Exception) {
                e.localizedMessage ?: "Could not export this photo."
            }
            busy = false
        }
    }

    fun film(photo: Photo, lookIndex: Int, strength: Float) {
        if (busy) return
        busy = true
        scope.launch {
            val look = FilmLooks.all[lookIndex]
            message = try {
                withContext(Dispatchers.IO) { repository.applyLook(photo, look, strength) }
                onChanged()
                filmOpen = false
                "${look.name} copy saved to Pictures/PIXORA"
            } catch (e: OutOfMemoryError) {
                "Not enough memory to process this photo."
            } catch (e: Exception) {
                e.localizedMessage ?: "Could not apply this look."
            }
            busy = false
        }
    }

    fun frame(photo: Photo, styleIndex: Int, stamp: DateStamp?) {
        if (busy) return
        busy = true
        scope.launch {
            val style = FrameStyles.all[styleIndex]
            message = try {
                withContext(Dispatchers.IO) { repository.applyFrame(photo, style, stamp) }
                onChanged()
                frameOpen = false
                "Framed copy saved to Pictures/PIXORA"
            } catch (e: OutOfMemoryError) {
                "Not enough memory to process this photo."
            } catch (e: Exception) {
                e.localizedMessage ?: "Could not frame this photo."
            }
            busy = false
        }
    }

    // Android 8 and 9 need storage permission to change the shared photo library.
    val deletePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val photo = photos.firstOrNull { it.id == pendingId }
        if (granted && photo != null) delete(photo)
        else if (!granted) message = "Storage permission is needed to delete photos."
    }
    val exportPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val photo = photos.firstOrNull { it.id == pendingId }
        if (granted && photo != null) export(photo, pendingEdge, pendingQuality)
        else if (!granted) message = "Storage permission is needed to save copies."
    }

    val filmPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val photo = photos.firstOrNull { it.id == pendingId }
        if (granted && photo != null) film(photo, pendingLook, pendingStrength)
        else if (!granted) message = "Storage permission is needed to save copies."
    }

    val framePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val photo = photos.firstOrNull { it.id == pendingId }
        if (granted && photo != null && pendingFrameIndex >= 0) {
            val stamp = pendingStampTakenMs?.let {
                DateStamp(it, pendingStampCorner, pendingStampFormat, pendingStampColour)
            }
            frame(photo, pendingFrameIndex, stamp)
        } else if (!granted) {
            message = "Storage permission is needed to save copies."
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                current.name,
                Modifier.weight(1f),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // A new pager when photos are added or removed, positioned on the current photo.
            key(photos.size, photos.first().id) {
                var zoomed by remember { mutableStateOf(false) }
                val pager = rememberPagerState(
                    initialPage = photos.indexOfFirst { it.id == currentId }.coerceAtLeast(0),
                ) { photos.size }
                LaunchedEffect(pager.settledPage) {
                    val shown = photos.getOrNull(pager.settledPage)
                    if (shown != null && shown.id != currentId) {
                        zoomed = false
                        onCurrentChange(shown.id)
                    }
                }
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = !zoomed,
                    key = { photos[it].id },
                ) { page ->
                    ViewerPage(photos[page], active = page == pager.settledPage, onZoomedChange = { zoomed = it })
                }
            }
            if (busy) CircularProgressIndicator()
            message?.let {
                Text(
                    it,
                    Modifier.align(Alignment.BottomCenter).padding(12.dp)
                        .background(Color(0xCC1C1A17)).padding(horizontal = 12.dp, vertical = 8.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // Six actions share the width equally and keep their label on one line. Equal weights with small
        // padding fit a 360 dp phone; before, fixed-width buttons pushed "Delete" off the edge or wrapped it
        // to "Dele / te" on narrow screens.
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
            ViewerAction("Share", Modifier.weight(1f)) {
                if (!share(context, current)) message = "Could not share this photo."
            }
            ViewerAction("Film", Modifier.weight(1f), enabled = !busy) { filmOpen = true }
            ViewerAction("Frame", Modifier.weight(1f), enabled = !busy) { frameOpen = true }
            ViewerAction("Export", Modifier.weight(1f), enabled = !busy) { dialog = ViewerDialog.EXPORT }
            ViewerAction("Details", Modifier.weight(1f)) { dialog = ViewerDialog.DETAILS }
            ViewerAction("Delete", Modifier.weight(1f), enabled = !busy) { dialog = ViewerDialog.DELETE }
        }
    }
        if (filmOpen) {
            FilmEditor(
                photo = current,
                busy = busy,
                message = message,
                onClose = { filmOpen = false },
                onSave = { lookIndex, strength ->
                    if (needsStoragePermission(context)) {
                        pendingId = current.id
                        pendingLook = lookIndex
                        pendingStrength = strength
                        filmPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        film(current, lookIndex, strength)
                    }
                },
            )
        }
        if (frameOpen) {
            FrameEditor(
                photo = current,
                busy = busy,
                message = message,
                onClose = { frameOpen = false },
                onSave = { styleIndex, stamp ->
                    if (needsStoragePermission(context)) {
                        pendingId = current.id
                        pendingFrameIndex = styleIndex
                        pendingStampTakenMs = stamp?.dateMs
                        if (stamp != null) {
                            pendingStampCorner = stamp.corner
                            pendingStampFormat = stamp.format
                            pendingStampColour = stamp.colour
                        }
                        framePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        frame(current, styleIndex, stamp)
                    }
                },
            )
        }
    }

    val close = { dialog = ViewerDialog.NONE }
    when (dialog) {
        ViewerDialog.NONE -> Unit
        ViewerDialog.DELETE -> DeleteDialog(current.name, onDismiss = close) {
            close()
            if (needsStoragePermission(context)) {
                pendingId = current.id
                deletePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                delete(current)
            }
        }
        ViewerDialog.DETAILS -> DetailsDialog(current, repository, onDismiss = close)
        ViewerDialog.EXPORT -> ExportDialog(onDismiss = close) { maxEdge, quality ->
            close()
            if (needsStoragePermission(context)) {
                pendingId = current.id
                pendingEdge = maxEdge
                pendingQuality = quality
                exportPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                export(current, maxEdge, quality)
            }
        }
    }
}

/** One viewer action: a text button that never wraps its label and has little side padding. */
@Composable
private fun ViewerAction(label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
    ) {
        Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ViewerPage(photo: Photo, active: Boolean, onZoomedChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val image by produceState(PhotoLoaderState.LOADING, photo.uri) {
        value = withContext(Dispatchers.IO) {
            try {
                PhotoLoaderState(PhotoLoader.decode(context, photo.uri, VIEW_PX).asImageBitmap(), failed = false)
            } catch (e: OutOfMemoryError) {
                PhotoLoaderState(null, failed = true)
            } catch (e: Exception) {
                PhotoLoaderState(null, failed = true)
            }
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val bitmap = image.bitmap
        when {
            bitmap != null -> ZoomableImage(bitmap, photo.name, active, onZoomedChange, Modifier.fillMaxSize())
            image.failed -> Text("This photo cannot be shown.", color = Color.White)
            else -> CircularProgressIndicator()
        }
    }
}

private fun needsStoragePermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
        PackageManager.PERMISSION_GRANTED

/** Opens the system share sheet. Returns false when the photo could not be handed over. */
private fun share(context: Context, photo: Photo): Boolean = try {
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/jpeg")
        .putExtra(Intent.EXTRA_STREAM, photo.uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(photo.name, photo.uri)
    context.startActivity(Intent.createChooser(send, "Share photo"))
    true
} catch (e: Exception) {
    false
}
