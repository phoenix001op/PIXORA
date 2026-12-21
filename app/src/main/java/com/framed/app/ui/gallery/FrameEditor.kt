package com.framed.app.ui.gallery

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.framed.app.data.gallery.FrameBitmap
import com.framed.app.data.gallery.Photo
import com.framed.app.data.gallery.PhotoLoader
import com.framed.app.image.frames.DateStamp
import com.framed.app.image.frames.FrameStyles
import com.framed.app.image.frames.StampColour
import com.framed.app.image.frames.StampCorner
import com.framed.app.image.frames.StampFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PREVIEW_PX = 960

/**
 * Pick a frame and an optional date stamp for [photo], see it on a preview and save a copy. The date is the
 * photo's capture date. The original is never changed.
 */
@Composable
internal fun FrameEditor(
    photo: Photo,
    busy: Boolean,
    message: String?,
    onClose: () -> Unit,
    onSave: (styleIndex: Int, stamp: DateStamp?) -> Unit,
) {
    val context = LocalContext.current
    var frame by rememberSaveable { mutableStateOf(1) }
    var stampOn by rememberSaveable { mutableStateOf(false) }
    var corner by rememberSaveable { mutableStateOf(StampCorner.BOTTOM_RIGHT) }
    var format by rememberSaveable { mutableStateOf(StampFormat.LONG) }
    var colour by rememberSaveable { mutableStateOf(StampColour.AMBER) }
    BackHandler(onBack = onClose)

    var loadFailed by remember(photo.uri) { mutableStateOf(false) }
    val stamp = if (stampOn) DateStamp(photo.takenMs, corner, format, colour) else null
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
    val preview by produceState<ImageBitmap?>(null, base, frame, stamp) {
        val source = base ?: return@produceState
        value = withContext(Dispatchers.Default) {
            FrameBitmap.render(source, FrameStyles.all[frame], stamp).asImageBitmap()
        }
    }

    val style = FrameStyles.all[frame]
    val nothingToSave = style.isNone && !stampOn
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text("Frame and date", color = Color.White, style = MaterialTheme.typography.titleSmall)
        }

        Box(Modifier.weight(1f).fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
            val shown = preview
            if (shown != null) {
                Image(shown, "Framed preview", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else if (loadFailed) {
                Text("Could not load this photo.", color = Color.White)
            } else {
                CircularProgressIndicator()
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
            "${style.name} · ${style.description}",
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(FrameStyles.all.size) { index ->
                FilterChip(
                    selected = index == frame, onClick = { frame = index },
                    label = { Text(FrameStyles.all[index].name) },
                )
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Print the date", Modifier.weight(1f), color = Color.White)
            Switch(checked = stampOn, onCheckedChange = { stampOn = it })
        }
        if (stampOn) {
            ChipRow(StampCorner.entries, corner, { it.label }) { corner = it }
            ChipRow(StampFormat.entries, format, { it.label }) { format = it }
            ChipRow(StampColour.entries, colour, { it.label }) { colour = it }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onClose, enabled = !busy) { Text("Cancel") }
            Button(onClick = { onSave(frame, stamp) }, enabled = !busy && !nothingToSave && base != null) {
                Text(if (busy) "Saving…" else "Save copy")
            }
        }
    }
}

@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options) { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}
