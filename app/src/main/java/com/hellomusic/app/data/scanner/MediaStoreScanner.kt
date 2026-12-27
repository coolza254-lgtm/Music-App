package com.hellomusic.app.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.hellomusic.app.data.local.TrackOverrideEntity
import com.hellomusic.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class MediaStoreScanner(private val context: Context) {

    suspend fun scanSongs(overrides: Map<Long, TrackOverrideEntity>): List<Song> =
        withContext(Dispatchers.IO) {
            val songs = mutableListOf<Song>()
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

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
                add(MediaStore.Audio.Media.YEAR)
                add(MediaStore.Audio.Media.TRACK)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Audio.Media.RELATIVE_PATH)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    add(MediaStore.Audio.Media.ALBUM_ARTIST)
                    add(MediaStore.Audio.Media.GENRE)
                }
            }.toTypedArray()

            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 1000"
            val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

            try {
                context.contentResolver.query(
                    collection,
                    projection,
                    selection,
                    null,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                    val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                    val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                    val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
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
                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            id
                        )
                        val displayName = cursor.getString(displayNameCol) ?: "Unknown"
                        val rawTitle = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                            ?: displayName.substringBeforeLast('.')
                        val rawArtist = cursor.getString(artistCol)
                            ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                            ?: "Unknown Artist"
                        val rawAlbum = cursor.getString(albumCol)
                            ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                            ?: "Unknown Album"
                        val albumId = cursor.getLong(albumIdCol)
                        val durationMs = cursor.getLong(durationCol)
                        val sizeBytes = cursor.getLong(sizeCol)
                        val filePath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                        val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                        val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                        val dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
                        val rawYear = if (yearCol >= 0) {
                            cursor.getInt(yearCol).takeIf { it > 0 }?.toString().orEmpty()
                        } else ""
                        val rawTrack = if (trackCol >= 0) {
                            cursor.getInt(trackCol).takeIf { it > 0 }?.let { (it % 1000).toString() }.orEmpty()
                        } else ""
                        val rawAlbumArtist = if (albumArtistCol >= 0) {
                            cursor.getString(albumArtistCol).orEmpty()
                        } else ""
                        val rawGenre = if (genreCol >= 0) {
                            cursor.getString(genreCol).orEmpty()
                        } else ""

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
            } catch (_: SecurityException) {
                return@withContext emptyList()
            }

            songs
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
}
