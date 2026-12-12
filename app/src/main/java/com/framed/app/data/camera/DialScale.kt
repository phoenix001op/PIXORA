package com.framed.app.data.camera

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Maps a camera value (ISO, shutter time, focus distance, EV index) to a position 0..1 on the ruler under the
 * viewfinder and back. Pure maths, no UI types, so it is unit-tested.
 *
 * @param logarithmic ISO and shutter time span orders of magnitude, so they are spaced evenly in log terms
 * @param tickCount number of ruler intervals from [min] to [max]
 * @param majorEvery every n-th tick is a long, labelled tick
 * @param discrete values snap to whole numbers (exposure compensation is an integer step index)
 */
data class DialScale(
    val min: Float,
    val max: Float,
    val logarithmic: Boolean = false,
    val tickCount: Int = 40,
    val majorEvery: Int = 5,
    val discrete: Boolean = false,
) {
    init {
        require(max > min) { "max must be greater than min" }
        require(!logarithmic || min > 0f) { "a logarithmic scale needs a positive minimum" }
        require(tickCount > 0 && majorEvery > 0) { "tickCount and majorEvery must be positive" }
    }

    fun toNorm(value: Float): Float {
        val v = value.coerceIn(min, max)
        return if (logarithmic) (ln(v) - ln(min)) / (ln(max) - ln(min)) else (v - min) / (max - min)
    }

    fun fromNorm(norm: Float): Float {
        val n = norm.coerceIn(0f, 1f)
        val raw = if (logarithmic) exp(ln(min) + n * (ln(max) - ln(min))) else min + n * (max - min)
        return if (discrete) raw.roundToInt().toFloat().coerceIn(min, max) else raw.coerceIn(min, max)
    }

    fun valueAtTick(tick: Int): Float = fromNorm(tick.toFloat() / tickCount)

    fun isMajor(tick: Int): Boolean = tick % majorEvery == 0
}

/** One zoom button under the viewfinder. [custom] is the live value when it is not on a standard stop. */
data class ZoomStop(val ratio: Float, val selected: Boolean, val custom: Boolean = false) {
    val label: String
        get() = if (ratio == ratio.roundToInt().toFloat()) "${ratio.roundToInt()}×"
        else String.format(java.util.Locale.US, "%.1f×", ratio)
}

/** Builds the zoom buttons from the camera's REAL zoom range: a stop is offered only if the camera reaches it. */
object ZoomStops {
    private val STANDARD = floatArrayOf(0.5f, 1f, 2f, 3f, 5f, 10f)
    private const val RANGE_SLACK = 0.01f
    private const val MATCH_TOLERANCE = 0.05f

    fun build(minZoom: Float, maxZoom: Float, current: Float): List<ZoomStop> {
        if (maxZoom - minZoom < 0.01f) return emptyList() // zoom not supported on this camera
        val ratios = STANDARD.filter { it >= minZoom - RANGE_SLACK && it <= maxZoom + RANGE_SLACK }
        val nearest = ratios.minByOrNull { abs(it - current) }
        val onStop = nearest != null && abs(nearest - current) <= MATCH_TOLERANCE
        val stops = ratios.map { ZoomStop(it, selected = onStop && it == nearest) }.toMutableList()
        if (!onStop) {
            val shown = (current * 10f).roundToInt() / 10f
            stops += ZoomStop(shown, selected = true, custom = true)
            stops.sortBy { it.ratio }
        }
        return stops
    }
}
