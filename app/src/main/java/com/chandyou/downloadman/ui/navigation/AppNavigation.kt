package com.chandyou.downloadman.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer

enum class AppScreen { DOWNLOADS, BROWSER, SETTINGS }

object AppNavTokens {
    val DecelEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    const val EnterDurationMs = 200
    const val ExitDurationMs = 170
    const val ParallaxFactor = 0.22f
    const val DimAlpha = 0.24f
}

/**
 * Renders the underlying screen with smooth parallax shift and dim scrim driven by [shiftProvider]
 * during forward transitions and live predictive back gestures.
 */
@Composable
fun NavParallaxUnderlay(
    shiftProvider: () -> Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val shift = shiftProvider()
                    translationX = if (shift > 0.001f) -size.width * AppNavTokens.ParallaxFactor * shift else 0f
                },
            content = content
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = AppNavTokens.DimAlpha * shiftProvider() }
                .background(Color.Black)
        )
    }
}

/**
 * Right-to-left sliding screen overlay that suppresses duplicate exit animation when [dismissedByBack]
 * is true (predictive back already animated the screen to off-screen).
 */
@Composable
fun NavSlideOverlay(
    visible: Boolean,
    dismissedByBack: Boolean,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(tween(AppNavTokens.EnterDurationMs, easing = AppNavTokens.DecelEasing)) { it },
        exit = if (dismissedByBack) {
            ExitTransition.None
        } else {
            slideOutHorizontally(tween(AppNavTokens.ExitDurationMs, easing = AppNavTokens.DecelEasing)) { it }
        }
    ) {
        content()
    }
}
