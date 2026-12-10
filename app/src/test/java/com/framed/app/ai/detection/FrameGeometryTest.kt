package com.framed.app.ai.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FrameGeometryTest {
    private val delta = 1e-4f

    private fun assertBox(expected: NormBox, actual: NormBox?) {
        assertNotNull(actual)
        actual!!
        assertEquals(expected.left, actual.left, delta)
        assertEquals(expected.top, actual.top, delta)
        assertEquals(expected.right, actual.right, delta)
        assertEquals(expected.bottom, actual.bottom, delta)
    }

    @Test
    fun noRotationFullCrop() {
        val g = FrameGeometry(640, 480, 0, null)
        assertBox(NormBox(0.5f, 0.5f, 1f, 1f), g.toFrame(PixelRect(320f, 240f, 640f, 480f), mirror = false))
    }

    @Test
    fun uprightSizeSwapsForQuarterTurns() {
        assertEquals(480, FrameGeometry(640, 480, 90, null).uprightWidth)
        assertEquals(640, FrameGeometry(640, 480, 90, null).uprightHeight)
        assertEquals(640, FrameGeometry(640, 480, 180, null).uprightWidth)
        assertEquals(480, FrameGeometry(640, 480, 270, null).uprightWidth)
    }

    @Test
    fun rotation90MapsCropIntoUprightSpace() {
        // Buffer crop (0,0)-(640,360) rotated 90 degrees clockwise is x 120..480, y 0..640 (upright 480x640).
        val g = FrameGeometry(640, 480, 90, PixelRect(0f, 0f, 640f, 360f))
        assertBox(NormBox(0.5f, 0.5f, 1f, 1f), g.toFrame(PixelRect(300f, 320f, 480f, 640f), mirror = false))
    }

    @Test
    fun rotation270MapsCropIntoUprightSpace() {
        // Same buffer crop rotated 270 degrees is x 0..360, y 0..640.
        val g = FrameGeometry(640, 480, 270, PixelRect(0f, 0f, 640f, 360f))
        assertBox(NormBox(0f, 0f, 0.5f, 0.5f), g.toFrame(PixelRect(0f, 0f, 180f, 320f), mirror = false))
    }

    @Test
    fun rotation180MapsCrop() {
        // Crop (0,0)-(320,480) rotated 180 degrees is x 320..640, y 0..480.
        val g = FrameGeometry(640, 480, 180, PixelRect(0f, 0f, 320f, 480f))
        assertBox(NormBox(0f, 0f, 0.5f, 0.5f), g.toFrame(PixelRect(320f, 0f, 480f, 240f), mirror = false))
    }

    @Test
    fun mirrorFlipsHorizontally() {
        val g = FrameGeometry(100, 100, 0, null)
        assertBox(NormBox(0.7f, 0.2f, 0.9f, 0.4f), g.toFrame(PixelRect(10f, 20f, 30f, 40f), mirror = true))
    }

    @Test
    fun boxOutsideCropIsDropped() {
        // Crop is the right half; a box entirely in the left half is not visible in the preview frame.
        val g = FrameGeometry(100, 100, 0, PixelRect(50f, 0f, 100f, 100f))
        assertNull(g.toFrame(PixelRect(0f, 10f, 40f, 50f), mirror = false))
    }

    @Test
    fun boxPartlyOutsideCropKeepsNegativeEdge() {
        val g = FrameGeometry(100, 100, 0, PixelRect(50f, 0f, 100f, 100f))
        val box = g.toFrame(PixelRect(30f, 10f, 75f, 50f), mirror = false)
        assertBox(NormBox(-0.4f, 0.1f, 0.5f, 0.5f), box)
    }

    @Test
    fun emptyCropFallsBackToFullImage() {
        val g = FrameGeometry(200, 100, 0, PixelRect(0f, 0f, 0f, 0f))
        assertBox(NormBox(0.5f, 0f, 1f, 1f), g.toFrame(PixelRect(100f, 0f, 200f, 100f), mirror = false))
    }
}
