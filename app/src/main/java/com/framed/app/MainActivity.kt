package com.framed.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.framed.app.navigation.FramedRoot
import com.framed.app.ui.onboarding.StartupPermissions
import com.framed.app.ui.theme.FramedTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Dark is the default look; the theme setting is persisted and applied in Stage 9.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            FramedTheme(darkTheme = true) {
                StartupPermissions { FramedRoot() }
            }
        }
    }
}
