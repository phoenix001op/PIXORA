package com.framed.app.image.gallery

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** A run of photos taken on the same calendar day. */
data class DayGroup<T>(val label: String, val items: List<T>)

private val DAY_FORMAT = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.US)

/** Groups [items] (already newest first) by the local day they were taken. */
fun <T> groupByDay(items: List<T>, nowMs: Long, zone: ZoneId, takenMs: (T) -> Long): List<DayGroup<T>> {
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    return items
        .groupBy { Instant.ofEpochMilli(takenMs(it)).atZone(zone).toLocalDate() }
        .map { (day, group) -> DayGroup(dayLabel(day, today), group) }
}

private fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> day.format(DAY_FORMAT)
}

/** Size of an image whose long side is limited to [maxEdge]. Never enlarges; null keeps the full size. */
fun scaledSize(width: Int, height: Int, maxEdge: Int?): Pair<Int, Int> {
    val longSide = max(width, height)
    if (maxEdge == null || longSide <= maxEdge) return width to height
    val scale = maxEdge.toFloat() / longSide
    return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
}

/** Largest power-of-two decode sample that still leaves the long side at least [maxEdge]. */
fun sampleSize(width: Int, height: Int, maxEdge: Int): Int {
    var sample = 1
    while (max(width, height) / (sample * 2) >= maxEdge) sample *= 2
    return sample
}

/** File name of an exported copy. Keeps the PIXORA_ prefix so the copy is listed in the gallery. */
fun exportName(sourceName: String, maxEdge: Int?, quality: Int): String =
    "${sourceName.substringBeforeLast('.')}_${maxEdge ?: "full"}_q$quality.jpg"

/** File name of a copy made with a film look; keeps the PIXORA_ prefix so it is listed in the gallery. */
fun filmName(sourceName: String, lookId: String): String =
    "${sourceName.substringBeforeLast('.')}_film_$lookId.jpg"

/** File name of a copy with a frame and/or date stamp; keeps the PIXORA_ prefix so it is listed in the gallery. */
fun frameName(sourceName: String, frameId: String, stamped: Boolean): String =
    "${sourceName.substringBeforeLast('.')}_frame_$frameId${if (stamped) "_date" else ""}.jpg"

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000L -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> "${bytes / 1_000L} KB"
    else -> "$bytes B"
}
