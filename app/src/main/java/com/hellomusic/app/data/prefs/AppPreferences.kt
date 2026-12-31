package com.hellomusic.app.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("hello_music_settings", Context.MODE_PRIVATE)

    private val _showAudioQuality = MutableStateFlow(
        prefs.getBoolean(KEY_SHOW_AUDIO_QUALITY, true)
    )
    val showAudioQuality: StateFlow<Boolean> = _showAudioQuality.asStateFlow()

    private val _showOutputMonitor = MutableStateFlow(
        prefs.getBoolean(KEY_SHOW_OUTPUT_MONITOR, true)
    )
    val showOutputMonitor: StateFlow<Boolean> = _showOutputMonitor.asStateFlow()

    fun setShowAudioQuality(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_AUDIO_QUALITY, enabled).apply()
        _showAudioQuality.value = enabled
    }

    fun setShowOutputMonitor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_OUTPUT_MONITOR, enabled).apply()
        _showOutputMonitor.value = enabled
    }

    companion object {
        private const val KEY_SHOW_AUDIO_QUALITY = "show_audio_quality"
        private const val KEY_SHOW_OUTPUT_MONITOR = "show_output_monitor"
    }
}
