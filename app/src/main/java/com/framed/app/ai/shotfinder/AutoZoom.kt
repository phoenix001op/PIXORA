package com.framed.app.ai.shotfinder

import com.framed.app.ai.detection.NormBox
import com.framed.app.ai.detection.SubjectKind
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Decides when the Shot Finder should zoom by itself. It waits until the subject has held still for
 * [settleMs], zooms once, and then leaves the zoom alone so it never hunts in and out. It becomes ready again
 * after the subject has been gone for [rearmMs], or after [reset].
 */
class AutoZoom(
    private val settleMs: Long = 700L,
    private val rearmMs: Long = 2000L,
) {
    private var anchor: NormBox? = null
    private var anchorSinceMs = 0L
    private var lastSeenMs = 0L
    private var done = false

    /** The zoom ratio to move to now, or null to leave the zoom as it is. */
    fun update(
        subject: NormBox?,
        kind: SubjectKind?,
        zoom: Float,
        minZoom: Float,
        maxZoom: Float,
        nowMs: Long,
    ): Float? {
        if (subject == null || kind == null) {
            anchor = null
            if (done && nowMs - lastSeenMs >= rearmMs) done = false
            return null
        }
        lastSeenMs = nowMs
        if (done) return null
        val from = anchor
        if (from == null || hypot(subject.centerX - from.centerX, subject.centerY - from.centerY) > STILL) {
            anchor = subject
            anchorSinceMs = nowMs
            return null
        }
        if (nowMs - anchorSinceMs < settleMs) return null
        done = true
        return zoomFor(subject, kind, zoom, minZoom, maxZoom)
    }

    fun reset() {
        anchor = null
        done = false
    }

    companion object {
        private const val STILL = 0.06f
        private const val FACE_AREA = 0.09f
        private const val OBJECT_AREA = 0.25f
        private const val EDGE = 0.03f
        private const val MIN_CHANGE = 1.15f

        /**
         * The zoom that gives [subject] a flattering size without pushing any part of it out of the frame.
         * Zoom scales everything around the middle of the picture, so an off-centre subject limits how far
         * it can go. Null when the change would be too small to notice or the camera cannot make it.
         */
        fun zoomFor(
            subject: NormBox,
            kind: SubjectKind,
            zoom: Float,
            minZoom: Float,
            maxZoom: Float,
        ): Float? {
            val area = subject.width * subject.height
            if (area <= 0f || zoom <= 0f || maxZoom <= minZoom) return null
            var ratio = sqrt((if (kind == SubjectKind.FACE) FACE_AREA else OBJECT_AREA) / area)
            if (ratio > 1f) {
                val reach = max(
                    max(abs(subject.left - 0.5f), abs(subject.right - 0.5f)),
                    max(abs(subject.top - 0.5f), abs(subject.bottom - 0.5f)),
                )
                if (reach > 0f) ratio = min(ratio, max(1f, (0.5f - EDGE) / reach))
            }
            val wanted = (zoom * ratio).coerceIn(minZoom, maxZoom)
            return if (abs(ln(wanted / zoom)) < ln(MIN_CHANGE)) null else wanted
        }
    }
}
