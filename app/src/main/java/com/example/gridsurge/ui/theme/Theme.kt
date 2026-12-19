package com.example.gridsurge.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.example.gridsurge.game.util.DisplayMetricsPreloader

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF00E5FF),
    secondary = Color(0xFFFF0055),
    tertiary = Color(0xFFFFD600),
    background = Color(0xFF03060E),
    surface = Color(0xFF03060E),
    onBackground = Color.White,
    onSurface = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = Purple40,
    secondary = PurpleGrey40,
    tertiary = Pink40

    /* Other default colors to override
    background = Color(0xFFFFFBFE),
    surface = Color(0xFFFFFBFE),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
    */
)

@Composable
fun GridSurgeTheme(
    darkTheme: Boolean = true, // Always dark
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false, // Disable dynamic to keep brand colors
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

    val context = LocalContext.current
    val baseDensity = LocalDensity.current
    val configuration = LocalConfiguration.current
    val gameDensity = remember(
        baseDensity.density,
        configuration.screenWidthDp,
        configuration.screenHeightDp
    ) {
        val normalized = DisplayMetricsPreloader.normalizedDensity(context)
        Density(density = normalized, fontScale = 1.0f)
    }

    CompositionLocalProvider(LocalDensity provides gameDensity) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CyberMaterialTypography,
            content = content
        )
    }
}