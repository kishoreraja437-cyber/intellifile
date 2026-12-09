package com.simats.intellifile.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

// Dark Scheme (Neutral Dark Palette)
private val DarkColorScheme = darkColorScheme(
    primary = AppPrimaryDark,           // #55A9AF Dusky Aqua Accent
    secondary = AppSecondaryDark,       // #9E9E9E Neutral Secondary
    tertiary = Color(0xFF10B981),       // #10B981 Green Accent
    background = AppBackgroundDark,     // #121212 Neutral Deep Dark
    surface = AppSurfaceDark,           // #1E1E1E Elevated Surface
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = AppTextLight,        // #F5F5F5 Primary Text
    onSurface = AppTextLight,           // #F5F5F5 Primary Text
    surfaceVariant = Color(0xFF242424), // #242424 Nested / Input Container
    onSurfaceVariant = Color(0xFF9E9E9E), // #9E9E9E Secondary Text & Inactive Icons
    outline = Color(0xFF2C2C2C),
    outlineVariant = Color(0xFF2C2C2C)
)

// Main / Light Scheme (Dusty Aqua & Mint Green Theme)
private val LightColorScheme = lightColorScheme(
    primary = AppPrimary,              // #55A9AF Dusty Aqua
    secondary = AppSecondary,          // #6FBEC3 Light Aqua
    tertiary = Color(0xFF26E07F),       // #26E07F Vibrant Mint Green Accent
    background = AppBackgroundLight,   // #EFF8F8 Soft Light Aqua Background
    surface = AppSurfaceLight,         // #FFFFFF Pure White Surface
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = AppTextDark,        // #183A3C Deep Ocean Teal Text
    onSurface = AppTextDark,
    surfaceVariant = AppContainerLight, // #D5ECEE Soft Dusty Aqua Container
    onSurfaceVariant = AppPrimary      // #55A9AF Dusty Aqua Accent Text/Icon
)

@Composable
fun IntellifileTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.show(WindowInsetsCompat.Type.statusBars())
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
                @Suppress("DEPRECATION")
                window.statusBarColor = colorScheme.background.toArgb()
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
