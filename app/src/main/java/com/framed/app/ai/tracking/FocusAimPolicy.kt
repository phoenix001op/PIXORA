package com.framed.app.ai.tracking

import kotlin.math.hypot

/**
 * Decides when the camera focus / metering should be re-aimed at a tracked subject. Re-aiming on every
 * frame would make focus hunt, so it only happens when the subject has moved noticeably and enough time
 * has passed since the last re-aim.
 */
class FocusAimPolicy(
    private val minIntervalMs: Long = 1200L,
    private val minMove: Float = 0.08f,
) {
    private var lastX = Float.NaN
    private var lastY = Float.NaN
    private var lastAtMs = 0L

    /** [cx], [cy] are the subject centre in frame coordinates. Returns true when focus should be re-aimed now. */
    fun shouldAim(cx: Float, cy: Float, nowMs: Long): Boolean {
        val first = lastX.isNaN()
        val moved = !first && hypot(cx - lastX, cy - lastY) >= minMove
        val due = !first && nowMs - lastAtMs >= minIntervalMs
        if (first || (moved && due)) {
            lastX = cx
            lastY = cy
            lastAtMs = nowMs
            return true
        }
        return false
    }

    fun reset() {
        lastX = Float.NaN
        lastY = Float.NaN
    }
}
