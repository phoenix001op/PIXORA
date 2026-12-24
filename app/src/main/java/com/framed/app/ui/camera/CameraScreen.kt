package com.framed.app.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import com.framed.app.data.settings.AppSettings
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.framed.app.R
import com.framed.app.ai.detection.DetectionHub
import com.framed.app.ai.detection.SubjectAnalyzer
import com.framed.app.ai.tracking.FocusAimPolicy
import com.framed.app.data.camera.CameraAspect
import com.framed.app.data.camera.CameraCapabilities
import com.framed.app.data.camera.CameraController
import com.framed.app.data.camera.ManualCameraSettings
import com.framed.app.data.camera.ZoomStops
import com.framed.app.data.gallery.PhotoLoader
import com.framed.app.data.gallery.PhotoRepository
import com.framed.app.navigation.Destination
import com.framed.app.ui.components.PermissionGate
import com.framed.app.ui.theme.FramedAmber
import com.framed.app.ui.theme.FramedBlack
import com.framed.app.ui.theme.FramedGrey
import com.framed.app.ui.theme.FramedSurface
import com.framed.app.ui.theme.FramedWhite
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Good = Color(0xFF9FE3B0)
private val Bad = Color(0xFFFFB4AB)

/**
 * Camera entry point.
 *
 * @param onNavigate opens another top-level section (used by the "···" menu and the gallery button)
 * @param onLiveChanged tells the app shell whether the live viewfinder is showing, so it can hide its tab bar
 */
@Composable
fun CameraScreen(
    onNavigate: (Destination) -> Unit = {},
    onLiveChanged: (Boolean) -> Unit = {},
    onOpenPhoto: (Uri) -> Unit = {},
) {
    PermissionGate(
        permission = Manifest.permission.CAMERA,
        title = stringResource(R.string.permission_camera_title),
        rationale = stringResource(R.string.permission_camera_rationale),
    ) { LiveCameraScreen(onNavigate, onLiveChanged, onOpenPhoto) }
}

@Composable
private fun LiveCameraScreen(
    onNavigate: (Destination) -> Unit,
    onLiveChanged: (Boolean) -> Unit,
    onOpenPhoto: (Uri) -> Unit,
) {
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
    val settings = remember(context) { AppSettings(context) }
    var aspect by remember { mutableStateOf(settings.aspect) }
    var capabilities by remember { mutableStateOf<CameraCapabilities?>(null) }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isCapturing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var flashMode by remember { mutableStateOf(ImageCapture.FLASH_MODE_OFF) }
    var zoom by remember { mutableStateOf(1f) }
    var exposure by remember { mutableStateOf(0f) }
    var guidesOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var dialOpen by rememberSaveable { mutableStateOf(false) }
    var gridOn by rememberSaveable { mutableStateOf(settings.gridOn) }
    var levelOn by rememberSaveable { mutableStateOf(settings.levelOn) }
    var manualSettings by remember { mutableStateOf(ManualCameraSettings()) }
    var dial by remember { mutableStateOf(DialParam.AUTO) }
    var focusMessage by remember { mutableStateOf<String?>(null) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusOk by remember { mutableStateOf<Boolean?>(null) } // null while focusing
    var hasBack by remember { mutableStateOf(true) }
    var hasFront by remember { mutableStateOf(true) }
    var lastPhoto by remember { mutableStateOf<Uri?>(null) }
    var thumbnail by remember { mutableStateOf<ImageBitmap?>(null) }

    // Stage 4 detection. Detection results live in the hub, so a new frame redraws only the overlay.
    var facesOn by rememberSaveable { mutableStateOf(settings.facesOn) }
    var objectsOn by rememberSaveable { mutableStateOf(settings.objectsOn) }
    var hintsOn by rememberSaveable { mutableStateOf(settings.hintsOn) }
    // AI Shot Finder (Stage 11) is always off when the app starts: the user starts it each time.
    var shotOn by rememberSaveable { mutableStateOf(false) }
    var shotStartedDetection by rememberSaveable { mutableStateOf(false) }
    val detection = remember { DetectionHub() }
    // Exposure index from before the Shot Finder changed it, so stopping puts it back.
    var exposureBeforeShot by remember { mutableStateOf<Float?>(null) }
    var zoomBeforeShot by remember { mutableStateOf<Float?>(null) }
    var autoZoomOn by rememberSaveable { mutableStateOf(true) }
    val aimPolicy = remember { FocusAimPolicy() }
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
            onSaved = { uri, verification ->
                isCapturing = false
                lastPhoto = uri
                val saved = context.getString(R.string.camera_photo_saved)
                statusMessage = if (verification != null) "$saved ($verification)" else saved
            },
            onFailure = { message ->
                isCapturing = false
                statusMessage = message
            },
        )
    }

    /** Switches manual exposure on (seeded from what automatic mode was using) or back to automatic. */
    fun setManualEnabled(enabled: Boolean) {
        val caps = capabilities ?: return
        if (enabled) {
            flashMode = ImageCapture.FLASH_MODE_OFF
            controller.setFlashMode(ImageCapture.FLASH_MODE_OFF)
            // Start from what automatic mode was using so the picture does not suddenly go dark.
            val auto = controller.autoSnapshot()
            manualSettings = manualSettings.copy(
                enabled = true,
                iso = (auto?.iso ?: 400).coerceIn(caps.minIso, caps.maxIso),
                exposureTimeNanos = (auto?.exposureNanos ?: 33_333_333L)
                    .coerceIn(caps.minExposureNanos, caps.maxExposureNanos),
                focusDistance = (auto?.focusDiopters ?: 0f).coerceIn(0f, caps.minFocusDistance),
            )
        } else {
            manualSettings = manualSettings.copy(enabled = false)
            statusMessage = "Automatic exposure and focus restored."
        }
    }

    fun selectDial(param: DialParam) {
        dial = param
        if (param.manual && !manualSettings.enabled) setManualEnabled(true)
        else if (!param.manual && manualSettings.enabled) setManualEnabled(false)
    }

    fun setShotFinder(on: Boolean) {
        if (!on) {
            shotOn = false
            exposureBeforeShot?.let {
                exposure = it
                controller.setExposure(it.roundToInt()) { message -> statusMessage = message }
                exposureBeforeShot = null
            }
            zoomBeforeShot?.let {
                zoom = it
                controller.setZoom(it) { message -> statusMessage = message }
                zoomBeforeShot = null
            }
            detection.customFrame = null
            // Put detection back the way it was if the Shot Finder was the one that switched it on.
            if (shotStartedDetection) {
                facesOn = false
                objectsOn = false
                shotStartedDetection = false
            }
            return
        }
        if (capabilities?.supportsAnalysis != true) {
            statusMessage = "AI Shot Finder needs detection, which this camera cannot run while taking photos."
            return
        }
        if (!(facesOn || objectsOn)) {
            facesOn = true
            objectsOn = true
            shotStartedDetection = true
        }
        autoZoomOn = true
        shotOn = true
    }

    fun openLastPhoto() {
        val uri = lastPhoto
        if (uri == null) onNavigate(Destination.Gallery) else onOpenPhoto(uri)
    }

    // The thumbnail shows the newest saved photo, also after a restart or a deletion in the gallery.
    var resumes by remember { mutableStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    LaunchedEffect(resumes) {
        try {
            lastPhoto = withContext(Dispatchers.IO) { PhotoRepository(context).load() }.firstOrNull()?.uri
        } catch (e: Exception) {
            // No access to the library (Android 8 and 9): keep whatever was taken this session.
        }
    }

    // Tell the app shell the live viewfinder is showing (it hides its tab bar) and when it goes away.
    DisposableEffect(Unit) {
        onLiveChanged(true)
        onDispose { onLiveChanged(false) }
    }

    LaunchedEffect(lastPhoto) {
        val uri = lastPhoto
        thumbnail = if (uri == null) null else withContext(Dispatchers.IO) {
            PhotoLoader.thumbnail(context, uri, 192)?.asImageBitmap()
        }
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
                    dial = DialParam.AUTO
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
    // Remember the camera's switches and ratio for next time, and apply the saved performance mode.
    LaunchedEffect(gridOn, levelOn, facesOn, objectsOn, hintsOn, aspect, shotStartedDetection) {
        settings.gridOn = gridOn
        settings.levelOn = levelOn
        settings.facesOn = if (shotStartedDetection) false else facesOn
        settings.objectsOn = if (shotStartedDetection) false else objectsOn
        settings.hintsOn = hintsOn
        settings.aspect = aspect
    }
    LaunchedEffect(analyzer) { analyzer.minIntervalMs = settings.performance.analysisIntervalMs }
    // Switching all detection off also ends the Shot Finder, which depends on it.
    LaunchedEffect(facesOn, objectsOn) {
        if (shotOn && !facesOn && !objectsOn) {
            setShotFinder(false)
        }
    }
    LaunchedEffect(analyzer, facesOn, objectsOn, hintsOn, shotOn, lensFacing, analysisSupported) {
        analyzer.detectFaces = facesOn
        analyzer.detectObjects = objectsOn
        analyzer.mirror = lensFacing == CameraSelector.LENS_FACING_FRONT
        // The Shot Finder gives its own instruction, so the Stage 4 hint line is paused while it runs.
        detection.hintsEnabled = hintsOn && !shotOn
        val active = (facesOn || objectsOn) && analysisSupported
        detection.shotFinderEnabled = shotOn && active
        analyzer.measureLight = shotOn && active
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
    LaunchedEffect(detection, cameraReady) {
        detection.state.collect { snapshot ->
            val tracked = snapshot.tracked
            if (tracked == null) {
                if (aimPolicy.release()) controller.releaseFocusLock()
                return@collect
            }
            val manualFocusActive = manualSettings.enabled && (capabilities?.minFocusDistance ?: 0f) > 0f
            if (!cameraReady || snapshot.trackedStale || manualFocusActive) return@collect
            val w = previewView.width
            val h = previewView.height
            val cx = tracked.box.centerX.coerceIn(0f, 1f)
            val cy = tracked.box.centerY.coerceIn(0f, 1f)
            if (w > 0 && h > 0 && aimPolicy.shouldAim(cx, cy, SystemClock.elapsedRealtime())) {
                controller.focus(previewView, cx * w, cy * h, keepLocked = true)
            }
        }
    }

    // A manual parameter cannot stay selected once manual mode is off (for example after switching camera).
    val shownDial = if (dial.manual && !manualSettings.enabled) DialParam.AUTO else dial

    Column(Modifier.fillMaxSize().background(FramedBlack)) {
        // Top bar: ratio chip on the left; flash, switch camera, guides and the menu on the right.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RatioChip(
                ratio = aspect.label,
                format = "JPEG",
                enabled = !isCapturing,
                onClick = { aspect = ratios[(ratios.indexOf(aspect) + 1) % ratios.size] },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (capabilities?.hasFlash == true && !manualSettings.enabled) {
                    TopIconButton(
                        icon = when (flashMode) {
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto
                            ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
                            else -> Icons.Filled.FlashOff
                        },
                        description = when (flashMode) {
                            ImageCapture.FLASH_MODE_AUTO -> "Flash auto"
                            ImageCapture.FLASH_MODE_ON -> "Flash on"
                            else -> "Flash off"
                        },
                        tint = if (flashMode == ImageCapture.FLASH_MODE_OFF) FramedWhite else FramedAmber,
                        onClick = {
                            flashMode = when (flashMode) {
                                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                else -> ImageCapture.FLASH_MODE_OFF
                            }
                            controller.setFlashMode(flashMode)
                        },
                    )
                }
                if (hasBack && hasFront) {
                    TopIconButton(
                        icon = Icons.Filled.Cameraswitch,
                        description = stringResource(R.string.camera_switch_lens),
                        enabled = !isCapturing,
                        onClick = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                                CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                            flashMode = ImageCapture.FLASH_MODE_OFF
                            manualSettings = ManualCameraSettings()
                            dial = DialParam.AUTO
                            zoom = 1f
                            zoomBeforeShot = null
                            exposure = 0f
                            exposureBeforeShot = null
                        },
                    )
                }
                TopIconButton(
                    icon = Icons.Filled.Tune,
                    description = "Guides and assist",
                    tint = if (guidesOpen) FramedAmber else FramedWhite,
                    onClick = { guidesOpen = !guidesOpen },
                )
                Box {
                    TopIconButton(
                        icon = Icons.Filled.MoreHoriz,
                        description = "More options",
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (dialOpen) "Hide manual controls" else "Manual controls") },
                            onClick = {
                                menuOpen = false
                                dialOpen = !dialOpen
                                // Closing returns to automatic, so no hidden setting stays applied.
                                if (!dialOpen) {
                                    selectDial(DialParam.AUTO)
                                    exposureBeforeShot = null
                                    if (exposure != 0f) {
                                        exposure = 0f
                                        controller.setExposure(0) { message -> statusMessage = message }
                                    }
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            onClick = { menuOpen = false; onNavigate(Destination.Edit) },
                        )
                        DropdownMenuItem(
                            text = { Text("Gallery") },
                            onClick = { menuOpen = false; onNavigate(Destination.Gallery) },
                        )
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            onClick = { menuOpen = false; onNavigate(Destination.Settings) },
                        )
                    }
                }
            }
        }

        // Preview area: takes all remaining space; the frame inside has exactly the selected ratio.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .aspectRatio(aspect.widthOverHeight(portrait))
                    .clip(RoundedCornerShape(2.dp))
                    .background(FramedSurface),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

                // Composition aids (Stage 4). Drawn over the exact-ratio frame, so they match what is saved.
                // The Shot Finder shows only its own target frame; the other lines return when it stops.
                if (gridOn && !shotOn) GridOverlay(Modifier.fillMaxSize())
                if ((facesOn || objectsOn) && !shotOn) DetectionOverlay(detection, Modifier.fillMaxSize())

                // Transparent gesture layer: pinch to zoom, tap to focus (or to track a detected subject).
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(cameraReady) {
                            detectTransformGestures { _, _, zoomChange, _ ->
                                val caps = capabilities
                                if (cameraReady && caps != null && caps.maxZoom > caps.minZoom && zoomChange != 1f) {
                                    val next = (zoom * zoomChange).coerceIn(caps.minZoom, caps.maxZoom)
                                    zoom = next
                                    autoZoomOn = false
                                    zoomBeforeShot = null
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
                                        "Manual focus is on. Choose AUTO to tap-focus."
                                    }
                                } else {
                                    focusPoint = point
                                    focusOk = null
                                    focusMessage = if (trackingStarted) "Tracking subject…" else "Focusing…"
                                    // Tapping a subject sets the held region here, so the follow loop must not
                                    // immediately repeat it. Tapping elsewhere while tracking pauses following.
                                    val now = SystemClock.elapsedRealtime()
                                    if (trackingStarted) {
                                        aimPolicy.aimedAt(point.x / size.width, point.y / size.height, now)
                                    } else if (detection.state.value.tracked != null) {
                                        aimPolicy.yieldToTap(now)
                                    }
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
                                        keepLocked = trackingStarted,
                                    )
                                }
                            }
                        },
                )

                // Above the gesture layer so its Calibrate / Reset buttons receive taps; the rest passes through.
                if (levelOn && !shotOn) LevelIndicator(Modifier.fillMaxSize())

                if (shotOn) {
                    // Keyed so a drawn frame on screen is dropped together with the hub's copy.
                    key(lensFacing, aspect, portrait) { ShotFinderOverlay(
                        hub = detection,
                        camera = capabilities?.takeIf { cameraReady }?.let { caps ->
                            ShotCameraState(
                                zoom = zoom,
                                minZoom = caps.minZoom,
                                maxZoom = caps.maxZoom,
                                exposureIndex = exposure.roundToInt(),
                                exposureStep = caps.exposureStep,
                                exposureMin = caps.exposureMin,
                                exposureMax = caps.exposureMax,
                                autoExposure = !manualSettings.enabled,
                            )
                        },
                        autoZoom = autoZoomOn,
                        onAutoZoom = { autoZoomOn = it },
                        onZoom = { ratio ->
                            if (zoomBeforeShot == null) zoomBeforeShot = zoom
                            zoom = ratio
                            controller.setZoom(ratio) { message -> statusMessage = message }
                        },
                        onExposure = { index ->
                            if (exposureBeforeShot == null) exposureBeforeShot = exposure
                            exposure = index.toFloat()
                            controller.setExposure(index) { message -> statusMessage = message }
                        },
                        onStop = { setShotFinder(false) },
                        modifier = Modifier.fillMaxSize(),
                    ) }
                }

                if (facesOn || objectsOn) {
                    DetectionChips(
                        hub = detection,
                        onStopTracking = { detection.clearSelection() },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (!cameraReady && cameraError == null) {
                    Surface(color = Color(0xCC1C1A17), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = FramedWhite, strokeWidth = 2.dp)
                            Text(stringResource(R.string.camera_starting), color = FramedWhite)
                        }
                    }
                }
                cameraError?.let {
                    Surface(Modifier.padding(20.dp), color = Color(0xE61C1A17), shape = RoundedCornerShape(16.dp)) {
                        Text(it, Modifier.padding(20.dp), color = FramedWhite)
                    }
                }
                focusPoint?.let { p ->
                    val ringColor = when (focusOk) {
                        true -> Good
                        false -> Bad
                        null -> FramedAmber
                    }
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .offset { IntOffset(p.x.roundToInt() - 32.dp.roundToPx(), p.y.roundToInt() - 32.dp.roundToPx()) }
                            .size(64.dp)
                            .border(2.dp, ringColor, CircleShape),
                    )
                }
            }

            // Short-lived messages float over the top of the preview so the layout never jumps.
            Column(Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                focusMessage?.let { Toast(it, FramedWhite) }
                statusMessage?.let {
                    Toast(it, if (it.startsWith(context.getString(R.string.camera_photo_saved))) Good else Bad)
                }
            }

            if (guidesOpen && cameraReady) {
                GuidesPanel(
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
                    shotOn = shotOn,
                    onShot = ::setShotFinder,
                    analysisSupported = analysisSupported,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                )
            }
        }

        // Controls under the viewfinder: hint line, zoom buttons, then gallery / shutter / Shot Finder.
        // The exposure dial is opened from the "···" menu.
        val caps = capabilities
        if (dialOpen || manualSettings.enabled) {
            if (caps != null && cameraReady) {
                ExposureDial(
                    caps = caps,
                    manual = manualSettings,
                    exposure = exposure,
                    selected = shownDial,
                    onSelect = ::selectDial,
                    onUnavailable = { statusMessage = it },
                    onExposure = {
                        exposure = it
                        exposureBeforeShot = null
                        controller.setExposure(it.roundToInt()) { message -> statusMessage = message }
                    },
                    onManual = { manualSettings = it },
                )
            } else {
                Spacer(Modifier.height(ExposureDialHeight))
            }
        }

        Text(
            text = when {
                !cameraReady -> " "
                !analysisSupported -> "Pinch to zoom · tap to focus"
                shotOn -> "Follow the guide, then press the shutter"
                facesOn || objectsOn -> "Tap an outlined subject to track it · ✦ to scan"
                else -> "Tap ✦ to scan a new scene"
            },
            color = FramedGrey,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )

        Box(Modifier.fillMaxWidth().heightIn(min = 38.dp), contentAlignment = Alignment.Center) {
            val stops = caps?.let { ZoomStops.build(it.minZoom, it.maxZoom, zoom) }.orEmpty()
            if (cameraReady && stops.isNotEmpty()) {
                ZoomPills(
                    stops = stops,
                    onSelect = { ratio ->
                        autoZoomOn = false
                        zoomBeforeShot = null
                        zoom = ratio
                        controller.setZoom(ratio) { message -> statusMessage = message }
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThumbnailButton(
                thumbnail = thumbnail,
                description = if (lastPhoto != null) "Open last photo" else "Open gallery",
                onClick = ::openLastPhoto,
            )
            ShutterButton(
                enabled = cameraReady,
                busy = isCapturing,
                description = stringResource(R.string.camera_capture),
                onClick = {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                    ) storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    else capturePhoto()
                },
            )
            AssistButton(
                active = shotOn,
                supported = analysisSupported,
                description = if (shotOn) "Stop AI Shot Finder" else "Start AI Shot Finder",
                onClick = { setShotFinder(!shotOn) },
            )
        }
    }
}

@Composable
private fun Toast(text: String, color: Color) {
    Surface(Modifier.padding(bottom = 4.dp), color = Color(0xCC1C1A17), shape = RoundedCornerShape(8.dp)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = color,
            style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * Composition guides and on-device detection switches, opened from the top bar. Zoom, exposure and manual
 * controls live on the viewfinder itself (zoom buttons and the exposure dial).
 */
@Composable
private fun GuidesPanel(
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
    shotOn: Boolean,
    onShot: (Boolean) -> Unit,
    analysisSupported: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.fillMaxWidth(), color = Color(0xF01C1A17), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text("AI Shot Finder", color = FramedWhite, style = MaterialTheme.typography.labelMedium)
            SwitchRow("Start AI Shot Finder", shotOn, onShot, enabled = analysisSupported)
            Text("Suggests a target frame for the main face or object (or draw your own), tells you how to move " +
                "the phone, and offers zoom and exposure changes. You still press the shutter. It uses the detection on this phone and works best with one clear " +
                "subject; it does not recognise scenes.",
                color = FramedGrey, style = MaterialTheme.typography.bodySmall)

            Text("Composition aids", color = FramedWhite, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 8.dp))
            SwitchRow("Grid (rule of thirds)", gridOn, onGrid)
            SwitchRow("Level", levelOn, onLevel)

            Text("Detection (on this phone)", color = FramedWhite, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 8.dp))
            if (!analysisSupported) {
                Text("This camera cannot run detection while taking photos, so it is unavailable here.",
                    color = FramedGrey, style = MaterialTheme.typography.bodySmall)
            } else {
                SwitchRow("Faces", facesOn, onFaces)
                SwitchRow("Objects", objectsOn, onObjects)
                val detecting = facesOn || objectsOn
                SwitchRow("Composition hints", hintsOn && detecting, onHints, enabled = detecting)
                Text("Faces are outlined in white, objects in amber. Tap one to track it: the box follows it and " +
                    "focus is re-aimed at it. Hints are worked out from where the detected subject sits in the " +
                    "frame, so they need Faces or Objects on. The object model is coarse: it outlines prominent " +
                    "objects but does not name them, and it misses many. Nothing leaves your phone.",
                    color = FramedGrey, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (enabled) FramedWhite else FramedGrey)
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
