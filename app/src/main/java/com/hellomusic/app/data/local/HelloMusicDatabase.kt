package com.hellomusic.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FavoriteEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        PlayHistoryEntity::class,
        TrackOverrideEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class HelloMusicDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun statsDao(): StatsDao
    abstract fun trackOverrideDao(): TrackOverrideDao

    companion object {
        @Volatile
        private var instance: HelloMusicDatabase? = null

        fun getInstance(context: Context): HelloMusicDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    HelloMusicDatabase::class.java,
                    "hello_music.db"
                ).build().also { instance = it }
            }
        }
    }
}
