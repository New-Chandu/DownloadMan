package com.chandyou.downloadman.ui.browser

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Attaches Chromium's HTML5 fullscreen custom view directly to the Activity's decor view
 * so rotation and Compose recompositions never detach the video surface or pause playback.
 */
@Composable
internal fun FullscreenCustomVideoHost(customVideoView: View?) {
    val context = LocalContext.current

    DisposableEffect(customVideoView) {
        val fsView = customVideoView ?: return@DisposableEffect onDispose {}
        val activity = context.findActivity() ?: return@DisposableEffect onDispose {}
        val window = activity.window
        val decorView = window.decorView as? ViewGroup ?: return@DisposableEffect onDispose {}
        val previousOrientation = activity.requestedOrientation
        val insetsController = WindowCompat.getInsetsController(window, decorView)
        val previousBehavior = insetsController.systemBarsBehavior
        val hadKeepScreenOn = (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0

        val container = FrameLayout(activity).apply {
            setBackgroundColor(AndroidColor.BLACK)
            keepScreenOn = true
        }
        (fsView.parent as? ViewGroup)?.removeView(fsView)
        container.addView(
            fsView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        decorView.addView(
            container,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        onDispose {
            runCatching {
                container.removeView(fsView)
                decorView.removeView(container)
            }
            if (!hadKeepScreenOn) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            insetsController.systemBarsBehavior = previousBehavior
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = previousOrientation
        }
    }
}
