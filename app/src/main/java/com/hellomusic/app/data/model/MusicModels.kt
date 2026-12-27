package com.hellomusic.app.data.model

import android.content.IntentSender
import android.net.Uri
import java.io.File

data class Song(
    val id: Long,
    val contentUri: Uri,
    val filePath: String,
    val displayName: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String = "",
    val genre: String = "",
    val year: String = "",
    val trackNumber: String = "",
    val durationMs: Long,
    val sizeBytes: Long,
    val folderPath: String,
    val folderName: String,
    val albumId: Long,
    val albumArtUri: Uri?,
    val customArtPath: String? = null,
    val customArtUpdatedAt: Long = 0L,
    val mimeType: String = "",
    val dateAddedSec: Long = 0L
) {
    val effectiveArtModel: Any?
        get() {
            val custom = customArtPath?.let { File(it) }
            return if (custom != null && custom.exists()) custom else albumArtUri
        }

    val formatLabel: String
        get() {
            val ext = displayName.substringAfterLast('.', "").uppercase()
            if (ext.isNotBlank() && ext.length <= 5) return ext
            return when {
                mimeType.contains("flac", ignoreCase = true) -> "FLAC"
                mimeType.contains("mpeg", ignoreCase = true) -> "MP3"
                mimeType.contains("wav", ignoreCase = true) -> "WAV"
                mimeType.contains("mp4", ignoreCase = true) -> "M4A"
                mimeType.contains("ogg", ignoreCase = true) -> "OGG"
                else -> "AUDIO"
            }
        }
}

data class Album(
    val id: Long,
    val name: String,
    val artist: String,
    val artModel: Any?,
    val songs: List<Song>
) {
    val songCount: Int get() = songs.size
}

data class Artist(
    val name: String,
    val albumCount: Int,
    val artModel: Any?,
    val songs: List<Song>
) {
    val songCount: Int get() = songs.size
}

data class MusicFolder(
    val path: String,
    val name: String,
    val songs: List<Song>
) {
    val songCount: Int get() = songs.size
}

data class PlaylistWithSongs(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val songs: List<Song>
) {
    val songCount: Int get() = songs.size
    val coverArtModel: Any? get() = songs.firstOrNull()?.effectiveArtModel
}

data class TopSongStat(
    val songId: Long,
    val title: String,
    val artist: String,
    val playCount: Int,
    val totalListeningMs: Long,
    val song: Song?
)

data class TopArtistStat(
    val artist: String,
    val playCount: Int,
    val totalListeningMs: Long,
    val artModel: Any?
)

data class RecentPlayItem(
    val historyId: Long,
    val songId: Long,
    val title: String,
    val artist: String,
    val playedAt: Long,
    val song: Song?
)

data class ListeningStatsSummary(
    val totalPlayCount: Int = 0,
    val totalListeningMs: Long = 0L,
    val uniqueSongsPlayed: Int = 0,
    val topSongs: List<TopSongStat> = emptyList(),
    val topArtists: List<TopArtistStat> = emptyList(),
    val recentPlays: List<RecentPlayItem> = emptyList()
)

data class TagEditRequest(
    val song: Song,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String = "",
    val genre: String = "",
    val year: String = "",
    val trackNumber: String = "",
    val newDisplayName: String? = null,
    val newCoverArtUri: Uri? = null,
    val removeCoverArt: Boolean = false
)

sealed class TagEditResult {
    data class Success(
        val fileTagsWritten: Boolean,
        val message: String
    ) : TagEditResult()

    data class RequiresPermission(
        val intentSender: IntentSender,
        val pendingRequest: TagEditRequest
    ) : TagEditResult()

    data class Error(val message: String) : TagEditResult()
}

sealed class DeleteFileResult {
    data object Deleted : DeleteFileResult()
    data class RequiresPermission(val intentSender: IntentSender, val songId: Long) : DeleteFileResult()
    data class Error(val message: String) : DeleteFileResult()
}
