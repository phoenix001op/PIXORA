package com.framed.app.ui.camera

import android.os.SystemClock
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.framed.app.ai.detection.DetectionHub
import com.framed.app.ai.detection.NormBox
import com.framed.app.ai.shotfinder.AutoZoom
import com.framed.app.ai.shotfinder.ExposureAdvisor
import com.framed.app.ai.shotfinder.ShotFinder
import com.framed.app.ai.shotfinder.ShotState
import com.framed.app.ai.shotfinder.ShotStatus
import com.framed.app.ui.theme.FramedAmber
import com.framed.app.ui.theme.FramedGrey
import com.framed.app.ui.theme.FramedWhite
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val ReadyColor = Color(0xFF9FE3B0)

/** What the camera can do right now, so the Shot Finder only offers buttons that will work. */
data class ShotCameraState(
    val zoom: Float,
    val minZoom: Float,
    val maxZoom: Float,
    val exposureIndex: Int,
    val exposureStep: Float,
    val exposureMin: Int,
    val exposureMax: Int,
    /** False in manual mode, where exposure compensation does not apply. */
    val autoExposure: Boolean,
)

/**
 * AI Shot Finder (Stage 11): draws the target frame (suggested, or drawn by the user) and a card with the next
 * move, an alignment bar, and one-tap zoom and exposure suggestions. The target is in preview-frame
 * coordinates, the same as the detection boxes, and this canvas fills exactly that frame, so it lines up at
 * every ratio and lens. The target is four corners, thicker with a "Ready" label when aligned, so
 * colour is never the only cue. Nothing changes on the camera unless the user taps a button.
 */
@Composable
fun ShotFinderOverlay(
    hub: DetectionHub,
    camera: ShotCameraState?,
    autoZoom: Boolean,
    onAutoZoom: (Boolean) -> Unit,
    onZoom: (Float) -> Unit,
    onExposure: (Int) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot by hub.state.collectAsStateWithLifecycle()
    val shot = snapshot.shot
    var custom by remember { mutableStateOf<NormBox?>(null) }
    var drawing by remember { mutableStateOf(false) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }

    fun useFrame(frame: NormBox?) {
        custom = frame
        hub.customFrame = frame
    }

    RollSensor { hub.rollDegrees = it }
    // A drawn frame belongs to this preview shape and lens: the caller recreates the overlay when they change.
    DisposableEffect(Unit) {
        hub.customFrame = null
        onDispose { hub.customFrame = null }
    }

    // Zooms in once on a subject that is holding still. A drawn frame is left to the user.
    val zoomer = remember { AutoZoom() }
    val latestCamera by rememberUpdatedState(camera)
    val latestOnZoom by rememberUpdatedState(onZoom)
    LaunchedEffect(autoZoom, custom, drawing) {
        zoomer.reset()
        if (!autoZoom || custom != null || drawing) return@LaunchedEffect
        while (true) {
            delay(100)
            val cam = latestCamera ?: continue
            val now = hub.state.value.shot
            val wanted = zoomer.update(now?.subjectBox, now?.subjectKind, cam.zoom, cam.minZoom, cam.maxZoom,
                SystemClock.elapsedRealtime()) ?: continue
            animate(cam.zoom, wanted, animationSpec = tween(600)) { value, _ -> latestOnZoom(value) }
        }
    }

    val ready = shot?.isReady == true && !drawing
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(ready) {
        if (ready) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Box(modifier) {
        if (drawing) {
            Canvas(
                Modifier.matchParentSize().pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        dragStart = down.position
                        dragEnd = down.position
                        val finished = drag(down.id) { change ->
                            change.consume()
                            dragEnd = change.position
                        }
                        val a = dragStart
                        val b = dragEnd
                        if (finished && a != null && b != null) {
                            val frame = ShotFinder.customFrame(
                                a.x / size.width, a.y / size.height, b.x / size.width, b.y / size.height)
                            // Too small a drag keeps drawing mode open so the user can try again.
                            if (frame != null) {
                                useFrame(frame)
                                drawing = false
                            }
                        }
                        dragStart = null
                        dragEnd = null
                    }
                },
            ) {
                val a = dragStart
                val b = dragEnd
                if (a != null && b != null) {
                    drawRect(
                        color = FramedAmber,
                        topLeft = Offset(minOf(a.x, b.x), minOf(a.y, b.y)),
                        size = Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y)),
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
            }
        } else {
            val target = custom ?: shot?.target
            if (target != null) {
                Canvas(Modifier.matchParentSize()) { drawTarget(target, ready) }
            }
        }

        // The card moves to the top when the target reaches into the bottom of the frame.
        val target = custom ?: shot?.target
        val atTop = drawing || (target?.bottom ?: 0f) > 0.75f
        Surface(
            modifier = Modifier.align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp,
                    top = if (atTop && (snapshot.tracked != null || snapshot.lost)) 44.dp else 8.dp),
            color = Color(0xE61C1A17),
            shape = RoundedCornerShape(14.dp),
        ) {
            Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("AI Shot Finder", color = FramedAmber, style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = onStop) { Text("Stop") }
                }
                val message = when {
                    drawing -> "Drag on the picture to draw your frame."
                    shot == null -> "Looking for a subject…"
                    else -> shot.message
                }
                Text(
                    text = if (ready) "✓ $message" else message,
                    color = FramedWhite,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(end = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
                val hasScore = !drawing && (shot?.status == ShotStatus.GUIDING || ready)
                if (hasScore) {
                    val score = shot?.score ?: 0f
                    val percent = (score * 100f).roundToInt()
                    Row(Modifier.padding(top = 6.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LinearProgressIndicator(
                            progress = { score },
                            modifier = Modifier.weight(1f).height(6.dp)
                                .semantics { contentDescription = "Alignment $percent percent" },
                            color = if (ready) ReadyColor else FramedAmber,
                            trackColor = Color(0x33FFFFFF),
                        )
                        Text("$percent%", color = FramedGrey, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    when {
                        drawing -> TextButton(onClick = { drawing = false }) { Text("Cancel") }
                        else -> {
                            TextButton(onClick = { onAutoZoom(!autoZoom) }) {
                                Text(if (autoZoom) "Auto zoom: on" else "Auto zoom: off")
                            }
                            if (camera != null && shot != null) {
                                // With automatic zoom on there is nothing for a Zoom button to do.
                                Suggestions(shot, camera, autoZoom && custom == null, onZoom, onExposure)
                            }
                            TextButton(onClick = { drawing = true }) { Text("Draw frame") }
                            if (custom != null) {
                                TextButton(onClick = { useFrame(null) }) { Text("Auto frame") }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Zoom and exposure buttons, shown only when there is something real to change. */
@Composable
private fun Suggestions(
    shot: ShotState,
    camera: ShotCameraState,
    zoomIsAutomatic: Boolean,
    onZoom: (Float) -> Unit,
    onExposure: (Int) -> Unit,
) {
    val subject = shot.subjectBox
    val target = shot.target
    if (!zoomIsAutomatic && subject != null && target != null) {
        val zoom = ShotFinder.suggestedZoom(subject, target, camera.zoom, camera.minZoom, camera.maxZoom)
        if (zoom != null) {
            TextButton(onClick = { onZoom(zoom) }) { Text("Zoom ${String.format(Locale.US, "%.1f", zoom)}×") }
        }
    }
    val stops = shot.lightStops
    if (stops != null && camera.autoExposure) {
        val index = ExposureAdvisor.index(
            stops, camera.exposureIndex, camera.exposureStep, camera.exposureMin, camera.exposureMax)
        if (index != null) {
            TextButton(onClick = { onExposure(index) }) { Text(if (stops > 0f) "Brighten" else "Darken") }
        }
    }
}

private fun DrawScope.drawTarget(target: NormBox, ready: Boolean) {
    val color = if (ready) ReadyColor else FramedAmber
    val stroke = (if (ready) 4.dp else 2.5.dp).toPx()
    val left = target.left * size.width
    val top = target.top * size.height
    val right = target.right * size.width
    val bottom = target.bottom * size.height
    val arm = minOf(20.dp.toPx(), (right - left) / 3f, (bottom - top) / 3f)
    fun corner(x: Float, y: Float, dx: Float, dy: Float) {
        drawLine(color, Offset(x, y), Offset(x + dx * arm, y), stroke, StrokeCap.Round)
        drawLine(color, Offset(x, y), Offset(x, y + dy * arm), stroke, StrokeCap.Round)
    }
    corner(left, top, 1f, 1f)
    corner(right, top, -1f, 1f)
    corner(left, bottom, 1f, -1f)
    corner(right, bottom, -1f, -1f)
}
