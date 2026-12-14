package com.framed.app.image.gallery

import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomMathTest {
    @Test
    fun scaleStaysInRange() {
        assertEquals(1f, ZoomMath.scale(1f, 0.5f), 0.001f)
        assertEquals(5f, ZoomMath.scale(4f, 2f), 0.001f)
        assertEquals(2f, ZoomMath.scale(1f, 2f), 0.001f)
    }

    @Test
    fun noPanningWhenTheImageFits() {
        assertEquals(0f, ZoomMath.maxPan(1000f, 2000f, 3000f, 4000f, 1f), 0.001f)
    }

    @Test
    fun panLimitFollowsTheFittedImage() {
        // A 3000x4000 photo in 1000x2000 is fitted to 1000x1333.
        assertEquals(500f, ZoomMath.maxPan(1000f, 2000f, 3000f, 4000f, 2f), 0.5f)
        assertEquals(333.3f, ZoomMath.maxPan(2000f, 1000f, 4000f, 3000f, 2f), 0.5f)
    }

    @Test
    fun emptySizesDoNotPan() {
        assertEquals(0f, ZoomMath.maxPan(0f, 0f, 0f, 0f, 3f), 0.001f)
    }
}
