package com.hellomusic.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
    @Query("SELECT songId FROM favorites ORDER BY addedAt DESC")
    fun observeFavoriteIds(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun removeFavorite(songId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songId = :songId)")
    suspend fun isFavorite(songId: Long): Boolean
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_songs ORDER BY position ASC, addedAt ASC")
    fun observeAllPlaylistSongs(): Flow<List<PlaylistSongEntity>>

    @Insert
    suspend fun createPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addSongToPlaylist(entry: PlaylistSongEntity)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long)

    @Query("DELETE FROM playlist_songs WHERE songId = :songId")
    suspend fun removeSongEverywhere(songId: Long)
}

data class SongStatProjection(
    val songId: Long,
    val songTitle: String,
    val songArtist: String,
    val playCount: Int,
    val totalListeningMs: Long
)

data class ArtistStatProjection(
    val songArtist: String,
    val playCount: Int,
    val totalListeningMs: Long
)

@Dao
interface StatsDao {
    @Insert
    suspend fun recordPlay(entry: PlayHistoryEntity)

    @Query("SELECT COUNT(*) FROM play_history")
    fun observeTotalPlayCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(durationListenedMs), 0) FROM play_history")
    fun observeTotalListeningMs(): Flow<Long>

    @Query("SELECT COUNT(DISTINCT songId) FROM play_history")
    fun observeUniqueSongsCount(): Flow<Int>

    @Query(
        """
        SELECT songId,
               MAX(songTitle) AS songTitle,
               MAX(songArtist) AS songArtist,
               COUNT(*) AS playCount,
               COALESCE(SUM(durationListenedMs), 0) AS totalListeningMs
        FROM play_history
        GROUP BY songId
        ORDER BY playCount DESC, totalListeningMs DESC
        LIMIT 10
        """
    )
    fun observeTopSongs(): Flow<List<SongStatProjection>>

    @Query(
        """
        SELECT songArtist,
               COUNT(*) AS playCount,
               COALESCE(SUM(durationListenedMs), 0) AS totalListeningMs
        FROM play_history
        WHERE songArtist != ''
        GROUP BY songArtist
        ORDER BY playCount DESC, totalListeningMs DESC
        LIMIT 8
        """
    )
    fun observeTopArtists(): Flow<List<ArtistStatProjection>>

    @Query("SELECT * FROM play_history ORDER BY playedAt DESC LIMIT 20")
    fun observeRecentPlays(): Flow<List<PlayHistoryEntity>>

    @Query("DELETE FROM play_history")
    suspend fun clearHistory()
}

@Dao
interface TrackOverrideDao {
    @Query("SELECT * FROM track_overrides")
    suspend fun getAllOverrides(): List<TrackOverrideEntity>

    @Query("SELECT * FROM track_overrides WHERE songId = :songId")
    suspend fun getOverride(songId: Long): TrackOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOverride(entity: TrackOverrideEntity)

    @Query("DELETE FROM track_overrides WHERE songId = :songId")
    suspend fun deleteOverride(songId: Long)
}
