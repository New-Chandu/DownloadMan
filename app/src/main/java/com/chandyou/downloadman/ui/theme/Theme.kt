package com.chandyou.downloadman.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import com.chandyou.downloadman.core.settings.ThemeMode

private val PitchBlackBg = Color(0xFF000000)
private val PitchSurfaceLowest = Color(0xFF000000)
private val PitchSurfaceLow = Color(0xFF0F0F10)
private val PitchSurfaceContainer = Color(0xFF141416)
private val PitchSurfaceHigh = Color(0xFF1C1C1E)
private val PitchSurfaceHighest = Color(0xFF262628)
private val PitchOutlineVariant = Color(0xFF242428)

private val NeutralLightBg = Color(0xFFFFFFFF)
private val NeutralLightCard = Color(0xFFF2F2F2)
private val NeutralLightHigh = Color(0xFFE8E8E8)
private val NeutralLightHighest = Color(0xFFDEDEDE)
private val NeutralLightText = Color(0xFF000000)
private val NeutralLightSecondary = Color(0xFF6B6B6B)
private val NeutralLightOutline = Color(0xFFE2E2E2)

val LocalIsDarkTheme = compositionLocalOf { false }

private fun ColorScheme.asPitchBlack(): ColorScheme = copy(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = PitchSurfaceHigh,
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF8A8A8A),
    onSecondary = Color.Black,
    secondaryContainer = PitchSurfaceHigh,
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFB0B0B0),
    onTertiary = Color.Black,
    background = PitchBlackBg,
    onBackground = Color.White,
    surface = PitchBlackBg,
    onSurface = Color.White,
    surfaceDim = PitchBlackBg,
    surfaceBright = PitchSurfaceHigh,
    surfaceContainerLowest = PitchSurfaceLowest,
    surfaceContainerLow = PitchSurfaceLow,
    surfaceContainer = PitchSurfaceContainer,
    surfaceContainerHigh = PitchSurfaceHigh,
    surfaceContainerHighest = PitchSurfaceHighest,
    surfaceVariant = PitchSurfaceContainer,
    onSurfaceVariant = Color(0xFF8A8A8A),
    outline = Color(0xFF3A3A3D),
    outlineVariant = PitchOutlineVariant
)

private val DarkColorScheme = darkColorScheme().asPitchBlack()

private val LightColorScheme = lightColorScheme(
    primary = NeutralLightText,
    onPrimary = NeutralLightBg,
    primaryContainer = NeutralLightHigh,
    onPrimaryContainer = NeutralLightText,
    secondary = NeutralLightSecondary,
    onSecondary = NeutralLightBg,
    secondaryContainer = NeutralLightHigh,
    onSecondaryContainer = NeutralLightText,
    tertiary = NeutralLightSecondary,
    onTertiary = NeutralLightBg,
    background = NeutralLightBg,
    onBackground = NeutralLightText,
    surface = NeutralLightBg,
    onSurface = NeutralLightText,
    surfaceDim = NeutralLightCard,
    surfaceBright = NeutralLightBg,
    surfaceContainerLowest = NeutralLightBg,
    surfaceContainerLow = NeutralLightCard,
    surfaceContainer = NeutralLightCard,
    surfaceContainerHigh = NeutralLightHigh,
    surfaceContainerHighest = NeutralLightHighest,
    surfaceVariant = NeutralLightCard,
    onSurfaceVariant = NeutralLightSecondary,
    outline = Color(0xFFCCCCCC),
    outlineVariant = NeutralLightOutline
)

@Composable
fun resolveDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun DownloadManTheme(
    themeMode: ThemeMode,
    browserForceDarkMode: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = resolveDarkTheme(themeMode)
    val effectiveCanvasDark = darkTheme || browserForceDarkMode
    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(darkTheme, effectiveCanvasDark) {
            val window = view.context.findActivity()?.window
            if (window != null) {
                window.setBackgroundDrawable(
                    ColorDrawable(
                        if (effectiveCanvasDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                    )
                )
                val controller = WindowInsetsControllerCompat(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    DownloadManTheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        content = content
    )
}

@Composable
fun DownloadManTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context).asPitchBlack() else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
