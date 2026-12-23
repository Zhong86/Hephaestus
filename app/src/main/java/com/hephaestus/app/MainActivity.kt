package com.hephaestus.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hephaestus.app.data.AppSettings
import com.hephaestus.app.data.ThemeMode
import com.hephaestus.app.ui.HephaestusApp
import com.hephaestus.app.ui.theme.HephaestusTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settings = AppSettings.get(this)
        setContent {
            val mode by settings.themeMode.collectAsStateWithLifecycle()
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Status/navigation bar icons follow the app's theme, not just the system's.
            LaunchedEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, BAR_SCRIM)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            HephaestusTheme(darkTheme = dark) {
                HephaestusApp()
            }
        }
    }

    private companion object {
        // Used behind light bars on old Android versions that can't draw dark bar icons.
        const val BAR_SCRIM = 0x801B1714.toInt()
    }
}
