package com.framed.app.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.framed.app.R
import com.framed.app.ai.detection.DetectionHub
import com.framed.app.ai.detection.SubjectAnalyzer
import com.framed.app.ai.tracking.FocusAimPolicy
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

private val Amber = Color(0xFFFFD180)
private val Good = Color(0xFF9FE3B0)
private val Bad = Color(0xFFFFB4AB)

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
    var advancedOpen by remember { mutableStateOf(false) }
    var gridOn by remember { mutableStateOf(false) }
    var levelOn by remember { mutableStateOf(false) }
    var manualSettings by remember { mutableStateOf(ManualCameraSettings()) }
    var focusMessage by remember { mutableStateOf<String?>(null) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusOk by remember { mutableStateOf<Boolean?>(null) } // null while focusing
    var hasBack by remember { mutableStateOf(true) }
    var hasFront by remember { mutableStateOf(true) }

    // Stage 4 detection. Detection results live in the hub, so a new frame redraws only the overlay.
    var facesOn by remember { mutableStateOf(false) }
    var objectsOn by remember { mutableStateOf(false) }
    var hintsOn by remember { mutableStateOf(false) }
    val detection = remember { DetectionHub() }
    val analyzer = remember {
        val main = Handler(Looper.getMainLooper())
        SubjectAnalyzer(
            onResult = detection::onFrame,
            onError = { message -> main.post { statusMessage = message } },
        )
    }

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
    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(5_000)
            statusMessage = null
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) capturePhoto()
        else statusMessage = context.getString(R.string.camera_storage_permission_denied)
    }

    // Bind only when the lens, ratio or orientation changes. Manual settings never rebind the camera.
    DisposableEffect(controller, previewView, lifecycleOwner, lensFacing, aspect, portrait) {
        cameraReady = false
        capabilities = null
        cameraError = null
        controller.bind(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            lensFacing = lensFacing,
            aspect = aspect,
            portrait = portrait,
            onReady = { caps ->
                capabilities = caps
                cameraReady = true
                cameraError = null

                val restoredZoom = zoom.coerceIn(caps.minZoom, caps.maxZoom)
                zoom = restoredZoom
                controller.setZoom(restoredZoom) { message -> statusMessage = message }

                if (!caps.hasFlash) flashMode = ImageCapture.FLASH_MODE_OFF
                // Flash cannot fire with auto-exposure off, so manual exposure captures without flash.
                controller.setFlashMode(if (manualSettings.enabled) ImageCapture.FLASH_MODE_OFF else flashMode)

                // A freshly bound camera starts at 0 EV; restore the user's value within the real range.
                val restoredExposure = exposure.coerceIn(caps.exposureMin.toFloat(), caps.exposureMax.toFloat())
                exposure = restoredExposure
                if (restoredExposure.roundToInt() != 0) {
                    controller.setExposure(restoredExposure.roundToInt()) { message -> statusMessage = message }
                }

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

    // Live manual settings: applied on the running camera, or automatic mode restored when switched off.
    LaunchedEffect(manualSettings, capabilities, cameraReady) {
        val caps = capabilities
        if (cameraReady && caps != null) {
            controller.setManual(manualSettings, caps) { message -> statusMessage = message }
        }
    }

    // Detection runs only while a feature is on. With both off the analyzer is detached, CameraX delivers no
    // frames to the app, and there is no analysis work at all.
    val analysisSupported = capabilities?.supportsAnalysis == true
    LaunchedEffect(analyzer, facesOn, objectsOn, hintsOn, lensFacing, analysisSupported) {
        analyzer.detectFaces = facesOn
        analyzer.detectObjects = objectsOn
        analyzer.mirror = lensFacing == CameraSelector.LENS_FACING_FRONT
        detection.hintsEnabled = hintsOn
        val active = (facesOn || objectsOn) && analysisSupported
        controller.setAnalyzer(if (active) analyzer else null)
        if (!active) detection.reset()
    }
    DisposableEffect(controller, analyzer) {
        onDispose {
            controller.release()
            analyzer.close()
        }
    }

    // Focus follows the tracked subject: re-aimed only when it has moved noticeably (see FocusAimPolicy), held
    // until tracking ends, and skipped while manual focus owns the lens or the subject is not currently visible.
    val aimPolicy = remember { FocusAimPolicy() }
    LaunchedEffect(detection, cameraReady) {
        var aiming = false
        detection.state.collect { snapshot ->
            val tracked = snapshot.tracked
            if (tracked == null) {
                aimPolicy.reset()
                if (aiming) {
                    controller.releaseFocusLock()
                    aiming = false
                }
                return@collect
            }
            val manualFocusActive = manualSettings.enabled && (capabilities?.minFocusDistance ?: 0f) > 0f
            if (!cameraReady || snapshot.trackedStale || manualFocusActive) return@collect
            val w = previewView.width
            val h = previewView.height
            val cx = tracked.box.centerX.coerceIn(0f, 1f)
            val cy = tracked.box.centerY.coerceIn(0f, 1f)
            if (w > 0 && h > 0 && aimPolicy.shouldAim(cx, cy, SystemClock.elapsedRealtime())) {
                aiming = true
                controller.focus(previewView, cx * w, cy * h, keepLocked = true)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        // Compact top bar: ratio, flash, switch camera, then Advanced settings on the far right.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("PIXORA", color = Color.White, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { aspect = ratios[(ratios.indexOf(aspect) + 1) % ratios.size] },
                    enabled = !isCapturing,
                ) { Text(aspect.label, color = Amber) }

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

                if (hasBack && hasFront) {
                    IconButton(
                        onClick = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                                CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                            flashMode = ImageCapture.FLASH_MODE_OFF
                            manualSettings = ManualCameraSettings()
                            zoom = 1f
                            exposure = 0f
                        },
                        enabled = !isCapturing,
                    ) {
                        Icon(Icons.Filled.Cameraswitch, contentDescription = stringResource(R.string.camera_switch_lens),
                            tint = Color.White)
                    }
                }

                IconButton(onClick = { advancedOpen = !advancedOpen }) {
                    Icon(Icons.Filled.Tune, contentDescription = "Advanced settings",
                        tint = if (advancedOpen) Amber else Color.White)
                }
            }
        }

        // Preview area: takes all remaining space; the frame inside has exactly the selected ratio.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .aspectRatio(aspect.widthOverHeight(portrait))
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF151515)),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

                // Composition aids (Stage 4). Drawn over the exact-ratio frame, so they match what is saved.
                if (gridOn) GridOverlay(Modifier.fillMaxSize())
                if (levelOn) LevelIndicator(Modifier.fillMaxSize())
                if (facesOn || objectsOn) DetectionOverlay(detection, Modifier.fillMaxSize())

                // Transparent gesture layer: pinch to zoom, tap to focus.
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(cameraReady) {
                            detectTransformGestures { _, _, zoomChange, _ ->
                                val caps = capabilities
                                if (cameraReady && caps != null && caps.maxZoom > caps.minZoom && zoomChange != 1f) {
                                    val next = (zoom * zoomChange).coerceIn(caps.minZoom, caps.maxZoom)
                                    zoom = next
                                    controller.setZoom(next) { message -> statusMessage = message }
                                }
                            }
                        }
                        .pointerInput(cameraReady) {
                            detectTapGestures { tap ->
                                if (!cameraReady) return@detectTapGestures
                                // With detection on, tapping a detected face / object selects it for tracking
                                // and focuses on its centre. Anywhere else it is an ordinary tap-to-focus.
                                var point = tap
                                var trackingStarted = false
                                if ((facesOn || objectsOn) && size.width > 0 && size.height > 0) {
                                    val picked = detection.selectAt(
                                        tap.x / size.width, tap.y / size.height, SystemClock.elapsedRealtime())
                                    if (picked != null) {
                                        point = Offset(
                                            picked.box.centerX.coerceIn(0f, 1f) * size.width,
                                            picked.box.centerY.coerceIn(0f, 1f) * size.height,
                                        )
                                        trackingStarted = true
                                    }
                                }
                                val manualFocusActive = manualSettings.enabled &&
                                    (capabilities?.minFocusDistance ?: 0f) > 0f
                                if (manualFocusActive) {
                                    focusPoint = null
                                    focusMessage = if (trackingStarted) {
                                        "Tracking subject. Manual focus is on, so focus will not follow it."
                                    } else {
                                        "Manual focus is on. Switch manual mode off to tap-focus."
                                    }
                                } else {
                                    focusPoint = point
                                    focusOk = null
                                    focusMessage = if (trackingStarted) "Tracking subject…" else "Focusing…"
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

                if (facesOn || objectsOn) {
                    DetectionChips(
                        hub = detection,
                        onStopTracking = { detection.clearSelection() },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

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
                        true -> Good
                        false -> Bad
                        null -> Amber
                    }
                    Box(
                        Modifier
                            .offset { IntOffset(p.x.roundToInt() - 32.dp.roundToPx(), p.y.roundToInt() - 32.dp.roundToPx()) }
                            .size(64.dp)
                            .border(2.dp, ringColor, CircleShape),
                    )
                }

                val zoomCaps = capabilities
                if (cameraReady && zoomCaps != null && zoom > zoomCaps.minZoom + 0.05f) {
                    Surface(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                        color = Color(0x99000000), shape = RoundedCornerShape(50),
                    ) {
                        Text("${"%.1f".format(zoom)}×", Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Short-lived messages float over the top of the preview so the layout never jumps.
            Column(Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                focusMessage?.let { Toast(it, Color.White) }
                statusMessage?.let {
                    Toast(it, if (it.startsWith(context.getString(R.string.camera_photo_saved))) Good else Bad)
                }
            }

            val panelCaps = capabilities
            if (advancedOpen && cameraReady && panelCaps != null) {
                AdvancedPanel(
                    caps = panelCaps,
                    zoom = zoom,
                    onZoom = { zoom = it; controller.setZoom(it) { message -> statusMessage = message } },
                    exposure = exposure,
                    onExposure = {
                        exposure = it
                        controller.setExposure(it.roundToInt()) { message -> statusMessage = message }
                    },
                    manual = manualSettings,
                    onManual = { manualSettings = it },
                    onManualToggle = { enabled ->
                        if (enabled) {
                            flashMode = ImageCapture.FLASH_MODE_OFF
                            controller.setFlashMode(ImageCapture.FLASH_MODE_OFF)
                            // Start from what automatic mode was using so the picture does not suddenly go dark.
                            val auto = controller.autoSnapshot()
                            manualSettings = manualSettings.copy(
                                enabled = true,
                                iso = (auto?.iso ?: 400).coerceIn(panelCaps.minIso, panelCaps.maxIso),
                                exposureTimeNanos = (auto?.exposureNanos ?: 33_333_333L)
                                    .coerceIn(panelCaps.minExposureNanos, panelCaps.maxExposureNanos),
                                focusDistance = (auto?.focusDiopters ?: 0f).coerceIn(0f, panelCaps.minFocusDistance),
                            )
                        } else {
                            manualSettings = manualSettings.copy(enabled = false)
                            statusMessage = "Automatic exposure and focus restored."
                        }
                    },
                    gridOn = gridOn,
                    onGrid = { gridOn = it },
                    levelOn = levelOn,
                    onLevel = { levelOn = it },
                    facesOn = facesOn,
                    onFaces = { facesOn = it },
                    objectsOn = objectsOn,
                    onObjects = { objectsOn = it },
                    hintsOn = hintsOn,
                    onHints = { hintsOn = it },
                    analysisSupported = analysisSupported,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                )
            }
        }

        // Bottom: just the shutter, like a normal camera app.
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center) {
            FilledIconButton(
                onClick = {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                    ) storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    else capturePhoto()
                },
                enabled = cameraReady && !isCapturing,
                modifier = Modifier.size(72.dp), shape = CircleShape,
            ) {
                if (isCapturing) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                else Icon(Icons.Filled.PhotoCamera, contentDescription = stringResource(R.string.camera_capture),
                    modifier = Modifier.size(32.dp))
            }
        }
    }
}

@Composable
private fun Toast(text: String, color: Color) {
    Surface(Modifier.padding(bottom = 4.dp), color = Color(0xCC202020), shape = RoundedCornerShape(8.dp)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = color,
            style = MaterialTheme.typography.bodySmall)
    }
}

/** Zoom, exposure compensation and capability-gated manual controls. Opened from the top-bar Tune button. */
@Composable
private fun AdvancedPanel(
    caps: CameraCapabilities,
    zoom: Float,
    onZoom: (Float) -> Unit,
    exposure: Float,
    onExposure: (Float) -> Unit,
    manual: ManualCameraSettings,
    onManual: (ManualCameraSettings) -> Unit,
    onManualToggle: (Boolean) -> Unit,
    gridOn: Boolean,
    onGrid: (Boolean) -> Unit,
    levelOn: Boolean,
    onLevel: (Boolean) -> Unit,
    facesOn: Boolean,
    onFaces: (Boolean) -> Unit,
    objectsOn: Boolean,
    onObjects: (Boolean) -> Unit,
    hintsOn: Boolean,
    onHints: (Boolean) -> Unit,
    analysisSupported: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.fillMaxWidth(), color = Color(0xEB121212), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(14.dp)) {
            if (caps.maxZoom > caps.minZoom) {
                Text("Zoom  ${"%.1f".format(zoom)}×  (or pinch the preview)", color = Color.White,
                    style = MaterialTheme.typography.labelMedium)
                Slider(value = zoom.coerceIn(caps.minZoom, caps.maxZoom), onValueChange = onZoom,
                    valueRange = caps.minZoom..caps.maxZoom)
            }
            if (!manual.enabled && caps.exposureMin < caps.exposureMax) {
                Text("Exposure  ${"%.2f".format(exposure.roundToInt() * caps.exposureStep)} EV", color = Color.White,
                    style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = exposure.coerceIn(caps.exposureMin.toFloat(), caps.exposureMax.toFloat()),
                    steps = (caps.exposureMax - caps.exposureMin - 1).coerceAtLeast(0),
                    onValueChange = onExposure,
                    valueRange = caps.exposureMin.toFloat()..caps.exposureMax.toFloat(),
                )
            }

            Text("Composition aids", color = Color.White, style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Grid (rule of thirds)", color = Color.White)
                Switch(checked = gridOn, onCheckedChange = onGrid)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Level", color = Color.White)
                Switch(checked = levelOn, onCheckedChange = onLevel)
            }

            Text("Detection (on this phone)", color = Color.White, style = MaterialTheme.typography.labelMedium)
            if (!analysisSupported) {
                Text("This camera cannot run detection while taking photos, so it is unavailable here.",
                    color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Faces", color = Color.White)
                    Switch(checked = facesOn, onCheckedChange = onFaces)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Objects", color = Color.White)
                    Switch(checked = objectsOn, onCheckedChange = onObjects)
                }
                val detecting = facesOn || objectsOn
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Composition hints", color = if (detecting) Color.White else Color.Gray)
                    Switch(checked = hintsOn && detecting, onCheckedChange = onHints, enabled = detecting)
                }
                Text("Faces are outlined in white, objects in amber. Tap one to track it: the box follows it and " +
                    "focus is re-aimed at it. Hints are worked out from where the detected subject sits in the " +
                    "frame, so they need Faces or Objects on. The object model is coarse: it outlines prominent " +
                    "objects but does not name them, and it misses many. Nothing leaves your phone.",
                    color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            }

            if (!caps.supportsManualSensor) {
                Text("Manual ISO / shutter / focus are not supported by this camera. Automatic mode stays active.",
                    color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (manual.enabled) "Manual mode" else "Manual mode (off, automatic)", color = Color.White)
                    Switch(checked = manual.enabled, onCheckedChange = onManualToggle)
                }
                if (manual.enabled) {
                    if (caps.maxIso > caps.minIso) {
                        Text("ISO  ${manual.iso}", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = manual.iso.toFloat().coerceIn(caps.minIso.toFloat(), caps.maxIso.toFloat()),
                            onValueChange = { onManual(manual.copy(iso = it.roundToInt())) },
                            valueRange = caps.minIso.toFloat()..caps.maxIso.toFloat(),
                        )
                    }
                    if (caps.maxExposureNanos > caps.minExposureNanos) {
                        Text("Shutter  ${formatShutterNanos(manual.exposureTimeNanos)}", color = Color.White,
                            style = MaterialTheme.typography.labelMedium)
                        // Logarithmic: shutter speeds span several orders of magnitude.
                        val lo = ln(caps.minExposureNanos.toFloat().coerceAtLeast(1f))
                        val hi = ln(caps.maxExposureNanos.toFloat())
                        Slider(
                            value = ln(manual.exposureTimeNanos.toFloat().coerceAtLeast(1f)).coerceIn(lo, hi),
                            onValueChange = { onManual(manual.copy(exposureTimeNanos = exp(it).toLong())) },
                            valueRange = lo..hi,
                        )
                    }
                    if (caps.minFocusDistance > 0f) {
                        val d = manual.focusDistance
                        Text(
                            "Focus  " + if (d < 0.05f) "infinity" else "${"%.2f".format(1f / d)} m",
                            color = Color.White, style = MaterialTheme.typography.labelMedium,
                        )
                        Slider(
                            value = d.coerceIn(0f, caps.minFocusDistance),
                            onValueChange = { onManual(manual.copy(focusDistance = it)) },
                            valueRange = 0f..caps.minFocusDistance,
                        )
                    }
                    Text("Changes apply live. After a photo, the saved file's real ISO and shutter are shown to confirm.",
                        color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
