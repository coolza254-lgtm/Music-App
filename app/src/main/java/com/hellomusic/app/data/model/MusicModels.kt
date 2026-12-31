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
    val dateAddedSec: Long = 0L,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0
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
                mimeType.contains("aac", ignoreCase = true) -> "AAC"
                mimeType.contains("ogg", ignoreCase = true) -> "OGG"
                mimeType.contains("opus", ignoreCase = true) -> "OPUS"
                else -> "AUDIO"
            }
        }

    val isLossless: Boolean
        get() = formatLabel in setOf("FLAC", "WAV", "ALAC", "AIFF", "AIF", "DSD", "DSF", "APE", "WV") ||
            mimeType.contains("flac", ignoreCase = true) ||
            mimeType.contains("wav", ignoreCase = true) ||
            mimeType.contains("alac", ignoreCase = true) ||
            mimeType.contains("aiff", ignoreCase = true)

    val isHiRes: Boolean
        get() = (sampleRateHz >= 88_200 || bitDepth >= 24) && isLossless ||
            (isLossless && bitrateKbps >= 1_600)

    val sampleRateLabel: String
        get() {
            if (sampleRateHz <= 0) return ""
            val khz = sampleRateHz / 1000.0
            return if (sampleRateHz % 1000 == 0) {
                "${sampleRateHz / 1000} kHz"
            } else {
                String.format(java.util.Locale.US, "%.1f kHz", khz)
            }
        }

    val compactQualityLabel: String
        get() = buildString {
            append(formatLabel)
            if (bitrateKbps > 0) {
                append(" · ")
                append(bitrateKbps)
                append(" kbps")
            } else if (bitDepth > 0 && sampleRateHz > 0) {
                append(" · ")
                append("$bitDepth-bit/$sampleRateLabel")
            } else if (sampleRateHz > 0) {
                append(" · ")
                append(sampleRateLabel)
            }
        }

    val detailedQualityLabel: String
        get() {
            val parts = mutableListOf(formatLabel)
            if (bitDepth > 0) parts.add("$bitDepth-bit")
            if (sampleRateHz > 0) parts.add(sampleRateLabel)
            if (bitrateKbps > 0) parts.add("$bitrateKbps kbps")
            return parts.joinToString(" · ")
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
    data class Deleted(val count: Int = 1) : DeleteFileResult()
    data class RequiresPermission(
        val intentSender: IntentSender,
        val songIds: List<Long>
    ) : DeleteFileResult()
    data class Error(val message: String) : DeleteFileResult()
}
