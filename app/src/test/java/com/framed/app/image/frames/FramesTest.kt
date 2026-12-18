package com.framed.app.image.frames

import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FramesTest {
    @Test fun noFrameKeepsTheSize() {
        assertEquals(FrameLayout(4000, 3000, 0, 0), FrameLayout.of(4000, 3000, FrameStyles.NONE))
    }

    @Test fun borderIsAShareOfTheShorterSide() {
        val style = FrameStyle("t", "t", "", 0.05f, 0f, 0)
        // 3000 * 0.05 = 150 on every side.
        assertEquals(FrameLayout(4300, 3300, 150, 150), FrameLayout.of(4000, 3000, style))
        // Portrait uses the same shorter side.
        assertEquals(FrameLayout(3300, 4300, 150, 150), FrameLayout.of(3000, 4000, style))
    }

    @Test fun bottomStripOnlyAddsHeight() {
        val style = FrameStyle("t", "t", "", 0.05f, 0.1f, 0)
        assertEquals(FrameLayout(1100, 1200, 50, 50), FrameLayout.of(1000, 1000, style))
    }

    @Test fun everyFrameIsLargerThanThePhotoExceptNone() {
        for (style in FrameStyles.all) {
            val l = FrameLayout.of(2000, 1500, style)
            if (style.isNone) assertEquals(2000, l.width) else assertTrue(style.id, l.width > 2000 && l.height > 1500)
        }
    }

    @Test fun frameIdsAreUnique() {
        assertEquals(FrameStyles.all.size, FrameStyles.all.map { it.id }.toSet().size)
    }

    private val noon = 1_797_595_200_000L // 2026-12-18T12:00:00Z

    @Test fun dateFormats() {
        val long = DateStamp(noon, format = StampFormat.LONG)
        val compact = DateStamp(noon, format = StampFormat.COMPACT)
        assertEquals("18 Dec 2026", DateStamps.text(long, ZoneOffset.UTC))
        assertEquals("'26 12 18", DateStamps.text(compact, ZoneOffset.UTC))
    }

    @Test fun dateUsesTheLocalDay() {
        val stamp = DateStamp(noon)
        assertEquals("18 Dec 2026", DateStamps.text(stamp, ZoneId.of("Asia/Kolkata")))
        // 23:30 UTC on the 18th is already the 19th in India.
        val late = DateStamp(noon + 11L * 3_600_000 + 1_800_000)
        assertEquals("19 Dec 2026", DateStamps.text(late, ZoneId.of("Asia/Kolkata")))
    }

    @Test fun stampStaysInsideThePhotoInEveryCorner() {
        for (corner in StampCorner.entries) {
            val (x, y) = DateStamps.origin(corner, 100, 100, 2000, 1500, 300f)
            assertTrue("$corner x", x >= 100f && x + 300f <= 2100f)
            assertTrue("$corner y", y > 100f && y <= 1600f)
        }
    }

    @Test fun cornersAreOnTheRightSides() {
        val br = DateStamps.origin(StampCorner.BOTTOM_RIGHT, 0, 0, 2000, 1500, 300f)
        val tl = DateStamps.origin(StampCorner.TOP_LEFT, 0, 0, 2000, 1500, 300f)
        assertTrue(br.first > tl.first)
        assertTrue(br.second > tl.second)
        assertEquals(1500 - 1500 * DateStamps.MARGIN, br.second, 0.01f)
        assertEquals(1500 * DateStamps.MARGIN, tl.first, 0.01f)
    }

    @Test fun wideTextNeverStartsLeftOfThePhoto() {
        val (x, _) = DateStamps.origin(StampCorner.BOTTOM_RIGHT, 50, 0, 100, 100, 500f)
        assertEquals(50f, x, 0f)
    }
}
