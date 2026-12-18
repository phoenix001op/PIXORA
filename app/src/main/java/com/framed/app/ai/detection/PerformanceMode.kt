package com.framed.app.ai.detection

/**
 * How hard live detection works. It only sets how often a camera frame is analysed
 * ([SubjectAnalyzer.minIntervalMs]); a longer gap means less CPU use and heat, with boxes and hints that
 * update less often. It does not change the camera, preview or photo quality.
 */
enum class PerformanceMode(val id: String, val label: String, val description: String, val analysisIntervalMs: Long) {
    STANDARD("standard", "Standard", "Detection about 8 times a second.", 120L),
    BATTERY_SAVER("saver", "Battery saver", "Detection about 2 times a second. Cooler, but boxes and hints react slower.", 500L),
    ;

    companion object {
        val DEFAULT = STANDARD

        /** The mode saved under [id], or [DEFAULT] when it is missing or unknown. */
        fun fromId(id: String?): PerformanceMode = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}
