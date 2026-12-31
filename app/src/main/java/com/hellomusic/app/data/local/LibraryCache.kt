package com.hellomusic.app.data.local

import android.content.Context
import android.net.Uri
import com.hellomusic.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class LibraryCache(context: Context) {

    private val cacheFile = File(context.filesDir, "library_cache.json")

    suspend fun load(): List<Song> = withContext(Dispatchers.IO) {
        if (!cacheFile.exists() || cacheFile.length() == 0L) return@withContext emptyList()
        runCatching {
            val raw = cacheFile.readText()
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val artStr = obj.optString("albumArtUri", "").takeIf { it.isNotBlank() }
                    add(
                        Song(
                            id = obj.getLong("id"),
                            contentUri = Uri.parse(obj.getString("contentUri")),
                            filePath = obj.optString("filePath", ""),
                            displayName = obj.optString("displayName", "Unknown"),
                            title = obj.optString("title", "Unknown"),
                            artist = obj.optString("artist", "Unknown Artist"),
                            album = obj.optString("album", "Unknown Album"),
                            albumArtist = obj.optString("albumArtist", ""),
                            genre = obj.optString("genre", ""),
                            year = obj.optString("year", ""),
                            trackNumber = obj.optString("trackNumber", ""),
                            durationMs = obj.optLong("durationMs", 0L),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            folderPath = obj.optString("folderPath", "Music"),
                            folderName = obj.optString("folderName", "Music"),
                            albumId = obj.optLong("albumId", 0L),
                            albumArtUri = artStr?.let(Uri::parse),
                            customArtPath = obj.optString("customArtPath", "").takeIf { it.isNotBlank() },
                            customArtUpdatedAt = obj.optLong("customArtUpdatedAt", 0L),
                            mimeType = obj.optString("mimeType", ""),
                            dateAddedSec = obj.optLong("dateAddedSec", 0L),
                            bitrateKbps = obj.optInt("bitrateKbps", 0),
                            sampleRateHz = obj.optInt("sampleRateHz", 0),
                            bitDepth = obj.optInt("bitDepth", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun save(songs: List<Song>) = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            for (song in songs) {
                arr.put(
                    JSONObject().apply {
                        put("id", song.id)
                        put("contentUri", song.contentUri.toString())
                        put("filePath", song.filePath)
                        put("displayName", song.displayName)
                        put("title", song.title)
                        put("artist", song.artist)
                        put("album", song.album)
                        put("albumArtist", song.albumArtist)
                        put("genre", song.genre)
                        put("year", song.year)
                        put("trackNumber", song.trackNumber)
                        put("durationMs", song.durationMs)
                        put("sizeBytes", song.sizeBytes)
                        put("folderPath", song.folderPath)
                        put("folderName", song.folderName)
                        put("albumId", song.albumId)
                        put("albumArtUri", song.albumArtUri?.toString().orEmpty())
                        put("customArtPath", song.customArtPath.orEmpty())
                        put("customArtUpdatedAt", song.customArtUpdatedAt)
                        put("mimeType", song.mimeType)
                        put("dateAddedSec", song.dateAddedSec)
                        put("bitrateKbps", song.bitrateKbps)
                        put("sampleRateHz", song.sampleRateHz)
                        put("bitDepth", song.bitDepth)
                    }
                )
            }
            cacheFile.writeText(arr.toString())
        }
    }
}
