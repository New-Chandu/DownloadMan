package com.chandyou.downloadman.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScrollModifierNode
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh

/**
 * Zero-subcomposition spring press scale-down using Modifier.Node for interactive pills and buttons.
 */
fun Modifier.bounceClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.92f,
    shape: Shape? = null,
    onClick: () -> Unit
): Modifier {
    val clipped = if (shape != null) this.clip(shape) else this
    return clipped.then(BounceClickableElement(enabled, pressedScale, onClick))
}

private data class BounceClickableElement(
    val enabled: Boolean,
    val pressedScale: Float,
    val onClickAction: () -> Unit
) : ModifierNodeElement<BounceClickableNode>() {
    override fun create(): BounceClickableNode =
        BounceClickableNode(enabled, pressedScale, onClickAction)

    override fun update(node: BounceClickableNode) {
        node.updateParams(enabled, pressedScale, onClickAction)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "bounceClickable"
        properties["enabled"] = enabled
        properties["pressedScale"] = pressedScale
    }
}

private class BounceClickableNode(
    private var enabled: Boolean,
    private var pressedScale: Float,
    private var onClickAction: () -> Unit
) : DelegatingNode(), LayoutModifierNode, PointerInputModifierNode, SemanticsModifierNode {
    private val scaleAnim = Animatable(1f)
    private var animJob: Job? = null

    private val pointerNode = delegate(
        SuspendingPointerInputModifierNode {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                if (!enabled) {
                    waitForUpOrCancellation()
                    return@awaitEachGesture
                }
                animateScaleTo(pressedScale)
                val up = waitForUpOrCancellation()
                if (up != null && enabled) {
                    up.consume()
                    onClickAction()
                }
                animateScaleTo(1f)
            }
        }
    )

    fun updateParams(enabled: Boolean, pressedScale: Float, onClickAction: () -> Unit) {
        this.enabled = enabled
        this.pressedScale = pressedScale
        this.onClickAction = onClickAction
    }

    private fun animateScaleTo(target: Float) {
        animJob?.cancel()
        if (!isAttached) return
        animJob = coroutineScope.launch {
            scaleAnim.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessHigh)
            )
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val s = scaleAnim.value
                scaleX = s
                scaleY = s
            }
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize
    ) {
        pointerNode.onPointerEvent(pointerEvent, pass, bounds)
    }

    override fun onCancelPointerInput() {
        pointerNode.onCancelPointerInput()
        animateScaleTo(1f)
    }

    override fun SemanticsPropertyReceiver.applySemantics() {
        role = Role.Button
        if (enabled) {
            onClick {
                onClickAction()
                true
            }
        } else {
            disabled()
        }
    }
}

/**
 * Apple-style asymptotic rubber-band overscroll physics implemented as a zero-overhead Modifier.Node
 * with a single persistent Animatable (no Modifier.composed subcomposition or per-release allocation).
 */
fun Modifier.appleRubberBandOverscroll(
    maxStretchDp: Dp = 84.dp,
    canOverscrollTop: () -> Boolean = { true }
): Modifier = this
    .clipToBounds()
    .then(RubberBandOverscrollElement(maxStretchDp, canOverscrollTop))

private data class RubberBandOverscrollElement(
    val maxStretchDp: Dp,
    val canOverscrollTop: () -> Boolean
) : ModifierNodeElement<RubberBandOverscrollNode>() {
    override fun create() = RubberBandOverscrollNode(maxStretchDp, canOverscrollTop)

    override fun update(node: RubberBandOverscrollNode) {
        node.maxStretchDp = maxStretchDp
        node.canOverscrollTop = canOverscrollTop
        node.refreshMaxStretch()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "appleRubberBandOverscroll"
        properties["maxStretchDp"] = maxStretchDp
    }
}

private class RubberBandOverscrollNode(
    var maxStretchDp: Dp,
    var canOverscrollTop: () -> Boolean
) : DelegatingNode(), LayoutModifierNode, CompositionLocalConsumerModifierNode {
    private val offsetAnim = Animatable(0f)
    private var maxStretchPx: Float = 0f
    private var rawAccumPx: Float = 0f
    private var isSettling: Boolean = false
    private var snapJob: Job? = null

    private val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val dy = available.y
            if (dy != 0f && isSettling) {
                snapJob?.cancel()
                isSettling = false
            }
            if (rawAccumPx > 0.5f && dy < 0f) {
                val prevVisual = offsetAnim.value
                rawAccumPx = (rawAccumPx + dy).coerceAtLeast(0f)
                val nextVisual = damp(rawAccumPx)
                snapToImmediate(nextVisual)
                return Offset(0f, (nextVisual - prevVisual).coerceAtLeast(dy))
            }
            if (rawAccumPx < -0.5f && dy > 0f) {
                val prevVisual = offsetAnim.value
                rawAccumPx = (rawAccumPx + dy).coerceAtMost(0f)
                val nextVisual = damp(rawAccumPx)
                snapToImmediate(nextVisual)
                return Offset(0f, (nextVisual - prevVisual).coerceAtMost(dy))
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            val dy = available.y
            if (dy == 0f || source != NestedScrollSource.UserInput) return Offset.Zero
            if (dy > 0f && !canOverscrollTop()) return Offset.Zero
            if (isSettling) {
                snapJob?.cancel()
                isSettling = false
            }
            rawAccumPx += dy
            snapToImmediate(damp(rawAccumPx))
            return Offset(0f, dy)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (abs(rawAccumPx) > 0.5f || abs(offsetAnim.value) > 0.5f) {
                startSingleReturn()
                return Velocity(0f, available.y)
            }
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val vy = available.y
            if (isSettling) return Velocity.Zero
            if (abs(rawAccumPx) > 0.5f || abs(offsetAnim.value) > 0.5f) {
                startSingleReturn()
                return Velocity.Zero
            }
            if (abs(vy) > 900f) {
                if (vy > 0f && !canOverscrollTop()) return Velocity.Zero
                rawAccumPx = 0f
                isSettling = true
                snapJob?.cancel()
                snapJob = coroutineScope.launch {
                    try {
                        val kick = (vy * 0.028f).coerceIn(-maxStretchPx * 0.35f, maxStretchPx * 0.35f)
                        offsetAnim.animateTo(
                            targetValue = kick,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessHigh
                            )
                        )
                        offsetAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    } finally {
                        isSettling = false
                    }
                }
            }
            return Velocity.Zero
        }
    }

    init {
        delegate(nestedScrollModifierNode(connection, dispatcher = null))
    }

    override fun onAttach() {
        refreshMaxStretch()
    }

    override fun onDetach() {
        snapJob?.cancel()
        isSettling = false
        rawAccumPx = 0f
    }

    fun refreshMaxStretch() {
        if (!isAttached) return
        maxStretchPx = with(currentValueOf(LocalDensity)) { maxStretchDp.toPx() }
    }

    private fun damp(raw: Float): Float {
        if (raw == 0f || maxStretchPx <= 0f) return 0f
        return maxStretchPx * tanh((abs(raw) / (maxStretchPx * 1.65f)).toDouble()).toFloat() * sign(raw)
    }

    private fun snapToImmediate(value: Float) {
        snapJob?.cancel()
        if (!isAttached) return
        snapJob = coroutineScope.launch {
            offsetAnim.snapTo(value)
        }
    }

    private fun startSingleReturn() {
        rawAccumPx = 0f
        if (isSettling || !isAttached) return
        snapJob?.cancel()
        isSettling = true
        snapJob = coroutineScope.launch {
            try {
                offsetAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            } finally {
                isSettling = false
            }
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                translationY = offsetAnim.value
            }
        }
    }
}
