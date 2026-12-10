package com.framed.app.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.framed.app.R
import com.framed.app.data.camera.CameraAspect
import com.framed.app.data.camera.CameraCapabilities
import com.framed.app.data.camera.CameraController
import com.framed.app.data.camera.ManualCameraSettings
import com.framed.app.data.camera.formatShutterNanos
import com.framed.app.ui.components.PermissionGate
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun CameraScreen() {
    PermissionGate(
        permission = Manifest.permission.CAMERA,
        title = stringResource(R.string.permission_camera_title),
        rationale = stringResource(R.string.permission_camera_rationale),
    ) { LiveCameraScreen() }
}

@Composable
private fun LiveCameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember(context) { CameraController(context) }
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val ratios = remember { CameraAspect.entries.toList() }
    // Preview frame and saved photo share this orientation-aware ratio (see CameraAspect).
    val portrait = LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE

    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var aspect by remember { mutableStateOf(ratios[0]) }
    var capabilities by remember { mutableStateOf<CameraCapabilities?>(null) }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isCapturing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var flashMode by remember { mutableStateOf(ImageCapture.FLASH_MODE_OFF) }
    var zoom by remember { mutableStateOf(1f) }
    var exposure by remember { mutableStateOf(0f) }
    var manualExpanded by remember { mutableStateOf(false) }
    var restoreAutoExposureOnReady by remember { mutableStateOf(false) }
    var manualDraftIso by remember { mutableStateOf(100f) }
    var manualDraftExposure by remember { mutableStateOf(10_000_000f) }
    var manualDraftFocus by remember { mutableStateOf(0f) }
    var manualSettings by remember { mutableStateOf(ManualCameraSettings()) }
    var focusMessage by remember { mutableStateOf<String?>(null) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusOk by remember { mutableStateOf<Boolean?>(null) } // null while focusing
    var hasBack by remember { mutableStateOf(true) }
    var hasFront by remember { mutableStateOf(true) }

    fun capturePhoto() {
        if (!cameraReady || isCapturing) return
        isCapturing = true
        statusMessage = null
        controller.takePhoto(
            verifyManual = manualSettings.enabled,
            onSaved = { _, verification ->
                isCapturing = false
                val saved = context.getString(R.string.camera_photo_saved)
                statusMessage = if (verification != null) "$saved ($verification)" else saved
            },
            onFailure = { message ->
                isCapturing = false
                statusMessage = message
            },
        )
    }

    LaunchedEffect(focusMessage) {
        if (focusMessage != null) {
            delay(1_300)
            focusMessage = null
            focusPoint = null
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) capturePhoto()
        else statusMessage = context.getString(R.string.camera_storage_permission_denied)
    }

    DisposableEffect(controller, previewView, lifecycleOwner, lensFacing, aspect, portrait, manualSettings) {
        cameraReady = false
        capabilities = null
        cameraError = null
        controller.bind(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            lensFacing = lensFacing,
            aspect = aspect,
            portrait = portrait,
            manualSettings = manualSettings,
            onReady = { caps ->
                capabilities = caps
                cameraReady = true
                cameraError = null
                val restoredZoom = zoom.coerceIn(caps.minZoom, caps.maxZoom)
                zoom = restoredZoom
                controller.setZoom(restoredZoom) { message -> statusMessage = message }

                if (!caps.hasFlash) flashMode = ImageCapture.FLASH_MODE_OFF
                // Flash cannot fire with auto-exposure off, so manual exposure always captures without flash.
                controller.setFlashMode(if (manualSettings.enabled) ImageCapture.FLASH_MODE_OFF else flashMode)

                if (!manualSettings.enabled) {
                    val restoringAuto = restoreAutoExposureOnReady
                    val requestedExposure = if (restoringAuto) 0f else exposure
                    val restoredExposure = requestedExposure.coerceIn(
                        caps.exposureMin.toFloat(), caps.exposureMax.toFloat()
                    )
                    exposure = restoredExposure
                    // A freshly bound CameraX camera starts at 0 EV. Avoid issuing a
                    // competing exposure request while returning from manual AE-off mode.
                    if (!restoringAuto && restoredExposure.roundToInt() != 0) {
                        controller.setExposure(restoredExposure.roundToInt()) { message -> statusMessage = message }
                    }
                }
                restoreAutoExposureOnReady = false

                if (!caps.supportsManualSensor && manualSettings.enabled) {
                    manualSettings = ManualCameraSettings()
                    statusMessage = "Manual sensor controls are not supported by this camera."
                }
            },
            onError = { message ->
                cameraReady = false
                cameraError = message
            },
            onLenses = { back, front ->
                hasBack = back
                hasFront = front
                // Requested lens missing but the other exists (for example a front-only tablet): switch to it.
                if (lensFacing == CameraSelector.LENS_FACING_BACK && !back && front) {
                    lensFacing = CameraSelector.LENS_FACING_FRONT
                } else if (lensFacing == CameraSelector.LENS_FACING_FRONT && !front && back) {
                    lensFacing = CameraSelector.LENS_FACING_BACK
                }
            },
        )
        onDispose {
            cameraReady = false
            controller.unbind()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(stringResource(R.string.camera_title), color = Color.White,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (lensFacing == CameraSelector.LENS_FACING_BACK) stringResource(R.string.camera_rear_lens)
                    else stringResource(R.string.camera_front_lens),
                    color = Color.LightGray, style = MaterialTheme.typography.labelMedium,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (capabilities?.hasFlash == true && !manualSettings.enabled) {
                    TextButton(onClick = {
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                        controller.setFlashMode(flashMode)
                    }) {
                        Text(when (flashMode) {
                            ImageCapture.FLASH_MODE_AUTO -> "Flash Auto"
                            ImageCapture.FLASH_MODE_ON -> "Flash On"
                            else -> "Flash Off"
                        }, color = Color.White)
                    }
                }
                if (hasBack && hasFront) FilledIconButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                            CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                        flashMode = ImageCapture.FLASH_MODE_OFF
                        manualSettings = ManualCameraSettings()
                    },
                    enabled = !isCapturing,
                ) {
                    Icon(Icons.Filled.Cameraswitch, contentDescription = stringResource(R.string.camera_switch_lens))
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            ratios.forEach { choice ->
                TextButton(onClick = { aspect = choice }, enabled = aspect != choice) {
                    Text(choice.label, color = if (aspect == choice) Color(0xFFFFD180) else Color.White)
                }
            }
        }

        // The frame below has exactly the selected ratio, so what you see is what gets saved.
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
        Box(
            modifier = Modifier
                .aspectRatio(aspect.widthOverHeight(portrait))
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF151515)),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize().pointerInput(cameraReady) {
                    detectTapGestures { point ->
                        if (!cameraReady) return@detectTapGestures
                        val manualFocusActive = manualSettings.enabled &&
                            (capabilities?.minFocusDistance ?: 0f) > 0f
                        if (manualFocusActive) {
                            focusPoint = null
                            focusMessage = "Manual focus is on. Use Auto to tap-focus."
                        } else {
                            focusPoint = point
                            focusOk = null
                            focusMessage = "Focusing…"
                            controller.focus(
                                previewView, point.x, point.y,
                                onComplete = { focused ->
                                    focusOk = focused
                                    focusMessage = if (focused) "Focused" else "Could not lock focus here"
                                },
                                onFailure = { message ->
                                    focusOk = false
                                    focusMessage = message
                                },
                            )
                        }
                    }
                },
            )
            if (!cameraReady && cameraError == null) {
                Surface(color = Color(0xCC202020), shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        Text("Starting camera…", color = Color.White)
                    }
                }
            }
            cameraError?.let {
                Surface(Modifier.padding(20.dp), color = Color(0xE6202020), shape = RoundedCornerShape(16.dp)) {
                    Text(it, Modifier.padding(20.dp), color = Color.White)
                }
            }
            focusPoint?.let { p ->
                val ringColor = when (focusOk) {
                    true -> Color(0xFF9FE3B0)
                    false -> Color(0xFFFFB4AB)
                    null -> Color(0xFFFFD180)
                }
                Box(
                    Modifier
                        .offset { IntOffset(p.x.roundToInt() - 32.dp.roundToPx(), p.y.roundToInt() - 32.dp.roundToPx()) }
                        .size(64.dp)
                        .border(2.dp, ringColor, CircleShape),
                )
            }
            focusMessage?.let {
                Surface(Modifier.align(Alignment.TopCenter).padding(10.dp),
                    color = Color(0xAA202020), shape = RoundedCornerShape(8.dp)) {
                    Text(it, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = Color.White)
                }
            }
        }
        }

        // Controls scroll inside a bounded panel so the preview and shutter always stay on screen.
        Column(Modifier.fillMaxWidth().heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
        val caps = capabilities
        if (caps != null && cameraReady) {
            if (caps.maxZoom > caps.minZoom) {
                Text("Zoom  ${"%.1f".format(zoom)}×", color = Color.White, style = MaterialTheme.typography.labelMedium)
                Slider(value = zoom.coerceIn(caps.minZoom, caps.maxZoom),
                    onValueChange = { zoom = it; controller.setZoom(it) { message -> statusMessage = message } },
                    valueRange = caps.minZoom..caps.maxZoom)
            }
            if (!manualSettings.enabled && caps.exposureMin < caps.exposureMax) {
                Text("Exposure  ${"%.2f".format(exposure.roundToInt() * caps.exposureStep)} EV", color = Color.White,
                    style = MaterialTheme.typography.labelMedium)
                Slider(value = exposure.coerceIn(caps.exposureMin.toFloat(), caps.exposureMax.toFloat()),
                    steps = (caps.exposureMax - caps.exposureMin - 1).coerceAtLeast(0),
                    onValueChange = { exposure = it; controller.setExposure(it.roundToInt()) { message -> statusMessage = message } },
                    valueRange = caps.exposureMin.toFloat()..caps.exposureMax.toFloat())
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Manual controls", color = Color.White, style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = { manualExpanded = !manualExpanded }) {
                    Text(if (manualExpanded) "Hide" else "Advanced", color = Color(0xFFFFD180))
                }
            }
            if (manualExpanded) {
                if (!caps.supportsManualSensor) {
                    Text("This camera does not report manual sensor support. Automatic mode remains active.",
                        color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (manualSettings.enabled) "Manual mode" else "Automatic mode", color = Color.White)
                        Spacer(Modifier.weight(1f))
                        Button(onClick = {
                            if (manualSettings.enabled) {
                                manualSettings = ManualCameraSettings()
                                manualDraftIso = 100f
                                manualDraftExposure = 10_000_000f
                                manualDraftFocus = 0f
                                exposure = 0f
                                restoreAutoExposureOnReady = true
                                statusMessage = "Automatic exposure and focus restored."
                            } else {
                                manualSettings = ManualCameraSettings(
                                    enabled = true,
                                    iso = manualDraftIso.roundToInt().coerceIn(caps.minIso, caps.maxIso),
                                    exposureTimeNanos = manualDraftExposure.toLong().coerceIn(caps.minExposureNanos, caps.maxExposureNanos),
                                    focusDistance = manualDraftFocus.coerceIn(0f, caps.minFocusDistance),
                                )
                                statusMessage = "Manual mode enabled. Apply your settings when ready."
                            }
                        }) { Text(if (manualSettings.enabled) "Use Auto" else "Enable Manual") }
                    }
                    if (caps.minFocusDistance > 0f) {
                        Text("Focus distance", color = Color.White, style = MaterialTheme.typography.labelSmall)
                        Slider(manualDraftFocus.coerceIn(0f, caps.minFocusDistance),
                            { manualDraftFocus = it },
                            valueRange = 0f..caps.minFocusDistance)
                    }
                    Text("ISO: ${manualDraftIso.roundToInt()}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    if (caps.maxIso > caps.minIso) {
                        Slider(manualDraftIso.coerceIn(caps.minIso.toFloat(), caps.maxIso.toFloat()),
                            { manualDraftIso = it },
                            valueRange = caps.minIso.toFloat()..caps.maxIso.toFloat())
                    }
                    Text("Shutter: ${formatShutterNanos(manualDraftExposure.toLong())}",
                        color = Color.White, style = MaterialTheme.typography.labelSmall)
                    if (caps.maxExposureNanos > caps.minExposureNanos) {
                        // Logarithmic scale: shutter speeds span several orders of magnitude.
                        Slider(
                            value = ln(manualDraftExposure.coerceIn(
                                caps.minExposureNanos.toFloat().coerceAtLeast(1f), caps.maxExposureNanos.toFloat())),
                            onValueChange = { manualDraftExposure = exp(it) },
                            valueRange = ln(caps.minExposureNanos.toFloat().coerceAtLeast(1f))..ln(caps.maxExposureNanos.toFloat()),
                        )
                    }
                    Button(onClick = {
                        if (manualSettings.enabled) manualSettings = ManualCameraSettings(
                            enabled = true,
                            iso = manualDraftIso.roundToInt().coerceIn(caps.minIso, caps.maxIso),
                            exposureTimeNanos = manualDraftExposure.toLong().coerceIn(caps.minExposureNanos, caps.maxExposureNanos),
                            focusDistance = manualDraftFocus.coerceIn(0f, caps.minFocusDistance),
                        )
                    }, enabled = manualSettings.enabled) { Text("Apply manual settings") }
                    Text("Changes apply when you press Apply; rebinding briefly restarts the preview.",
                        color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        }

        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.Center) {
            FilledIconButton(
                onClick = {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                    ) storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    else capturePhoto()
                },
                enabled = cameraReady && !isCapturing,
                modifier = Modifier.size(68.dp), shape = CircleShape,
            ) {
                if (isCapturing) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                else Icon(Icons.Filled.PhotoCamera, contentDescription = stringResource(R.string.camera_capture), modifier = Modifier.size(32.dp))
            }
        }
        statusMessage?.let { Text(it, Modifier.fillMaxWidth().padding(bottom = 4.dp),
            color = if (it.startsWith(context.getString(R.string.camera_photo_saved))) Color(0xFF9FE3B0) else Color(0xFFFFB4AB),
            style = MaterialTheme.typography.bodySmall) }
    }
}
