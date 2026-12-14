package com.framed.app.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.framed.app.data.gallery.Photo
import com.framed.app.data.gallery.PhotoRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun DeleteDialog(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete photo?") },
        text = { Text("$name will be permanently removed from this phone.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun DetailsDialog(photo: Photo, repository: PhotoRepository, onDismiss: () -> Unit) {
    val lines by produceState(emptyList<Pair<String, String>>(), photo.id) {
        value = withContext(Dispatchers.IO) { repository.details(photo) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Details") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for ((label, value) in lines) {
                    Text(label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Size (long side; null = full) and JPEG quality for an exported copy. */
@Composable
internal fun ExportDialog(onDismiss: () -> Unit, onExport: (maxEdge: Int?, quality: Int) -> Unit) {
    var size by rememberSaveable { mutableStateOf(0) }
    var quality by rememberSaveable { mutableStateOf(0) }
    val sizes = listOf("Full size" to null, "2048 px" to 2048, "1080 px" to 1080)
    val qualities = listOf("High (95)" to 95, "Medium (85)" to 85, "Small file (70)" to 70)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export a copy") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Size (long side)", style = MaterialTheme.typography.labelMedium)
                sizes.forEachIndexed { i, (label, _) -> Choice(label, size == i) { size = i } }
                Text("JPEG quality", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium)
                qualities.forEachIndexed { i, (label, _) -> Choice(label, quality == i) { quality = i } }
            }
        },
        confirmButton = {
            TextButton(onClick = { onExport(sizes[size].second, qualities[quality].second) }) { Text("Save copy") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onSelect).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label)
    }
}
