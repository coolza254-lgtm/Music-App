package com.hellomusic.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.hellomusic.app.data.model.Song
import com.hellomusic.app.data.repository.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class RepeatModeUi {
    OFF, ALL, ONE
}

data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeUi = RepeatModeUi.OFF,
    val sleepTimer: SleepTimerState = SleepTimerState()
)

class PlaybackController(
    private val context: Context,
    private val repository: MusicRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controller: MediaController? = null
    private var currentQueue: List<Song> = emptyList()

    // Listening stats tracking
    private var activeTrackedSong: Song? = null
    private var activeAccumulatedMs: Long = 0L
    private var lastPlayResumeTimestamp: Long? = null

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    val sleepTimerManager = SleepTimerManager(
        scope = scope,
        onVolumeChange = { volume -> controller?.volume = volume },
        onTimerFinished = { controller?.pause() }
    )

    init {
        connectController()
        startProgressLoop()
        observeSleepTimer()
    }

    private fun observeSleepTimer() {
        scope.launch {
            sleepTimerManager.state.collect { timerState ->
                _uiState.update { it.copy(sleepTimer = timerState) }
            }
        }
    }

    private fun connectController() {
        scope.launch {
            try {
                val token = SessionToken(
                    context,
                    ComponentName(context, HelloMusicService::class.java)
                )
                val mc = MediaController.Builder(context, token).buildAsync().await()
                controller = mc
                mc.addListener(playerListener)
                syncStateFromPlayer(mc)
            } catch (_: Exception) {
                // Will retry on next user playback command
            }
        }
    }

    private suspend fun ensureController(): MediaController? {
        controller?.let { return it }
        return try {
            val token = SessionToken(
                context,
                ComponentName(context, HelloMusicService::class.java)
            )
            val mc = MediaController.Builder(context, token).buildAsync().await()
            controller = mc
            mc.addListener(playerListener)
            mc
        } catch (_: Exception) {
            null
        }
    }

    private fun startProgressLoop() {
        scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null && mc.isPlaying) {
                    _uiState.update {
                        it.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = mc.duration.takeIf { d -> d > 0L }
                                ?: it.currentSong?.durationMs
                                ?: it.durationMs
                        )
                    }
                }
                delay(400L)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                lastPlayResumeTimestamp = System.currentTimeMillis()
            } else {
                accumulatePlayingTime()
            }
            controller?.let { syncStateFromPlayer(it) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            flushCurrentTrackStat()
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                if (sleepTimerManager.onTrackTransition()) {
                    controller?.let { syncStateFromPlayer(it) }
                    return
                }
            }
            val mc = controller ?: return
            syncStateFromPlayer(mc)
            activeTrackedSong = _uiState.value.currentSong
            activeAccumulatedMs = 0L
            lastPlayResumeTimestamp = if (mc.isPlaying) System.currentTimeMillis() else null
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                flushCurrentTrackStat()
                sleepTimerManager.onTrackTransition()
            }
            controller?.let { syncStateFromPlayer(it) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            controller?.let { syncStateFromPlayer(it) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            controller?.let { syncStateFromPlayer(it) }
        }
    }

    fun playQueue(songs: List<Song>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        scope.launch {
            val mc = ensureController() ?: return@launch
            flushCurrentTrackStat()
            currentQueue = songs
            val items = songs.map { it.toMediaItem() }
            mc.setMediaItems(items, safeIndex, 0L)
            mc.prepare()
            mc.play()
            activeTrackedSong = songs[safeIndex]
            activeAccumulatedMs = 0L
            lastPlayResumeTimestamp = System.currentTimeMillis()
            syncStateFromPlayer(mc)
        }
    }

    fun playNext(song: Song) {
        scope.launch {
            val mc = ensureController() ?: return@launch
            if (currentQueue.isEmpty()) {
                playQueue(listOf(song), 0)
                return@launch
            }
            val insertIndex = (mc.currentMediaItemIndex + 1).coerceIn(0, currentQueue.size)
            currentQueue = currentQueue.toMutableList().apply { add(insertIndex, song) }
            mc.addMediaItem(insertIndex, song.toMediaItem())
            syncStateFromPlayer(mc)
        }
    }

    fun addToQueue(song: Song) {
        scope.launch {
            val mc = ensureController() ?: return@launch
            if (currentQueue.isEmpty()) {
                playQueue(listOf(song), 0)
                return@launch
            }
            currentQueue = currentQueue + song
            mc.addMediaItem(song.toMediaItem())
            syncStateFromPlayer(mc)
        }
    }

    fun skipToQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index in currentQueue.indices) {
            mc.seekToDefaultPosition(index)
            mc.play()
        }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            mc.play()
        }
    }

    fun skipNext() {
        controller?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3_500L) {
            mc.seekTo(0L)
        } else {
            mc.seekToPreviousMediaItem()
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        mc.seekTo(positionMs.coerceAtLeast(0L))
        _uiState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun refreshSongsMetadata(allSongs: List<Song>) {
        if (currentQueue.isEmpty()) return
        val map = allSongs.associateBy { it.id }
        // Keep queue length/order aligned with ExoPlayer's MediaItems so indices never shift.
        currentQueue = currentQueue.map { old -> map[old.id] ?: old }
        val mc = controller ?: return
        syncStateFromPlayer(mc)
    }

    private fun syncStateFromPlayer(mc: MediaController) {
        val rawIdx = mc.currentMediaItemIndex
        val playingMediaId = mc.currentMediaItem?.mediaId?.toLongOrNull()
        val matchedById = if (playingMediaId != null) {
            currentQueue.firstOrNull { it.id == playingMediaId }
        } else null
        val currentSong = matchedById ?: currentQueue.getOrNull(rawIdx)
        val resolvedIndex = if (currentSong != null) {
            val found = currentQueue.indexOfFirst { it.id == currentSong.id }
            if (found >= 0) found else rawIdx
        } else -1
        val repeatUi = when (mc.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatModeUi.ALL
            Player.REPEAT_MODE_ONE -> RepeatModeUi.ONE
            else -> RepeatModeUi.OFF
        }
        _uiState.update {
            it.copy(
                currentSong = currentSong,
                queue = currentQueue,
                currentIndex = resolvedIndex,
                isPlaying = mc.isPlaying,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = mc.duration.takeIf { d -> d > 0L } ?: currentSong?.durationMs ?: 0L,
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = repeatUi
            )
        }
    }

    private fun accumulatePlayingTime() {
        val started = lastPlayResumeTimestamp ?: return
        val delta = (System.currentTimeMillis() - started).coerceAtLeast(0L)
        activeAccumulatedMs += delta
        lastPlayResumeTimestamp = null
    }

    private fun flushCurrentTrackStat() {
        accumulatePlayingTime()
        val song = activeTrackedSong
        val listened = activeAccumulatedMs
        activeAccumulatedMs = 0L
        if (song != null && listened >= 3_000L) {
            scope.launch(Dispatchers.IO) {
                repository.recordPlay(song, listened)
            }
        }
    }

    private fun Song.toMediaItem(): MediaItem {
        val artUri: Uri? = customArtPath?.let { path ->
            val f = File(path)
            if (f.exists()) Uri.fromFile(f) else albumArtUri
        } ?: albumArtUri

        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artUri)
            .build()

        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(contentUri)
            .setMediaMetadata(metadata)
            .build()
    }
}
