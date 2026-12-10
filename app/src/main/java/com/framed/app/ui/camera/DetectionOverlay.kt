package com.framed.app.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.framed.app.ai.detection.DetectionHub
import com.framed.app.ai.detection.NormBox
import com.framed.app.ai.detection.SubjectKind

private val FaceColor = Color(0xFFFFFFFF)
private val ObjectColor = Color(0xFFFFD180)
private val TrackedColor = Color(0xFF9FE3B0)

/**
 * Draws detected faces (white), objects (amber) and the tracked subject (green, dimmed while it is missing).
 * Boxes are in preview-frame coordinates and this canvas fills exactly that frame, so they sit on the subject
 * at every ratio. Only this composable recomposes for new detection frames.
 */
@Composable
fun DetectionOverlay(hub: DetectionHub, modifier: Modifier = Modifier) {
    val snapshot by hub.state.collectAsStateWithLifecycle()
    Canvas(modifier) {
        val stroke = 2.dp.toPx()
        val tracked = snapshot.tracked
        for (subject in snapshot.subjects) {
            // The tracked box is drawn separately, thicker, so skip its raw detection.
            if (tracked != null && subject.kind == tracked.kind && subject.box.iou(tracked.box) > 0.5f) continue
            val color = if (subject.kind == SubjectKind.FACE) FaceColor else ObjectColor
            drawSubjectBox(subject.box, color.copy(alpha = 0.85f), stroke)
        }
        if (tracked != null) {
            val color = if (snapshot.trackedStale) Color.White.copy(alpha = 0.35f) else TrackedColor
            drawSubjectBox(tracked.box, color, stroke * 1.8f)
        }
    }
}

private fun DrawScope.drawSubjectBox(box: NormBox, color: Color, strokeWidth: Float) {
    val b = box.clamped()
    if (b.width <= 0f || b.height <= 0f) return
    drawRoundRect(
        color = color,
        topLeft = Offset(b.left * size.width, b.top * size.height),
        size = Size(b.width * size.width, b.height * size.height),
        cornerRadius = CornerRadius(6.dp.toPx()),
        style = Stroke(width = strokeWidth),
    )
}
