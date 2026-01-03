package com.rahul.videoplayer.video

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.widget.ImageButton
import androidx.activity.compose.BackHandler
import androidx.annotation.FloatRange
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.RepeatModeUtil
import androidx.media3.ui.PlayerView
import com.rahul.videoplayer.viewmodel.VideoPlayerViewModel
import com.rahul.videoplayer.video.controller.VideoPlayerControllerConfig
import com.rahul.videoplayer.video.controller.applyToExoPlayerView
import com.rahul.videoplayer.video.pip.enterPIPMode
import com.rahul.videoplayer.video.pip.isActivityStatePipMode
import com.rahul.videoplayer.video.uri.VideoPlayerMediaItem
import com.rahul.videoplayer.video.util.findActivity
import com.rahul.videoplayer.video.util.setFullScreen
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import com.rahul.videoplayer.R

@SuppressLint("SourceLockedOrientationActivity", "UnsafeOptInUsageError")
@Composable
fun VideoPlayer(
    modifier: Modifier = Modifier,
    viewModel: VideoPlayerViewModel = hiltViewModel(),
    handleLifecycle: Boolean = true,
    usePlayerController: Boolean = true,
    controllerConfig: VideoPlayerControllerConfig = VideoPlayerControllerConfig.Default,
    resizeMode: ResizeMode = ResizeMode.FIT,
    @FloatRange(from = 0.0, to = 1.0) volume: Float = 1f,
    fullScreenSecurePolicy: SecureFlagPolicy = SecureFlagPolicy.Inherit,
    onFullScreenEnter: () -> Unit = {},
    onFullScreenExit: () -> Unit = {},
    enablePip: Boolean = false,
    defaultFullScreen: Boolean = false,
    enablePipWhenBackPressed: Boolean = false,
) {
    val context = LocalContext.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val player = viewModel.getPlayer()
    // Full screen state
    var isFullScreenModeEntered by remember { mutableStateOf(defaultFullScreen) }

    val defaultPlayerView = remember {
        PlayerView(context).apply {
            useController = usePlayerController
            this.resizeMode = resizeMode.toPlayerViewResizeMode()
            setBackgroundColor(context.getColor(R.color.black))
        }
    }

    // Set player to view
    LaunchedEffect(player) {
        if (player != null) {
            defaultPlayerView.player = player
        }
    }

    BackHandler(enablePip && enablePipWhenBackPressed && isFullScreenModeEntered) {
        enterPIPMode(context, defaultPlayerView)
    }

    // Handle controller config
    LaunchedEffect(controllerConfig) {
        controllerConfig.applyToExoPlayerView(defaultPlayerView) { isFullScreen ->
            isFullScreenModeEntered = isFullScreen

            if (isFullScreen) {
                val activity = context.findActivity()
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                activity.setFullScreen(true)
                onFullScreenEnter()
            }
        }
    }


    // Handle repeat mode changes
    LaunchedEffect(uiState.repeatMode, controllerConfig) {
        defaultPlayerView.setRepeatToggleModes(
            if (controllerConfig.showRepeatModeButton) {
                RepeatModeUtil.REPEAT_TOGGLE_MODE_ALL or RepeatModeUtil.REPEAT_TOGGLE_MODE_ONE
            } else {
                RepeatModeUtil.REPEAT_TOGGLE_MODE_NONE
            }
        )
    }

    // Handle volume changes
    LaunchedEffect(volume) {
        viewModel.updateVolume(volume)
    }

    // Player surface with lifecycle handling
    VideoPlayerSurface(
        modifier = modifier,
        defaultPlayerView = defaultPlayerView,
        player = player,
        usePlayerController = usePlayerController,
        handleLifecycle = handleLifecycle,
        enablePip = enablePip,
        surfaceResizeMode = resizeMode,
        onPipEntered = { viewModel.enterPipMode() }
    )

    // Full screen dialog
    if (isFullScreenModeEntered && player != null) {
        var fullScreenPlayerView by remember { mutableStateOf<PlayerView?>(null) }

        VideoPlayerFullScreenDialog(
            player = player,
            currentPlayerView = defaultPlayerView,
            controllerConfig = controllerConfig,
            repeatMode = uiState.repeatMode,
            resizeMode = resizeMode,
            onDismissRequest = {
                fullScreenPlayerView?.let {
                    PlayerView.switchTargetView(player, it, defaultPlayerView)
                    defaultPlayerView.findViewById<ImageButton>(androidx.media3.ui.R.id.exo_fullscreen)
                        .performClick()
                    val currentActivity = context.findActivity()
                    currentActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    currentActivity.setFullScreen(false)
                    onFullScreenExit()
                }

                isFullScreenModeEntered = false
            },
            securePolicy = fullScreenSecurePolicy,
            enablePip = enablePip,
            fullScreenPlayerView = {
                fullScreenPlayerView = this
            },
        )
    }
}

@SuppressLint("UnsafeOptInUsageError")
@Composable
internal fun VideoPlayerSurface(
    modifier: Modifier = Modifier,
    defaultPlayerView: PlayerView,
    player: Player?,
    usePlayerController: Boolean,
    handleLifecycle: Boolean,
    enablePip: Boolean,
    surfaceResizeMode: ResizeMode,
    onPipEntered: () -> Unit = {},
) {
    val lifecycleOwner = rememberUpdatedState(androidx.lifecycle.compose.LocalLifecycleOwner.current)
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var isPendingPipMode by remember { mutableStateOf(false) }
    var isActivityResumed by remember { mutableStateOf(false) }
    var isInPipMode by remember { mutableStateOf(false) }

    DisposableEffect(
        Box(modifier.fillMaxSize()) {
            AndroidView(
                modifier = modifier.fillMaxSize(),
                factory = { defaultPlayerView }
            )
            if (
                enablePip &&
                !isInPipMode &&
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
            ) {
                IconButton(
                    onClick = {
                        enterPIPMode(context, defaultPlayerView)
                        onPipEntered()
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PictureInPicture,
                        contentDescription = "PIP",
                        tint = Color.White,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                            .padding(6.dp)
                    )
                }
            }
        }
    ) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isInPipMode = context.isActivityStatePipMode()
                    isActivityResumed = true

                    if (handleLifecycle) {
                        player?.play()
                    }

                    if (enablePip && player?.playWhenReady == true) {
                        defaultPlayerView.useController = usePlayerController
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    isInPipMode = context.isActivityStatePipMode()

                    if (handleLifecycle && !isInPipMode) {
                        player?.pause()
                    }

                    // Only attempt PiP if activity is still resumed and not already in PiP
                    if (enablePip && player?.playWhenReady == true && isActivityResumed && !context.isActivityStatePipMode()) {
                        isPendingPipMode = true

                        coroutineScope.launch {
                            try {
                                kotlinx.coroutines.delay(100)

                                if (!context.isActivityStatePipMode()) {
                                    val success = enterPIPMode(context, defaultPlayerView)
                                    if (success) {
                                        onPipEntered()
                                    }
                                }
                            } catch (e: Exception) {
                                e.printStackTrace()
                            } finally {
                                coroutineScope.launch {
                                    kotlinx.coroutines.delay(500)
                                    isPendingPipMode = false
                                    isActivityResumed = false
                                }
                            }
                        }
                    } else {
                        isActivityResumed = false
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    val isPipMode = context.isActivityStatePipMode()

                    if (handleLifecycle && !isPipMode) {
                        player?.stop()
                    }
                }

                else -> {}
            }
        }

        val lifecycle = lifecycleOwner.value.lifecycle
        lifecycle.addObserver(observer)

        onDispose {
            lifecycle.removeObserver(observer)
            // Note: Player cleanup is handled by ViewModel
        }
    }
}