package com.framed.app.data.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DialScaleTest {
    @Test
    fun linearEndpointsAndMiddle() {
        val s = DialScale(min = 0f, max = 10f)
        assertEquals(0f, s.toNorm(0f), 1e-4f)
        assertEquals(1f, s.toNorm(10f), 1e-4f)
        assertEquals(0.5f, s.toNorm(5f), 1e-4f)
        assertEquals(5f, s.fromNorm(0.5f), 1e-4f)
    }

    @Test
    fun logarithmicMiddleIsGeometricMean() {
        val s = DialScale(min = 100f, max = 400f, logarithmic = true)
        assertEquals(0.5f, s.toNorm(200f), 1e-4f)
        assertEquals(200f, s.fromNorm(0.5f), 0.01f)
    }

    @Test
    fun roundTripIsStable() {
        val s = DialScale(min = 50f, max = 6400f, logarithmic = true)
        for (v in listOf(50f, 100f, 400f, 1600f, 6400f)) {
            assertEquals(v, s.fromNorm(s.toNorm(v)), v * 0.001f)
        }
    }

    @Test
    fun valuesOutsideRangeAreClamped() {
        val s = DialScale(min = 100f, max = 800f, logarithmic = true)
        assertEquals(0f, s.toNorm(10f), 1e-4f)
        assertEquals(1f, s.toNorm(99999f), 1e-4f)
        assertEquals(100f, s.fromNorm(-3f), 0.01f)
        assertEquals(800f, s.fromNorm(3f), 0.01f)
    }

    @Test
    fun discreteScaleSnapsToWholeSteps() {
        val s = DialScale(min = -6f, max = 6f, tickCount = 12, majorEvery = 3, discrete = true)
        assertEquals(0f, s.fromNorm(0.5f), 0f)
        assertEquals(0f, s.fromNorm(0.51f), 0f)
        assertEquals(1f, s.fromNorm(0.6f), 0f)
        assertEquals(-6f, s.fromNorm(0f), 0f)
        assertEquals(6f, s.fromNorm(1f), 0f)
    }

    @Test
    fun tickValuesAndMajorTicks() {
        val s = DialScale(min = 0f, max = 40f, tickCount = 40, majorEvery = 10)
        assertEquals(0f, s.valueAtTick(0), 1e-4f)
        assertEquals(10f, s.valueAtTick(10), 1e-4f)
        assertEquals(40f, s.valueAtTick(40), 1e-4f)
        assertTrue(s.isMajor(0))
        assertTrue(s.isMajor(20))
        assertFalse(s.isMajor(5))
    }

    @Test
    fun invalidScalesAreRejected() {
        try {
            DialScale(min = 5f, max = 5f)
            fail("equal min and max must be rejected")
        } catch (expected: IllegalArgumentException) {
        }
        try {
            DialScale(min = 0f, max = 10f, logarithmic = true)
            fail("log scale with zero minimum must be rejected")
        } catch (expected: IllegalArgumentException) {
        }
    }

    @Test
    fun zoomStopsOnlyOfferWhatTheCameraReaches() {
        val stops = ZoomStops.build(minZoom = 1f, maxZoom = 8f, current = 1f)
        assertEquals(listOf(1f, 2f, 3f, 5f), stops.map { it.ratio })
        assertEquals(listOf(true, false, false, false), stops.map { it.selected })
    }

    @Test
    fun zoomStopsIncludeUltraWideWhenSupported() {
        val stops = ZoomStops.build(minZoom = 0.5f, maxZoom = 10f, current = 1f)
        assertEquals(listOf(0.5f, 1f, 2f, 3f, 5f, 10f), stops.map { it.ratio })
        assertEquals(1f, stops.single { it.selected }.ratio, 0f)
    }

    @Test
    fun zoomStopsExcludeUltraWideWhenMinIsHigher() {
        val stops = ZoomStops.build(minZoom = 0.6f, maxZoom = 3f, current = 1f)
        assertEquals(listOf(1f, 2f, 3f), stops.map { it.ratio })
    }

    @Test
    fun zoomBetweenStopsShowsALiveCustomValue() {
        val stops = ZoomStops.build(minZoom = 1f, maxZoom = 8f, current = 1.7f)
        assertEquals(listOf(1f, 1.7f, 2f, 3f, 5f), stops.map { it.ratio })
        val selected = stops.single { it.selected }
        assertTrue(selected.custom)
        assertEquals("1.7×", selected.label)
    }

    @Test
    fun noZoomRangeMeansNoButtons() {
        assertTrue(ZoomStops.build(1f, 1f, 1f).isEmpty())
    }

    @Test
    fun zoomLabels() {
        assertEquals("2×", ZoomStop(2f, selected = false).label)
        assertEquals("0.5×", ZoomStop(0.5f, selected = false).label)
    }
}
