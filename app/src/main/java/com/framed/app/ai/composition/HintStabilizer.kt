package com.framed.app.ai.composition

/**
 * Stops the hint text from flickering. A different hint must be the raw result continuously for [confirmMs]
 * before it replaces the one on screen, and the hint is cleared only after no subject has been seen for
 * [clearMs]. The text always comes from a real computation; this only smooths when it changes.
 */
class HintStabilizer(
    private val confirmMs: Long = 450L,
    private val clearMs: Long = 700L,
) {
    private var shown: CompositionHint? = null
    private var candidate: CompositionHint? = null
    private var candidateSinceMs = 0L
    private var lastSubjectMs = 0L

    fun update(raw: CompositionHint?, nowMs: Long): CompositionHint? {
        if (raw == null) {
            candidate = null
            if (shown != null && nowMs - lastSubjectMs >= clearMs) shown = null
            return shown
        }
        lastSubjectMs = nowMs
        if (raw.kind == shown?.kind) {
            shown = raw
            candidate = null
            return shown
        }
        if (candidate?.kind != raw.kind) {
            candidate = raw
            candidateSinceMs = nowMs
        }
        if (nowMs - candidateSinceMs >= confirmMs) {
            shown = raw
            candidate = null
        }
        return shown
    }

    fun reset() {
        shown = null
        candidate = null
    }
}
