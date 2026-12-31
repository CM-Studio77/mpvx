package com.cmstudio.player.ui.settings

import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.theme.MpvxTheme

class ModernSettingsActivity : ComponentActivity() {

    companion object {
        const val EXTRA_CATEGORY = "extra_settings_category"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val systemDarkInitial = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val initialBarStyle = SystemBarStyle.auto(
            lightScrim = android.graphics.Color.TRANSPARENT,
            darkScrim = android.graphics.Color.TRANSPARENT,
        ) { systemDarkInitial }
        enableEdgeToEdge(
            statusBarStyle = initialBarStyle,
            navigationBarStyle = initialBarStyle,
        )
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        applyEdgeToEdgeMode()
        val initialCategory = intent?.getStringExtra(EXTRA_CATEGORY)

        setContent {
            val darkMode by AppSettings.darkMode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val effectiveDark = when (darkMode.uppercase()) {
                "DARK" -> true
                "LIGHT" -> false
                else -> systemDark
            }
            val themePreset by AppSettings.themePreset.collectAsState()
            val isAmoled by AppSettings.isAmoled.collectAsState()
            val customPrimary by AppSettings.customPrimaryColor.collectAsState()
            val customAccent by AppSettings.customAccentColor.collectAsState()
            val customBg by AppSettings.customBackgroundColor.collectAsState()
            val customSurface by AppSettings.customSurfaceColor.collectAsState()

            LaunchedEffect(effectiveDark, isAmoled) {
                applyEdgeToEdgeMode()
            }

            MpvxTheme(
                darkTheme = effectiveDark,
                themePreset = themePreset,
                isAmoled = isAmoled,
                customPrimaryArgb = customPrimary,
                customAccentArgb = customAccent,
                customBackgroundArgb = customBg,
                customSurfaceArgb = customSurface
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = if (com.cmstudio.player.ui.theme.LocalHasCustomWallpaper.current) {
                        androidx.compose.ui.graphics.Color.Transparent
                    } else {
                        MaterialTheme.colorScheme.background
                    }
                ) {
                    SettingsScreen(
                        onBackClick = { finish() },
                        initialCategory = initialCategory
                    )
                }
            }
        }
    }

    private fun applyEdgeToEdgeMode() {
        val dark = when (AppSettings.darkMode.value.uppercase()) {
            "DARK" -> true
            "LIGHT" -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val windowBgColor = if (dark) {
            if (AppSettings.isAmoled.value) 0xFF000000.toInt() else 0xFF121318.toInt()
        } else {
            0xFFF8F9FE.toInt()
        }
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(windowBgColor))
    }
}
