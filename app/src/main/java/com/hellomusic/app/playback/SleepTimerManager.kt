package com.hellomusic.app.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingMs: Long = 0L,
    val stopAfterCurrentTrack: Boolean = false
)

class SleepTimerManager(
    private val scope: CoroutineScope,
    private val onVolumeChange: (Float) -> Unit,
    private val onTimerFinished: () -> Unit
) {
    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    private var timerJob: Job? = null

    fun startCountdown(minutes: Int) {
        if (minutes <= 0) {
            cancel()
            return
        }
        cancel()
        val totalMs = minutes * 60_000L
        _state.value = SleepTimerState(
            isActive = true,
            remainingMs = totalMs,
            stopAfterCurrentTrack = false
        )

        timerJob = scope.launch {
            var remaining = totalMs
            val fadeWindowMs = 5_000L
            while (remaining > 0L) {
                val step = if (remaining <= fadeWindowMs) 250L else 1_000L
                delay(step)
                remaining = (remaining - step).coerceAtLeast(0L)
                _state.value = SleepTimerState(
                    isActive = true,
                    remainingMs = remaining,
                    stopAfterCurrentTrack = false
                )
                if (remaining in 1..fadeWindowMs) {
                    val volume = (remaining.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.05f, 1f)
                    onVolumeChange(volume)
                }
            }
            onTimerFinished()
            delay(200L)
            onVolumeChange(1f)
            _state.value = SleepTimerState()
        }
    }

    fun startStopAfterCurrentTrack() {
        cancel()
        _state.value = SleepTimerState(
            isActive = true,
            remainingMs = 0L,
            stopAfterCurrentTrack = true
        )
    }

    fun onTrackTransition(): Boolean {
        if (_state.value.isActive && _state.value.stopAfterCurrentTrack) {
            _state.value = SleepTimerState()
            onTimerFinished()
            return true
        }
        return false
    }

    fun cancel() {
        timerJob?.cancel()
        timerJob = null
        onVolumeChange(1f)
        _state.value = SleepTimerState()
    }
}
