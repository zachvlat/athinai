package com.zachvlat.athinai.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = Blue80,
    onPrimary = Blue20,
    primaryContainer = Blue30,
    onPrimaryContainer = Blue90,
    secondary = Grey80,
    onSecondary = Grey20,
    secondaryContainer = Grey30,
    onSecondaryContainer = Grey90,
    tertiary = Teal80,
    onTertiary = Teal30,
    tertiaryContainer = Teal40,
    onTertiaryContainer = Teal90,
    background = Grey10,
    onBackground = Grey90,
    surface = Grey10,
    onSurface = Grey90,
    surfaceVariant = Grey30,
    onSurfaceVariant = Grey80,
    error = Red80,
    onError = Red30,
    errorContainer = Red30,
    onErrorContainer = Red90,
)

private val LightColorScheme = lightColorScheme(
    primary = Blue40,
    onPrimary = Color.White,
    primaryContainer = Blue90,
    onPrimaryContainer = Blue10,
    secondary = Grey30,
    onSecondary = Color.White,
    secondaryContainer = Grey95,
    onSecondaryContainer = Grey20,
    tertiary = Teal40,
    onTertiary = Color.White,
    tertiaryContainer = Teal90,
    onTertiaryContainer = Teal30,
    background = Grey95,
    onBackground = Grey10,
    surface = Grey95,
    onSurface = Grey10,
    surfaceVariant = Grey95,
    onSurfaceVariant = Grey30,
    error = Red30,
    onError = Color.White,
    errorContainer = Red90,
    onErrorContainer = Red30,
)

/**
 * App theme. Dynamic color (Material You, Android 12+) is the default and follows
 * the user's wallpaper; older devices fall back to the blue/teal palette above.
 *
 * Bus line colors on the map deliberately do NOT follow the theme — a tracked line
 * keeps the same color everywhere (see `ui/components/Common.kt`, `LineColors`).
 */
@Composable
fun AthinaiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
