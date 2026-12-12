package com.framed.app.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framed.app.data.camera.CameraCapabilities
import com.framed.app.data.camera.DialScale
import com.framed.app.data.camera.ManualCameraSettings
import com.framed.app.data.camera.formatShutterNanos
import com.framed.app.ui.theme.FramedAmber
import com.framed.app.ui.theme.FramedGrey
import com.framed.app.ui.theme.FramedWhite
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * What the ruler under the viewfinder currently adjusts. AUTO and EV keep automatic exposure on (EV is exposure
 * compensation); the other three switch the camera to manual mode.
 */
enum class DialParam(val title: String, val manual: Boolean) {
    AUTO("AUTO", false),
    EV("EV", false),
    SHUTTER("SHUTTER", true),
    ISO("ISO", true),
    FOCUS("FOCUS", true),
}

/** Height reserved for the dial so the layout does not jump while the camera starts. */
val ExposureDialHeight = 96.dp

/** Why a parameter cannot be used on this camera, or null when it can. Shown when a dimmed chip is tapped. */
internal fun DialParam.unavailableReason(caps: CameraCapabilities): String? = when (this) {
    DialParam.AUTO -> null
    DialParam.EV ->
        if (caps.exposureMin < caps.exposureMax) null else "Exposure compensation is not supported by this camera."
    DialParam.SHUTTER ->
        if (caps.supportsManualSensor && caps.maxExposureNanos > caps.minExposureNanos) null
        else "Manual shutter speed is not supported by this camera."
    DialParam.ISO ->
        if (caps.supportsManualSensor && caps.maxIso > caps.minIso) null
        else "Manual ISO is not supported by this camera."
    DialParam.FOCUS ->
        if (caps.supportsManualSensor && caps.minFocusDistance > 0f) null
        else "Manual focus is not supported by this camera."
}

/**
 * Pro-camera control strip: a row of AUTO / EV / SHUTTER / ISO / FOCUS chips and, under it, a ruler you drag
 * to change the selected value. Every control is driven by the camera's real capabilities: a parameter the
 * camera cannot do is dimmed and tapping it says why. Nothing here is decorative.
 *
 * Selecting SHUTTER, ISO or FOCUS turns manual mode on (the caller seeds it from automatic mode so the picture
 * does not jump); selecting AUTO or EV returns to automatic exposure.
 */
@Composable
fun ExposureDial(
    caps: CameraCapabilities,
    manual: ManualCameraSettings,
    exposure: Float,
    selected: DialParam,
    onSelect: (DialParam) -> Unit,
    onUnavailable: (String) -> Unit,
    onExposure: (Float) -> Unit,
    onManual: (ManualCameraSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            DialParam.entries.forEach { param ->
                val reason = param.unavailableReason(caps)
                // In manual mode exposure compensation does not apply, so EV is dimmed rather than hidden.
                val dimmed = reason != null || (param == DialParam.EV && manual.enabled)
                DialChip(
                    text = chipText(param, caps, manual, exposure),
                    selected = param == selected && param.unavailableReason(caps) == null,
                    dimmed = dimmed,
                    onClick = {
                        if (reason != null) onUnavailable(reason) else onSelect(param)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // A parameter the camera cannot do never gets a ruler, even if it was selected before capabilities changed.
        val active = if (selected.unavailableReason(caps) != null) DialParam.AUTO else selected
        Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
            when (active) {
                DialParam.AUTO -> Text(
                    if (caps.supportsManualSensor) "Automatic exposure and focus"
                    else "Automatic exposure and focus. Manual shutter, ISO and focus are not supported by this camera.",
                    color = FramedGrey,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                DialParam.EV -> {
                    val step = if (caps.exposureStep > 0f) caps.exposureStep else 1f
                    DialRuler(
                        scale = DialScale(
                            min = caps.exposureMin.toFloat(),
                            max = caps.exposureMax.toFloat(),
                            tickCount = caps.exposureMax - caps.exposureMin,
                            majorEvery = max(1, (1f / step).roundToInt()),
                            discrete = true,
                        ),
                        value = exposure.roundToInt().toFloat(),
                        label = { evText(it * step) },
                        onValue = onExposure,
                    )
                }
                DialParam.SHUTTER -> DialRuler(
                    scale = DialScale(
                        min = caps.minExposureNanos.toFloat().coerceAtLeast(1f),
                        max = caps.maxExposureNanos.toFloat(),
                        logarithmic = true,
                    ),
                    value = manual.exposureTimeNanos.toFloat(),
                    label = { formatShutterNanos(it.toLong()) },
                    onValue = { onManual(manual.copy(exposureTimeNanos = it.toLong())) },
                )
                DialParam.ISO -> DialRuler(
                    scale = DialScale(
                        min = caps.minIso.toFloat().coerceAtLeast(1f),
                        max = caps.maxIso.toFloat(),
                        logarithmic = true,
                    ),
                    value = manual.iso.toFloat(),
                    label = { it.roundToInt().toString() },
                    onValue = { onManual(manual.copy(iso = it.roundToInt())) },
                )
                DialParam.FOCUS -> DialRuler(
                    scale = DialScale(min = 0f, max = caps.minFocusDistance),
                    value = manual.focusDistance,
                    label = { focusText(it) },
                    onValue = { onManual(manual.copy(focusDistance = it)) },
                )
            }
        }
    }
}

private fun evText(ev: Float): String =
    if (abs(ev) < 0.05f) "0" else String.format(Locale.US, "%+.1f", ev)

private fun focusText(diopters: Float): String =
    if (diopters < 0.05f) "∞" else String.format(Locale.US, "%.1fm", 1f / diopters)

/** Chip label: the value once it is meaningful (manual values only in manual mode), otherwise the parameter name. */
private fun chipText(
    param: DialParam,
    caps: CameraCapabilities,
    manual: ManualCameraSettings,
    exposure: Float,
): String = when (param) {
    DialParam.AUTO -> "AUTO"
    DialParam.EV -> {
        val step = if (caps.exposureStep > 0f) caps.exposureStep else 1f
        if (manual.enabled) "EV" else "EV " + evText(exposure.roundToInt() * step)
    }
    DialParam.SHUTTER -> if (manual.enabled) formatShutterNanos(manual.exposureTimeNanos) else "SHUTTER"
    DialParam.ISO -> if (manual.enabled) "ISO ${manual.iso}" else "ISO"
    DialParam.FOCUS -> if (manual.enabled && caps.minFocusDistance > 0f) focusText(manual.focusDistance) else "FOCUS"
}

@Composable
private fun DialChip(
    text: String,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = when {
        selected -> FramedAmber
        dimmed -> FramedGrey.copy(alpha = 0.45f)
        else -> FramedWhite.copy(alpha = 0.8f)
    }
    Column(
        modifier.heightIn(min = 40.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text,
            color = color,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .width(16.dp)
                .height(2.dp)
                .background(if (selected) FramedAmber else Color.Transparent),
        )
    }
}

/**
 * Horizontal ruler with a fixed amber marker at the centre. Dragging slides the ticks under the marker; the
 * value under the marker is the selected value. Ticks fade towards the edges.
 */
@Composable
private fun DialRuler(
    scale: DialScale,
    value: Float,
    label: (Float) -> String,
    onValue: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacingPx = with(LocalDensity.current) { 12.dp.toPx() }
    val textMeasurer = rememberTextMeasurer()
    var dragNorm by remember { mutableStateOf<Float?>(null) }
    val currentValue by rememberUpdatedState(value)
    val currentOnValue by rememberUpdatedState(onValue)
    val labelStyle = TextStyle(color = FramedWhite.copy(alpha = 0.7f), fontSize = 10.sp)
    val shownNorm = dragNorm ?: scale.toNorm(value)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .pointerInput(scale) {
                detectHorizontalDragGestures(
                    onDragStart = { dragNorm = scale.toNorm(currentValue) },
                    onDragEnd = { dragNorm = null },
                    onDragCancel = { dragNorm = null },
                ) { change, amount ->
                    change.consume()
                    val span = spacingPx * scale.tickCount
                    val next = ((dragNorm ?: scale.toNorm(currentValue)) - amount / span).coerceIn(0f, 1f)
                    dragNorm = next
                    currentOnValue(scale.fromNorm(next))
                }
            },
    ) {
        val cx = size.width / 2f
        val offsetTicks = shownNorm * scale.tickCount
        for (i in 0..scale.tickCount) {
            val x = cx + (i - offsetTicks) * spacingPx
            if (x < -spacingPx || x > size.width + spacingPx) continue
            val major = scale.isMajor(i)
            val fade = (1f - abs(x - cx) / cx).coerceIn(0f, 1f)
            val tickHeight = (if (major) 16.dp else 9.dp).toPx()
            drawLine(
                color = FramedWhite.copy(alpha = 0.2f + 0.6f * fade),
                start = Offset(x, 0f),
                end = Offset(x, tickHeight),
                strokeWidth = (if (major) 1.5.dp else 1.dp).toPx(),
            )
            if (major) {
                val layout = textMeasurer.measure(label(scale.valueAtTick(i)), labelStyle)
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(x - layout.size.width / 2f, tickHeight + 4.dp.toPx()),
                    alpha = 0.3f + 0.7f * fade,
                )
            }
        }
        drawLine(
            color = FramedAmber,
            start = Offset(cx, 0f),
            end = Offset(cx, 26.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
        )
    }
}
