package com.framed.app.ai.tracking

import kotlin.math.hypot

/**
 * Decides when the camera focus / metering should be re-aimed at a tracked subject. Re-aiming on every
 * frame would make focus hunt, so it only happens when the subject has moved noticeably and enough time
 * has passed since the last re-aim.
 *
 * It also remembers whether the camera is holding a focus region for the subject, so the caller knows when
 * there is one to release.
 */
class FocusAimPolicy(
    private val minIntervalMs: Long = 1200L,
    private val minMove: Float = 0.08f,
) {
    private var lastX = Float.NaN
    private var lastY = Float.NaN
    private var lastAtMs = 0L
    private var blockedUntilMs = 0L
    private var holding = false

    /** [cx], [cy] are the subject centre in frame coordinates. Returns true when focus should be re-aimed now. */
    fun shouldAim(cx: Float, cy: Float, nowMs: Long): Boolean {
        if (nowMs < blockedUntilMs) return false
        val first = lastX.isNaN()
        val moved = !first && hypot(cx - lastX, cy - lastY) >= minMove
        val due = !first && nowMs - lastAtMs >= minIntervalMs
        if (first || (moved && due)) {
            aimedAt(cx, cy, nowMs)
            return true
        }
        return false
    }

    /** Records a focus region the caller has just set on the subject itself (the tap that selected it). */
    fun aimedAt(cx: Float, cy: Float, nowMs: Long) {
        lastX = cx
        lastY = cy
        lastAtMs = nowMs
        blockedUntilMs = 0L
        holding = true
    }

    /**
     * The user tap-focused somewhere else while a subject is tracked. That replaces the held region, so
     * following pauses for [holdOffMs] and then aims at the subject again.
     */
    fun yieldToTap(nowMs: Long, holdOffMs: Long = 3000L) {
        reset()
        blockedUntilMs = nowMs + holdOffMs
    }

    /** Ends following. Returns true when a held focus region should now be released. */
    fun release(): Boolean {
        val wasHolding = holding
        reset()
        return wasHolding
    }

    fun reset() {
        lastX = Float.NaN
        lastY = Float.NaN
        blockedUntilMs = 0L
        holding = false
    }
}
