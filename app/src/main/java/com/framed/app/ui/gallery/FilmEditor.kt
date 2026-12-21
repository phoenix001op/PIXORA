package com.framed.app.ui.gallery

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.framed.app.data.gallery.FilmBitmap
import com.framed.app.data.gallery.Photo
import com.framed.app.data.gallery.PhotoLoader
import com.framed.app.image.processing.FilmLooks
import com.framed.app.ui.theme.FramedAmber
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PREVIEW_PX = 960
private const val THUMB_PX = 160

/**
 * Pick a film look for [photo], see it on a preview, set its strength and save a copy. The original photo is
 * never changed. Previews are made from a reduced copy; the saved copy is processed at up to 4096 px.
 */
@Composable
internal fun FilmEditor(
    photo: Photo,
    busy: Boolean,
    message: String?,
    onClose: () -> Unit,
    onSave: (lookIndex: Int, intensity: Float) -> Unit,
) {
    val context = LocalContext.current
    var selected by rememberSaveable { mutableStateOf(0) }
    var intensity by rememberSaveable { mutableStateOf(1f) }
    BackHandler(onBack = onClose)

    var loadFailed by remember(photo.uri) { mutableStateOf(false) }
    val base by produceState<Bitmap?>(null, photo.uri) {
        loadFailed = false
        val decoded = withContext(Dispatchers.IO) {
            try {
                PhotoLoader.decode(context, photo.uri, PREVIEW_PX)
            } catch (e: Exception) {
                null
            } catch (e: OutOfMemoryError) {
                null
            }
        }
        if (decoded == null) loadFailed = true
        value = decoded
    }
    val thumbs by produceState(emptyList<ImageBitmap>(), base) {
        val source = base ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val scale = THUMB_PX.toFloat() / max(source.width, source.height)
            val small = Bitmap.createScaledBitmap(
                source, max(1, (source.width * scale).roundToInt()), max(1, (source.height * scale).roundToInt()), true,
            )
            try {
                FilmLooks.all.map { FilmBitmap.apply(small, it, 1f).asImageBitmap() }
            } finally {
                if (small !== source) small.recycle()
            }
        }
    }
    // The look is processed once, at full strength. The strength slider only changes how much of it is drawn
    // over the original (the same result as processing at that strength), so dragging it needs no processing.
    val original = remember(base) { base?.asImageBitmap() }
    val styled by produceState<ImageBitmap?>(null, base, selected) {
        value = null
        val source = base ?: return@produceState
        value = withContext(Dispatchers.Default) {
            FilmBitmap.apply(source, FilmLooks.all[selected], 1f).asImageBitmap()
        }
    }

    val look = FilmLooks.all[selected]
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text("Film looks", color = Color.White, style = MaterialTheme.typography.titleSmall)
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val shown = original
            if (shown != null) {
                Image(shown, "Original photo", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                styled?.let {
                    Image(
                        it, "${look.name} preview", Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit, alpha = intensity,
                    )
                }
                if (styled == null && !look.isIdentity) CircularProgressIndicator()
            } else if (loadFailed) {
                Text("Could not load this photo.", color = Color.White)
            } else {
                Text("Loading…", color = Color.White)
            }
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

        Text(
            "${look.name} · ${look.description}",
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            color = Color.White,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (!look.isIdentity) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Strength ${(intensity * 100).roundToInt()}%", color = Color.White,
                    style = MaterialTheme.typography.labelMedium)
                Slider(value = intensity, onValueChange = { intensity = it }, modifier = Modifier.weight(1f).padding(start = 12.dp))
            }
        }

        LazyRow(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(FilmLooks.all) { index, item ->
                val shape = RoundedCornerShape(10.dp)
                Column(
                    Modifier.clickable(onClickLabel = "Use ${item.name}") { selected = index },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(68.dp).clip(shape)
                            .border(if (index == selected) 2.dp else 0.dp, FramedAmber, shape)
                            .background(Color(0xFF1C1A17)),
                    ) {
                        thumbs.getOrNull(index)?.let {
                            Image(it, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                    Text(
                        item.name, Modifier.size(width = 68.dp, height = 28.dp).padding(top = 2.dp),
                        color = if (index == selected) FramedAmber else Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onClose, enabled = !busy) { Text("Cancel") }
            Button(onClick = { onSave(selected, intensity) }, enabled = !busy && !look.isIdentity && base != null) {
                Text(if (busy) "Saving…" else "Save copy")
            }
        }
    }
}
