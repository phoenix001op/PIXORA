package com.framed.app.image.gallery

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryLogicTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun at(day: Int, hour: Int) =
        LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun groupsByLocalDayWithRelativeLabels() {
        val photos = listOf(at(14, 9), at(14, 0), at(13, 23), at(10, 12))
        val groups = groupByDay(photos, at(14, 11), zone) { it }
        assertEquals(listOf("Today", "Yesterday", "10 December 2026"), groups.map { it.label })
        assertEquals(listOf(2, 1, 1), groups.map { it.items.size })
    }

    @Test
    fun noPhotosNoGroups() {
        assertEquals(0, groupByDay(emptyList<Long>(), at(14, 11), zone) { it }.size)
    }

    @Test
    fun scalingLimitsTheLongSideAndNeverEnlarges() {
        assertEquals(2048 to 1536, scaledSize(4000, 3000, 2048))
        assertEquals(1536 to 2048, scaledSize(3000, 4000, 2048))
        assertEquals(800 to 600, scaledSize(800, 600, 2048))
        assertEquals(4000 to 3000, scaledSize(4000, 3000, null))
    }

    @Test
    fun sampleSizeKeepsAtLeastTheRequestedSize() {
        assertEquals(1, sampleSize(4000, 3000, 2560))
        assertEquals(2, sampleSize(4000, 3000, 2000))
        assertEquals(8, sampleSize(4000, 3000, 400))
    }

    @Test
    fun exportNamesDescribeTheCopy() {
        assertEquals("PIXORA_1_2048_q85.jpg", exportName("PIXORA_1.jpg", 2048, 85))
        assertEquals("PIXORA_1_full_q95.jpg", exportName("PIXORA_1.jpg", null, 95))
    }

    @Test
    fun filmCopiesNameTheLook() {
        assertEquals("PIXORA_1_film_noir.jpg", filmName("PIXORA_1.jpg", "noir"))
    }

    @Test
    fun bytesAreReadable() {
        assertEquals("512 B", formatBytes(512))
        assertEquals("12 KB", formatBytes(12_345))
        assertEquals("3.5 MB", formatBytes(3_500_000))
    }
}
