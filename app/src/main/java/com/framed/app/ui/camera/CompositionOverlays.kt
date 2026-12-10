package com.framed.app.ui.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

private val GuideAmber = Color(0xFFFFD180)
private val GuideGreen = Color(0xFF9FE3B0)

/** Rule-of-thirds grid. Drawn over the preview frame, so lines are at exactly 1/3 and 2/3 of what is saved. */
@Composable
fun GridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 1.dp.toPx()
        val color = Color.White.copy(alpha = 0.55f)
        for (i in 1..2) {
            val x = size.width * i / 3f
            drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke)
            val y = size.height * i / 3f
            drawLine(color, Offset(0f, y), Offset(size.width, y), stroke)
        }
    }
}

/**
 * Horizon level driven by the accelerometer. The line rotates against the phone's tilt (like a real
 * horizon) and turns green within 1 degree of level. Tilt is measured from the nearest upright
 * orientation, so it works in portrait and landscape. Hidden with an explanation when the phone lies
 * flat, and replaced by a message when the device has no accelerometer.
 */
@Composable
fun LevelIndicator(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val sensorManager = remember(context) { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    val accelerometer = remember(sensorManager) { sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    var roll by remember { mutableStateOf<Float?>(null) }
    val available = sensorManager != null && accelerometer != null

    if (available) {
        DisposableEffect(sensorManager, accelerometer) {
            var smoothed: Float? = null
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    val g = sqrt(ax * ax + ay * ay + az * az)
                    if (g < 1f || abs(az) / g > 0.9f) {
                        // Lying flat or no usable gravity: a horizon is meaningless.
                        smoothed = null
                        roll = null
                        return
                    }
                    var deg = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                    deg %= 90f
                    if (deg > 45f) deg -= 90f
                    if (deg < -45f) deg += 90f
                    val previous = smoothed
                    val next = if (previous == null) deg else previous + 0.25f * (deg - previous)
                    smoothed = next
                    roll = next
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager!!.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
            onDispose { sensorManager.unregisterListener(listener) }
        }
    }

    val tilt = roll
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val half = size.width * 0.28f
            val tick = Color.White.copy(alpha = 0.8f)
            drawLine(tick, Offset(cx - half - 26.dp.toPx(), cy), Offset(cx - half - 6.dp.toPx(), cy), 2.dp.toPx())
            drawLine(tick, Offset(cx + half + 6.dp.toPx(), cy), Offset(cx + half + 26.dp.toPx(), cy), 2.dp.toPx())
            if (tilt != null) {
                val color = if (abs(tilt) < 1f) GuideGreen else GuideAmber
                rotate(degrees = tilt, pivot = Offset(cx, cy)) {
                    drawLine(color, Offset(cx - half, cy), Offset(cx + half, cy), 3.dp.toPx(), cap = StrokeCap.Round)
                }
            }
        }
        val note = when {
            !available -> "This device has no level sensor."
            tilt == null -> "Hold the phone upright to use the level."
            else -> null
        }
        if (note != null) {
            Text(
                note,
                Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
