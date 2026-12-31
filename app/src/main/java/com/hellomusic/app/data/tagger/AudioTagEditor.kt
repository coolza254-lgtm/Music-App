package com.hellomusic.app.data.tagger

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.hellomusic.app.data.local.TrackOverrideDao
import com.hellomusic.app.data.local.TrackOverrideEntity
import com.hellomusic.app.data.model.DeleteFileResult
import com.hellomusic.app.data.model.Song
import com.hellomusic.app.data.model.TagEditRequest
import com.hellomusic.app.data.model.TagEditResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.AndroidArtwork
import org.jaudiotagger.tag.reference.PictureTypes
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class DetailedTags(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val year: String,
    val trackNumber: String
)

class AudioTagEditor(
    private val context: Context,
    private val trackOverrideDao: TrackOverrideDao
) {
    private val coversDir: File by lazy {
        File(context.filesDir, "covers").apply { mkdirs() }
    }

    suspend fun readDetailedTags(song: Song): DetailedTags = withContext(Dispatchers.IO) {
        val ext = song.displayName.substringAfterLast('.', "mp3").lowercase()
        val tempFile = File(context.cacheDir, "read_${song.id}.$ext")
        try {
            context.contentResolver.openInputStream(song.contentUri)?.use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
            }
            val audioFile = AudioFileIO.read(tempFile)
            val tag = audioFile.tag
            DetailedTags(
                title = tag?.getFirst(FieldKey.TITLE)?.takeIf { it.isNotBlank() } ?: song.title,
                artist = tag?.getFirst(FieldKey.ARTIST)?.takeIf { it.isNotBlank() } ?: song.artist,
                album = tag?.getFirst(FieldKey.ALBUM)?.takeIf { it.isNotBlank() } ?: song.album,
                albumArtist = tag?.getFirst(FieldKey.ALBUM_ARTIST)?.takeIf { it.isNotBlank() } ?: song.albumArtist,
                genre = tag?.getFirst(FieldKey.GENRE)?.takeIf { it.isNotBlank() } ?: song.genre,
                year = tag?.getFirst(FieldKey.YEAR)?.takeIf { it.isNotBlank() } ?: song.year,
                trackNumber = tag?.getFirst(FieldKey.TRACK)?.takeIf { it.isNotBlank() } ?: song.trackNumber
            )
        } catch (_: Exception) {
            DetailedTags(
                title = song.title,
                artist = song.artist,
                album = song.album,
                albumArtist = song.albumArtist,
                genre = song.genre,
                year = song.year,
                trackNumber = song.trackNumber
            )
        } finally {
            tempFile.delete()
        }
    }

    suspend fun saveTags(request: TagEditRequest): TagEditResult = withContext(Dispatchers.IO) {
        val song = request.song
        val coverBytes = request.newCoverArtUri?.let { loadAndCompressCover(it) }
        val customCoverFile = File(coversDir, "song_${song.id}.jpg")

        val savedCoverPath: String? = when {
            request.removeCoverArt -> {
                customCoverFile.delete()
                null
            }
            coverBytes != null -> {
                FileOutputStream(customCoverFile).use { it.write(coverBytes) }
                customCoverFile.absolutePath
            }
            else -> song.customArtPath
        }

        // First attempt to write directly to the underlying audio file via ContentResolver + JAudioTagger
        val ext = song.displayName.substringAfterLast('.', "mp3").lowercase()
        val tempFile = File(context.cacheDir, "edit_${song.id}_${System.currentTimeMillis()}.$ext")
        var fileTagsWritten = false

        try {
            // Copy original audio file to tempFile and verify it is readable & non-empty
            context.contentResolver.openInputStream(song.contentUri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            } ?: return@withContext TagEditResult.Error("ไม่สามารถอ่านไฟล์เพลงได้")

            val originalSize = tempFile.length()
            if (originalSize <= 1024L) {
                return@withContext TagEditResult.Error("ไฟล์ต้นฉบับว่างเปล่าหรือไม่สมบูรณ์")
            }

            val canTagWithJAudioTagger = ext in setOf("mp3", "flac", "m4a", "mp4", "ogg", "wma", "aiff", "wav")
            if (canTagWithJAudioTagger) {
                try {
                    val audioFile = AudioFileIO.read(tempFile)
                    val tag = audioFile.tagOrCreateAndSetDefault

                    tag.setField(FieldKey.TITLE, request.title.trim())
                    tag.setField(FieldKey.ARTIST, request.artist.trim())
                    tag.setField(FieldKey.ALBUM, request.album.trim())
                    if (request.albumArtist.isNotBlank()) {
                        tag.setField(FieldKey.ALBUM_ARTIST, request.albumArtist.trim())
                    } else {
                        tag.deleteField(FieldKey.ALBUM_ARTIST)
                    }
                    if (request.genre.isNotBlank()) {
                        tag.setField(FieldKey.GENRE, request.genre.trim())
                    } else {
                        tag.deleteField(FieldKey.GENRE)
                    }
                    if (request.year.isNotBlank()) {
                        tag.setField(FieldKey.YEAR, request.year.trim())
                    } else {
                        tag.deleteField(FieldKey.YEAR)
                    }
                    if (request.trackNumber.isNotBlank()) {
                        tag.setField(FieldKey.TRACK, request.trackNumber.trim())
                    } else {
                        tag.deleteField(FieldKey.TRACK)
                    }

                    if (request.removeCoverArt) {
                        tag.deleteArtworkField()
                    } else if (coverBytes != null) {
                        val artwork = AndroidArtwork().apply {
                            binaryData = coverBytes
                            mimeType = "image/jpeg"
                            pictureType = PictureTypes.DEFAULT_ID
                            description = ""
                        }
                        tag.deleteArtworkField()
                        tag.setField(artwork)
                    }

                    audioFile.commit()

                    // Verify tempFile was NOT truncated or corrupted by JAudioTagger before writing back
                    val newSize = tempFile.length()
                    val isValidTemp = tempFile.exists() && newSize > 1024L && newSize >= (originalSize * 0.5).toLong()
                    if (!isValidTemp) {
                        fileTagsWritten = false
                    } else {
                        val outStream = runCatching {
                            context.contentResolver.openOutputStream(song.contentUri, "rwt")
                        }.getOrNull() ?: context.contentResolver.openOutputStream(song.contentUri, "wt")

                        if (outStream != null) {
                            outStream.use { out ->
                                tempFile.inputStream().use { input -> input.copyTo(out) }
                                out.flush()
                            }
                            fileTagsWritten = true
                        }
                    }
                } catch (sec: SecurityException) {
                    return@withContext handleSecurityException(sec, request)
                } catch (_: Exception) {
                    // Format might not support some tag frames — keep original file untouched & fallback to Room override
                    fileTagsWritten = false
                }
            }

            // Rename file if requested
            val requestedName = request.newDisplayName?.trim()
            if (!requestedName.isNullOrBlank() && requestedName != song.displayName) {
                val finalName = if (requestedName.contains('.')) {
                    requestedName
                } else {
                    "$requestedName.$ext"
                }
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, finalName)
                    }
                    context.contentResolver.update(song.contentUri, values, null, null)
                } catch (sec: SecurityException) {
                    return@withContext handleSecurityException(sec, request)
                }
            }

            // Save override in Room so UI updates immediately and consistently
            trackOverrideDao.upsertOverride(
                TrackOverrideEntity(
                    songId = song.id,
                    title = request.title.trim(),
                    artist = request.artist.trim(),
                    album = request.album.trim(),
                    albumArtist = request.albumArtist.trim(),
                    genre = request.genre.trim(),
                    year = request.year.trim(),
                    trackNumber = request.trackNumber.trim(),
                    customArtPath = savedCoverPath,
                    removeArt = request.removeCoverArt,
                    updatedAt = System.currentTimeMillis()
                )
            )

            // Ask Android MediaScanner to re-index the updated file
            if (song.filePath.isNotBlank()) {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(song.filePath),
                    null,
                    null
                )
            }

            val msg = if (fileTagsWritten) {
                "บันทึกแท็กและปกเพลงลงไฟล์เรียบร้อยแล้ว"
            } else {
                "บันทึกข้อมูลเพลงในแอพเรียบร้อยแล้ว"
            }
            TagEditResult.Success(fileTagsWritten = fileTagsWritten, message = msg)
        } catch (sec: SecurityException) {
            handleSecurityException(sec, request)
        } catch (e: Exception) {
            TagEditResult.Error("ไม่สามารถบันทึกการแก้ไขได้: ${e.localizedMessage ?: "เกิดข้อผิดพลาด"}")
        } finally {
            tempFile.delete()
        }
    }

    suspend fun deleteSongFile(song: Song): DeleteFileResult = deleteSongFiles(listOf(song))

    suspend fun deleteSongFiles(songs: List<Song>): DeleteFileResult = withContext(Dispatchers.IO) {
        if (songs.isEmpty()) return@withContext DeleteFileResult.Deleted(0)

        val safSongs = songs.filter { DocumentsContract.isDocumentUri(context, it.contentUri) }
        val mediaStoreSongs = songs.filterNot { DocumentsContract.isDocumentUri(context, it.contentUri) }

        var deletedSafCount = 0
        for (song in safSongs) {
            val ok = runCatching {
                DocumentsContract.deleteDocument(context.contentResolver, song.contentUri)
            }.getOrDefault(false)
            if (ok) {
                cleanupAfterExternalDelete(song.id)
                deletedSafCount++
            }
        }

        if (mediaStoreSongs.isEmpty()) {
            return@withContext if (deletedSafCount > 0) {
                DeleteFileResult.Deleted(deletedSafCount)
            } else {
                DeleteFileResult.Error("ไม่สามารถลบไฟล์เพลงที่เลือกได้")
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pendingIntent = MediaStore.createDeleteRequest(
                    context.contentResolver,
                    mediaStoreSongs.map { it.contentUri }
                )
                return@withContext DeleteFileResult.RequiresPermission(
                    intentSender = pendingIntent.intentSender,
                    songIds = mediaStoreSongs.map { it.id }
                )
            }

            var deletedMediaCount = 0
            for (song in mediaStoreSongs) {
                val deleted = context.contentResolver.delete(song.contentUri, null, null)
                if (deleted > 0) {
                    cleanupAfterExternalDelete(song.id)
                    deletedMediaCount++
                }
            }
            val totalDeleted = deletedSafCount + deletedMediaCount
            if (totalDeleted > 0) {
                DeleteFileResult.Deleted(totalDeleted)
            } else {
                DeleteFileResult.Error("ไม่สามารถลบไฟล์เพลงได้")
            }
        } catch (sec: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                DeleteFileResult.RequiresPermission(
                    intentSender = sec.userAction.actionIntent.intentSender,
                    songIds = mediaStoreSongs.map { it.id }
                )
            } else {
                DeleteFileResult.Error("ไม่มีสิทธิ์ลบไฟล์ที่เลือก")
            }
        } catch (e: Exception) {
            DeleteFileResult.Error("เกิดข้อผิดพลาดในการลบไฟล์: ${e.localizedMessage}")
        }
    }

    suspend fun cleanupAfterExternalDelete(songId: Long) = withContext(Dispatchers.IO) {
        trackOverrideDao.deleteOverride(songId)
        File(coversDir, "song_$songId.jpg").delete()
    }

    suspend fun cleanupAfterExternalDelete(songIds: List<Long>) = withContext(Dispatchers.IO) {
        for (id in songIds) {
            trackOverrideDao.deleteOverride(id)
            File(coversDir, "song_$id.jpg").delete()
        }
    }

    private fun handleSecurityException(
        sec: SecurityException,
        request: TagEditRequest
    ): TagEditResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pendingIntent = MediaStore.createWriteRequest(
                context.contentResolver,
                listOf(request.song.contentUri)
            )
            return TagEditResult.RequiresPermission(
                intentSender = pendingIntent.intentSender,
                pendingRequest = request
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
            return TagEditResult.RequiresPermission(
                intentSender = sec.userAction.actionIntent.intentSender,
                pendingRequest = request
            )
        }
        return TagEditResult.Error("ไม่มีสิทธิ์แก้ไขไฟล์เพลงนี้")
    }

    private fun loadAndCompressCover(uri: Uri): ByteArray? {
        return try {
            val original = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return null

            val maxDim = 1000
            val scaled = if (original.width > maxDim || original.height > maxDim) {
                val ratio = minOf(
                    maxDim.toFloat() / original.width,
                    maxDim.toFloat() / original.height
                )
                val targetW = (original.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (original.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(original, targetW, targetH, true).also {
                    if (it != original) original.recycle()
                }
            } else {
                original
            }

            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, baos)
            scaled.recycle()
            baos.toByteArray()
        } catch (_: Exception) {
            null
        }
    }
}
