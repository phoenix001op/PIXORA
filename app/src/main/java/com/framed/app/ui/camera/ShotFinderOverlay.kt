package com.framed.app.ui.camera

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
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
import com.framed.app.ai.shotfinder.ExposureAdvisor
import com.framed.app.ai.shotfinder.ShotFinder
import com.framed.app.ai.shotfinder.ShotState
import com.framed.app.ai.shotfinder.ShotStatus
import com.framed.app.ui.theme.FramedAmber
import com.framed.app.ui.theme.FramedGrey
import com.framed.app.ui.theme.FramedWhite
import java.util.Locale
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
 * every ratio and lens. The target is dashed while guiding and solid with a "Ready" label when aligned, so
 * colour is never the only cue. Nothing changes on the camera unless the user taps a button.
 */
@Composable
fun ShotFinderOverlay(
    hub: DetectionHub,
    camera: ShotCameraState?,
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
                            if (camera != null && shot != null) Suggestions(shot, camera, onZoom, onExposure)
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
    onZoom: (Float) -> Unit,
    onExposure: (Int) -> Unit,
) {
    val subject = shot.subjectBox
    val target = shot.target
    if (subject != null && target != null) {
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
    val stroke = 2.5.dp.toPx()
    val left = target.left * size.width
    val top = target.top * size.height
    val boxSize = Size(target.width * size.width, target.height * size.height)
    drawRoundRect(
        color = color,
        topLeft = Offset(left, top),
        size = boxSize,
        cornerRadius = CornerRadius(8.dp.toPx()),
        style = Stroke(
            width = stroke,
            pathEffect = if (ready) null else PathEffect.dashPathEffect(floatArrayOf(18f, 12f)),
        ),
    )
    // A small cross at the target centre shows exactly where the subject's centre should be.
    val cx = left + boxSize.width / 2f
    val cy = top + boxSize.height / 2f
    val arm = 8.dp.toPx()
    drawLine(color, Offset(cx - arm, cy), Offset(cx + arm, cy), stroke)
    drawLine(color, Offset(cx, cy - arm), Offset(cx, cy + arm), stroke)
}
