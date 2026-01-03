package com.rahul.videoplayer.viewmodel

import android.content.Context
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import com.rahul.videoplayer.video.RepeatMode
import com.rahul.videoplayer.video.cache.VideoPlayerCacheManager
import com.rahul.videoplayer.video.uri.VideoPlayerMediaItem
import com.rahul.videoplayer.video.uri.toUri
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class VideoPlayerUiState(
    val selectedVideoIndex: Int? = null,
    val isPlaying: Boolean = false,
    val showPlayer: Boolean = false,
    val currentTime: Long = 0L,
    val isInPipMode: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.NONE,
    val volume: Float = 1f,
    val duration: Long = 0L
)

class VideoPlayerViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(VideoPlayerUiState())
    val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var currentTimeJob: Job? = null
    private var playerListener: Player.Listener? = null

    @OptIn(UnstableApi::class)
    fun initializePlayer(context: Context) {
        if (player != null) return

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()

        player = ExoPlayer.Builder(context)
            .setSeekBackIncrementMs(10000L)
            .setSeekForwardIncrementMs(10000L)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .apply {
                val cache = VideoPlayerCacheManager.getCache()
                if (cache != null) {
                    val cacheDataSourceFactory = CacheDataSource.Factory()
                        .setCache(cache)
                        .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context, httpDataSourceFactory))
                    setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
                }
            }
            .build()

        setupMediaSession(context)
        startCurrentTimeTracking()
        setupPlayerListeners()
    }

    private fun setupPlayerListeners() {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                updatePlayingState(playWhenReady)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePlayingState(isPlaying)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _uiState.update { it.copy(repeatMode = repeatMode.toRepeatMode()) }
            }

            override fun onVolumeChanged(volume: Float) {
                _uiState.update { it.copy(volume = volume) }
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_TIMELINE_CHANGED) ||
                    events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                    player.currentMediaItem?.let { mediaItem ->
                        _uiState.update { it.copy(duration = mediaItem.mediaMetadata.extras?.getLong("duration") ?: 0L) }
                    }
                }

                // Update selected index when media item changes
                if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                    _uiState.update { it.copy(selectedVideoIndex = player.currentMediaItemIndex) }
                }
            }
        }

        playerListener = listener
        player?.addListener(listener)
    }

    private fun setupMediaSession(context: Context) {
        player?.let { player ->
            mediaSession = MediaSession.Builder(context, player)
                .setId("VideoPlayerMediaSession_${UUID.randomUUID()}")
                .build()
        }
    }

    private fun startCurrentTimeTracking() {
        currentTimeJob?.cancel()
        currentTimeJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                player?.let { player ->
                    val currentPosition = player.currentPosition
                    if (currentPosition != _uiState.value.currentTime) {
                        _uiState.update { it.copy(currentTime = currentPosition) }
                    }
                }
            }
        }
    }

    fun loadMediaItems(mediaItems: List<VideoPlayerMediaItem>, context: Context, startIndex: Int = 0) {
        viewModelScope.launch {
            player?.let { player ->
                val exoPlayerMediaItems = mediaItems.map { videoItem ->
                    val uri = videoItem.toUri(context)
                    MediaItem.Builder().apply {
                        setUri(uri)
                        setMediaMetadata(videoItem.mediaMetadata)
                        setMimeType(videoItem.mimeType)
                        setDrmConfiguration(
                            if (videoItem is VideoPlayerMediaItem.NetworkMediaItem) {
                                videoItem.drmConfiguration
                            } else {
                                null
                            }
                        )
                    }.build()
                }

                player.setMediaItems(exoPlayerMediaItems, startIndex, C.TIME_UNSET)
                player.prepare()

                if (_uiState.value.isPlaying) {
                    player.play()
                }
            }
        }
    }

    fun selectVideo(index: Int, mediaItems: List<VideoPlayerMediaItem>, context: Context) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedVideoIndex = index,
                    showPlayer = true,
                    isPlaying = true
                )
            }

            // Load all media items with the selected index
            loadMediaItems(mediaItems, context, index)
            player?.play()
        }
    }

    fun showPlaylist() {
        viewModelScope.launch {
            player?.pause()
            _uiState.update {
                it.copy(
                    showPlayer = false,
                    isPlaying = false
                )
            }
        }
    }

    fun updatePlayingState(isPlaying: Boolean) {
        _uiState.update { it.copy(isPlaying = isPlaying) }
    }

    fun togglePlayPause() {
        player?.let { player ->
            if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
            }
        }
    }

    fun updateRepeatMode(repeatMode: RepeatMode) {
        viewModelScope.launch {
            _uiState.update { it.copy(repeatMode = repeatMode) }
            player?.repeatMode = repeatMode.toExoPlayerRepeatMode()
        }
    }

    fun updateVolume(volume: Float) {
        viewModelScope.launch {
            _uiState.update { it.copy(volume = volume) }
            player?.volume = volume
        }
    }

    fun enterPipMode() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isInPipMode = true)
            }
        }
    }

    fun exitPipMode() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInPipMode = false,
                    showPlayer = true
                )
            }
        }
    }

    fun seekTo(position: Long) {
        player?.seekTo(position)
    }

    fun seekForward() {
        player?.seekForward()
    }

    fun seekBack() {
        player?.seekBack()
    }

    fun seekToPrevious() {
        player?.seekToPrevious()
    }

    fun seekToNext() {
        player?.seekToNext()
    }

    fun setPlaybackSpeed(speed: Float) {
        player?.setPlaybackSpeed(speed)
    }

    fun getPlaybackSpeed(): Float {
        return player?.playbackParameters?.speed ?: 1.0f
    }

    override fun onCleared() {
        super.onCleared()
        cleanupResources()
    }

    private fun cleanupResources() {
        currentTimeJob?.cancel()
        currentTimeJob = null

        playerListener?.let { listener ->
            player?.removeListener(listener)
        }
        playerListener = null

        mediaSession?.release()
        mediaSession = null

        player?.release()
        player = null
    }

    fun getPlayer(): ExoPlayer? = player

    private fun Int.toRepeatMode(): RepeatMode {
        return when (this) {
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            else -> RepeatMode.NONE
        }
    }
}

fun RepeatMode.toExoPlayerRepeatMode(): Int {
    return when (this) {
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        else -> Player.REPEAT_MODE_OFF
    }
}