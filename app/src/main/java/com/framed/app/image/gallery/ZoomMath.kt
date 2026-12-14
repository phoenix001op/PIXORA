package com.framed.app.image.gallery

import kotlin.math.max
import kotlin.math.min

/** Limits for zooming and panning one photo that is fitted inside its container. */
object ZoomMath {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 5f

    fun scale(current: Float, change: Float): Float = (current * change).coerceIn(MIN_SCALE, MAX_SCALE)

    /**
     * Furthest the image may be panned from the centre on one axis, so that its edge never comes inside the
     * container's edge. [image] and [other] are the image size on this axis and the other one.
     */
    fun maxPan(
        container: Float,
        containerOther: Float,
        image: Float,
        other: Float,
        scale: Float,
    ): Float {
        if (container <= 0f || containerOther <= 0f || image <= 0f || other <= 0f) return 0f
        val fitted = image * min(container / image, containerOther / other)
        return max(0f, (fitted * scale - container) / 2f)
    }
}
