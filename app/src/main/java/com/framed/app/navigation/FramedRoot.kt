package com.framed.app.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.framed.app.ui.camera.CameraScreen
import com.framed.app.ui.components.FramedBottomBar
import com.framed.app.ui.editor.EditorScreen
import com.framed.app.ui.gallery.GalleryScreen
import com.framed.app.ui.settings.SettingsScreen

/**
 * App shell: the four top-level destinations, Camera first.
 *
 * While the live camera is showing it takes the whole screen like a dedicated camera app, so the tab bar is
 * hidden and the camera's own menu (and gallery button) navigate instead. The bar is shown on every other
 * screen, and also on the camera route when the camera is not live (for example while the camera permission
 * is missing), so the user is never stuck without navigation.
 */
@Composable
fun FramedRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    var cameraLive by remember { mutableStateOf(false) }

    val navigateTo: (Destination) -> Unit = { destination ->
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val showBottomBar = !(currentRoute == Destination.Camera.route && cameraLive)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) FramedBottomBar(currentRoute = currentRoute, onSelect = navigateTo)
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Camera.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Destination.Camera.route) {
                CameraScreen(onNavigate = navigateTo, onLiveChanged = { cameraLive = it })
            }
            composable(Destination.Edit.route) { EditorScreen() }
            composable(Destination.Gallery.route) { GalleryScreen() }
            composable(Destination.Settings.route) { SettingsScreen() }
        }
    }
}
