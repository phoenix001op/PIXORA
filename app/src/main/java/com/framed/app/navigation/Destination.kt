package com.framed.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import com.framed.app.R

/** Top-level sections shown in the bottom navigation bar. */
enum class Destination(
    val route: String,
    @StringRes val label: Int,
    val icon: ImageVector,
) {
    Camera("camera", R.string.nav_camera, Icons.Outlined.CameraAlt),
    Edit("edit", R.string.nav_edit, Icons.Outlined.Tune),
    Gallery("gallery", R.string.nav_gallery, Icons.Outlined.PhotoLibrary),
    Settings("settings", R.string.nav_settings, Icons.Outlined.Settings),
}
