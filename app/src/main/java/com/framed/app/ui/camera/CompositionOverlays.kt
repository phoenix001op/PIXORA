package com.framed.app.ui.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

/** Pure angle helpers. The level repeats every 90 degrees because portrait and landscape are both upright. */
internal object LevelMath {
    fun uprightDegrees(ax: Float, ay: Float): Float {
        var degrees = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat() % 90f
        if (degrees > 45f) degrees -= 90f
        if (degrees < -45f) degrees += 90f
        return degrees
    }

    /** Smallest signed difference for a 90-degree-periodic upright orientation. */
    fun delta(degrees: Float, reference: Float): Float {
        var result = (degrees - reference) % 90f
        if (result > 45f) result -= 90f
        if (result < -45f) result += 90f
        return result
    }

    fun smooth(previous: Float?, target: Float, gain: Float = 0.22f): Float {
        if (previous == null) return target
        return previous + gain.coerceIn(0f, 1f) * delta(target, previous)
    }
}

/** Level calibration, shared so the Shot Finder agrees with the on-screen level. Kept until the app closes. */
internal object LevelCalibration {
    var offset by mutableStateOf(0f)
}

/**
 * Reports how far the phone is from upright (degrees, after calibration) while in the composition, and null
 * when the phone is flat or has no suitable sensor.
 */
@Composable
internal fun RollSensor(onRoll: (Float?) -> Unit) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var smoothed: Float? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (ax, ay, az) = event.values
                val magnitude = sqrt(ax * ax + ay * ay + az * az)
                if (magnitude < 1f || sqrt(ax * ax + ay * ay) / magnitude < 0.18f) {
                    smoothed = null
                    onRoll(null)
                    return
                }
                val raw = LevelMath.uprightDegrees(ax, ay)
                smoothed = LevelMath.smooth(smoothed, LevelMath.delta(raw, LevelCalibration.offset))
                onRoll(smoothed)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose {
            manager?.unregisterListener(listener)
            onRoll(null)
        }
    }
}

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
 * Calibrated accelerometer level. For best accuracy, place the phone on a known-level surface and
 * tap Calibrate. Gravity sensor is preferred to reduce hand-motion noise; accelerometer is fallback.
 */
@Composable
fun LevelIndicator(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val sensorManager = remember(context) {
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    val gravitySensor = remember(sensorManager) {
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }
    var rawRoll by remember { mutableStateOf<Float?>(null) }
    var roll by remember { mutableStateOf<Float?>(null) }
    var smoothed by remember { mutableStateOf<Float?>(null) }
    val available = sensorManager != null && gravitySensor != null

    if (available) {
        DisposableEffect(sensorManager, gravitySensor) {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    val magnitude = sqrt(ax * ax + ay * ay + az * az)
                    val uprightGravity = sqrt(ax * ax + ay * ay)

                    // A useful roll cannot be calculated when the screen is facing straight up/down.
                    if (magnitude < 1f || uprightGravity / magnitude < 0.18f) {
                        smoothed = null
                        rawRoll = null
                        roll = null
                        return
                    }

                    val raw = LevelMath.uprightDegrees(ax, ay)
                    rawRoll = raw
                    val corrected = LevelMath.delta(raw, LevelCalibration.offset)
                    smoothed = LevelMath.smooth(smoothed, corrected)
                    roll = smoothed
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager!!.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_UI)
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

        Row(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = {
                    rawRoll?.let {
                        LevelCalibration.offset = it
                        smoothed = 0f
                        roll = 0f
                    }
                },
                enabled = available && rawRoll != null,
            ) { Text("Calibrate") }
            TextButton(
                onClick = {
                    LevelCalibration.offset = 0f
                    smoothed = null
                    roll = null
                },
                enabled = available,
            ) { Text("Reset") }
            if (tilt != null) {
                Text(
                    text = "${if (tilt > 0f) "+" else ""}${"%.1f".format(java.util.Locale.US, tilt)}°",
                    color = if (abs(tilt) < 1f) GuideGreen else Color.White,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        val note = when {
            !available -> "This device has no usable level sensor."
            tilt == null -> "Hold the phone upright to use the level."
            else -> null
        }
        if (note != null) {
            Text(
                note,
                Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
