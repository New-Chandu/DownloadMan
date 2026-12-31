package com.chandyou.downloadman.ui.browser

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.text.format.DateUtils
import android.util.Rational
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import android.util.Log
import com.chandyou.downloadman.R
import com.chandyou.downloadman.service.VideoPlaybackManager
import com.chandyou.downloadman.service.VideoPlaybackService
import com.chandyou.downloadman.service.VideoPlaybackUiState
import com.chandyou.downloadman.ui.components.bounceClickable
import com.chandyou.downloadman.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.delay

object VideoPipController {
    fun isSupported(activity: Activity): Boolean =
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    fun shouldEnterOnUserLeave(state: VideoPlaybackUiState): Boolean =
        state.item != null && state.isUiVisible && state.isPlaying

    fun shouldStopOnPipExit(isActivityStarted: Boolean, isFinishing: Boolean): Boolean =
        !isActivityStarted || isFinishing

    fun enter(activity: Activity) {
        if (!isSupported(activity)) return
        val st = VideoPlaybackManager.state.value
        if (st.item == null || !st.isUiVisible) return
        val params = buildParams(activity, st)
        runCatching {
            activity.enterPictureInPictureMode(params)
            Log.i("PIP", "Entered PiP mode")
        }.onFailure { err ->
            Log.w("PIP", "Failed to enter PiP mode", err)
        }
    }

    fun disableAutoEnter(activity: Activity) {
        if (!isSupported(activity)) return
        runCatching {
            activity.setPictureInPictureParams(
                PictureInPictureParams.Builder()
                    .setAutoEnterEnabled(false)
                    .build()
            )
        }
    }

    fun handleModeChanged(activity: Activity, isInPictureInPictureMode: Boolean) {
        VideoPlaybackManager.setPipActive(isInPictureInPictureMode)
        if (!isInPictureInPictureMode) {
            disableAutoEnter(activity)
            val isStarted = (activity as? LifecycleOwner)
                ?.lifecycle
                ?.currentState
                ?.isAtLeast(Lifecycle.State.STARTED) == true
            if (shouldStopOnPipExit(isStarted, activity.isFinishing)) {
                Log.i("PIP", "PiP closed — stopping playback")
                VideoPlaybackManager.stopAndRelease()
            } else if (VideoPlaybackManager.state.value.item != null) {
                VideoPlaybackManager.showPlayerUi()
            }
        }
    }

    private fun buildParams(activity: Activity, st: VideoPlaybackUiState): PictureInPictureParams {
        val rewindPi = PendingIntent.getService(
            activity,
            201,
            Intent(activity, VideoPlaybackService::class.java).setAction(VideoPlaybackService.ACTION_SEEK_BACK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val togglePi = PendingIntent.getService(
            activity,
            202,
            Intent(activity, VideoPlaybackService::class.java).setAction(VideoPlaybackService.ACTION_TOGGLE_PLAY_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val forwardPi = PendingIntent.getService(
            activity,
            203,
            Intent(activity, VideoPlaybackService::class.java).setAction(VideoPlaybackService.ACTION_SEEK_FORWARD),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val actions = listOf(
            RemoteAction(
                Icon.createWithResource(activity, R.drawable.ic_back),
                activity.getString(R.string.rewind_10s),
                activity.getString(R.string.rewind_10s),
                rewindPi
            ),
            RemoteAction(
                Icon.createWithResource(activity, if (st.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                activity.getString(if (st.isPlaying) R.string.pause else R.string.resume),
                activity.getString(if (st.isPlaying) R.string.pause else R.string.resume),
                togglePi
            ),
            RemoteAction(
                Icon.createWithResource(activity, R.drawable.ic_forward),
                activity.getString(R.string.forward_10s),
                activity.getString(R.string.forward_10s),
                forwardPi
            )
        )
        val aspectRatio = if (st.videoWidth > 0 && st.videoHeight > 0) {
            val clamped = (st.videoWidth.toFloat() / st.videoHeight.toFloat()).coerceIn(0.45f, 2.35f)
            Rational((clamped * 1000f).toInt(), 1000)
        } else {
            Rational(16, 9)
        }
        return PictureInPictureParams.Builder()
            .setAspectRatio(aspectRatio)
            .setActions(actions)
            // Keep auto-enter off so leaving the video or closing the app never traps the user in PiP.
            .setAutoEnterEnabled(false)
            .build()
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PipVideoSurface(modifier: Modifier = Modifier) {
    val player = VideoPlaybackManager.getPlayer()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (player != null) {
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.media3_texture_player_view, null) as PlayerView).apply {
                        this.player = player
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    view.useController = false
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun CinemaVideoPlayerDialog(
    state: VideoPlaybackUiState,
    pipSupported: Boolean,
    onRequestPip: () -> Unit,
    onMinimizeToAudio: () -> Unit,
    onDownload: (playUrl: String, audioUrl: String) -> Unit,
    onOpenExternal: () -> Unit,
    onCloseStop: () -> Unit
) {
    val item = state.item ?: return
    val player = VideoPlaybackManager.getPlayer()
    val haptics = LocalHapticFeedback.current
    var controlsVisible by remember { mutableStateOf(true) }
    var fillAspect by remember { mutableStateOf(false) }
    var scrubbingPosition by remember { mutableStateOf<Float?>(null) }
    var seekHintText by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            VideoPlaybackManager.setTemporaryBoost(false)
        }
    }

    LaunchedEffect(controlsVisible, state.isPlaying, scrubbingPosition, state.isSpeedBoosted) {
        if (controlsVisible && state.isPlaying && scrubbingPosition == null && !state.isSpeedBoosted && state.errorText == null) {
            delay(3_200L)
            controlsVisible = false
        }
    }

    LaunchedEffect(seekHintText) {
        if (seekHintText != null) {
            delay(750L)
            seekHintText = null
        }
    }

    Dialog(
        onDismissRequest = onCloseStop,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    var boostActive = false
                    detectTapGestures(
                        onPress = {
                            try {
                                tryAwaitRelease()
                            } finally {
                                if (boostActive) {
                                    boostActive = false
                                    VideoPlaybackManager.setTemporaryBoost(false)
                                }
                            }
                        },
                        onLongPress = {
                            if (state.errorText == null) {
                                boostActive = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                VideoPlaybackManager.setTemporaryBoost(true)
                            }
                        },
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (offset.x < size.width / 2f) {
                                VideoPlaybackManager.seekBy(-10_000L)
                                seekHintText = "-10s"
                            } else {
                                VideoPlaybackManager.seekBy(10_000L)
                                seekHintText = "+10s"
                            }
                        }
                    )
                }
        ) {
            if (player != null && state.errorText == null) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.media3_texture_player_view, null) as PlayerView).apply {
                            this.player = player
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    update = { view ->
                        if (view.player !== player) view.player = player
                        view.resizeMode = if (fillAspect) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (state.isBuffering && state.errorText == null) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .size(44.dp)
                        .align(Alignment.Center)
                )
            }

            AnimatedVisibility(
                visible = state.isSpeedBoosted,
                enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.88f),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    contentColor = Color.Black,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "2x",
                            style = TabularNumeralStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = seekHintText != null,
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.85f),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.9f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                ) {
                    Text(
                        text = seekHintText.orEmpty(),
                        color = Color.White,
                        style = TabularNumeralStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }

            if (state.errorText != null) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF141414),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Text(
                            text = state.errorText,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { VideoPlaybackManager.retryPlayback(manualBump = true) },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
                            ) {
                                Text(stringResource(R.string.retry), color = Color.White)
                            }
                            OutlinedButton(
                                onClick = onOpenExternal,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
                            ) {
                                Text(stringResource(R.string.open_external), color = Color.White)
                            }
                            Button(
                                onClick = { onDownload(state.playUrl, state.playAudioUrl) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black
                                )
                            ) {
                                Text(stringResource(R.string.download))
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = controlsVisible || state.errorText != null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top scrim & header controls
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                                )
                            )
                            .statusBarsPadding()
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        IconButton(onClick = onMinimizeToAudio) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = stringResource(R.string.minimize_to_audio),
                                tint = Color.White
                            )
                        }
                        if (pipSupported) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .size(38.dp)
                                    .bounceClickable(shape = CircleShape, onClick = onRequestPip)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.PictureInPictureAlt,
                                        contentDescription = stringResource(R.string.picture_in_picture),
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                            Text(
                                text = item.title,
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (state.detectedResolution.isNotBlank()) {
                                Text(
                                    text = state.detectedResolution,
                                    color = Color.White.copy(alpha = 0.7f),
                                    style = TabularNumeralStyle.copy(fontSize = 11.5.sp)
                                )
                            }
                        }
                        IconButton(onClick = { fillAspect = !fillAspect }) {
                            Icon(
                                imageVector = Icons.Rounded.AspectRatio,
                                contentDescription = stringResource(if (fillAspect) R.string.aspect_fit else R.string.aspect_fill),
                                tint = Color.White
                            )
                        }
                        IconButton(onClick = { onDownload(state.playUrl, state.playAudioUrl) }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_download),
                                contentDescription = stringResource(R.string.download_from_link),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onCloseStop) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.close),
                                tint = Color.White
                            )
                        }
                    }

                    // Center transport pill buttons
                    if (state.errorText == null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.56f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .size(50.dp)
                                    .bounceClickable(shape = CircleShape, onClick = {
                                        VideoPlaybackManager.seekBy(-10_000L)
                                        seekHintText = "-10s"
                                    })
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Replay10,
                                        contentDescription = stringResource(R.string.rewind_10s),
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                contentColor = Color.Black,
                                modifier = Modifier
                                    .size(66.dp)
                                    .bounceClickable(shape = CircleShape, onClick = VideoPlaybackManager::togglePlayPause)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                                        contentDescription = stringResource(if (state.isPlaying) R.string.pause else R.string.resume),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.56f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .size(50.dp)
                                    .bounceClickable(shape = CircleShape, onClick = {
                                        VideoPlaybackManager.seekBy(10_000L)
                                        seekHintText = "+10s"
                                    })
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Forward10,
                                        contentDescription = stringResource(R.string.forward_10s),
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom scrubber, speed & quality strip
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                )
                            )
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        if (item.variants.size > 1) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                item.variants.take(8).forEachIndexed { idx, variant ->
                                    val selected = state.selectedVariantIdx == idx
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.14f),
                                        contentColor = if (selected) Color.Black else Color.White,
                                        modifier = Modifier.bounceClickable(shape = CircleShape) {
                                            VideoPlaybackManager.selectVariant(idx)
                                        }
                                    ) {
                                        Text(
                                            text = variant.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val livePosMs by VideoPlaybackManager.positionMs.collectAsState()
                        val durSec = (state.durationMs / 1_000L).coerceAtLeast(0L)
                        val displayPosMs = scrubbingPosition?.toLong() ?: livePosMs
                        val posSec = (displayPosMs / 1_000L).coerceAtLeast(0L)
                        val maxMs = state.durationMs.coerceAtLeast(1_000L).toFloat()

                        if (state.durationMs > 0L) {
                            Slider(
                                value = displayPosMs.toFloat().coerceIn(0f, maxMs),
                                onValueChange = { scrubbingPosition = it },
                                onValueChangeFinished = {
                                    scrubbingPosition?.let { VideoPlaybackManager.seekTo(it.toLong()) }
                                    scrubbingPosition = null
                                },
                                valueRange = 0f..maxMs,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (durSec > 0L) {
                                    "${DateUtils.formatElapsedTime(posSec)} / ${DateUtils.formatElapsedTime(durSec)}"
                                } else {
                                    DateUtils.formatElapsedTime(posSec)
                                },
                                color = Color.White,
                                style = TabularNumeralStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val speedLabel = if (state.playbackSpeed % 1f == 0f) {
                                    "${state.playbackSpeed.toInt()}x"
                                } else {
                                    "${state.playbackSpeed}x"
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier.bounceClickable(shape = CircleShape, onClick = VideoPlaybackManager::cycleSpeed)
                                ) {
                                    Text(
                                        text = speedLabel,
                                        color = Color.White,
                                        style = TabularNumeralStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact embedded ExoPlayer surface shown directly inside a detected video card.
 */
@OptIn(UnstableApi::class)
@Composable
fun InlineDetectedVideoPlayer(
    state: VideoPlaybackUiState,
    onExpandFullscreen: () -> Unit,
    onDownload: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val player = VideoPlaybackManager.getPlayer()
    var scrubbingPos by remember { mutableStateOf<Float?>(null) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { VideoPlaybackManager.togglePlayPause() })
                    }
            ) {
                if (player != null && state.errorText == null) {
                    AndroidView(
                        factory = { ctx ->
                            (LayoutInflater.from(ctx).inflate(R.layout.media3_texture_player_view, null) as PlayerView).apply {
                                this.player = player
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        },
                        update = { view ->
                            if (view.player !== player) view.player = player
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (state.isBuffering && state.errorText == null) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp)
                    )
                }
                if (state.errorText != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = state.errorText,
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        OutlinedButton(
                            onClick = { VideoPlaybackManager.retryPlayback(manualBump = true) },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                        ) {
                            Text(stringResource(R.string.retry), color = Color.White)
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .size(30.dp)
                            .bounceClickable(shape = CircleShape, onClick = onExpandFullscreen)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInFull,
                                contentDescription = stringResource(R.string.open),
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .size(30.dp)
                            .bounceClickable(shape = CircleShape, onClick = onStop)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.stop_video),
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF101012))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    contentColor = Color.Black,
                    modifier = Modifier
                        .size(28.dp)
                        .bounceClickable(shape = CircleShape, onClick = VideoPlaybackManager::togglePlayPause)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                            contentDescription = stringResource(if (state.isPlaying) R.string.pause else R.string.resume),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                val inlineLivePosMs by VideoPlaybackManager.positionMs.collectAsState()
                val durMs = state.durationMs.coerceAtLeast(1_000L)
                val posMs = scrubbingPos?.toLong() ?: inlineLivePosMs
                if (state.durationMs > 0L) {
                    Slider(
                        value = posMs.toFloat().coerceIn(0f, durMs.toFloat()),
                        onValueChange = { scrubbingPos = it },
                        onValueChangeFinished = {
                            scrubbingPos?.let { VideoPlaybackManager.seekTo(it.toLong()) }
                            scrubbingPos = null
                        },
                        valueRange = 0f..durMs.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(22.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Text(
                    text = DateUtils.formatElapsedTime((posMs / 1_000L).coerceAtLeast(0L)),
                    color = Color.White.copy(alpha = 0.85f),
                    style = TabularNumeralStyle.copy(fontSize = 11.sp)
                )
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .size(28.dp)
                        .bounceClickable(shape = CircleShape, onClick = onDownload)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_download),
                            contentDescription = stringResource(R.string.download_from_link),
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating control pill shown whenever video/audio is playing in background so it can be stopped anytime.
 */
@Composable
fun ActivePlaybackMiniBar(
    state: VideoPlaybackUiState,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val item = state.item ?: return
    Surface(
        shape = CircleShape,
        color = Color(0xFF141417),
        contentColor = Color.White,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
            .fillMaxWidth()
            .bounceClickable(pressedScale = 0.97f, shape = CircleShape, onClick = onOpen)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White,
                contentColor = Color.Black,
                modifier = Modifier
                    .size(32.dp)
                    .bounceClickable(shape = CircleShape, onClick = VideoPlaybackManager::togglePlayPause)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                        contentDescription = stringResource(if (state.isPlaying) R.string.pause else R.string.resume),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        if (state.isPlaying) R.string.background_playback_active else R.string.paused
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1
                )
            }
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .size(32.dp)
                    .bounceClickable(shape = CircleShape, onClick = onStop)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.stop_video),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
