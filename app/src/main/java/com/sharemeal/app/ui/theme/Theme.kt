package com.sharemeal.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = PrimaryForestGreen,
    onPrimary = SurfaceWhite,
    primaryContainer = PrimaryForestGreen,
    onPrimaryContainer = SurfaceWhite,
    secondary = SecondaryGreen,
    onSecondary = SurfaceWhite,
    secondaryContainer = LightGreen,
    onSecondaryContainer = PrimaryForestGreen,
    tertiary = WarmOrangeAccent,
    onTertiary = DarkText,
    tertiaryContainer = LightGreen,
    onTertiaryContainer = DarkText,
    background = BackgroundCream,
    onBackground = DarkText,
    surface = SurfaceWhite,
    onSurface = DarkText,
    surfaceVariant = SurfaceWhite,
    onSurfaceVariant = SecondaryText,
    outline = BorderColor,
    error = ErrorColor,
    onError = SurfaceWhite,
    errorContainer = LightGreen,
    onErrorContainer = ErrorColor
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = WarmOrangeAccent,
    onTertiary = DarkOnPrimary,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkBorder,
    error = ErrorColor,
    onError = SurfaceWhite,
    errorContainer = DarkSurfaceVariant,
    onErrorContainer = ErrorColor
)

@Composable
fun ShareMealTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ShareMealTypography,
        shapes = ShareMealShapes,
        content = content
    )
}
