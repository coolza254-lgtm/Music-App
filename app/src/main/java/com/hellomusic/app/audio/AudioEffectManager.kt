package com.hellomusic.app.audio

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

data class EqBandUi(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int
) {
    val label: String
        get() = when {
            centerFreqHz >= 1000 -> {
                val khz = centerFreqHz / 1000.0
                if (centerFreqHz % 1000 == 0) "${centerFreqHz / 1000}k"
                else String.format(java.util.Locale.US, "%.1fk", khz)
            }
            else -> "$centerFreqHz"
        }

    val dbLabel: String
        get() {
            val db = levelMb / 100.0
            return if (db > 0) String.format(java.util.Locale.US, "+%.1f", db)
            else String.format(java.util.Locale.US, "%.1f", db)
        }
}

data class EqPreset(
    val id: String,
    val label: String,
    /** Normalized offsets in millibels mapped across 5 standard bands (60, 230, 910, 3.6k, 14k). */
    val bandLevelsMb: List<Int>,
    val bassBoostStrength: Int = 0
)

data class SavedEqProfile(
    val enabled: Boolean,
    val presetId: String,
    val bandLevelsMb: List<Int>,
    val bassBoostStrength: Int
)

data class EqualizerUiState(
    val enabled: Boolean = false,
    val autoSwitchPerDevice: Boolean = true,
    val activePresetId: String = "flat",
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val bands: List<EqBandUi> = defaultPreviewBands(),
    val bassBoostStrength: Int = 0,
    val currentDevice: OutputDeviceInfo = OutputDeviceInfo(
        key = "speaker",
        displayName = "ลำโพงเครื่อง",
        kind = OutputDeviceKind.SPEAKER
    ),
    val savedProfileKeys: Set<String> = emptySet(),
    val galaxyWearableInstalled: Boolean = false,
    val sessionAttached: Boolean = false
) {
    val activePresetLabel: String
        get() = EqPresets.find(activePresetId)?.label ?: "กำหนดเอง"

    val hasSavedProfileForCurrentDevice: Boolean
        get() = currentDevice.key in savedProfileKeys
}

object EqPresets {
    val all: List<EqPreset> = listOf(
        EqPreset("flat", "ปกติ", listOf(0, 0, 0, 0, 0), 0),
        EqPreset("buds_core", "Buds Core Hi-Fi", listOf(220, 120, -60, 200, 320), 220),
        EqPreset("bass", "เบสแน่น", listOf(520, 360, 40, -60, -80), 480),
        EqPreset("soft", "นุ่มนวล", listOf(120, 60, -100, -180, -240), 100),
        EqPreset("dynamic", "ไดนามิก", listOf(420, 180, -80, 240, 420), 300),
        EqPreset("clear", "เสียงร้องชัด", listOf(-140, -40, 260, 420, 180), 0),
        EqPreset("treble", "แหลมใส", listOf(-120, -60, 80, 340, 520), 0)
    )

    fun find(id: String): EqPreset? = all.firstOrNull { it.id == id }
}

private fun defaultPreviewBands(): List<EqBandUi> = listOf(
    EqBandUi(0, 60, 0),
    EqBandUi(1, 230, 0),
    EqBandUi(2, 910, 0),
    EqBandUi(3, 3600, 0),
    EqBandUi(4, 14000, 0)
)

class AudioEffectManager(
    context: Context,
    private val deviceMonitor: AudioDeviceMonitor
) {
    private val prefs = context.getSharedPreferences("hello_music_eq", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentSessionId: Int = 0

    private val _uiState = MutableStateFlow(
        EqualizerUiState(
            autoSwitchPerDevice = prefs.getBoolean(KEY_AUTO_SWITCH, true),
            currentDevice = deviceMonitor.currentDevice.value,
            savedProfileKeys = readAllProfileKeys(),
            galaxyWearableInstalled = deviceMonitor.isGalaxyWearableInstalled()
        )
    )
    val uiState: StateFlow<EqualizerUiState> = _uiState.asStateFlow()

    init {
        loadProfileForDevice(deviceMonitor.currentDevice.value)
        scope.launch {
            deviceMonitor.currentDevice.collect { device ->
                _uiState.update {
                    it.copy(
                        currentDevice = device,
                        galaxyWearableInstalled = deviceMonitor.isGalaxyWearableInstalled()
                    )
                }
                if (_uiState.value.autoSwitchPerDevice) {
                    loadProfileForDevice(device)
                }
            }
        }
    }

    fun attachAudioSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == currentSessionId) return
        releaseEffects()
        currentSessionId = sessionId

        try {
            val eq = Equalizer(0, sessionId)
            val numBands = eq.numberOfBands.toInt().coerceAtLeast(1)
            val minMb = eq.bandLevelRange.getOrNull(0)?.toInt() ?: -1500
            val maxMb = eq.bandLevelRange.getOrNull(1)?.toInt() ?: 1500

            val currentBands = (0 until numBands).map { idx ->
                val centerHz = (eq.getCenterFreq(idx.toShort()) / 1000).coerceAtLeast(1)
                val existingLevel = _uiState.value.bands.getOrNull(idx)?.levelMb ?: 0
                EqBandUi(
                    index = idx,
                    centerFreqHz = centerHz,
                    levelMb = existingLevel.coerceIn(minMb, maxMb)
                )
            }

            equalizer = eq
            bassBoost = runCatching { BassBoost(0, sessionId) }.getOrNull()

            _uiState.update {
                it.copy(
                    minLevelMb = minMb,
                    maxLevelMb = maxMb,
                    bands = currentBands,
                    sessionAttached = true
                )
            }
            applyCurrentStateToHardware()
        } catch (_: Exception) {
            _uiState.update { it.copy(sessionAttached = false) }
        }
    }

    fun setEnabled(enabled: Boolean) {
        _uiState.update { it.copy(enabled = enabled) }
        applyCurrentStateToHardware()
        saveCurrentProfile()
    }

    fun setAutoSwitchPerDevice(autoSwitch: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SWITCH, autoSwitch).apply()
        _uiState.update { it.copy(autoSwitchPerDevice = autoSwitch) }
        if (autoSwitch) {
            loadProfileForDevice(deviceMonitor.currentDevice.value)
        }
    }

    fun applyPreset(presetId: String) {
        val preset = EqPresets.find(presetId) ?: return
        val state = _uiState.value
        val mappedBands = state.bands.mapIndexed { idx, band ->
            val targetMb = mapFiveBandLevel(preset.bandLevelsMb, idx, state.bands.size)
            band.copy(levelMb = targetMb.coerceIn(state.minLevelMb, state.maxLevelMb))
        }
        _uiState.update {
            it.copy(
                enabled = if (presetId == "flat") it.enabled else true,
                activePresetId = preset.id,
                bands = mappedBands,
                bassBoostStrength = preset.bassBoostStrength
            )
        }
        applyCurrentStateToHardware()
        saveCurrentProfile()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val state = _uiState.value
        val clamped = levelMb.coerceIn(state.minLevelMb, state.maxLevelMb)
        val updated = state.bands.map { band ->
            if (band.index == bandIndex) band.copy(levelMb = clamped) else band
        }
        _uiState.update {
            it.copy(
                enabled = true,
                activePresetId = "custom",
                bands = updated
            )
        }
        applyCurrentStateToHardware()
        saveCurrentProfile()
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _uiState.update {
            it.copy(
                enabled = if (clamped > 0) true else it.enabled,
                activePresetId = if (it.activePresetId == "flat" && clamped > 0) "custom" else it.activePresetId,
                bassBoostStrength = clamped
            )
        }
        applyCurrentStateToHardware()
        saveCurrentProfile()
    }

    fun resetCurrentDevice() {
        applyPreset("flat")
        setBassBoost(0)
        setEnabled(false)
    }

    fun openGalaxyWearable(): Boolean = deviceMonitor.openGalaxyWearable()

    fun refreshDevice() {
        deviceMonitor.refreshDevice()
        _uiState.update {
            it.copy(galaxyWearableInstalled = deviceMonitor.isGalaxyWearableInstalled())
        }
    }

    private fun loadProfileForDevice(device: OutputDeviceInfo) {
        val saved = readProfile(device.key) ?: readProfile(KEY_GLOBAL_PROFILE)
        val state = _uiState.value
        if (saved != null) {
            val mapped = state.bands.mapIndexed { idx, band ->
                val raw = saved.bandLevelsMb.getOrElse(idx) { 0 }
                band.copy(levelMb = raw.coerceIn(state.minLevelMb, state.maxLevelMb))
            }
            _uiState.update {
                it.copy(
                    enabled = saved.enabled,
                    activePresetId = saved.presetId,
                    bands = mapped,
                    bassBoostStrength = saved.bassBoostStrength
                )
            }
        } else if (device.isGalaxyBudsCore) {
            // Friendly tuned starting suggestion for Samsung Galaxy Buds Core (stays off until user toggles/chooses or auto-saves)
            val preset = EqPresets.find("buds_core")!!
            val mapped = state.bands.mapIndexed { idx, band ->
                val raw = mapFiveBandLevel(preset.bandLevelsMb, idx, state.bands.size)
                band.copy(levelMb = raw.coerceIn(state.minLevelMb, state.maxLevelMb))
            }
            _uiState.update {
                it.copy(
                    enabled = false,
                    activePresetId = preset.id,
                    bands = mapped,
                    bassBoostStrength = preset.bassBoostStrength
                )
            }
        } else {
            val flat = state.bands.map { it.copy(levelMb = 0) }
            _uiState.update {
                it.copy(
                    enabled = false,
                    activePresetId = "flat",
                    bands = flat,
                    bassBoostStrength = 0
                )
            }
        }
        applyCurrentStateToHardware()
    }

    private fun applyCurrentStateToHardware() {
        val state = _uiState.value
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = state.enabled
                val numBands = eq.numberOfBands.toInt()
                state.bands.forEach { band ->
                    if (band.index in 0 until numBands) {
                        eq.setBandLevel(
                            band.index.toShort(),
                            band.levelMb.coerceIn(state.minLevelMb, state.maxLevelMb).toShort()
                        )
                    }
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = state.enabled && state.bassBoostStrength > 0
                if (bb.strengthSupported) {
                    bb.setStrength(state.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
    }

    private fun saveCurrentProfile() {
        val state = _uiState.value
        val profile = SavedEqProfile(
            enabled = state.enabled,
            presetId = state.activePresetId,
            bandLevelsMb = state.bands.map { it.levelMb },
            bassBoostStrength = state.bassBoostStrength
        )
        val json = JSONObject().apply {
            put("enabled", profile.enabled)
            put("presetId", profile.presetId)
            put("bassBoost", profile.bassBoostStrength)
            put("bands", JSONArray(profile.bandLevelsMb))
        }.toString()

        val targetKey = if (state.autoSwitchPerDevice) state.currentDevice.key else KEY_GLOBAL_PROFILE
        prefs.edit().putString("$PROFILE_PREFIX$targetKey", json).apply()

        _uiState.update {
            it.copy(savedProfileKeys = readAllProfileKeys())
        }
    }

    private fun readProfile(deviceKey: String): SavedEqProfile? {
        val raw = prefs.getString("$PROFILE_PREFIX$deviceKey", null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val bandsArr = json.optJSONArray("bands")
            val bands = buildList {
                if (bandsArr != null) {
                    for (i in 0 until bandsArr.length()) {
                        add(bandsArr.optInt(i, 0))
                    }
                }
            }
            SavedEqProfile(
                enabled = json.optBoolean("enabled", false),
                presetId = json.optString("presetId", "flat"),
                bandLevelsMb = bands,
                bassBoostStrength = json.optInt("bassBoost", 0)
            )
        }.getOrNull()
    }

    private fun readAllProfileKeys(): Set<String> {
        return prefs.all.keys
            .filter { it.startsWith(PROFILE_PREFIX) }
            .map { it.removePrefix(PROFILE_PREFIX) }
            .filter { it != KEY_GLOBAL_PROFILE }
            .toSet()
    }

    private fun mapFiveBandLevel(fiveBands: List<Int>, index: Int, totalBands: Int): Int {
        if (totalBands <= 1 || fiveBands.isEmpty()) return fiveBands.firstOrNull() ?: 0
        if (totalBands == fiveBands.size) return fiveBands[index]
        val pos = (index.toFloat() / (totalBands - 1).toFloat()) * (fiveBands.size - 1)
        val lo = pos.toInt().coerceIn(0, fiveBands.lastIndex)
        val hi = (lo + 1).coerceIn(0, fiveBands.lastIndex)
        val frac = pos - lo
        return (fiveBands[lo] + (fiveBands[hi] - fiveBands[lo]) * frac).roundToInt()
    }

    fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        currentSessionId = 0
    }

    companion object {
        private const val KEY_AUTO_SWITCH = "auto_switch_per_device"
        private const val KEY_GLOBAL_PROFILE = "__global__"
        private const val PROFILE_PREFIX = "profile_"
    }
}
