package com.hellomusic.app

import android.app.Application
import com.hellomusic.app.audio.AudioDeviceMonitor
import com.hellomusic.app.audio.AudioEffectManager
import com.hellomusic.app.audio.OutputAudioMonitor
import com.hellomusic.app.data.local.HelloMusicDatabase
import com.hellomusic.app.data.local.LibraryCache
import com.hellomusic.app.data.prefs.AppPreferences
import com.hellomusic.app.data.repository.MusicRepository
import com.hellomusic.app.data.scanner.AudioQualityInspector
import com.hellomusic.app.data.scanner.MediaStoreScanner
import com.hellomusic.app.data.tagger.AudioTagEditor
import com.hellomusic.app.playback.PlaybackController
import com.hellomusic.app.updater.AppUpdater

class HelloMusicApplication : Application() {

    lateinit var repository: MusicRepository
        private set

    lateinit var playbackController: PlaybackController
        private set

    lateinit var appUpdater: AppUpdater
        private set

    lateinit var appPreferences: AppPreferences
        private set

    lateinit var audioDeviceMonitor: AudioDeviceMonitor
        private set

    lateinit var audioEffectManager: AudioEffectManager
        private set

    lateinit var outputAudioMonitor: OutputAudioMonitor
        private set

    override fun onCreate() {
        super.onCreate()
        val database = HelloMusicDatabase.getInstance(this)
        val libraryCache = LibraryCache(this)
        val scanner = MediaStoreScanner(this)
        val qualityInspector = AudioQualityInspector(this)
        val tagEditor = AudioTagEditor(this, database.trackOverrideDao())
        repository = MusicRepository(scanner, database, tagEditor, qualityInspector, libraryCache)
        playbackController = PlaybackController(this, repository)
        appUpdater = AppUpdater(this)
        appPreferences = AppPreferences(this)
        audioDeviceMonitor = AudioDeviceMonitor(this)
        audioEffectManager = AudioEffectManager(this, audioDeviceMonitor)
        outputAudioMonitor = OutputAudioMonitor(this, audioDeviceMonitor).apply {
            setMonitoringEnabled(appPreferences.showOutputMonitor.value)
        }
    }
}
