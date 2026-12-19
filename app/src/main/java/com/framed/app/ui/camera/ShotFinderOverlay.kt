package com.framed.app.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.framed.app.ai.detection.DetectionHub
import com.framed.app.ai.shotfinder.ShotStatus
import com.framed.app.ui.theme.FramedAmber
import com.framed.app.ui.theme.FramedGrey
import com.framed.app.ui.theme.FramedWhite
import kotlin.math.roundToInt

private val ReadyColor = Color(0xFF9FE3B0)

/**
 * AI Shot Finder (Stage 11): draws the suggested target frame for the main subject and a card with the next
 * move, an alignment bar and a Stop button. The target is in preview-frame coordinates, the same as the
 * detection boxes, and this canvas fills exactly that frame, so it lines up at every ratio and lens. The
 * target is dashed while guiding and solid with a "Ready" label when aligned, so colour is never the only cue.
 */
@Composable
fun ShotFinderOverlay(hub: DetectionHub, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val snapshot by hub.state.collectAsStateWithLifecycle()
    val shot = snapshot.shot
    Box(modifier) {
        val target = shot?.target
        if (target != null) {
            val ready = shot.isReady
            val color = if (ready) ReadyColor else FramedAmber
            Canvas(Modifier.matchParentSize()) {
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
        }

        val message = shot?.message ?: "Looking for a subject…"
        val score = shot?.score ?: 0f
        val ready = shot?.isReady == true
        val hasTarget = shot?.status == ShotStatus.GUIDING || ready
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp),
            color = Color(0xE61C1A17),
            shape = RoundedCornerShape(14.dp),
        ) {
            Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("AI Shot Finder", color = FramedAmber, style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = onStop) { Text("Stop") }
                }
                Text(
                    text = if (ready) "✓ $message" else message,
                    color = FramedWhite,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(end = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (hasTarget) {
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
            }
        }
    }
}
