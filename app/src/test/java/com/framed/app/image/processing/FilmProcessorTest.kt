package com.framed.app.image.processing

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilmProcessorTest {
    private fun look(
        exposure: Float = 0f, contrast: Float = 0f, saturation: Float = 0f, warmth: Float = 0f,
        fade: Float = 0f, grain: Float = 0f, vignette: Float = 0f,
    ) = FilmLook(
        "t", "Test", "", exposure = exposure, contrast = contrast, saturation = saturation, warmth = warmth,
        fade = fade, grain = grain, vignette = vignette,
    )

    private fun solid(w: Int, h: Int, rgb: Int) = IntArray(w * h) { (0xFF shl 24) or rgb }

    private fun run(pixels: IntArray, w: Int, h: Int, look: FilmLook, intensity: Float = 1f, seed: Int = 1): IntArray {
        val copy = pixels.copyOf()
        FilmProcessor.apply(copy, w, h, 0, h, look, intensity, seed)
        return copy
    }

    private fun r(p: Int) = (p shr 16) and 0xFF
    private fun g(p: Int) = (p shr 8) and 0xFF
    private fun b(p: Int) = p and 0xFF

    @Test
    fun identityLookChangesNothing() {
        val src = solid(8, 8, 0x336699)
        assertArrayEquals(src, run(src, 8, 8, FilmLooks.ORIGINAL))
    }

    @Test
    fun zeroIntensityChangesNothing() {
        val src = solid(8, 8, 0x336699)
        assertArrayEquals(src, run(src, 8, 8, FilmLooks.all[1], intensity = 0f))
    }

    @Test
    fun halfIntensityLiesBetweenOriginalAndFullLook() {
        val src = solid(4, 4, 0x404040)
        val bright = look(exposure = 1f)
        val full = r(run(src, 4, 4, bright)[0])
        val half = r(run(src, 4, 4, bright, intensity = 0.5f)[0])
        assertTrue(full > half && half > 0x40)
        assertEquals((0x40 + full) / 2.0, half.toDouble(), 1.0)
    }

    @Test
    fun exposureBrightensAndDarkens() {
        val src = solid(4, 4, 0x808080)
        assertTrue(r(run(src, 4, 4, look(exposure = 0.5f))[0]) > 0x80)
        assertTrue(r(run(src, 4, 4, look(exposure = -0.5f))[0]) < 0x80)
    }

    @Test
    fun fullDesaturationGivesGrey() {
        val out = run(solid(4, 4, 0xC03020), 4, 4, look(saturation = -1f))
        assertEquals(r(out[0]), g(out[0]))
        assertEquals(g(out[0]), b(out[0]))
    }

    @Test
    fun warmthMovesRedUpAndBlueDown() {
        val out = run(solid(4, 4, 0x808080), 4, 4, look(warmth = 1f))[0]
        assertTrue(r(out) > b(out))
    }

    @Test
    fun fadeLiftsBlack() {
        val out = run(solid(4, 4, 0x000000), 4, 4, look(fade = 1f))[0]
        assertTrue(r(out) in 30..45)
    }

    @Test
    fun contrastPushesMidtonesApart() {
        val dark = r(run(solid(2, 2, 0x404040), 2, 2, look(contrast = 0.6f))[0])
        val light = r(run(solid(2, 2, 0xC0C0C0), 2, 2, look(contrast = 0.6f))[0])
        assertTrue(dark < 0x40)
        assertTrue(light > 0xC0)
    }

    @Test
    fun vignetteDarkensCornersNotCentre() {
        val w = 21
        val out = run(solid(w, w, 0x808080), w, w, look(vignette = 1f))
        assertEquals(0x80, r(out[10 * w + 10]))
        assertTrue(r(out[0]) < 0x80)
    }

    @Test
    fun grainIsRepeatableAndSeedDependent() {
        val src = solid(32, 32, 0x808080)
        val a = run(src, 32, 32, look(grain = 0.5f), seed = 3)
        val b = run(src, 32, 32, look(grain = 0.5f), seed = 3)
        val c = run(src, 32, 32, look(grain = 0.5f), seed = 4)
        assertArrayEquals(a, b)
        assertFalse(a.contentEquals(c))
        assertTrue(a.toSet().size > 1)
    }

    @Test
    fun alphaIsKept() {
        val src = IntArray(4) { (0x7F shl 24) or 0x808080 }
        val out = run(src, 2, 2, look(exposure = 0.5f))
        assertEquals(0x7F, out[0] ushr 24)
    }

    @Test
    fun bandsGiveTheSameResultAsTheWholeImage() {
        val w = 40
        val h = 30
        val src = IntArray(w * h) { (0xFF shl 24) or ((it * 7919) and 0xFFFFFF) }
        val l = FilmLooks.all[1].copy(vignette = 0.8f, grain = 0.6f)
        val whole = src.copyOf()
        FilmProcessor.apply(whole, w, h, 0, h, l, 1f, 5)
        val banded = src.copyOf()
        val top = banded.copyOfRange(0, w * 12)
        val bottom = banded.copyOfRange(w * 12, w * h)
        FilmProcessor.apply(top, w, 12, 0, h, l, 1f, 5)
        FilmProcessor.apply(bottom, w, h - 12, 12, h, l, 1f, 5)
        assertArrayEquals(whole, top + bottom)
    }

    @Test
    fun everyLookIsValidAndTheNonOriginalOnesChangeAPhoto() {
        val ids = FilmLooks.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(FilmLooks.all.first().isIdentity)
        val sample = IntArray(64) { (0xFF shl 24) or (((it * 37) and 0xFF) shl 16) or (((it * 91) and 0xFF) shl 8) or ((it * 53) and 0xFF) }
        for (l in FilmLooks.all) {
            assertTrue(l.name.isNotBlank() && l.description.isNotBlank())
            assertTrue(l.id, l.exposure in -1f..1f && l.contrast in -1f..1f && l.saturation in -1f..1f)
            assertTrue(l.id, l.warmth in -1f..1f && l.tint in -1f..1f)
            assertTrue(l.id, l.fade in 0f..1f && l.grain in 0f..1f && l.vignette in 0f..1f && l.toneStrength in 0f..1f)
            if (l.isIdentity) continue
            assertNotEquals(l.id, sample.toList(), run(sample, 8, 8, l).toList())
        }
    }
}
