package com.framed.app.ui.camera

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.framed.app.ai.composition.CompositionAdvisor
import com.framed.app.ai.detection.DetectionHub

private val ChipGood = Color(0xFF9FE3B0)
private val ChipAmber = Color(0xFFFFD180)
private val ChipBad = Color(0xFFFFB4AB)

/**
 * Text chips over the preview frame: the composition hint and the tracking status.
 *
 * The hint sits on the opposite half of the frame from the main subject (top when the subject is in the lower
 * half, bottom otherwise) so it does not cover what it is talking about. The tracking chip is tappable and
 * stops tracking. Drawn above the gesture layer so taps reach it.
 */
@Composable
fun DetectionChips(
    hub: DetectionHub,
    onStopTracking: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot by hub.state.collectAsStateWithLifecycle()
    Box(modifier) {
        snapshot.hint?.let { hint ->
            val subject = CompositionAdvisor.mainSubject(snapshot.subjects, snapshot.tracked)
            val atTop = (subject?.box?.centerY ?: 1f) > 0.5f
            Chip(
                text = hint.message,
                color = if (hint.isGood) ChipGood else ChipAmber,
                modifier = Modifier
                    .align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
                    .padding(top = 40.dp, bottom = 44.dp, start = 12.dp, end = 12.dp),
            )
        }

        val tracked = snapshot.tracked
        when {
            tracked != null -> Chip(
                text = if (snapshot.trackedStale) "Subject out of view… tap to stop" else "Tracking · tap to stop",
                color = if (snapshot.trackedStale) ChipBad else ChipGood,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clickable(onClick = onStopTracking),
            )
            snapshot.lost -> Chip(
                text = "Subject lost",
                color = ChipBad,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            )
        }
    }
}

@Composable
private fun Chip(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier, color = Color(0xB3000000), shape = RoundedCornerShape(50)) {
        Text(
            text,
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            color = color,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
