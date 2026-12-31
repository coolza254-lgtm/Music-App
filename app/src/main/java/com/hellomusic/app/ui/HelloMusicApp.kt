package com.hellomusic.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hellomusic.app.data.model.Song
import com.hellomusic.app.ui.components.AddToPlaylistSheet
import com.hellomusic.app.ui.components.AppUpdateDialog
import com.hellomusic.app.ui.components.CreatePlaylistDialog
import com.hellomusic.app.ui.components.DisplaySettingsSheet
import com.hellomusic.app.ui.components.EqualizerSheet
import com.hellomusic.app.ui.components.MiniPlayerBar
import com.hellomusic.app.ui.components.QueueSheet
import com.hellomusic.app.ui.components.SleepTimerSheet
import com.hellomusic.app.ui.components.TagEditorSheet
import com.hellomusic.app.ui.screens.CollectionDetailScreen
import com.hellomusic.app.ui.screens.LibraryScreen
import com.hellomusic.app.ui.screens.NowPlayingScreen
import com.hellomusic.app.ui.screens.PlaylistsScreen
import com.hellomusic.app.ui.screens.SongCollectionDetail
import com.hellomusic.app.ui.screens.StatsScreen
import com.hellomusic.app.ui.theme.EditorialColors
import com.hellomusic.app.ui.theme.rememberDynamicArtworkColors
import com.hellomusic.app.ui.viewmodel.HelloMusicViewModel

private enum class MainTab(val label: String) {
    LIBRARY("คลังเพลง"),
    PLAYLISTS("เพลย์ลิสต์"),
    STATS("สถิติ")
}

@Composable
fun HelloMusicApp(
    viewModel: HelloMusicViewModel,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onAssociateBluetoothDevice: () -> Unit,
    onPickMusicFolder: () -> Unit
) {
    val context = LocalContext.current
    val allSongs by viewModel.songs.collectAsStateWithLifecycle()
    val filteredSongs by viewModel.filteredSongs.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val showAudioQuality by viewModel.showAudioQuality.collectAsStateWithLifecycle()
    val showOutputMonitor by viewModel.showOutputMonitor.collectAsStateWithLifecycle()
    val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val outputMonitorState by viewModel.outputMonitorState.collectAsStateWithLifecycle()

    val resolvedOutputMonitor = remember(outputMonitorState, playbackState.currentSong) {
        outputMonitorState.resolveForSong(playbackState.currentSong)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    var currentTab by remember { mutableStateOf(MainTab.LIBRARY) }
    var activeDetail by remember { mutableStateOf<SongCollectionDetail?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var songForPlaylistPicker by remember { mutableStateOf<Song?>(null) }
    var songForTagEditor by remember { mutableStateOf<Song?>(null) }

    LaunchedEffect(showEqualizerSheet) {
        viewModel.setOutputMonitorSheetVisible(showEqualizerSheet)
    }

    // Keep detail view fresh when songs or playlists change
    val resolvedDetail = remember(activeDetail, allSongs, playlists, favoriteIds) {
        val detail = activeDetail ?: return@remember null
        when {
            detail.playlistId != null -> {
                val updated = playlists.find { it.id == detail.playlistId }
                if (updated != null) {
                    detail.copy(
                        title = updated.name,
                        subtitle = "${updated.songCount} เพลง",
                        artModel = updated.coverArtModel,
                        songs = updated.songs
                    )
                } else null
            }
            detail.title == "เพลงที่ถูกใจ" -> {
                val favs = allSongs.filter { it.id in favoriteIds }
                detail.copy(subtitle = "${favs.size} เพลง", songs = favs)
            }
            else -> {
                val map = allSongs.associateBy { it.id }
                val updatedSongs = detail.songs.mapNotNull { map[it.id] }
                detail.copy(songs = updatedSongs)
            }
        }
    }

    val dynamicColors = rememberDynamicArtworkColors(
        artModel = playbackState.currentSong?.effectiveArtModel,
        refreshKey = playbackState.currentSong?.customArtUpdatedAt ?: 0L
    )

    BackHandler(enabled = showNowPlaying || activeDetail != null) {
        when {
            showNowPlaying -> showNowPlaying = false
            activeDetail != null -> activeDetail = null
        }
    }

    val navItemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = EditorialColors.Terracotta,
        selectedTextColor = EditorialColors.Terracotta,
        indicatorColor = EditorialColors.TerracottaSoft,
        unselectedIconColor = EditorialColors.MutedGray,
        unselectedTextColor = EditorialColors.MutedGray
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = EditorialColors.Paper,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                Column {
                    if (playbackState.currentSong != null) {
                        MiniPlayerBar(
                            playbackState = playbackState,
                            dynamicColors = dynamicColors,
                            onOpenNowPlaying = { showNowPlaying = true },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSkipNext = viewModel::skipNext
                        )
                    }
                    HorizontalDivider(thickness = 0.8.dp, color = EditorialColors.Hairline)
                    NavigationBar(
                        containerColor = EditorialColors.NavSurface,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(
                            selected = currentTab == MainTab.LIBRARY,
                            onClick = {
                                currentTab = MainTab.LIBRARY
                                activeDetail = null
                            },
                            colors = navItemColors,
                            icon = { Icon(Icons.Rounded.LibraryMusic, null) },
                            label = { Text(MainTab.LIBRARY.label) }
                        )
                        NavigationBarItem(
                            selected = currentTab == MainTab.PLAYLISTS,
                            onClick = {
                                currentTab = MainTab.PLAYLISTS
                                activeDetail = null
                            },
                            colors = navItemColors,
                            icon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                            label = { Text(MainTab.PLAYLISTS.label) }
                        )
                        NavigationBarItem(
                            selected = currentTab == MainTab.STATS,
                            onClick = {
                                currentTab = MainTab.STATS
                                activeDetail = null
                            },
                            colors = navItemColors,
                            icon = { Icon(Icons.Rounded.BarChart, null) },
                            label = { Text(MainTab.STATS.label) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                if (resolvedDetail != null) {
                    CollectionDetailScreen(
                        detail = resolvedDetail,
                        favoriteIds = favoriteIds,
                        currentSongId = playbackState.currentSong?.id,
                        showAudioQuality = showAudioQuality,
                        onBack = { activeDetail = null },
                        onPlayQueue = viewModel::playQueue,
                        onPlayShuffled = viewModel::playShuffled,
                        onPlayNext = viewModel::playNext,
                        onAddToQueue = viewModel::addToQueue,
                        onAddToPlaylist = { songForPlaylistPicker = it },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onEditTags = { songForTagEditor = it },
                        onDeleteFile = { viewModel.deleteSongFile(it) },
                        onDeleteFiles = { viewModel.deleteSongFiles(it) },
                        onRemoveFromPlaylist = viewModel::removeSongFromPlaylist
                    )
                } else {
                    when (currentTab) {
                        MainTab.LIBRARY -> LibraryScreen(
                            hasPermission = hasAudioPermission,
                            isScanning = isScanning,
                            currentVersionName = viewModel.currentVersionName,
                            showAudioQuality = showAudioQuality,
                            songs = filteredSongs,
                            folders = folders,
                            albums = albums,
                            artists = artists,
                            favoriteIds = favoriteIds,
                            currentSongId = playbackState.currentSong?.id,
                            searchQuery = searchQuery,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onRequestPermission = onRequestAudioPermission,
                            onRefresh = { viewModel.refreshLibrary(triggerMediaRescan = true) },
                            onPickFolder = onPickMusicFolder,
                            onOpenSettings = { showSettingsSheet = true },
                            onPlayQueue = viewModel::playQueue,
                            onPlayShuffled = viewModel::playShuffled,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { songForPlaylistPicker = it },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onEditTags = { songForTagEditor = it },
                            onDeleteFile = { viewModel.deleteSongFile(it) },
                            onDeleteFiles = { viewModel.deleteSongFiles(it) },
                            onOpenDetail = { activeDetail = it }
                        )

                        MainTab.PLAYLISTS -> PlaylistsScreen(
                            favoriteSongs = allSongs.filter { it.id in favoriteIds },
                            playlists = playlists,
                            onCreatePlaylist = { showCreatePlaylist = true },
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onOpenDetail = { activeDetail = it }
                        )

                        MainTab.STATS -> StatsScreen(
                            stats = listeningStats,
                            onPlaySong = { song -> viewModel.playQueue(listOf(song), 0) },
                            onClearStats = viewModel::clearStats
                        )
                    }
                }
            }
        }

        // Full-screen Now Playing Overlay
        AnimatedVisibility(
            visible = showNowPlaying && playbackState.currentSong != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            val currentSong = playbackState.currentSong
            NowPlayingScreen(
                playbackState = playbackState,
                dynamicColors = dynamicColors,
                isFavorite = currentSong != null && currentSong.id in favoriteIds,
                showAudioQuality = showAudioQuality,
                showOutputMonitor = showOutputMonitor,
                outputMonitor = resolvedOutputMonitor,
                eqEnabled = equalizerState.enabled,
                onCollapse = { showNowPlaying = false },
                onTogglePlayPause = viewModel::togglePlayPause,
                onSkipNext = viewModel::skipNext,
                onSkipPrevious = viewModel::skipPrevious,
                onSeekTo = viewModel::seekTo,
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeat = viewModel::cycleRepeatMode,
                onToggleFavorite = { viewModel.toggleFavorite(it.id) },
                onToggleShowAudioQuality = viewModel::toggleShowAudioQuality,
                onToggleShowOutputMonitor = viewModel::toggleShowOutputMonitor,
                onOpenEqualizer = {
                    viewModel.refreshAudioDevice()
                    viewModel.refreshOutputMonitor()
                    showEqualizerSheet = true
                },
                onOpenSleepTimer = { showSleepTimer = true },
                onOpenQueue = { showQueue = true },
                onOpenAddToPlaylist = { songForPlaylistPicker = it },
                onOpenTagEditor = { songForTagEditor = it },
                onShareSong = { viewModel.shareSongToInstagram(context, it) }
            )
        }
    }

    // Bottom Sheets & Dialogs
    songForTagEditor?.let { song ->
        TagEditorSheet(
            song = song,
            loadDetailedTags = viewModel::loadDetailedTags,
            onDismiss = { songForTagEditor = null },
            onSave = { req ->
                viewModel.saveTags(req) {
                    songForTagEditor = null
                }
            },
            onRequestDelete = { target ->
                viewModel.deleteSongFile(target)
            }
        )
    }

    if (showSleepTimer) {
        SleepTimerSheet(
            sleepTimerState = playbackState.sleepTimer,
            onStartMinutes = viewModel::startSleepTimer,
            onStartEndOfTrack = viewModel::startSleepTimerEndOfTrack,
            onCancelTimer = viewModel::cancelSleepTimer,
            onDismiss = { showSleepTimer = false }
        )
    }

    if (showQueue) {
        QueueSheet(
            queue = playbackState.queue,
            currentIndex = playbackState.currentIndex,
            onSelectIndex = viewModel::skipToQueueIndex,
            onDismiss = { showQueue = false }
        )
    }

    if (showCreatePlaylist) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylist = false },
            onCreate = viewModel::createPlaylist
        )
    }

    songForPlaylistPicker?.let { song ->
        AddToPlaylistSheet(
            song = song,
            playlists = playlists,
            onSelectPlaylist = { pl ->
                viewModel.addSongToPlaylist(pl.id, pl.name, song)
            },
            onCreateNew = { showCreatePlaylist = true },
            onDismiss = { songForPlaylistPicker = null }
        )
    }

    if (showSettingsSheet) {
        val eqSummary = if (equalizerState.enabled) equalizerState.activePresetLabel else "ปิดอยู่"
        DisplaySettingsSheet(
            showAudioQuality = showAudioQuality,
            showOutputMonitor = showOutputMonitor,
            currentVersionName = viewModel.currentVersionName,
            connectedDeviceLabel = equalizerState.currentDevice.displayName,
            eqSummaryLabel = eqSummary,
            onToggleAudioQuality = viewModel::setShowAudioQuality,
            onToggleOutputMonitor = viewModel::setShowOutputMonitor,
            onOpenEqualizer = {
                viewModel.refreshAudioDevice()
                viewModel.refreshOutputMonitor()
                showEqualizerSheet = true
            },
            onOpenGalaxyWearable = viewModel::openGalaxyWearable,
            onPickFolder = onPickMusicFolder,
            onRefreshLibrary = { viewModel.refreshLibrary(triggerMediaRescan = true) },
            onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showEqualizerSheet) {
        EqualizerSheet(
            state = equalizerState,
            showOutputMonitor = showOutputMonitor,
            outputMonitor = resolvedOutputMonitor,
            onRequestBluetoothPermission = onRequestBluetoothPermission,
            onAssociateBluetoothDevice = onAssociateBluetoothDevice,
            onToggleEnabled = viewModel::setEqEnabled,
            onToggleAutoSwitch = viewModel::setEqAutoSwitch,
            onSelectPreset = viewModel::applyEqPreset,
            onBandLevelChange = viewModel::setEqBandLevel,
            onBassBoostChange = viewModel::setBassBoost,
            onReset = viewModel::resetEqForCurrentDevice,
            onOpenGalaxyWearable = viewModel::openGalaxyWearable,
            onDismiss = { showEqualizerSheet = false }
        )
    }

    AppUpdateDialog(
        state = updateState,
        canInstallPackages = viewModel::canInstallPackages,
        onCheckAgain = { viewModel.checkForUpdates(silent = false) },
        onDownload = viewModel::downloadUpdate,
        onInstall = viewModel::installUpdateApk,
        onOpenInstallSettings = {
            context.startActivity(viewModel.createUnknownSourcesSettingsIntent())
        },
        onDismiss = viewModel::dismissUpdateDialog
    )
}
