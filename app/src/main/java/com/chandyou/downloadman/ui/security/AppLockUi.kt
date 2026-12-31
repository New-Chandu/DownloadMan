package com.chandyou.downloadman.ui.security

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.security.BiometricLockHelper
import com.chandyou.downloadman.core.security.PinSecurityHelper
import com.chandyou.downloadman.core.settings.AppLockMethod
import com.chandyou.downloadman.core.settings.AppPinSource
import com.chandyou.downloadman.core.settings.AppSettings
import com.chandyou.downloadman.ui.components.bounceClickable
import com.chandyou.downloadman.ui.main.DockMorphMath
import com.chandyou.downloadman.ui.main.rememberReduceAnimations
import com.chandyou.downloadman.ui.theme.LocalIsDarkTheme
import com.chandyou.downloadman.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val UnlockMorphSpring = spring<Float>(dampingRatio = 0.8f, stiffness = 380f)
private val RelockMorphSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 420f)
private val KeySquishSpring = spring<Float>(dampingRatio = 0.56f, stiffness = Spring.StiffnessMedium)

/**
 * Full-screen monochrome lock gate (design #4: black background, outlined padlock inside
 * a circular progress ring, and white rounded keypad slab at the bottom).
 * When [shrinkToDock] is true, unlocking morphs the white slab continuously into the Home
 * "Paste link" dock while revealing Home (0.96 -> 1) strictly after verification.
 */
@Composable
fun AppLockGateOverlay(
    settings: AppSettings,
    unlockNonce: Int,
    shrinkToDock: Boolean = false,
    playReverseEntry: Boolean = false,
    onUnlockProgressChanged: (Float) -> Unit = {},
    onVerified: () -> Unit = {},
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val pageBg = if (isDark) Color.Black else Color.White
    val ink = if (isDark) Color.White else Color.Black
    val trackColor = if (isDark) Color(0xFF242424) else Color(0xFFE4E4E7)
    val reduceAnimations = rememberReduceAnimations()
    val useFingerprintFirst = settings.appLockMethod == AppLockMethod.FINGERPRINT_AND_PIN &&
        BiometricLockHelper.canAuthenticateBiometric(context)
    val useAppPinUi = settings.appPinSource == AppPinSource.APP_PIN && settings.appPinHash.isNotBlank()

    var awaitingBiometric by remember(unlockNonce, settings.appLockMethod, settings.appPinSource) {
        mutableStateOf(useFingerprintFirst)
    }
    var launchDeviceCredential by remember(unlockNonce, settings.appLockMethod, settings.appPinSource) {
        mutableIntStateOf(0)
    }
    var wrongAttempts by remember { mutableIntStateOf(0) }
    val lockPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("downloadman_settings", Context.MODE_PRIVATE)
    }
    var persistedFailures by remember { mutableIntStateOf(lockPrefs.getInt("pin_failed_attempts", 0)) }
    var lockedUntilMs by remember { mutableStateOf(lockPrefs.getLong("pin_locked_until_ms", 0L)) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var verifyingPin by remember { mutableStateOf(false) }
    var isUnlocking by remember(unlockNonce) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // 0f = full lock keypad slab, 1f = shrunk into "Paste link" dock.
    val morphProgress = remember(unlockNonce) {
        Animatable(if (shrinkToDock && playReverseEntry && !reduceAnimations) 1f else 0f)
    }
    val shackleOpen = remember(unlockNonce) { Animatable(0f) }

    LaunchedEffect(morphProgress.value) {
        onUnlockProgressChanged(morphProgress.value.coerceIn(0f, 1f))
    }

    // Reverse relock animation: dock expands smoothly back into white keypad slab.
    LaunchedEffect(unlockNonce, playReverseEntry) {
        if (shrinkToDock && playReverseEntry) {
            if (reduceAnimations) {
                morphProgress.snapTo(0f)
                onUnlockProgressChanged(0f)
            } else {
                morphProgress.animateTo(0f, RelockMorphSpring)
                onUnlockProgressChanged(0f)
            }
        }
    }

    val beginUnlockSequence: () -> Unit = {
        if (!isUnlocking) {
            isUnlocking = true
            onVerified()
            if (reduceAnimations) {
                onUnlockProgressChanged(1f)
                onUnlocked()
            } else {
                scope.launch {
                    shackleOpen.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f))
                    delay(90L)
                    if (shrinkToDock) {
                        morphProgress.animateTo(1f, UnlockMorphSpring)
                    } else {
                        delay(120L)
                    }
                    onUnlockProgressChanged(1f)
                    onUnlocked()
                }
            }
        }
    }

    BackHandler(enabled = true) {
        // Consume back presses while locked so hidden screens cannot be reached or dismissed.
    }

    LaunchedEffect(lockedUntilMs) {
        while (lockedUntilMs > System.currentTimeMillis()) {
            nowMs = System.currentTimeMillis()
            delay(500L)
        }
        nowMs = System.currentTimeMillis()
    }
    val remainingLockSec = ((lockedUntilMs - nowMs + 999L) / 1_000L).coerceAtLeast(0L)
    val isLockedOut = remainingLockSec > 0L

    val triggerDevicePin = {
        BiometricLockHelper.authenticateDevicePin(
            context = context,
            title = context.getString(R.string.biometric_app_lock),
            subtitle = context.getString(R.string.app_name),
            onSuccess = beginUnlockSequence,
            onError = {
                // Keep manual Unlock button visible on dismiss/cancel.
            }
        )
    }

    val triggerFingerprint = {
        awaitingBiometric = true
        BiometricLockHelper.authenticateBiometricFirst(
            context = context,
            title = context.getString(R.string.biometric_app_lock),
            subtitle = context.getString(R.string.app_name),
            usePinLabel = context.getString(R.string.use_pin),
            onSuccess = {
                awaitingBiometric = false
                beginUnlockSequence()
            },
            onFallbackToPin = {
                awaitingBiometric = false
                if (!useAppPinUi) {
                    launchDeviceCredential++
                }
            }
        )
    }

    LaunchedEffect(unlockNonce, settings.appLockMethod, settings.appPinSource) {
        when {
            useFingerprintFirst -> triggerFingerprint()
            !useAppPinUi -> triggerDevicePin()
        }
    }

    LaunchedEffect(launchDeviceCredential) {
        if (launchDeviceCredential > 0 && !useAppPinUi) {
            triggerDevicePin()
        }
    }

    val backdropAlpha = if (shrinkToDock) {
        (1f - DockMorphMath.range(morphProgress.value, 0.12f, 0.88f)).coerceIn(0f, 1f)
    } else {
        1f
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Pure black lock backdrop fades out only AFTER verification triggers morph.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = backdropAlpha }
                .background(pageBg)
        )

        if (useAppPinUi && (!awaitingBiometric || isUnlocking)) {
            var enteredPin by remember(unlockNonce) { mutableStateOf("") }
            var errorMessage by remember(unlockNonce) { mutableStateOf<String?>(null) }
            val wrongPinText = stringResource(R.string.wrong_pin)
            val pinLength = settings.appPinLength

            PinPadSlabContent(
                headerTitle = null,
                subtitle = if (isLockedOut) {
                    stringResource(R.string.pin_lockout_wait, remainingLockSec)
                } else {
                    errorMessage
                },
                isError = isLockedOut || errorMessage != null,
                isSuccess = isUnlocking,
                pinLength = pinLength,
                enteredLength = enteredPin.length,
                shakeKey = wrongAttempts,
                shackleOpenProgress = shackleOpen.value,
                morphProgress = morphProgress.value,
                shrinkToDock = shrinkToDock,
                showFingerprintButton = useFingerprintFirst,
                reduceAnimations = reduceAnimations,
                onDigit = { d ->
                    if (isLockedOut || verifyingPin || isUnlocking) return@PinPadSlabContent
                    if (enteredPin.length < pinLength) {
                        errorMessage = null
                        val next = enteredPin + d
                        enteredPin = next
                        if (next.length == pinLength) {
                            verifyingPin = true
                            scope.launch {
                                val ok = withContext(Dispatchers.Default) {
                                    PinSecurityHelper.verifyPin(next, settings.appPinHash)
                                }
                                verifyingPin = false
                                if (ok) {
                                    persistedFailures = 0
                                    lockedUntilMs = 0L
                                    lockPrefs.edit()
                                        .putInt("pin_failed_attempts", 0)
                                        .putLong("pin_locked_until_ms", 0L)
                                        .apply()
                                    beginUnlockSequence()
                                } else {
                                    val nextFails = persistedFailures + 1
                                    val nextLockUntil = PinSecurityHelper.computeLockoutUntilMs(
                                        nextFails,
                                        System.currentTimeMillis()
                                    )
                                    persistedFailures = nextFails
                                    lockedUntilMs = nextLockUntil
                                    nowMs = System.currentTimeMillis()
                                    lockPrefs.edit()
                                        .putInt("pin_failed_attempts", nextFails)
                                        .putLong("pin_locked_until_ms", nextLockUntil)
                                        .apply()
                                    wrongAttempts++
                                    errorMessage = wrongPinText
                                    enteredPin = ""
                                }
                            }
                        }
                    }
                },
                onBackspace = {
                    if (!isUnlocking && enteredPin.isNotEmpty()) {
                        enteredPin = enteredPin.dropLast(1)
                        errorMessage = null
                    }
                },
                onFingerprintClick = {
                    if (!isUnlocking) {
                        enteredPin = ""
                        errorMessage = null
                        triggerFingerprint()
                    }
                }
            )
        } else {
            val ringProgress = if (isUnlocking) 1f else 0f
            val animatedRing by animateFloatAsState(
                targetValue = ringProgress,
                animationSpec = if (reduceAnimations) tween(0) else tween(200),
                label = "biometricRing"
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = backdropAlpha }
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
            ) {
                LockRingBadge(
                    progress = animatedRing,
                    shackleOpen = shackleOpen.value,
                    isError = false,
                    ringColor = ink,
                    iconColor = ink,
                    trackColor = trackColor,
                    sizeDp = 128f
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.locked),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ink
                )
                Spacer(modifier = Modifier.height(22.dp))
                Button(
                    onClick = if (useFingerprintFirst) triggerFingerprint else triggerDevicePin,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ink,
                        contentColor = pageBg
                    )
                ) {
                    Text(stringResource(R.string.unlock))
                }
            }
        }
    }
}

/**
 * Two-step monochrome setup dialog for creating/updating a 4- or 6-digit App PIN.
 */
@Composable
fun PinSetupDialog(
    pinLength: Int,
    onPinConfirmed: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val normalizedLength = if (pinLength == 6) 6 else 4
    val isDark = LocalIsDarkTheme.current
    val pageBg = if (isDark) Color.Black else Color.White
    val ink = if (isDark) Color.White else Color.Black
    val reduceAnimations = rememberReduceAnimations()
    var firstPin by remember(normalizedLength) { mutableStateOf("") }
    var currentInput by remember(normalizedLength) { mutableStateOf("") }
    var mismatchCount by remember { mutableIntStateOf(0) }
    var isSuccess by remember(normalizedLength) { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val shackleOpen = remember(normalizedLength) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val mismatchText = stringResource(R.string.pins_do_not_match)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBg)
        ) {
            PinPadSlabContent(
                headerTitle = if (firstPin.isEmpty()) {
                    stringResource(R.string.create_pin, normalizedLength)
                } else {
                    stringResource(R.string.confirm_pin)
                },
                subtitle = errorMessage,
                isError = errorMessage != null,
                isSuccess = isSuccess,
                pinLength = normalizedLength,
                enteredLength = currentInput.length,
                shakeKey = mismatchCount,
                shackleOpenProgress = shackleOpen.value,
                morphProgress = 0f,
                shrinkToDock = false,
                showFingerprintButton = false,
                reduceAnimations = reduceAnimations,
                onDigit = { d ->
                    if (isSuccess) return@PinPadSlabContent
                    if (currentInput.length < normalizedLength) {
                        errorMessage = null
                        val next = currentInput + d
                        currentInput = next
                        if (next.length == normalizedLength) {
                            if (firstPin.isEmpty()) {
                                scope.launch {
                                    delay(if (reduceAnimations) 0L else 140L)
                                    firstPin = next
                                    currentInput = ""
                                }
                            } else if (firstPin == next) {
                                isSuccess = true
                                scope.launch {
                                    if (!reduceAnimations) {
                                        shackleOpen.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f))
                                        delay(140L)
                                    }
                                    onPinConfirmed(next)
                                }
                            } else {
                                mismatchCount++
                                errorMessage = mismatchText
                                firstPin = ""
                                currentInput = ""
                            }
                        }
                    }
                },
                onBackspace = {
                    if (!isSuccess && currentInput.isNotEmpty()) {
                        currentInput = currentInput.dropLast(1)
                        errorMessage = null
                    }
                },
                onFingerprintClick = {}
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(stringResource(R.string.cancel), color = ink.copy(alpha = 0.78f))
            }
        }
    }
}

@Composable
private fun PinPadSlabContent(
    headerTitle: String?,
    subtitle: String?,
    isError: Boolean,
    isSuccess: Boolean,
    pinLength: Int,
    enteredLength: Int,
    shakeKey: Int,
    shackleOpenProgress: Float,
    morphProgress: Float,
    shrinkToDock: Boolean,
    showFingerprintButton: Boolean,
    reduceAnimations: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onFingerprintClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isDark = LocalIsDarkTheme.current
    val ink = if (isDark) Color.White else Color.Black
    val inverseInk = if (isDark) Color.Black else Color.White
    val trackColor = if (isDark) Color(0xFF262626) else Color(0xFFE4E4E7)
    val errorTint = if (isDark) Color(0xFFFF6B6B) else Color(0xFFDC2626)
    val pressedKeyBg = if (isDark) Color(0xFFEBEBEB) else Color(0xFF1F1F1F)
    val scope = rememberCoroutineScope()
    val shakeOffset = remember { Animatable(0f) }

    val targetRing = when {
        isSuccess -> 1f
        pinLength > 0 -> (enteredLength.toFloat() / pinLength.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
    var lastDrainProgress by remember { mutableFloatStateOf(0f) }
    val ringFill by animateFloatAsState(
        targetValue = targetRing,
        animationSpec = if (reduceAnimations) {
            tween(0)
        } else if (targetRing < lastDrainProgress && targetRing == 0f) {
            tween(durationMillis = 320)
        } else {
            spring(dampingRatio = 0.78f, stiffness = 360f)
        },
        label = "pinRingFill"
    )
    LaunchedEffect(targetRing) {
        lastDrainProgress = targetRing
    }

    LaunchedEffect(shakeKey) {
        if (shakeKey > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (!reduceAnimations) {
                val offsets = listOf(-22f, 22f, -16f, 16f, -8f, 8f, 0f)
                offsets.forEach { target ->
                    shakeOffset.animateTo(target, animationSpec = tween(38))
                }
            }
        }
    }

    val p = morphProgress.coerceIn(0f, 1f)
    val headerAlpha = (1f - DockMorphMath.range(p, 0f, 0.35f)).coerceIn(0f, 1f)
    val digitsAlpha = (1f - DockMorphMath.range(p, 0f, 0.25f)).coerceIn(0f, 1f)
    val digitsSinkPx = DockMorphMath.range(p, 0f, 0.25f) * with(density) { 26.dp.toPx() }
    val dockContentAlpha = if (shrinkToDock) DockMorphMath.range(p, 0.55f, 1f) else 0f
    val dockContentRisePx = (1f - dockContentAlpha) * with(density) { 12.dp.toPx() }

    val navBottomPx = with(density) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val fullW = with(density) { maxWidth.toPx() }
        val fullH = with(density) { maxHeight.toPx() }

        // Upper section: padlock with circular progress ring + subtle PIN dots
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 48.dp, bottom = 360.dp)
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    alpha = headerAlpha
                    translationY = -p * 24f
                    translationX = shakeOffset.value
                }
        ) {
            LockRingBadge(
                progress = ringFill,
                shackleOpen = shackleOpenProgress,
                isError = isError,
                ringColor = if (isError) errorTint else ink,
                iconColor = if (isError) errorTint else ink,
                trackColor = trackColor,
                sizeDp = 128f
            )
            if (!headerTitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = headerTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ink
                )
            }
            Spacer(modifier = Modifier.height(22.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pinLength) { idx ->
                    val filled = idx < enteredLength || isSuccess
                    val dotScale by animateFloatAsState(
                        targetValue = if (filled) 1.18f else 1f,
                        animationSpec = if (reduceAnimations) tween(0) else spring(dampingRatio = 0.52f, stiffness = 420f),
                        label = "pinDotScale_$idx"
                    )
                    val dotFill by animateColorAsState(
                        targetValue = when {
                            isError -> errorTint
                            filled -> ink
                            else -> Color.Transparent
                        },
                        animationSpec = tween(if (reduceAnimations) 0 else 130),
                        label = "pinDotFill_$idx"
                    )
                    val dotBorder by animateColorAsState(
                        targetValue = when {
                            isError -> errorTint
                            filled -> ink
                            else -> ink.copy(alpha = 0.35f)
                        },
                        animationSpec = tween(if (reduceAnimations) 0 else 130),
                        label = "pinDotBorder_$idx"
                    )
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .graphicsLayer(scaleX = dotScale, scaleY = dotScale)
                            .clip(CircleShape)
                            .background(dotFill)
                            .border(width = 1.3.dp, color = dotBorder, shape = CircleShape)
                    )
                }
            }
            AnimatedVisibility(
                visible = !subtitle.isNullOrBlank(),
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(120))
            ) {
                Text(
                    text = subtitle.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = errorTint,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }

        // Single morphing white container: full keypad slab (p=0) -> "Paste link" dock (p=1)
        val slabSideMarginPx = with(density) { 12.dp.toPx() }
        val slabBottomMarginPx = navBottomPx + with(density) { 10.dp.toPx() }
        val slabHeightPx = with(density) { 338.dp.toPx() }
        val slabCornerPx = with(density) { 28.dp.toPx() }

        val dockSideMarginPx = with(density) { 20.dp.toPx() }
        val dockBottomMarginPx = navBottomPx + with(density) { 14.dp.toPx() }
        val dockHeightPx = with(density) { 58.dp.toPx() }
        val dockCornerPx = dockHeightPx / 2f

        val curSideMarginPx = if (shrinkToDock) {
            slabSideMarginPx + (dockSideMarginPx - slabSideMarginPx) * p
        } else {
            slabSideMarginPx
        }
        val curBottomMarginPx = if (shrinkToDock) {
            slabBottomMarginPx + (dockBottomMarginPx - slabBottomMarginPx) * p
        } else {
            slabBottomMarginPx
        }
        val curHeightPx = if (shrinkToDock) {
            slabHeightPx + (dockHeightPx - slabHeightPx) * p
        } else {
            slabHeightPx
        }
        val curCornerPx = if (shrinkToDock) {
            slabCornerPx + (dockCornerPx - slabCornerPx) * p
        } else {
            slabCornerPx
        }

        val curWidthDp = with(density) { (fullW - curSideMarginPx * 2f).coerceAtLeast(1f).toDp() }
        val curHeightDp = with(density) { curHeightPx.coerceAtLeast(1f).toDp() }
        val curCornerDp = with(density) { curCornerPx.toDp() }
        val curTopY = fullH - curBottomMarginPx - curHeightPx

        Surface(
            shape = RoundedCornerShape(curCornerDp),
            color = ink,
            contentColor = inverseInk,
            modifier = Modifier
                .width(curWidthDp)
                .height(curHeightDp)
                .offset {
                    IntOffset(
                        x = (curSideMarginPx + shakeOffset.value).roundToInt(),
                        y = curTopY.roundToInt()
                    )
                }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Keypad digits (sink and fade out in first 25% of morph)
                if (digitsAlpha > 0.01f) {
                    Column(
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .graphicsLayer {
                                alpha = digitsAlpha
                                translationY = digitsSinkPx
                            }
                    ) {
                        val rows = listOf(
                            listOf('1', '2', '3'),
                            listOf('4', '5', '6'),
                            listOf('7', '8', '9')
                        )
                        rows.forEach { rowDigits ->
                            Row(
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                rowDigits.forEach { digit ->
                                    PinSlabKey(
                                        digit = digit,
                                        textColor = inverseInk,
                                        pressedBg = pressedKeyBg,
                                        reduceAnimations = reduceAnimations,
                                        onClick = {
                                            scope.launch {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            onDigit(digit)
                                        }
                                    )
                                }
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (showFingerprintButton) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(width = 84.dp, height = 64.dp)
                                        .clip(CircleShape)
                                        .bounceClickable(shape = CircleShape, onClick = onFingerprintClick)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fingerprint,
                                        contentDescription = stringResource(R.string.unlock),
                                        tint = inverseInk,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.size(width = 84.dp, height = 64.dp))
                            }
                            PinSlabKey(
                                digit = '0',
                                textColor = inverseInk,
                                pressedBg = pressedKeyBg,
                                reduceAnimations = reduceAnimations,
                                onClick = {
                                    scope.launch {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onDigit('0')
                                }
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(width = 84.dp, height = 64.dp)
                                    .clip(CircleShape)
                                    .bounceClickable(shape = CircleShape, onClick = onBackspace)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                    contentDescription = stringResource(R.string.delete),
                                    tint = inverseInk,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // Incoming "Paste link" + circle compass rising in during morph (0.55..1.0)
                if (dockContentAlpha > 0.01f) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 24.dp, end = 6.dp)
                            .graphicsLayer {
                                alpha = dockContentAlpha
                                translationY = dockContentRisePx
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_paste),
                                contentDescription = null,
                                tint = inverseInk,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = stringResource(R.string.paste_link),
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = inverseInk
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(inverseInk)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tab_browser),
                                contentDescription = stringResource(R.string.browser),
                                tint = ink,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockRingBadge(
    progress: Float,
    shackleOpen: Float,
    isError: Boolean,
    ringColor: Color,
    iconColor: Color,
    trackColor: Color,
    sizeDp: Float
) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val stroke = 3.6.dp.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)

        // Background track ring
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        // Progress arc filling clockwise with each digit
        if (progress > 0.005f) {
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }

        // Outlined padlock centered inside the ring with animated popping shackle
        val effectiveIconColor = if (isError) ringColor else iconColor
        val lockStroke = 2.6.dp.toPx()
        val bodyW = size.width * 0.27f
        val bodyH = size.height * 0.21f
        val bodyLeft = (size.width - bodyW) / 2f
        val bodyTop = size.height * 0.48f
        val bodyCorner = bodyW * 0.20f

        val shackleRadius = bodyW * 0.30f
        val shackleCx = size.width / 2f
        val shackleLift = shackleOpen.coerceIn(0f, 1f) * 6.dp.toPx()
        val shackleTilt = shackleOpen.coerceIn(0f, 1f) * -28f
        val pivot = Offset(shackleCx + shackleRadius, bodyTop - shackleLift)

        rotate(degrees = shackleTilt, pivot = pivot) {
            drawArc(
                color = effectiveIconColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(shackleCx - shackleRadius, bodyTop - shackleRadius * 1.45f - shackleLift),
                size = Size(shackleRadius * 2f, shackleRadius * 2f),
                style = Stroke(width = lockStroke, cap = StrokeCap.Round)
            )
            // Left shackle leg (lifts cleanly free on open)
            drawLine(
                color = effectiveIconColor,
                start = Offset(shackleCx - shackleRadius, bodyTop - shackleRadius * 0.45f - shackleLift),
                end = Offset(shackleCx - shackleRadius, bodyTop - shackleLift * 0.85f),
                strokeWidth = lockStroke,
                cap = StrokeCap.Round
            )
            // Right shackle leg
            drawLine(
                color = effectiveIconColor,
                start = Offset(shackleCx + shackleRadius, bodyTop - shackleRadius * 0.45f - shackleLift),
                end = Offset(shackleCx + shackleRadius, bodyTop),
                strokeWidth = lockStroke,
                cap = StrokeCap.Round
            )
        }

        drawRoundRect(
            color = effectiveIconColor,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(bodyCorner, bodyCorner),
            style = Stroke(width = lockStroke)
        )
    }
}

@Composable
private fun PinSlabKey(
    digit: Char,
    textColor: Color,
    pressedBg: Color,
    reduceAnimations: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = if (reduceAnimations) tween(0) else KeySquishSpring,
        label = "pinSlabKeyScale_$digit"
    )
    val bgColor by animateColorAsState(
        targetValue = if (pressed) pressedBg else Color.Transparent,
        animationSpec = tween(if (reduceAnimations) 0 else if (pressed) 50 else 160),
        label = "pinSlabKeyBg_$digit"
    )
    Surface(
        shape = CircleShape,
        color = bgColor,
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .size(width = 84.dp, height = 64.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit.toString(),
                style = TabularNumeralStyle.copy(fontSize = 26.sp, fontWeight = FontWeight.Medium),
                color = textColor
            )
        }
    }
}
