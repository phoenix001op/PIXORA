package com.framed.app.ai.shotfinder

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt

/**
 * Exposure suggestion from the measured brightness of the subject. It only looks at average brightness, so it
 * cannot tell a badly lit subject from one that really is very dark or very light. That is why it is only ever
 * offered as a button, never applied by itself.
 */
object ExposureAdvisor {
    /** Average luma (0..255) below this looks under-exposed. */
    const val DARK = 70f

    /** Average luma above this looks over-exposed. */
    const val BRIGHT = 190f

    private const val MIDDLE = 118f
    private const val GAMMA = 2.2f
    private const val MAX_STOPS = 1f

    /** Stops to add (positive) or remove (negative), or null when the brightness is in the normal range. */
    fun stops(meanLuma: Float): Float? {
        if (meanLuma in DARK..BRIGHT) return null
        return (GAMMA * log2(MIDDLE / meanLuma.coerceAtLeast(1f))).coerceIn(-MAX_STOPS, MAX_STOPS)
    }

    /**
     * The exposure compensation index that applies [stops] on top of [currentIndex] for a camera with steps of
     * [step] EV in [min]..[max], or null when the camera cannot move any further that way.
     */
    fun index(stops: Float, currentIndex: Int, step: Float, min: Int, max: Int): Int? {
        if (step <= 0f || max <= min || abs(stops) <= 0f) return null
        val next = (currentIndex + (stops / step).roundToInt()).coerceIn(min, max)
        return if (next == currentIndex) null else next
    }
}
