package com.framed.app.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

/** App shell: bottom bar plus the four top-level destinations. Camera is the start screen. */
@Composable
fun FramedRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            FramedBottomBar(
                currentRoute = currentRoute,
                onSelect = { destination ->
                    navController.navigate(destination.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Camera.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Destination.Camera.route) { CameraScreen() }
            composable(Destination.Edit.route) { EditorScreen() }
            composable(Destination.Gallery.route) { GalleryScreen() }
            composable(Destination.Settings.route) { SettingsScreen() }
        }
    }
}
