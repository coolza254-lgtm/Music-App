package com.hellomusic.app.data.repository

import com.hellomusic.app.data.local.FavoriteEntity
import com.hellomusic.app.data.local.HelloMusicDatabase
import com.hellomusic.app.data.local.LibraryCache
import com.hellomusic.app.data.local.PlayHistoryEntity
import com.hellomusic.app.data.local.PlaylistEntity
import com.hellomusic.app.data.local.PlaylistSongEntity
import com.hellomusic.app.data.model.Album
import com.hellomusic.app.data.model.Artist
import com.hellomusic.app.data.model.DeleteFileResult
import com.hellomusic.app.data.model.ListeningStatsSummary
import com.hellomusic.app.data.model.MusicFolder
import com.hellomusic.app.data.model.PlaylistWithSongs
import com.hellomusic.app.data.model.RecentPlayItem
import com.hellomusic.app.data.model.Song
import com.hellomusic.app.data.model.TagEditRequest
import com.hellomusic.app.data.model.TagEditResult
import com.hellomusic.app.data.model.TopArtistStat
import com.hellomusic.app.data.model.TopSongStat
import com.hellomusic.app.data.scanner.AudioQualityInspector
import com.hellomusic.app.data.scanner.MediaStoreScanner
import com.hellomusic.app.data.tagger.AudioTagEditor
import com.hellomusic.app.data.tagger.DetailedTags
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class MusicRepository(
    private val scanner: MediaStoreScanner,
    private val database: HelloMusicDatabase,
    private val tagEditor: AudioTagEditor,
    private val qualityInspector: AudioQualityInspector,
    private val libraryCache: LibraryCache
) {
    private val favoriteDao = database.favoriteDao()
    private val playlistDao = database.playlistDao()
    private val statsDao = database.statsDao()
    private val trackOverrideDao = database.trackOverrideDao()

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    val favoriteIds: Flow<Set<Long>> = favoriteDao.observeFavoriteIds().map { it.toSet() }

    val albums: Flow<List<Album>> = songs.map { list ->
        list.groupBy { it.albumId to it.album }
            .map { (key, tracks) ->
                val first = tracks.first()
                Album(
                    id = key.first,
                    name = key.second,
                    artist = first.albumArtist.ifBlank { first.artist },
                    artModel = tracks.firstNotNullOfOrNull { it.effectiveArtModel },
                    songs = tracks.sortedBy { it.trackNumber.toIntOrNull() ?: Int.MAX_VALUE }
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    val artists: Flow<List<Artist>> = songs.map { list ->
        list.groupBy { it.artist }
            .map { (artistName, tracks) ->
                Artist(
                    name = artistName,
                    albumCount = tracks.map { it.album }.distinct().size,
                    artModel = tracks.firstNotNullOfOrNull { it.effectiveArtModel },
                    songs = tracks.sortedBy { it.title.lowercase() }
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    val folders: Flow<List<MusicFolder>> = songs.map { list ->
        list.groupBy { it.folderPath }
            .map { (path, tracks) ->
                MusicFolder(
                    path = path,
                    name = tracks.first().folderName,
                    songs = tracks.sortedBy { it.title.lowercase() }
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    val playlists: Flow<List<PlaylistWithSongs>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllPlaylistSongs(),
        songs
    ) { playlistEntities, songRefs, allSongs ->
        val songMap = allSongs.associateBy { it.id }
        val refsByPlaylist = songRefs.groupBy { it.playlistId }
        playlistEntities.map { pl ->
            val tracks = refsByPlaylist[pl.id].orEmpty().mapNotNull { songMap[it.songId] }
            PlaylistWithSongs(
                id = pl.id,
                name = pl.name,
                createdAt = pl.createdAt,
                songs = tracks
            )
        }
    }

    val listeningStats: Flow<ListeningStatsSummary> = combine(
        statsDao.observeTotalPlayCount(),
        statsDao.observeTotalListeningMs(),
        statsDao.observeUniqueSongsCount(),
        statsDao.observeTopSongs(),
        statsDao.observeTopArtists(),
        statsDao.observeRecentPlays(),
        songs
    ) { values ->
        val totalPlays = values[0] as Int
        val totalMs = values[1] as Long
        val uniqueCount = values[2] as Int
        @Suppress("UNCHECKED_CAST")
        val topSongsRaw = values[3] as List<com.hellomusic.app.data.local.SongStatProjection>
        @Suppress("UNCHECKED_CAST")
        val topArtistsRaw = values[4] as List<com.hellomusic.app.data.local.ArtistStatProjection>
        @Suppress("UNCHECKED_CAST")
        val recentRaw = values[5] as List<PlayHistoryEntity>
        @Suppress("UNCHECKED_CAST")
        val allSongs = values[6] as List<Song>

        val songMap = allSongs.associateBy { it.id }
        val artistArtMap = allSongs.groupBy { it.artist }
            .mapValues { (_, list) -> list.firstNotNullOfOrNull { it.effectiveArtModel } }

        ListeningStatsSummary(
            totalPlayCount = totalPlays,
            totalListeningMs = totalMs,
            uniqueSongsPlayed = uniqueCount,
            topSongs = topSongsRaw.map {
                val matched = songMap[it.songId]
                TopSongStat(
                    songId = it.songId,
                    title = matched?.title ?: it.songTitle,
                    artist = matched?.artist ?: it.songArtist,
                    playCount = it.playCount,
                    totalListeningMs = it.totalListeningMs,
                    song = matched
                )
            },
            topArtists = topArtistsRaw.map {
                TopArtistStat(
                    artist = it.songArtist,
                    playCount = it.playCount,
                    totalListeningMs = it.totalListeningMs,
                    artModel = artistArtMap[it.songArtist]
                )
            },
            recentPlays = recentRaw.map {
                val matched = songMap[it.songId]
                RecentPlayItem(
                    historyId = it.id,
                    songId = it.songId,
                    title = matched?.title ?: it.songTitle,
                    artist = matched?.artist ?: it.songArtist,
                    playedAt = it.playedAt,
                    song = matched
                )
            }
        )
    }

    suspend fun loadCachedLibrary(): Boolean {
        val cached = libraryCache.load()
        if (cached.isNotEmpty()) {
            _songs.value = cached
            return true
        }
        return false
    }

    suspend fun refreshLibrary(triggerMediaRescan: Boolean = false): String? {
        if (triggerMediaRescan) {
            scanner.triggerPublicMediaScan()
        }
        val overrides = trackOverrideDao.getAllOverrides().associateBy { it.songId }
        val result = scanner.scanSongs(overrides)
        val mapped = result.songs.map { song ->
            if (song.bitrateKbps <= 0) {
                val fast = qualityInspector.estimateFast(song.sizeBytes, song.durationMs)
                song.copy(bitrateKbps = fast.bitrateKbps)
            } else song
        }
        _songs.value = mapped
        libraryCache.save(mapped)
        return result.errorMessage
    }

    suspend fun enrichAudioQuality() {
        val current = _songs.value
        if (current.isEmpty()) return
        val updated = current.toMutableList()
        var changed = false
        var anyUpdated = false
        for (i in current.indices) {
            val song = current[i]
            val info = qualityInspector.inspect(song)
            val newBitrate = if (info.bitrateKbps > 0) info.bitrateKbps else song.bitrateKbps
            val newSampleRate = if (info.sampleRateHz > 0) info.sampleRateHz else song.sampleRateHz
            val newBitDepth = if (info.bitDepth > 0) info.bitDepth else song.bitDepth
            if (newBitrate != song.bitrateKbps ||
                newSampleRate != song.sampleRateHz ||
                newBitDepth != song.bitDepth
            ) {
                updated[i] = song.copy(
                    bitrateKbps = newBitrate,
                    sampleRateHz = newSampleRate,
                    bitDepth = newBitDepth
                )
                changed = true
                anyUpdated = true
            }
            // Emit progressively for snappy UX on large libraries
            if (changed && (i % 12 == 11 || i == current.lastIndex)) {
                _songs.value = updated.toList()
                changed = false
            }
        }
        if (anyUpdated) {
            libraryCache.save(_songs.value)
        }
    }

    fun getSavedFolderCount(): Int = scanner.getSavedFolderUris().size

    suspend fun addCustomFolder(uri: android.net.Uri): Int {
        scanner.addCustomFolderUri(uri)
        refreshLibrary(triggerMediaRescan = false)
        return _songs.value.size
    }

    suspend fun toggleFavorite(songId: Long) {
        if (favoriteDao.isFavorite(songId)) {
            favoriteDao.removeFavorite(songId)
        } else {
            favoriteDao.addFavorite(FavoriteEntity(songId))
        }
    }

    suspend fun createPlaylist(name: String): Long {
        return playlistDao.createPlaylist(PlaylistEntity(name = name.trim()))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        playlistDao.renamePlaylist(playlistId, newName.trim())
    }

    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long) {
        val pos = playlistDao.nextPosition(playlistId)
        playlistDao.addSongToPlaylist(
            PlaylistSongEntity(
                playlistId = playlistId,
                songId = songId,
                position = pos
            )
        )
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        playlistDao.removeSongFromPlaylist(playlistId, songId)
    }

    suspend fun recordPlay(song: Song, durationListenedMs: Long) {
        if (durationListenedMs < 3_000L) return
        statsDao.recordPlay(
            PlayHistoryEntity(
                songId = song.id,
                songTitle = song.title,
                songArtist = song.artist,
                durationListenedMs = durationListenedMs
            )
        )
    }

    suspend fun clearListeningStats() {
        statsDao.clearHistory()
    }

    suspend fun readDetailedTags(song: Song): DetailedTags {
        return tagEditor.readDetailedTags(song)
    }

    suspend fun saveTags(request: TagEditRequest): TagEditResult {
        val result = tagEditor.saveTags(request)
        if (result is TagEditResult.Success) {
            refreshLibrary()
        }
        return result
    }

    suspend fun deleteSongFile(song: Song): DeleteFileResult = deleteSongFiles(listOf(song))

    suspend fun deleteSongFiles(songs: List<Song>): DeleteFileResult {
        val result = tagEditor.deleteSongFiles(songs)
        if (result is DeleteFileResult.Deleted) {
            for (song in songs) {
                favoriteDao.removeFavorite(song.id)
                playlistDao.removeSongEverywhere(song.id)
            }
            refreshLibrary()
        }
        return result
    }

    suspend fun onExternalDeleteConfirmed(songIds: List<Long>) {
        tagEditor.cleanupAfterExternalDelete(songIds)
        for (songId in songIds) {
            favoriteDao.removeFavorite(songId)
            playlistDao.removeSongEverywhere(songId)
        }
        refreshLibrary()
    }
}
