package com.hellomusic.app.data.scanner

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.hellomusic.app.data.local.TrackOverrideEntity
import com.hellomusic.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

data class ScanResult(
    val songs: List<Song>,
    val mediaStoreCount: Int,
    val customFolderCount: Int,
    val errorMessage: String? = null
)

class MediaStoreScanner(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences("hello_music_folders", Context.MODE_PRIVATE)
    }

    private val audioExtensions = setOf(
        "mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "wma", "aiff", "alac", "m4b", "webm", "amr", "mpga"
    )

    fun getSavedFolderUris(): Set<String> {
        return prefs.getStringSet(KEY_CUSTOM_FOLDERS, emptySet())?.toSet().orEmpty()
    }

    fun addCustomFolderUri(uri: Uri) {
        val current = getSavedFolderUris().toMutableSet()
        current.add(uri.toString())
        prefs.edit().putStringSet(KEY_CUSTOM_FOLDERS, current).apply()
    }

    fun removeCustomFolderUri(uriString: String) {
        val current = getSavedFolderUris().toMutableSet()
        current.remove(uriString)
        prefs.edit().putStringSet(KEY_CUSTOM_FOLDERS, current).apply()
    }

    suspend fun triggerPublicMediaScan() = withContext(Dispatchers.IO) {
        try {
            val roots = listOfNotNull(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PODCASTS),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_AUDIOBOOKS),
                runCatching { File(Environment.getExternalStorageDirectory(), "Audio") }.getOrNull(),
                runCatching { File(Environment.getExternalStorageDirectory(), "Songs") }.getOrNull()
            ).filter { it.exists() && it.isDirectory }

            val paths = mutableListOf<String>()
            roots.forEach { root ->
                collectAudioPaths(root, maxDepth = 4, maxFiles = 300, out = paths)
            }
            if (paths.isNotEmpty()) {
                MediaScannerConnection.scanFile(
                    context,
                    paths.toTypedArray(),
                    null,
                    null
                )
            }
        } catch (_: Exception) {
            // Best-effort index refresh
        }
    }

    private fun collectAudioPaths(dir: File, maxDepth: Int, maxFiles: Int, out: MutableList<String>) {
        if (maxDepth < 0 || out.size >= maxFiles) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (out.size >= maxFiles) break
            if (child.isDirectory && !child.name.startsWith(".")) {
                collectAudioPaths(child, maxDepth - 1, maxFiles, out)
            } else if (child.isFile) {
                val ext = child.extension.lowercase()
                if (ext in audioExtensions) {
                    out.add(child.absolutePath)
                }
            }
        }
    }

    suspend fun scanSongs(overrides: Map<Long, TrackOverrideEntity>): ScanResult =
        withContext(Dispatchers.IO) {
            val mediaStoreSongs = mutableListOf<Song>()
            var scanError: String? = null

            val candidateCollections = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL))
                }
                add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
            }.distinct()

            for (collection in candidateCollections) {
                val result = queryMediaStore(collection, overrides, includeOptionalColumns = true)
                if (result.isSuccess) {
                    mediaStoreSongs.addAll(result.getOrDefault(emptyList()))
                    if (mediaStoreSongs.isNotEmpty()) break
                } else {
                    val fallback = queryMediaStore(collection, overrides, includeOptionalColumns = false)
                    if (fallback.isSuccess) {
                        mediaStoreSongs.addAll(fallback.getOrDefault(emptyList()))
                        if (mediaStoreSongs.isNotEmpty()) break
                    } else {
                        scanError = fallback.exceptionOrNull()?.localizedMessage
                    }
                }
            }

            // Also query MediaStore.Downloads (API 29+) for files downloaded from Gemini/Chrome
            val downloadSongs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                queryDownloadsAudio(overrides).getOrDefault(emptyList())
            } else {
                emptyList()
            }

            // Also scan user-selected SAF folders (handles .nomedia, Download, SD Card, custom ROMs)
            val customSongs = scanCustomFolders(overrides)

            // Deduplicate by displayName + sizeBytes (fallback to contentUri) so songs aren't duplicated
            val merged = LinkedHashMap<String, Song>()
            for (song in mediaStoreSongs + downloadSongs + customSongs) {
                val key = if (song.sizeBytes > 0L) {
                    "${song.displayName.lowercase()}_${song.sizeBytes}"
                } else {
                    song.contentUri.toString()
                }
                if (!merged.containsKey(key)) {
                    merged[key] = song
                }
            }

            val finalSongs = merged.values.sortedBy { it.title.lowercase() }
            ScanResult(
                songs = finalSongs,
                mediaStoreCount = mediaStoreSongs.size + downloadSongs.size,
                customFolderCount = customSongs.size,
                errorMessage = if (finalSongs.isEmpty()) scanError else null
            )
        }

    private fun queryDownloadsAudio(overrides: Map<Long, TrackOverrideEntity>): Result<List<Song>> =
        runCatching {
            val songs = mutableListOf<Song>()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@runCatching songs

            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL)
            val projection = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.DISPLAY_NAME,
                MediaStore.Downloads.MIME_TYPE,
                MediaStore.Downloads.SIZE,
                MediaStore.Downloads.RELATIVE_PATH,
                MediaStore.Downloads.DATE_ADDED
            )

            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Downloads.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Downloads._ID)
                if (idCol < 0) return@use
                val nameCol = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.Downloads.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.Downloads.SIZE)
                val relPathCol = cursor.getColumnIndex(MediaStore.Downloads.RELATIVE_PATH)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Downloads.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.safeString(nameCol).orEmpty()
                    if (displayName.isBlank()) continue
                    val mimeType = cursor.safeString(mimeCol).orEmpty()
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val isAudioExt = ext in audioExtensions
                    val isAudioMime = mimeType.startsWith("audio/", ignoreCase = true)
                    val isAudioOnlyMp4 = ext == "mp4" && isAudioOnlyMedia(contentUri)
                    if (!isAudioExt && !isAudioMime && !isAudioOnlyMp4) continue
                    val sizeBytes = cursor.safeLong(sizeCol)
                    val relPath = cursor.safeString(relPathCol).orEmpty().ifBlank { "Download/" }
                    val dateAdded = cursor.safeLong(dateAddedCol)
                    val syntheticId = 2_000_000_000_000L + id
                    val override = overrides[syntheticId]
                    val meta = extractMetadataLight(contentUri)
                    val fallbackTitle = displayName.substringBeforeLast('.')
                    val (folderPath, folderName) = resolveFolder("", relPath)

                    songs.add(
                        Song(
                            id = syntheticId,
                            contentUri = contentUri,
                            filePath = "",
                            displayName = displayName,
                            title = override?.title?.takeIf { it.isNotBlank() }
                                ?: meta.title.ifBlank { fallbackTitle },
                            artist = override?.artist?.takeIf { it.isNotBlank() }
                                ?: meta.artist.ifBlank { "Unknown Artist" },
                            album = override?.album?.takeIf { it.isNotBlank() }
                                ?: meta.album.ifBlank { folderName },
                            albumArtist = override?.albumArtist ?: "",
                            genre = override?.genre ?: meta.genre,
                            year = override?.year ?: meta.year,
                            trackNumber = override?.trackNumber ?: meta.track,
                            durationMs = meta.durationMs,
                            sizeBytes = sizeBytes,
                            folderPath = folderPath,
                            folderName = folderName,
                            albumId = syntheticId,
                            albumArtUri = null,
                            customArtPath = if (override?.removeArt == true) null else override?.customArtPath,
                            customArtUpdatedAt = override?.updatedAt ?: 0L,
                            mimeType = mimeType.ifBlank { "audio/$ext" },
                            dateAddedSec = dateAdded
                        )
                    )
                }
            }
            songs
        }

    private fun queryMediaStore(
        collection: Uri,
        overrides: Map<Long, TrackOverrideEntity>,
        includeOptionalColumns: Boolean
    ): Result<List<Song>> = runCatching {
        val songs = mutableListOf<Song>()
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            if (includeOptionalColumns) {
                add(MediaStore.Audio.Media.IS_MUSIC)
                add(MediaStore.Audio.Media.IS_RINGTONE)
                add(MediaStore.Audio.Media.IS_ALARM)
                add(MediaStore.Audio.Media.IS_NOTIFICATION)
                add(MediaStore.Audio.Media.YEAR)
                add(MediaStore.Audio.Media.TRACK)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Audio.Media.RELATIVE_PATH)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    add(MediaStore.Audio.Media.ALBUM_ARTIST)
                    add(MediaStore.Audio.Media.GENRE)
                }
            }
        }.toTypedArray()

        // Query without overly restrictive IS_MUSIC / DURATION filters so downloaded files are never hidden
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
            if (idCol < 0) return@use

            val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
            val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val isMusicCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
            val isRingtoneCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_RINGTONE)
            val isAlarmCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_ALARM)
            val isNotifCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_NOTIFICATION)
            val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
            val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else -1
            val albumArtistCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
            } else -1
            val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else -1

            val artworkBaseUri = Uri.parse("content://media/external/audio/albumart")

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val displayName = cursor.safeString(displayNameCol).orEmpty().ifBlank { "Unknown" }
                val mimeType = cursor.safeString(mimeCol).orEmpty()
                val filePath = cursor.safeString(dataCol).orEmpty()
                val ext = displayName.substringAfterLast('.', "").lowercase()
                    .ifBlank { filePath.substringAfterLast('.', "").lowercase() }

                val isMusic = if (isMusicCol >= 0) cursor.safeInt(isMusicCol) != 0 else true
                val isRingtone = isRingtoneCol >= 0 && cursor.safeInt(isRingtoneCol) != 0
                val isAlarm = isAlarmCol >= 0 && cursor.safeInt(isAlarmCol) != 0
                val isNotif = isNotifCol >= 0 && cursor.safeInt(isNotifCol) != 0
                val durationMs = cursor.safeLong(durationCol)

                // Skip system ringtones/notifications/alarms unless explicitly marked as music
                if (!isMusic && (isRingtone || isAlarm || isNotif)) continue

                // Skip known tiny sound effects (only when MediaStore actually reports a duration > 0)
                if (durationMs in 1L..999L) continue

                // Skip obvious non-audio entries if both extension and mimeType aren't audio
                val looksLikeAudio = ext in audioExtensions ||
                    mimeType.startsWith("audio/", ignoreCase = true) ||
                    mimeType.contains("ogg", ignoreCase = true) ||
                    isMusic
                if (!looksLikeAudio) continue

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                )
                val rawTitle = cursor.safeString(titleCol)?.takeIf { it.isNotBlank() }
                    ?: displayName.substringBeforeLast('.')
                val rawArtist = cursor.safeString(artistCol)
                    ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    ?: "Unknown Artist"
                val rawAlbum = cursor.safeString(albumCol)
                    ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    ?: "Unknown Album"
                val albumId = cursor.safeLong(albumIdCol)
                val sizeBytes = cursor.safeLong(sizeCol)
                val relPath = cursor.safeString(relPathCol).orEmpty()
                val dateAdded = cursor.safeLong(dateAddedCol)
                val rawYear = if (yearCol >= 0) {
                    cursor.safeInt(yearCol).takeIf { it > 0 }?.toString().orEmpty()
                } else ""
                val rawTrack = if (trackCol >= 0) {
                    cursor.safeInt(trackCol).takeIf { it > 0 }?.let { (it % 1000).toString() }.orEmpty()
                } else ""
                val rawAlbumArtist = cursor.safeString(albumArtistCol).orEmpty()
                val rawGenre = cursor.safeString(genreCol).orEmpty()

                val (folderPath, folderName) = resolveFolder(filePath, relPath)
                val override = overrides[id]

                val albumArtUri = if (override?.removeArt == true) {
                    null
                } else if (albumId > 0L) {
                    ContentUris.withAppendedId(artworkBaseUri, albumId)
                } else {
                    null
                }

                songs.add(
                    Song(
                        id = id,
                        contentUri = contentUri,
                        filePath = filePath,
                        displayName = displayName,
                        title = override?.title?.takeIf { it.isNotBlank() } ?: rawTitle,
                        artist = override?.artist?.takeIf { it.isNotBlank() } ?: rawArtist,
                        album = override?.album?.takeIf { it.isNotBlank() } ?: rawAlbum,
                        albumArtist = override?.albumArtist ?: rawAlbumArtist,
                        genre = override?.genre ?: rawGenre,
                        year = override?.year ?: rawYear,
                        trackNumber = override?.trackNumber ?: rawTrack,
                        durationMs = durationMs,
                        sizeBytes = sizeBytes,
                        folderPath = folderPath,
                        folderName = folderName,
                        albumId = albumId,
                        albumArtUri = albumArtUri,
                        customArtPath = if (override?.removeArt == true) null else override?.customArtPath,
                        customArtUpdatedAt = override?.updatedAt ?: 0L,
                        mimeType = mimeType,
                        dateAddedSec = dateAdded
                    )
                )
            }
        }
        songs
    }

    private fun scanCustomFolders(overrides: Map<Long, TrackOverrideEntity>): List<Song> {
        val result = mutableListOf<Song>()
        val saved = getSavedFolderUris()
        for (uriStr in saved) {
            try {
                val treeUri = Uri.parse(uriStr)
                val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val folderName = rootDocId.substringAfterLast('/').substringAfterLast(':').ifBlank { "โฟลเดอร์ที่เลือก" }
                walkSafDirectory(
                    treeUri = treeUri,
                    parentDocId = rootDocId,
                    folderLabel = folderName,
                    folderPath = rootDocId,
                    depth = 0,
                    overrides = overrides,
                    out = result
                )
            } catch (_: Exception) {
                // Permission may have been revoked; skip gracefully
            }
        }
        return result
    }

    private fun walkSafDirectory(
        treeUri: Uri,
        parentDocId: String,
        folderLabel: String,
        folderPath: String,
        depth: Int,
        overrides: Map<Long, TrackOverrideEntity>,
        out: MutableList<Song>
    ) {
        if (depth > 5 || out.size >= 1500) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

            while (cursor.moveToNext()) {
                val docId = cursor.safeString(idCol).orEmpty()
                if (docId.isBlank()) continue
                val displayName = cursor.safeString(nameCol).orEmpty().ifBlank { "Unknown" }
                val mimeType = cursor.safeString(mimeCol).orEmpty()
                val sizeBytes = cursor.safeLong(sizeCol)

                if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (!displayName.startsWith(".")) {
                        walkSafDirectory(
                            treeUri = treeUri,
                            parentDocId = docId,
                            folderLabel = displayName,
                            folderPath = "$folderPath/$displayName",
                            depth = depth + 1,
                            overrides = overrides,
                            out = out
                        )
                    }
                    continue
                }

                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val ext = displayName.substringAfterLast('.', "").lowercase()
                val isAudio = ext in audioExtensions ||
                    mimeType.startsWith("audio/", ignoreCase = true) ||
                    (ext == "mp4" && isAudioOnlyMedia(docUri))
                if (!isAudio) continue

                // Create a stable positive ID in a high namespace so SAF songs won't collide with MediaStore IDs
                val syntheticId = 1_000_000_000_000L + abs(docUri.toString().hashCode().toLong())
                val override = overrides[syntheticId]

                val meta = extractMetadataLight(docUri)
                val fallbackTitle = displayName.substringBeforeLast('.')

                out.add(
                    Song(
                        id = syntheticId,
                        contentUri = docUri,
                        filePath = "",
                        displayName = displayName,
                        title = override?.title?.takeIf { it.isNotBlank() } ?: meta.title.ifBlank { fallbackTitle },
                        artist = override?.artist?.takeIf { it.isNotBlank() } ?: meta.artist.ifBlank { "Unknown Artist" },
                        album = override?.album?.takeIf { it.isNotBlank() } ?: meta.album.ifBlank { folderLabel },
                        albumArtist = override?.albumArtist ?: "",
                        genre = override?.genre ?: meta.genre,
                        year = override?.year ?: meta.year,
                        trackNumber = override?.trackNumber ?: meta.track,
                        durationMs = meta.durationMs,
                        sizeBytes = sizeBytes,
                        folderPath = folderPath,
                        folderName = folderLabel,
                        albumId = syntheticId,
                        albumArtUri = null,
                        customArtPath = if (override?.removeArt == true) null else override?.customArtPath,
                        customArtUpdatedAt = override?.updatedAt ?: 0L,
                        mimeType = mimeType.ifBlank { "audio/$ext" },
                        dateAddedSec = 0L
                    )
                )
            }
        }
    }

    private data class LightMeta(
        val title: String = "",
        val artist: String = "",
        val album: String = "",
        val genre: String = "",
        val year: String = "",
        val track: String = "",
        val durationMs: Long = 0L
    )

    private fun isAudioOnlyMedia(uri: Uri): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            hasAudio && !hasVideo
        } catch (_: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractMetadataLight(uri: Uri): LightMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            LightMeta(
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty(),
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty(),
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty(),
                genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty(),
                year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR).orEmpty(),
                track = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                    ?.substringBefore('/')?.orEmpty().orEmpty(),
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            )
        } catch (_: Exception) {
            LightMeta()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun android.database.Cursor.safeString(colIndex: Int): String? {
        return if (colIndex >= 0 && !isNull(colIndex)) getString(colIndex) else null
    }

    private fun android.database.Cursor.safeLong(colIndex: Int): Long {
        return if (colIndex >= 0 && !isNull(colIndex)) getLong(colIndex) else 0L
    }

    private fun android.database.Cursor.safeInt(colIndex: Int): Int {
        return if (colIndex >= 0 && !isNull(colIndex)) getInt(colIndex) else 0
    }

    private fun resolveFolder(filePath: String, relativePath: String): Pair<String, String> {
        val parentFromData = filePath.takeIf { it.isNotBlank() }?.let { File(it).parent }
        if (!parentFromData.isNullOrBlank()) {
            val name = File(parentFromData).name.ifBlank { "Internal Storage" }
            return parentFromData to name
        }
        val cleanedRel = relativePath.trimEnd('/')
        if (cleanedRel.isNotBlank()) {
            val name = cleanedRel.substringAfterLast('/').ifBlank { cleanedRel }
            return cleanedRel to name
        }
        return "Music" to "Music"
    }

    companion object {
        private const val KEY_CUSTOM_FOLDERS = "custom_folder_uris"
    }
}
