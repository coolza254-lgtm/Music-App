package com.hellomusic.app.ui.viewmodel

import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hellomusic.app.audio.AudioEffectManager
import com.hellomusic.app.audio.EqualizerUiState
import com.hellomusic.app.audio.OutputAudioMonitor
import com.hellomusic.app.audio.OutputMonitorUiState
import com.hellomusic.app.data.model.Album
import com.hellomusic.app.data.model.Artist
import com.hellomusic.app.data.model.DeleteFileResult
import com.hellomusic.app.data.model.ListeningStatsSummary
import com.hellomusic.app.data.model.MusicFolder
import com.hellomusic.app.data.model.PlaylistWithSongs
import com.hellomusic.app.data.model.Song
import com.hellomusic.app.data.model.TagEditRequest
import com.hellomusic.app.data.model.TagEditResult
import com.hellomusic.app.data.prefs.AppPreferences
import com.hellomusic.app.data.repository.MusicRepository
import com.hellomusic.app.data.tagger.DetailedTags
import com.hellomusic.app.playback.PlaybackController
import com.hellomusic.app.playback.PlaybackUiState
import com.hellomusic.app.updater.AppUpdater
import com.hellomusic.app.updater.ReleaseInfo
import com.hellomusic.app.updater.UpdateState
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingWritePermission(
    val intentSender: IntentSender,
    val request: TagEditRequest
)

data class PendingDeletePermission(
    val intentSender: IntentSender,
    val songIds: List<Long>
)

class HelloMusicViewModel(
    private val repository: MusicRepository,
    private val playbackController: PlaybackController,
    private val appUpdater: AppUpdater,
    private val appPreferences: AppPreferences,
    private val audioEffectManager: AudioEffectManager,
    private val outputAudioMonitor: OutputAudioMonitor
) : ViewModel() {

    val songs: StateFlow<List<Song>> = repository.songs
    val playbackState: StateFlow<PlaybackUiState> = playbackController.uiState
    val updateState: StateFlow<UpdateState> = appUpdater.state
    val currentVersionName: String = appUpdater.currentVersionName
    val showAudioQuality: StateFlow<Boolean> = appPreferences.showAudioQuality
    val showOutputMonitor: StateFlow<Boolean> = appPreferences.showOutputMonitor
    val equalizerState: StateFlow<EqualizerUiState> = audioEffectManager.uiState
    val outputMonitorState: StateFlow<OutputMonitorUiState> = outputAudioMonitor.uiState

    private var enrichJob: Job? = null

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _pendingWritePermission = MutableStateFlow<PendingWritePermission?>(null)
    val pendingWritePermission: StateFlow<PendingWritePermission?> = _pendingWritePermission.asStateFlow()

    private val _pendingDeletePermission = MutableStateFlow<PendingDeletePermission?>(null)
    val pendingDeletePermission: StateFlow<PendingDeletePermission?> = _pendingDeletePermission.asStateFlow()

    val filteredSongs: StateFlow<List<Song>> = combine(songs, searchQuery) { list, q ->
        val query = q.trim()
        if (query.isBlank()) list
        else list.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true) ||
                it.folderName.contains(query, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albums: StateFlow<List<Album>> = repository.albums
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists: StateFlow<List<Artist>> = repository.artists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val folders: StateFlow<List<MusicFolder>> = repository.folders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistWithSongs>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteIds: StateFlow<Set<Long>> = repository.favoriteIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val listeningStats: StateFlow<ListeningStatsSummary> = repository.listeningStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListeningStatsSummary())

    init {
        viewModelScope.launch {
            songs.collect { updated ->
                playbackController.refreshSongsMetadata(updated)
            }
        }
    }

    fun loadLibraryOnStartup() {
        viewModelScope.launch {
            val loadedFromCache = repository.loadCachedLibrary()
            if (!loadedFromCache) {
                refreshLibrary(triggerMediaRescan = true)
            }
        }
    }

    fun refreshLibrary(triggerMediaRescan: Boolean = false) {
        viewModelScope.launch {
            _isScanning.value = true
            val error = repository.refreshLibrary(triggerMediaRescan = triggerMediaRescan)
            _isScanning.value = false
            if (error != null) {
                _snackbarMessage.value = "สแกนเพลงไม่สำเร็จ: $error"
            } else if (triggerMediaRescan) {
                _snackbarMessage.value = "พบทั้งหมด ${songs.value.size} เพลง"
            }
            startQualityEnrichment()
        }
    }

    fun addCustomFolderUri(uri: android.net.Uri) {
        viewModelScope.launch {
            _isScanning.value = true
            val count = repository.addCustomFolder(uri)
            _isScanning.value = false
            _snackbarMessage.value = "เพิ่มโฟลเดอร์เพลงแล้ว • พบทั้งหมด $count เพลง"
            startQualityEnrichment()
        }
    }

    private fun startQualityEnrichment() {
        enrichJob?.cancel()
        enrichJob = viewModelScope.launch {
            repository.enrichAudioQuality()
        }
    }

    fun setShowAudioQuality(enabled: Boolean) {
        appPreferences.setShowAudioQuality(enabled)
    }

    fun toggleShowAudioQuality() {
        appPreferences.setShowAudioQuality(!showAudioQuality.value)
    }

    fun setShowOutputMonitor(enabled: Boolean) {
        appPreferences.setShowOutputMonitor(enabled)
        outputAudioMonitor.setMonitoringEnabled(enabled)
    }

    fun toggleShowOutputMonitor() {
        setShowOutputMonitor(!showOutputMonitor.value)
    }

    fun refreshOutputMonitor() {
        outputAudioMonitor.refreshNow()
    }

    fun setOutputMonitorSheetVisible(visible: Boolean) {
        outputAudioMonitor.setSheetVisible(visible)
    }

    fun requestCompanionAssociation(onIntentSender: (IntentSender) -> Unit) {
        outputAudioMonitor.requestCompanionAssociation(
            onIntentSender = onIntentSender,
            onCompleted = {
                _snackbarMessage.value = "เชื่อมโยงหูฟังเรียบร้อยแล้ว กำลังอ่าน Codec จริง..."
            },
            onMessage = { msg ->
                _snackbarMessage.value = msg
            }
        )
    }

    fun onCompanionAssociationResult(granted: Boolean) {
        outputAudioMonitor.refreshNow()
        if (granted) {
            _snackbarMessage.value = "เชื่อมโยงหูฟังเรียบร้อยแล้ว"
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    // Playback actions
    fun playQueue(list: List<Song>, startIndex: Int = 0) = playbackController.playQueue(list, startIndex)
    fun playShuffled(list: List<Song>) {
        if (list.isEmpty()) return
        val shuffled = list.shuffled()
        playbackController.playQueue(shuffled, 0)
    }
    fun playNext(song: Song) {
        playbackController.playNext(song)
        _snackbarMessage.value = "เพิ่ม \"${song.title}\" เป็นเพลงถัดไปแล้ว"
    }
    fun addToQueue(song: Song) {
        playbackController.addToQueue(song)
        _snackbarMessage.value = "เพิ่ม \"${song.title}\" เข้าคิวแล้ว"
    }
    fun skipToQueueIndex(index: Int) = playbackController.skipToQueueIndex(index)
    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun seekTo(ms: Long) = playbackController.seekTo(ms)
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()

    // Sleep Timer
    fun startSleepTimer(minutes: Int) {
        playbackController.sleepTimerManager.startCountdown(minutes)
        _snackbarMessage.value = "ตั้งเวลาปิดเพลงใน $minutes นาที"
    }
    fun startSleepTimerEndOfTrack() {
        playbackController.sleepTimerManager.startStopAfterCurrentTrack()
        _snackbarMessage.value = "จะหยุดเพลงเมื่อจบเพลงนี้"
    }
    fun cancelSleepTimer() {
        playbackController.sleepTimerManager.cancel()
        _snackbarMessage.value = "ยกเลิกตัวตั้งเวลาปิดเพลงแล้ว"
    }

    // Favorites & Playlists
    fun toggleFavorite(songId: Long) {
        viewModelScope.launch {
            repository.toggleFavorite(songId)
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name)
            _snackbarMessage.value = "สร้างเพลย์ลิสต์ \"$name\" แล้ว"
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, newName)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _snackbarMessage.value = "ลบเพลย์ลิสต์แล้ว"
        }
    }

    fun addSongToPlaylist(playlistId: Long, playlistName: String, song: Song) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, song.id)
            _snackbarMessage.value = "เพิ่ม \"${song.title}\" ลงใน $playlistName แล้ว"
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(playlistId, songId)
        }
    }

    fun clearStats() {
        viewModelScope.launch {
            repository.clearListeningStats()
            _snackbarMessage.value = "ล้างสถิติการฟังเรียบร้อยแล้ว"
        }
    }

    // Tag Editor & File Management
    suspend fun loadDetailedTags(song: Song): DetailedTags {
        return repository.readDetailedTags(song)
    }

    fun saveTags(request: TagEditRequest, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            when (val result = repository.saveTags(request)) {
                is TagEditResult.Success -> {
                    _snackbarMessage.value = result.message
                    onComplete()
                }
                is TagEditResult.RequiresPermission -> {
                    _pendingWritePermission.value = PendingWritePermission(
                        intentSender = result.intentSender,
                        request = result.pendingRequest
                    )
                }
                is TagEditResult.Error -> {
                    _snackbarMessage.value = result.message
                }
            }
        }
    }

    fun onWritePermissionResult(granted: Boolean) {
        val pending = _pendingWritePermission.value
        _pendingWritePermission.value = null
        if (granted && pending != null) {
            saveTags(pending.request)
        } else if (!granted) {
            _snackbarMessage.value = "ไม่ได้รับอนุญาตให้แก้ไขไฟล์เพลง"
        }
    }

    fun deleteSongFile(song: Song, onDeleted: () -> Unit = {}) {
        deleteSongFiles(listOf(song), onDeleted)
    }

    fun deleteSongFiles(songs: List<Song>, onDeleted: () -> Unit = {}) {
        if (songs.isEmpty()) return
        viewModelScope.launch {
            when (val result = repository.deleteSongFiles(songs)) {
                is DeleteFileResult.Deleted -> {
                    _snackbarMessage.value = if (songs.size == 1) {
                        "ลบไฟล์ \"${songs.first().title}\" แล้ว"
                    } else {
                        "ลบไฟล์เพลง ${result.count} รายการแล้ว"
                    }
                    onDeleted()
                }
                is DeleteFileResult.RequiresPermission -> {
                    _pendingDeletePermission.value = PendingDeletePermission(
                        intentSender = result.intentSender,
                        songIds = result.songIds
                    )
                }
                is DeleteFileResult.Error -> {
                    _snackbarMessage.value = result.message
                }
            }
        }
    }

    fun onDeletePermissionResult(granted: Boolean) {
        val pending = _pendingDeletePermission.value
        _pendingDeletePermission.value = null
        if (granted && pending != null) {
            viewModelScope.launch {
                repository.onExternalDeleteConfirmed(pending.songIds)
                _snackbarMessage.value = if (pending.songIds.size == 1) {
                    "ลบไฟล์เพลงเรียบร้อยแล้ว"
                } else {
                    "ลบไฟล์เพลง ${pending.songIds.size} รายการเรียบร้อยแล้ว"
                }
            }
        }
    }

    // In-App Updater
    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            appUpdater.checkForUpdate(silent = silent)
        }
    }

    fun downloadUpdate(release: ReleaseInfo) {
        viewModelScope.launch {
            appUpdater.downloadUpdate(release)
        }
    }

    fun canInstallPackages(): Boolean = appUpdater.canRequestPackageInstalls()

    fun installUpdateApk(apkFile: File) {
        val launched = appUpdater.installApk(apkFile)
        if (!launched) {
            _snackbarMessage.value = "ไม่สามารถเปิดหน้าติดตั้ง APK ได้"
        }
    }

    fun createUnknownSourcesSettingsIntent() = appUpdater.createUnknownSourcesSettingsIntent()

    fun dismissUpdateDialog() {
        appUpdater.dismiss()
    }

    // Equalizer & Earbuds Profile
    fun setEqEnabled(enabled: Boolean) = audioEffectManager.setEnabled(enabled)
    fun setEqAutoSwitch(autoSwitch: Boolean) = audioEffectManager.setAutoSwitchPerDevice(autoSwitch)
    fun applyEqPreset(presetId: String) = audioEffectManager.applyPreset(presetId)
    fun setEqBandLevel(bandIndex: Int, levelMb: Int) = audioEffectManager.setBandLevel(bandIndex, levelMb)
    fun setBassBoost(strength: Int) = audioEffectManager.setBassBoost(strength)
    fun resetEqForCurrentDevice() = audioEffectManager.resetCurrentDevice()
    fun refreshAudioDevice() = audioEffectManager.refreshDevice()
    fun openGalaxyWearable() {
        val opened = audioEffectManager.openGalaxyWearable()
        if (!opened) {
            _snackbarMessage.value = "ไม่พบแอพ Galaxy Wearable หรือหน้าตั้งค่า Bluetooth"
        }
    }

    fun shareSongToInstagram(context: android.content.Context, song: Song) {
        viewModelScope.launch {
            _snackbarMessage.value = "กำลังสร้างการ์ดเพลงสำหรับแชร์..."
            val result = com.hellomusic.app.share.InstagramStoryShareHelper.shareToInstagramStory(
                context = context,
                song = song,
                showAudioQuality = showAudioQuality.value
            )
            result.onFailure { err ->
                _snackbarMessage.value = "แชร์เพลงไม่สำเร็จ: ${err.localizedMessage ?: "เกิดข้อผิดพลาด"}"
            }
        }
    }

    class Factory(
        private val repository: MusicRepository,
        private val playbackController: PlaybackController,
        private val appUpdater: AppUpdater,
        private val appPreferences: AppPreferences,
        private val audioEffectManager: AudioEffectManager,
        private val outputAudioMonitor: OutputAudioMonitor
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HelloMusicViewModel(
                repository,
                playbackController,
                appUpdater,
                appPreferences,
                audioEffectManager,
                outputAudioMonitor
            ) as T
        }
    }
}
