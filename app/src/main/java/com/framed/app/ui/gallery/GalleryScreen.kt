package com.framed.app.ui.gallery

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.framed.app.data.gallery.Photo
import com.framed.app.data.gallery.PhotoLoader
import com.framed.app.data.gallery.PhotoRepository
import com.framed.app.image.gallery.groupByDay
import com.framed.app.ui.components.findActivity
import com.framed.app.ui.components.openAppSettings
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val NONE = -1L

/**
 * The PIXORA gallery: a grid grouped by day, and a full-screen viewer.
 *
 * @param openPhotoId photo to open straight away (from the camera's thumbnail), or -1
 * @param onOpenHandled called once [openPhotoId] has been dealt with
 * @param onFullScreenChange tells the app shell to hide its tab bar while the viewer is open
 */
@Composable
fun GalleryScreen(
    openPhotoId: Long = NONE,
    onOpenHandled: () -> Unit = {},
    onFullScreenChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val repository = remember(context) { PhotoRepository(context) }
    var photos by remember { mutableStateOf<List<Photo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var viewerId by rememberSaveable { mutableLongStateOf(NONE) }
    var fullAccess by remember { mutableStateOf(GalleryPermissions.hasFullAccess(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val gridState = rememberLazyGridState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        fullAccess = GalleryPermissions.hasFullAccess(context)
        val activity = context.findActivity()
        denied = !fullAccess && activity != null &&
            !activity.shouldShowRequestPermissionRationale(GalleryPermissions.request[0])
        version++
    }

    // Reload when returning to the app and whenever the media library changes.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        fullAccess = GalleryPermissions.hasFullAccess(context)
        version++
    }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                version++
            }
        }
        context.contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer,
        )
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(version) {
        try {
            photos = withContext(Dispatchers.IO) { repository.load() }
            error = null
        } catch (e: SecurityException) {
            photos = emptyList()
            error = "Photo access is needed to show your PIXORA photos."
        } catch (e: Exception) {
            photos = emptyList()
            error = e.localizedMessage ?: "Could not read the photo library."
        }
    }

    val loaded = photos
    LaunchedEffect(openPhotoId, loaded) {
        if (openPhotoId != NONE && loaded != null) {
            if (loaded.any { it.id == openPhotoId }) viewerId = openPhotoId
            onOpenHandled()
        }
    }

    val viewing = viewerId != NONE && loaded?.any { it.id == viewerId } == true
    LaunchedEffect(viewing) { onFullScreenChange(viewing) }
    DisposableEffect(Unit) { onDispose { onFullScreenChange(false) } }

    when {
        loaded == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        viewing -> PhotoViewer(
            photos = loaded,
            currentId = viewerId,
            repository = repository,
            onCurrentChange = { viewerId = it },
            onClose = { viewerId = NONE },
            onChanged = { version++ },
        )
        else -> Column(Modifier.fillMaxSize()) {
            Text("Gallery", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
            if (!fullAccess) {
                AccessBanner(
                    denied = denied,
                    onAllow = {
                        if (denied) context.openAppSettings()
                        else permissionLauncher.launch(GalleryPermissions.request)
                    },
                )
            }
            if (loaded.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        error ?: "No photos yet. Take one with the camera and it will show up here.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                PhotoGrid(loaded, gridState, onOpen = { viewerId = it.id })
            }
        }
    }
}

@Composable
private fun AccessBanner(denied: Boolean, onAllow: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Allow photo access to also see photos from before you reinstalled PIXORA.",
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = onAllow) { Text(if (denied) "Open settings" else "Allow access") }
    }
}

@Composable
private fun PhotoGrid(photos: List<Photo>, state: LazyGridState, onOpen: (Photo) -> Unit) {
    val groups = remember(photos) {
        groupByDay(photos, System.currentTimeMillis(), ZoneId.systemDefault()) { it.takenMs }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(110.dp),
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (group in groups) {
            item(key = group.label, span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    group.label,
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            items(group.items, key = { it.id }) { photo -> Thumbnail(photo, onOpen) }
        }
    }
}

@Composable
private fun Thumbnail(photo: Photo, onOpen: (Photo) -> Unit) {
    val context = LocalContext.current
    val image by produceState(PhotoLoaderState.LOADING, photo.uri) {
        val bitmap = withContext(Dispatchers.IO) { PhotoLoader.thumbnail(context, photo.uri, THUMBNAIL_PX) }
        value = PhotoLoaderState(bitmap?.asImageBitmap(), failed = bitmap == null)
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClickLabel = "Open ${photo.name}") { onOpen(photo) },
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image.bitmap
        if (bitmap != null) {
            Image(bitmap, photo.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (image.failed) {
            Text("Unreadable", style = MaterialTheme.typography.labelSmall)
        }
    }
}

private const val THUMBNAIL_PX = 384
