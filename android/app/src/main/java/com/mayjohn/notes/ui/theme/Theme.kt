package com.mayjohn.notes.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalMayJohnColors = staticCompositionLocalOf { LightExtraColors }

private val LightColorScheme = lightColorScheme(
    primary = PaletteEmerald,
    onPrimary = Color.White,
    primaryContainer = LightPrimarySoft,
    onPrimaryContainer = PaletteEmerald,
    secondary = PaletteTerracotta,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF8EAE3),
    onSecondaryContainer = PaletteTerracotta,
    tertiary = PaletteAmber,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceSubtle,
    onSurfaceVariant = LightTextMuted,
    outline = LightBorder,
    error = PaletteBurgundy,
    onError = Color.White,
    errorContainer = LightDangerSoft,
    onErrorContainer = PaletteBurgundy
)

private val DarkColorScheme = darkColorScheme(
    primary = PaletteEmeraldDark,
    onPrimary = Color.White,
    primaryContainer = DarkPrimarySoft,
    onPrimaryContainer = Color(0xFF8CE0D5),
    secondary = PaletteTerracottaDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF3E2216),
    onSecondaryContainer = Color(0xFFF6C2A8),
    tertiary = PaletteAmber,
    onTertiary = Color(0xFF1F160E),
    background = DarkBg,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceSubtle,
    onSurfaceVariant = DarkTextMuted,
    outline = DarkBorder,
    error = DarkDanger,
    onError = Color.White,
    errorContainer = DarkDangerSoft,
    onErrorContainer = Color(0xFFF5B5C0)
)

@Composable
fun MayJohnTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalMayJohnColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MayJohnTypography,
            content = content
        )
    }
}
