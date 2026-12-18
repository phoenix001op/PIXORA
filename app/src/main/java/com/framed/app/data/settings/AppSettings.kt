package com.framed.app.data.settings

import android.content.Context
import com.framed.app.ai.detection.PerformanceMode
import com.framed.app.data.camera.CameraAspect

/**
 * Settings kept on the phone (SharedPreferences). Nothing here is sent anywhere. The camera writes its aid
 * switches and ratio here when they change, so the camera opens the way it was left.
 */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var gridOn: Boolean
        get() = prefs.getBoolean(GRID, false)
        set(value) = prefs.edit().putBoolean(GRID, value).apply()

    var levelOn: Boolean
        get() = prefs.getBoolean(LEVEL, false)
        set(value) = prefs.edit().putBoolean(LEVEL, value).apply()

    var facesOn: Boolean
        get() = prefs.getBoolean(FACES, false)
        set(value) = prefs.edit().putBoolean(FACES, value).apply()

    var objectsOn: Boolean
        get() = prefs.getBoolean(OBJECTS, false)
        set(value) = prefs.edit().putBoolean(OBJECTS, value).apply()

    var hintsOn: Boolean
        get() = prefs.getBoolean(HINTS, false)
        set(value) = prefs.edit().putBoolean(HINTS, value).apply()

    var aspect: CameraAspect
        get() = CameraAspect.entries.firstOrNull { it.name == prefs.getString(ASPECT, null) } ?: CameraAspect.entries[0]
        set(value) = prefs.edit().putString(ASPECT, value.name).apply()

    var performance: PerformanceMode
        get() = PerformanceMode.fromId(prefs.getString(PERFORMANCE, null))
        set(value) = prefs.edit().putString(PERFORMANCE, value.id).apply()

    /** Back to the defaults: everything off, first ratio, standard performance. */
    fun reset() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val FILE = "pixora_settings"
        const val GRID = "grid"
        const val LEVEL = "level"
        const val FACES = "faces"
        const val OBJECTS = "objects"
        const val HINTS = "hints"
        const val ASPECT = "aspect"
        const val PERFORMANCE = "performance"
    }
}
