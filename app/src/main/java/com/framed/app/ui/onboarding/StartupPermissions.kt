package com.framed.app.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.framed.app.ui.components.findActivity
import com.framed.app.ui.components.openAppSettings
import com.framed.app.ui.gallery.GalleryPermissions

private const val PREFS = "pixora_startup"
private const val KEY_ASKED = "asked_permissions"

/**
 * The first thing PIXORA shows: one screen that asks for camera and photo access together.
 *
 * - Camera is required. Without it this screen stays.
 * - Photos is optional (it only brings back photos from before a reinstall). If it is refused the app opens
 *   anyway, and the Gallery explains how to allow it later.
 * - Once both have been asked for, the screen is not shown again unless the camera permission is lost.
 */
@Composable
fun StartupPermissions(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var cameraGranted by remember { mutableStateOf(context.has(Manifest.permission.CAMERA)) }
    var photosGranted by remember { mutableStateOf(GalleryPermissions.hasFullAccess(context)) }
    var asked by remember { mutableStateOf(prefs.getBoolean(KEY_ASKED, false)) }
    var cameraPermanentlyDenied by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        cameraGranted = context.has(Manifest.permission.CAMERA)
        photosGranted = GalleryPermissions.hasFullAccess(context)
        asked = true
        prefs.edit().putBoolean(KEY_ASKED, true).apply()
        val activity = context.findActivity()
        cameraPermanentlyDenied = !cameraGranted && activity != null &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
    }

    // Picks up changes made in the system settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        cameraGranted = context.has(Manifest.permission.CAMERA)
        photosGranted = GalleryPermissions.hasFullAccess(context)
    }

    if (cameraGranted && (photosGranted || asked)) {
        content()
        return
    }

    val cameraRefused = asked && !cameraGranted
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (cameraRefused) "Camera access is needed" else "Welcome to PIXORA",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            if (cameraRefused) {
                "PIXORA is a camera app, so it cannot work without the camera. " +
                    if (cameraPermanentlyDenied) "Open settings, tap Permissions and allow Camera."
                    else "Please allow it to continue."
            } else {
                "To get started, allow these two things:"
            },
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Reason("Camera", "Shows the live preview and takes your photos.", granted = cameraGranted)
        Reason(
            "Photos",
            "Shows your PIXORA photos in the gallery, including ones taken before you reinstalled. Optional.",
            granted = photosGranted,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Your photos stay on your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (cameraRefused && cameraPermanentlyDenied) context.openAppSettings()
                else launcher.launch(permissionsToAsk())
            },
        ) {
            Text(
                when {
                    cameraRefused && cameraPermanentlyDenied -> "Open settings"
                    cameraRefused -> "Try again"
                    else -> "Allow camera and photos"
                },
            )
        }
    }
}

@Composable
private fun Reason(title: String, text: String, granted: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            if (granted) "$title ✓" else title,
            style = MaterialTheme.typography.titleMedium,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Camera and photo library access, plus the write access Android 8 and 9 need to save photos. */
private fun permissionsToAsk(): Array<String> {
    val list = mutableListOf(Manifest.permission.CAMERA)
    list += GalleryPermissions.request
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) list += Manifest.permission.WRITE_EXTERNAL_STORAGE
    return list.distinct().toTypedArray()
}

private fun Context.has(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
