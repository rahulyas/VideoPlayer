package com.rahul.videoplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rahul.videoplayer.ui.theme.VideoPlayerTheme
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.rahul.videoplayer.video.ResizeMode
import com.rahul.videoplayer.video.VideoPlayer
import com.rahul.videoplayer.video.cache.VideoPlayerCacheManager
import com.rahul.videoplayer.video.controller.VideoPlayerControllerConfig
import com.rahul.videoplayer.video.pip.isActivityStatePipMode
import com.rahul.videoplayer.video.uri.VideoPlayerMediaItem
import com.rahul.videoplayer.viewmodel.VideoPlayerViewModel
import dagger.hilt.android.AndroidEntryPoint

const val MIME_TYPE_DASH = MimeTypes.APPLICATION_MPD
const val MIME_TYPE_HLS = MimeTypes.APPLICATION_M3U8
const val MIME_TYPE_VIDEO_MP4 = MimeTypes.VIDEO_MP4

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    val samplePlayList = listOf(
/*        VideoPlayerMediaItem.NetworkMediaItem(
            url = "https://www.youtube.com/watch?v=thjRNwjmAdQ&list=RD9SE6B0h-4-Q&index=17",
            mediaMetadata = MediaMetadata.Builder().setTitle("Clear DASH: Tears").build(),
            mimeType = MIME_TYPE_DASH,
        ),*/
        VideoPlayerMediaItem.RawResourceMediaItem(
            resourceId = R.raw.test_video,
            mediaMetadata = MediaMetadata.Builder().setTitle("Test Video").build(),
        ),
        VideoPlayerMediaItem.NetworkMediaItem(
            url = "https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8",
            mediaMetadata = MediaMetadata.Builder().setTitle("Clear HLS: Angel one").build(),
            mimeType = MIME_TYPE_HLS,
        ),
        VideoPlayerMediaItem.NetworkMediaItem(
            url = "https://html5demos.com/assets/dizzy.mp4",
            mediaMetadata = MediaMetadata.Builder().setTitle("Clear MP4: Dizzy").build(),
            mimeType = MIME_TYPE_VIDEO_MP4,
        ),
        VideoPlayerMediaItem.NetworkMediaItem(
            url = "https://storage.googleapis.com/wvmedia/cenc/h264/tears/tears.mpd",
            mediaMetadata = MediaMetadata.Builder().setTitle("Widevine DASH cenc: Tears").build(),
            mimeType = MIME_TYPE_DASH,
            drmConfiguration = MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                .setLicenseUri("https://proxy.uat.widevine.com/proxy?provider=widevine_test")
                .build(),
        ),
        VideoPlayerMediaItem.NetworkMediaItem(
            url = "https://storage.googleapis.com/wvmedia/cbc1/h264/tears/tears_aes_cbc1.mpd",
            mediaMetadata = MediaMetadata.Builder().setTitle("Widevine DASH cbc1: Tears").build(),
            mimeType = MIME_TYPE_DASH,
            drmConfiguration = MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                .setLicenseUri("https://proxy.uat.widevine.com/proxy?provider=widevine_test")
                .build(),
        ),
        VideoPlayerMediaItem.NetworkMediaItem(
            url = "https://storage.googleapis.com/wvmedia/cbcs/h264/tears/tears_aes_cbcs.mpd",
            mediaMetadata = MediaMetadata.Builder().setTitle("Widevine DASH cbcs: Tears").build(),
            mimeType = MIME_TYPE_DASH,
            drmConfiguration = MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                .setLicenseUri("https://proxy.uat.widevine.com/proxy?provider=widevine_test")
                .build(),
        ),
    )

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        VideoPlayerCacheManager.initialize(this, 1024 * 1024 * 1024) // 1GB

        setContent {
            VideoPlayerTheme {
                VideoPlayerWithList(samplePlayList)
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerWithList(playlist: List<VideoPlayerMediaItem>) {
    val viewModel: VideoPlayerViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isInPipMode = context.isActivityStatePipMode()

    LaunchedEffect(Unit) {
        viewModel.initializePlayer(context)
        viewModel.loadMediaItems(playlist, context)
    }


    if (isInPipMode) {
        // ONLY show the player surface, reusing the existing player
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val player = viewModel.getPlayer()
            if (player != null) {
                val defaultPlayerView = remember {
                    PlayerView(context).apply {
                        useController = false
                        this.player = player
                        setBackgroundColor(context.getColor(R.color.black))
                    }
                }

                AndroidView(
                    factory = { defaultPlayerView },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }else{
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        {
            // Header
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .statusBarsPadding(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.VideoLibrary,
                        contentDescription = "Video Library",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Video Playlist",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Player or List
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                if (uiState.showPlayer && uiState.selectedVideoIndex != null) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Player - Load ALL videos, not just the selected one
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .background(Color.Black)
                        ) {
                            VideoPlayer(
                                viewModel = viewModel,
                                handleLifecycle = true,
                                usePlayerController = true,
                                enablePipWhenBackPressed = true,
                                enablePip = true,
                                defaultFullScreen = false,
                                controllerConfig = VideoPlayerControllerConfig.Default.copy(
                                    showSubtitleButton = true,
                                    showNextTrackButton = true,  // Enable next button
                                    showBackTrackButton = true,  // Enable previous button
                                    showBackwardIncrementButton = true,
                                    showForwardIncrementButton = true,
                                    showRepeatModeButton = true,
                                    showFullScreenButton = true,
                                ),
                                resizeMode = ResizeMode.FIT,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        // Back to list button
                        Button(
                            onClick = { viewModel.showPlaylist() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Text("Back to Playlist")
                        }

                        // Show remaining videos
                        Text(
                            text = "Other Videos",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(playlist) { index, item ->
                                if (index != uiState.selectedVideoIndex) {
                                    VideoListItem(
                                        item = item,
                                        index = index,
                                        isSelected = false,
                                        onClick = {
                                            // Use seekTo to change to the selected video
                                            viewModel.getPlayer()?.seekToDefaultPosition(index)
                                            viewModel.getPlayer()?.play()
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Video List
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(playlist) { index, item ->
                            VideoListItem(
                                item = item,
                                index = index,
                                isSelected = uiState.selectedVideoIndex == index,
                                onClick = {
                                    viewModel.selectVideo(index, playlist, context = context)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VideoListItem(
    item: VideoPlayerMediaItem,
    index: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isSelected) 8.dp else 2.dp
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected)
                MaterialTheme.colorScheme.primaryContainer
            else
                MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail placeholder
            Box(
                modifier = Modifier
                    .size(80.dp, 60.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Video info
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = item.mediaMetadata.title?.toString() ?: "Video ${index + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isSelected)
                        MaterialTheme.colorScheme.onPrimaryContainer
                    else
                        MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = when (item) {
                        is VideoPlayerMediaItem.NetworkMediaItem -> {
                            when (item.mimeType) {
                                MIME_TYPE_DASH -> "DASH Stream"
                                MIME_TYPE_HLS -> "HLS Stream"
                                MIME_TYPE_VIDEO_MP4 -> "MP4 Video"
                                else -> "Network Video"
                            }
                        }
                        is VideoPlayerMediaItem.RawResourceMediaItem -> "Local Video"
                        else -> "Video"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected)
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Playing",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}