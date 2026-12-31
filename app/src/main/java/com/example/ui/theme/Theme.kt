package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val VoiceStudioColorScheme = darkColorScheme(
    primary = CoralAcoustic,
    onPrimary = StudioObsidian,
    primaryContainer = CoralContainer,
    onPrimaryContainer = CoralAcoustic,
    secondary = MintSignal,
    onSecondary = StudioObsidian,
    secondaryContainer = MintContainer,
    onSecondaryContainer = MintSignal,
    tertiary = AmberWarm,
    onTertiary = StudioObsidian,
    background = StudioObsidian,
    onBackground = IvoryPrimary,
    surface = StudioSurface,
    onSurface = IvoryPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = SlateSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceBright,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = ErrorCoral,
    onError = StudioObsidian,
    errorContainer = ErrorContainer,
    onErrorContainer = ErrorCoral
)

private val VoiceStudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VoiceStudioTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = VoiceStudioColorScheme,
        typography = StudioTypography,
        shapes = VoiceStudioShapes,
        content = content
    )
}
