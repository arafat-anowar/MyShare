package com.veylco.photosync.ui.viewer

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

/**
 * Observable playback state and controls for the active video page in [MediaViewerScreen],
 * enabling docked Compose controls that never collide with viewer navigation chrome.
 */
@Stable
class VideoPlaybackController(
    val contentUri: String,
    private val player: ExoPlayer,
) {
    var isPlaying by mutableStateOf(false)
        internal set
    var durationMs by mutableLongStateOf(0L)
        internal set
    var positionMs by mutableLongStateOf(0L)
        internal set
    var isMuted by mutableStateOf(false)
        internal set
    var playbackSpeed by mutableFloatStateOf(1f)
        internal set
    var isLooping by mutableStateOf(false)
        internal set

    fun syncSnapshot() {
        isPlaying = player.isPlaying
        durationMs = player.duration.takeIf { it > 0L } ?: 0L
        positionMs = player.currentPosition.coerceAtLeast(0L)
        isLooping = player.repeatMode == Player.REPEAT_MODE_ONE
    }

    fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
        syncSnapshot()
    }

    fun seekTo(targetMs: Long) {
        val dur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val clamped = targetMs.coerceIn(0L, dur)
        player.seekTo(clamped)
        positionMs = clamped
    }

    fun seekBy(deltaMs: Long) {
        seekTo(player.currentPosition + deltaMs)
    }

    fun toggleMute() {
        val nextMuted = !isMuted
        player.volume = if (nextMuted) 0f else 1f
        isMuted = nextMuted
    }

    fun cycleSpeed() {
        val speeds = listOf(1f, 1.25f, 1.5f, 2f, 0.5f)
        val idx = speeds.indexOfFirst { kotlin.math.abs(it - playbackSpeed) < 0.05f }
        val next = speeds[(idx + 1) % speeds.size]
        player.setPlaybackSpeed(next)
        playbackSpeed = next
    }

    fun toggleLoop() {
        val nextLoop = !isLooping
        player.repeatMode = if (nextLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        isLooping = nextLoop
    }
}

/**
 * Lifecycle-aware Media3 ExoPlayer surface delegating playback controls to Compose UI
 * so controls stack cleanly above viewer navigation bars without overlapping.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerView(
    contentUri: String,
    isActive: Boolean,
    onSingleTap: () -> Unit = {},
    onControllerChanged: (VideoPlaybackController?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val player = remember(contentUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(contentUri)))
            prepare()
        }
    }
    val controller = remember(player, contentUri) {
        VideoPlaybackController(contentUri = contentUri, player = player)
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                controller.syncSnapshot()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                controller.syncSnapshot()
            }

            override fun onEvents(player: Player, events: Player.Events) {
                controller.syncSnapshot()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
        }
    }

    LaunchedEffect(isActive, player) {
        if (isActive) {
            onControllerChanged(controller)
            player.playWhenReady = true
            controller.syncSnapshot()
        } else {
            player.pause()
            controller.syncSnapshot()
        }
    }

    LaunchedEffect(isActive, controller.isPlaying) {
        while (isActive && controller.isPlaying) {
            controller.syncSnapshot()
            delay(150L)
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player.pause()
                controller.syncSnapshot()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onControllerChanged(null)
            player.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(onSingleTap) {
                detectTapGestures(onTap = { onSingleTap() })
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    // Controls are rendered in Compose above ViewerBottomDock to eliminate overlap.
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                }
            },
            update = { view ->
                if (view.player !== player) {
                    view.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
