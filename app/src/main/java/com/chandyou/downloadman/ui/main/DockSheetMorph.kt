package com.chandyou.downloadman.ui.main

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tanh

internal val SheetMorphDarkSurface = Color(0xFF111111)

/**
 * Pure piecewise geometry & kinematics for the continuous single-container
 * "Paste link" dock -> Add Download sheet morph.
 * progress: 0f = floating dock, 1f = settled sheet, >1f = rubber-band past top.
 */
internal object DockMorphMath {
    const val SNAP_THRESHOLD = 0.32f
    const val ITEMS_REVEAL_THRESHOLD = 0.55f
    const val ICON_MORPH_THRESHOLD = 0.60f
    const val STAGGER_DELAY_MS = 35L

    /** Smoothly clamps progress into 0..1 on [start, end]. */
    fun range(p: Float, start: Float, end: Float): Float =
        ((p - start) / (end - start)).coerceIn(0f, 1f)

    /** Smooth cubic ease-in-out on 0..1. */
    fun smoothStep(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /** 0â€“15%: lift 6dp & slight upward stretch like peeling off. */
    fun peelFactor(p: Float): Float {
        val raw = range(p, 0f, 0.15f)
        return smoothStep(raw)
    }

    /** 10â€“60%: left and right edges spread from pill margin to full width. */
    fun widthExpandFactor(p: Float): Float = smoothStep(range(p, 0.10f, 0.60f))

    /** 30â€“80%: bottom edge drops flush to screen bottom. */
    fun bottomAttachFactor(p: Float): Float = smoothStep(range(p, 0.30f, 0.80f))

    /** 20â€“55%: background transitions from dock color to sheet color (#141414 in dark mode). */
    fun colorFactor(p: Float): Float = smoothStep(range(p, 0.20f, 0.55f))

    /** Asymptotic rubber-band offset (in px) when dragged past top (p > 1f). */
    fun overDragPx(p: Float, maxRubberPx: Float): Float {
        if (p <= 1f) return 0f
        return (maxRubberPx * tanh(((p - 1f) * 2.4f).toDouble())).toFloat()
    }

    /** Link icon tilts -20 deg mid-flight, then settles back to 0 deg. */
    fun linkTiltDegrees(p: Float): Float {
        val c = p.coerceIn(0f, 1f)
        return -20f * sin(c * PI).toFloat()
    }

    /** Compass spins linearly with drag progress before morphing into X at 60%. */
    fun compassSpinDegrees(p: Float): Float = range(p, 0f, ICON_MORPH_THRESHOLD) * 240f

    /** Small scale pop (1.15 -> 1.0) right as browser compass turns into close X at 60%. */
    fun iconPopScale(p: Float): Float {
        if (p < ICON_MORPH_THRESHOLD) return 1f
        val t = range(p, ICON_MORPH_THRESHOLD, 0.85f)
        return 1.15f - 0.15f * smoothStep(t)
    }

    /** Quadratic Bezier interpolation for the browser -> close X curved path. */
    fun quadBezier(p0: Float, p1: Float, p2: Float, t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        val u = 1f - c
        return u * u * p0 + 2f * u * c * p1 + c * c * p2
    }

    /** Label & icon tint transition (dark -> white in dark mode). */
    fun labelColor(p: Float, dockFg: Color, sheetFg: Color): Color =
        lerp(dockFg, sheetFg, colorFactor(p))

    /** Container background transition (white -> #141414 in dark mode). */
    fun containerColor(p: Float, dockBg: Color, sheetBg: Color): Color =
        lerp(dockBg, sheetBg, colorFactor(p))
}

/** Respects system "Remove animations" (Settings.Global.ANIMATOR_DURATION_SCALE == 0). */
@Composable
internal fun rememberReduceAnimations(): Boolean {
    val context = LocalContext.current
    return remember(context) { isReduceAnimationsEnabled(context) }
}

private fun isReduceAnimationsEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) == 0f
}.getOrDefault(false)
