package com.framed.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.framed.app.R
import com.framed.app.ai.detection.PerformanceMode
import com.framed.app.data.camera.CameraAspect
import com.framed.app.data.settings.AppSettings

/** Settings: how the camera opens, detection performance and a reset. All values are saved on the phone. */
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val settings = remember(context) { AppSettings(context) }
    var grid by remember { mutableStateOf(settings.gridOn) }
    var level by remember { mutableStateOf(settings.levelOn) }
    var faces by remember { mutableStateOf(settings.facesOn) }
    var objects by remember { mutableStateOf(settings.objectsOn) }
    var hints by remember { mutableStateOf(settings.hintsOn) }
    var aspect by remember { mutableStateOf(settings.aspect) }
    var performance by remember { mutableStateOf(settings.performance) }
    var confirmReset by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.nav_settings), style = MaterialTheme.typography.titleLarge)

        Section("Camera opens with")
        Text(
            "The camera remembers what you leave on. You can set it here too.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
        Toggle("Grid (rule of thirds)", grid) { grid = it; settings.gridOn = it }
        Toggle("Level", level) { level = it; settings.levelOn = it }
        Toggle("Face detection", faces) { faces = it; settings.facesOn = it }
        Toggle("Object detection", objects) { objects = it; settings.objectsOn = it }
        Toggle("Composition hints", hints) { hints = it; settings.hintsOn = it }

        Text("Photo ratio", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in CameraAspect.entries) {
                FilterChip(
                    selected = aspect == option,
                    onClick = { aspect = option; settings.aspect = option },
                    label = { Text(option.label) },
                )
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Section("Performance")
        Text(
            "Controls how often the camera analyses frames for faces and objects. It does not change " +
                "photo quality. It only matters while detection is on.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
        for (mode in PerformanceMode.entries) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = performance == mode,
                    onClick = { performance = mode; settings.performance = mode },
                    label = { Text(mode.label) },
                )
                Text(
                    mode.description, Modifier.padding(start = 12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Section("About")
        Text(
            "PIXORA keeps photos on your phone. Detection runs on the phone with bundled models. ML Kit sends " +
                "diagnostic data to Google; see the README for details.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
        OutlinedButton(onClick = { confirmReset = true }, Modifier.padding(top = 8.dp)) { Text("Reset settings") }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset settings?") },
            text = { Text("Everything above goes back to its default. Your photos are not touched.") },
            confirmButton = {
                TextButton(onClick = {
                    settings.reset()
                    grid = false; level = false; faces = false; objects = false; hints = false
                    aspect = settings.aspect
                    performance = settings.performance
                    confirmReset = false
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
