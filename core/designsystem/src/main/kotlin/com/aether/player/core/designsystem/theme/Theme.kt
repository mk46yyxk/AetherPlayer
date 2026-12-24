package com.aether.player.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aether.player.core.model.ThemeMode
import com.aether.player.core.model.UiDesignStyle
import dev.chrisbanes.haze.HazeState

val LocalUiDesignStyle = compositionLocalOf { UiDesignStyle.SOLID }
val LocalIsDarkTheme = compositionLocalOf { false }
val LocalFloatingChromeInsets = compositionLocalOf { PaddingValues(0.dp) }
val LocalHazeState = compositionLocalOf<HazeState?> { null }

// Both translucent styles share floating layouts and the progressive header.
val isLiquidGlassStyle: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalUiDesignStyle.current != UiDesignStyle.SOLID

val isRefractiveGlass: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalUiDesignStyle.current == UiDesignStyle.LIQUID_GLASS

private val LightColors = lightColorScheme(
    primary = AetherPrimaryLight,
    onPrimary = AetherOnPrimaryLight,
    primaryContainer = AetherPrimaryContainerLight,
    onPrimaryContainer = AetherOnPrimaryContainerLight,
    secondary = AetherSecondaryLight,
    onSecondary = AetherOnSecondaryLight,
    secondaryContainer = AetherSecondaryContainerLight,
    onSecondaryContainer = AetherOnSecondaryContainerLight,
    background = AetherBackgroundLight,
    surface = AetherSurfaceLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F6FA),
    surfaceContainer = Color(0xFFEDF1F7),
    surfaceContainerHigh = Color(0xFFE6ECF5),
    surfaceContainerHighest = Color(0xFFDFE6F1),
    surfaceVariant = AetherSurfaceVariantLight,
)

private val DarkColors = darkColorScheme(
    primary = AetherPrimaryDark,
    onPrimary = AetherOnPrimaryDark,
    primaryContainer = AetherPrimaryContainerDark,
    onPrimaryContainer = AetherOnPrimaryContainerDark,
    secondary = AetherSecondaryDark,
    onSecondary = AetherOnSecondaryDark,
    secondaryContainer = AetherSecondaryContainerDark,
    onSecondaryContainer = AetherOnSecondaryContainerDark,
    background = AetherBackgroundDark,
    surface = AetherSurfaceDark,
    surfaceContainer = AetherSurfaceContainerDark,
    surfaceVariant = AetherSurfaceVariantDark,
)

@Composable
fun AetherTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColor: Boolean = true,
    designStyle: UiDesignStyle = UiDesignStyle.SOLID,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val isAmoled = themeMode == ThemeMode.AMOLED

    val context = LocalContext.current
    val baseScheme = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> DarkColors
        else -> LightColors
    }

    val finalScheme = when {
        isAmoled -> baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0D),
            surfaceContainer = Color(0xFF111217),
        )
        designStyle != UiDesignStyle.SOLID && useDark -> baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF101217),
            surfaceContainer = Color(0xFF161920),
            surfaceContainerHigh = Color(0xFF1E222B),
        )
        designStyle != UiDesignStyle.SOLID && !useDark -> baseScheme.copy(
            background = Color(0xFFF5F7FB),
            surface = Color(0xFFF5F7FB),
            surfaceContainerLow = Color(0xFFFFFFFF),
            surfaceContainer = Color(0xFFF0F3F9),
            surfaceContainerHigh = Color(0xFFE7ECF5),
        )
        else -> baseScheme
    }

    CompositionLocalProvider(
        LocalUiDesignStyle provides designStyle,
        LocalIsDarkTheme provides useDark,
    ) {
        MaterialTheme(
            colorScheme = finalScheme,
            typography = AetherTypography,
        ) {
            // Guarantee valid foreground content color even inside Box/Canvas layouts without Scaffold/Surface
            CompositionLocalProvider(
                LocalContentColor provides finalScheme.onBackground,
                content = content,
            )
        }
    }
}
