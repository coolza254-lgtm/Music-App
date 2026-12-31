package com.hellomusic.app.audio

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.hellomusic.app.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class DecoderStreamInfo(
    val codecLabel: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val channelCount: Int = 0,
    val outputSampleRateHz: Int = 0,
    val outputBitDepth: Int = 0,
    val isPlaying: Boolean = false
)

data class BluetoothCodecSnapshot(
    val codecName: String,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val bitrateLabel: String,
    val isEstimated: Boolean,
    val rawCodecType: Int,
    val selectableCodecNames: List<String> = emptyList()
)

data class OutputMonitorUiState(
    val device: OutputDeviceInfo,
    val decoder: DecoderStreamInfo = DecoderStreamInfo(),
    val bluetoothCodec: BluetoothCodecSnapshot? = null,
    val hasBluetoothPermission: Boolean = false,
    val isBluetoothReadingSupported: Boolean = false,
    val isPlaying: Boolean = false,
    val shortDeviceName: String = "",
    val compactOutputLabel: String = "",
    val sourceSummary: String = "",
    val outputSummary: String = "",
    val capabilitySummary: String = "",
    val statusHint: String = "",
    val needsBluetoothPermissionPrompt: Boolean = false,
    val isDirectLossless: Boolean = false
) {
    /**
     * Builds an enriched view combining live hardware state with the currently playing [Song]
     * metadata (used when ExoPlayer reports NO_VALUE for container bitrate/bit depth).
     */
    fun resolveForSong(song: Song?): OutputMonitorUiState {
        if (song == null) return this

        val effectiveSourceBitrate = if (decoder.bitrateKbps > 0) decoder.bitrateKbps else song.bitrateKbps
        val effectiveSourceSampleRate = if (decoder.sampleRateHz > 0) decoder.sampleRateHz else song.sampleRateHz
        val effectiveSourceBitDepth = if (decoder.bitDepth > 0) decoder.bitDepth else song.bitDepth
        val effectiveCodec = decoder.codecLabel.ifBlank { song.formatLabel }

        val srcParts = mutableListOf(effectiveCodec)
        if (effectiveSourceBitDepth > 0) srcParts.add("$effectiveSourceBitDepth-bit")
        if (effectiveSourceSampleRate > 0) srcParts.add(formatSampleRate(effectiveSourceSampleRate))
        if (effectiveSourceBitrate > 0) srcParts.add("$effectiveSourceBitrate kbps")
        val resolvedSource = srcParts.joinToString(" · ")

        val outSampleRate = when {
            device.kind == OutputDeviceKind.BLUETOOTH && (bluetoothCodec?.sampleRateHz ?: 0) > 0 ->
                bluetoothCodec!!.sampleRateHz
            decoder.outputSampleRateHz > 0 -> decoder.outputSampleRateHz
            effectiveSourceSampleRate > 0 -> effectiveSourceSampleRate
            else -> device.maxSampleRateHz
        }
        val outBitDepth = when {
            device.kind == OutputDeviceKind.BLUETOOTH && (bluetoothCodec?.bitDepth ?: 0) > 0 ->
                bluetoothCodec!!.bitDepth
            decoder.outputBitDepth > 0 -> decoder.outputBitDepth
            effectiveSourceBitDepth > 0 -> effectiveSourceBitDepth
            else -> device.maxBitDepth
        }

        val resolvedOutput: String
        val resolvedCompact: String
        val resolvedHint: String
        val directLossless: Boolean

        if (device.kind == OutputDeviceKind.BLUETOOTH) {
            directLossless = false
            val bt = bluetoothCodec
            if (bt != null) {
                val outParts = mutableListOf(bt.codecName)
                if (bt.bitrateLabel.isNotBlank()) outParts.add(bt.bitrateLabel)
                val spec = formatBitAndRate(outBitDepth, outSampleRate)
                if (spec.isNotBlank()) outParts.add(spec)
                resolvedOutput = outParts.joinToString(" · ")

                val shortRate = if (outSampleRate > 0) formatSampleRate(outSampleRate) else ""
                val compactBitrate = bt.bitrateLabel.replace(" (ปรับอัตโนมัติ)", "")
                resolvedCompact = listOfNotNull(
                    shortDeviceName.ifBlank { null },
                    shortCodecName(bt.codecName),
                    compactBitrate.ifBlank { null },
                    shortRate.ifBlank { null }
                ).joinToString(" · ")

                resolvedHint = when {
                    bt.codecName.contains("SSC", ignoreCase = true) ||
                        bt.codecName.contains("Scalable", ignoreCase = true) ->
                        if (song.isLossless) {
                            "ไฟล์ Lossless ถูกส่งผ่าน Bluetooth SSC (ปรับ Bitrate อัตโนมัติตามสัญญาณ ระบบ Android ไม่เปิดเผยค่า kbps รายวินาที)"
                        } else {
                            "ส่งผ่าน Bluetooth SSC (ปรับ Bitrate อัตโนมัติตามความเสถียรของสัญญาณ)"
                        }
                    bt.isEstimated && song.isLossless ->
                        "บีบอัดผ่าน Bluetooth (${bt.codecName}) • ค่า Bitrate เป็นช่วงปกติของ Codec เนื่องจาก Android ไม่เปิดเผยค่าจริงรายวินาที"
                    bt.isEstimated ->
                        "ส่งผ่าน Bluetooth (${bt.codecName}) • ค่า Bitrate เป็นค่าประมาณตามมาตรฐาน Codec"
                    song.isLossless ->
                        "บีบอัดผ่าน Bluetooth (${bt.codecName}) จากต้นฉบับ ${effectiveSourceBitrate.takeIf { it > 0 }?.let { "$it kbps" } ?: effectiveCodec}"
                    else ->
                        "ส่งผ่าน Bluetooth (${bt.codecName})"
                }
            } else if (!hasBluetoothPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val fallbackSpec = formatBitAndRate(outBitDepth, outSampleRate)
                resolvedOutput = if (fallbackSpec.isNotBlank()) {
                    "Bluetooth · AudioTrack $fallbackSpec"
                } else {
                    "Bluetooth (ยังไม่ได้อนุญาตอ่าน Codec)"
                }
                resolvedCompact = listOfNotNull(
                    shortDeviceName.ifBlank { null },
                    "BT",
                    "แตะเพื่อดู Codec"
                ).joinToString(" · ")
                resolvedHint = "อนุญาตสิทธิ์ Bluetooth (อุปกรณ์ใกล้เคียง) เพื่ออ่าน Codec และอัตราบิตขาออกจริงของหูฟัง"
            } else {
                val fallbackSpec = formatBitAndRate(outBitDepth, outSampleRate)
                resolvedOutput = if (fallbackSpec.isNotBlank()) {
                    "Bluetooth · AudioTrack $fallbackSpec"
                } else {
                    "Bluetooth A2DP"
                }
                resolvedCompact = listOfNotNull(
                    shortDeviceName.ifBlank { null },
                    "BT",
                    if (outSampleRate > 0) formatSampleRate(outSampleRate) else null
                ).joinToString(" · ")
                resolvedHint = "Android รุ่นนี้จำกัดการอ่าน Codec Bluetooth โดยตรง • แสดงค่าฝั่ง AudioTrack ของเครื่องแทน"
            }
        } else {
            val outSpec = formatBitAndRate(outBitDepth, outSampleRate)
            val isResampled = effectiveSourceSampleRate > 0 &&
                decoder.outputSampleRateHz > 0 &&
                decoder.outputSampleRateHz != effectiveSourceSampleRate
            val pcmKbps = if (effectiveSourceBitrate > 0 && !song.isLossless) {
                "$effectiveSourceBitrate kbps"
            } else if (effectiveSourceBitrate > 0) {
                "$effectiveSourceBitrate kbps"
            } else {
                ""
            }
            val outParts = mutableListOf<String>()
            if (outSpec.isNotBlank()) outParts.add(outSpec)
            if (pcmKbps.isNotBlank()) outParts.add(pcmKbps)
            resolvedOutput = outParts.joinToString(" · ").ifBlank { "PCM Output" }

            resolvedCompact = listOfNotNull(
                shortDeviceName.ifBlank { null },
                outSpec.ifBlank { null },
                pcmKbps.ifBlank { null }
            ).joinToString(" · ")

            directLossless = song.isLossless && !isResampled &&
                (device.kind == OutputDeviceKind.USB || device.kind == OutputDeviceKind.WIRED)
            resolvedHint = when {
                directLossless -> "ส่งออกตรงสเปก Lossless ไปยัง ${device.displayName}"
                song.isLossless && isResampled ->
                    "ระบบ Android ปรับ Sample Rate จาก ${formatSampleRate(effectiveSourceSampleRate)} เป็น ${formatSampleRate(decoder.outputSampleRateHz)}"
                device.kind == OutputDeviceKind.SPEAKER -> "เล่นผ่านลำโพงเครื่อง"
                else -> "ส่งออกเสียงผ่านระบบเสียง Android (${device.displayName})"
            }
        }

        return copy(
            sourceSummary = resolvedSource,
            outputSummary = resolvedOutput,
            compactOutputLabel = resolvedCompact,
            statusHint = resolvedHint,
            isDirectLossless = directLossless
        )
    }
}

class OutputAudioMonitor(
    private val context: Context,
    private val deviceMonitor: AudioDeviceMonitor
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var a2dpProxy: BluetoothA2dp? = null
    private var proxyRequested = false
    private var pollingJob: Job? = null
    private var monitoringEnabled = true
    private var sheetVisible = false

    private val _decoderInfo = MutableStateFlow(DecoderStreamInfo())
    private val _btCodec = MutableStateFlow<BluetoothCodecSnapshot?>(null)
    private val _hasBtPermission = MutableStateFlow(checkBluetoothConnectPermission())
    private val _btReadingSupported = MutableStateFlow(true)

    private val _uiState = MutableStateFlow(buildUiState(deviceMonitor.currentDevice.value))
    val uiState: StateFlow<OutputMonitorUiState> = _uiState.asStateFlow()

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.A2DP && proxy is BluetoothA2dp) {
                a2dpProxy = proxy
                refreshBluetoothCodecNow()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.A2DP) {
                a2dpProxy = null
                _btCodec.value = null
                emitState()
            }
        }
    }

    init {
        scope.launch {
            deviceMonitor.currentDevice.collect { device ->
                _hasBtPermission.value = checkBluetoothConnectPermission()
                if (device.kind == OutputDeviceKind.BLUETOOTH) {
                    ensureA2dpProxyIfPermitted()
                    refreshBluetoothCodecNow()
                } else {
                    _btCodec.value = null
                }
                emitState()
                updatePollingState()
            }
        }
    }

    fun setMonitoringEnabled(enabled: Boolean) {
        monitoringEnabled = enabled
        if (enabled) {
            refreshNow()
        }
        updatePollingState()
    }

    fun setSheetVisible(visible: Boolean) {
        sheetVisible = visible
        if (visible) {
            refreshNow()
        }
        updatePollingState()
    }

    fun updateDecoderFormat(
        mimeType: String?,
        bitrateBps: Int,
        sampleRateHz: Int,
        bitDepth: Int,
        channelCount: Int
    ) {
        val codec = mapMimeToCodec(mimeType)
        _decoderInfo.update { current ->
            current.copy(
                codecLabel = codec.ifBlank { current.codecLabel },
                bitrateKbps = if (bitrateBps > 0) (bitrateBps / 1000) else 0,
                sampleRateHz = if (sampleRateHz > 0) sampleRateHz else current.sampleRateHz,
                bitDepth = if (bitDepth > 0) bitDepth else current.bitDepth,
                channelCount = if (channelCount > 0) channelCount else current.channelCount
            )
        }
        emitState()
    }

    fun updateAudioTrackOutput(sampleRateHz: Int, bitDepth: Int, channelCount: Int) {
        _decoderInfo.update { current ->
            current.copy(
                outputSampleRateHz = if (sampleRateHz > 0) sampleRateHz else current.outputSampleRateHz,
                outputBitDepth = if (bitDepth > 0) bitDepth else current.outputBitDepth,
                channelCount = if (channelCount > 0) channelCount else current.channelCount
            )
        }
        emitState()
    }

    fun updateIsPlaying(isPlaying: Boolean) {
        _decoderInfo.update { it.copy(isPlaying = isPlaying) }
        emitState()
        updatePollingState()
        if (isPlaying && deviceMonitor.currentDevice.value.kind == OutputDeviceKind.BLUETOOTH) {
            refreshBluetoothCodecNow()
        }
    }

    fun refreshNow() {
        deviceMonitor.refreshDevice()
        _hasBtPermission.value = checkBluetoothConnectPermission()
        if (deviceMonitor.currentDevice.value.kind == OutputDeviceKind.BLUETOOTH) {
            ensureA2dpProxyIfPermitted()
            refreshBluetoothCodecNow()
        } else {
            _btCodec.value = null
        }
        emitState()
    }

    private fun updatePollingState() {
        val shouldPoll = monitoringEnabled &&
            deviceMonitor.currentDevice.value.kind == OutputDeviceKind.BLUETOOTH &&
            (_decoderInfo.value.isPlaying || sheetVisible) &&
            _hasBtPermission.value

        if (shouldPoll && pollingJob?.isActive != true) {
            pollingJob = scope.launch {
                while (true) {
                    refreshBluetoothCodecNow()
                    delay(1_500L)
                }
            }
        } else if (!shouldPoll) {
            pollingJob?.cancel()
            pollingJob = null
        }
    }

    private fun checkBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun ensureA2dpProxyIfPermitted() {
        if (a2dpProxy != null || proxyRequested || !checkBluetoothConnectPermission()) return
        val adapter = getBluetoothAdapter() ?: return
        proxyRequested = true
        val ok = runCatching {
            adapter.getProfileProxy(context, profileListener, BluetoothProfile.A2DP)
        }.getOrDefault(false)
        if (!ok) {
            proxyRequested = false
        }
    }

    @Suppress("DEPRECATION")
    private fun getBluetoothAdapter(): BluetoothAdapter? {
        return runCatching {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            manager?.adapter ?: BluetoothAdapter.getDefaultAdapter()
        }.getOrNull()
    }

    private fun refreshBluetoothCodecNow() {
        if (!checkBluetoothConnectPermission()) {
            _btCodec.value = null
            emitState()
            return
        }
        val proxy = a2dpProxy ?: run {
            ensureA2dpProxyIfPermitted()
            return
        }
        val snapshot = runCatching {
            readCodecStatusViaReflection(proxy, deviceMonitor.currentDevice.value)
        }.onFailure {
            _btReadingSupported.value = false
        }.getOrNull()

        if (snapshot != null) {
            _btReadingSupported.value = true
        }
        _btCodec.value = snapshot
        emitState()
    }

    private fun readCodecStatusViaReflection(
        a2dp: BluetoothA2dp,
        activeOutput: OutputDeviceInfo
    ): BluetoothCodecSnapshot? {
        val connectedDevices: List<BluetoothDevice> = runCatching {
            a2dp.connectedDevices
        }.getOrDefault(emptyList())

        val targetDevice = connectedDevices.firstOrNull { bt ->
            val btName = runCatching { bt.name }.getOrNull()?.trim().orEmpty()
            btName.isNotEmpty() && activeOutput.displayName.contains(btName, ignoreCase = true)
        } ?: connectedDevices.firstOrNull() ?: return null

        val getCodecStatusMethod = a2dp.javaClass.methods.firstOrNull {
            it.name == "getCodecStatus" && it.parameterTypes.size == 1
        } ?: run {
            _btReadingSupported.value = false
            return null
        }

        val status = getCodecStatusMethod.invoke(a2dp, targetDevice) ?: return null
        val config = status.javaClass.methods.firstOrNull {
            it.name == "getCodecConfig" && it.parameterTypes.isEmpty()
        }?.invoke(status) ?: return null

        val codecType = runCatching {
            config.javaClass.methods.firstOrNull {
                it.name == "getCodecType" && it.parameterTypes.isEmpty()
            }?.invoke(config) as? Int ?: -1
        }.getOrDefault(-1)

        val rawCodecName = runCatching {
            config.javaClass.methods.firstOrNull {
                it.name == "getCodecName" && it.parameterTypes.isEmpty()
            }?.invoke(config) as? String ?: ""
        }.getOrDefault("")

        val sampleRateMask = runCatching {
            config.javaClass.methods.firstOrNull {
                it.name == "getSampleRate" && it.parameterTypes.isEmpty()
            }?.invoke(config) as? Int ?: 0
        }.getOrDefault(0)

        val bitsPerSampleMask = runCatching {
            config.javaClass.methods.firstOrNull {
                it.name == "getBitsPerSample" && it.parameterTypes.isEmpty()
            }?.invoke(config) as? Int ?: 0
        }.getOrDefault(0)

        val codecSpecific1 = runCatching {
            config.javaClass.methods.firstOrNull {
                it.name == "getCodecSpecific1" && it.parameterTypes.isEmpty()
            }?.invoke(config) as? Long ?: 0L
        }.getOrDefault(0L)

        // Read selectable capabilities reported by the phone + earbuds handshake
        val selectableNames = runCatching {
            val list = status.javaClass.methods.firstOrNull {
                it.name == "getCodecsSelectableCapabilities" && it.parameterTypes.isEmpty()
            }?.invoke(status) as? List<*> ?: emptyList<Any>()
            list.mapNotNull { cap ->
                if (cap == null) return@mapNotNull null
                val cType = cap.javaClass.methods.firstOrNull {
                    it.name == "getCodecType" && it.parameterTypes.isEmpty()
                }?.invoke(cap) as? Int ?: -1
                val cName = cap.javaClass.methods.firstOrNull {
                    it.name == "getCodecName" && it.parameterTypes.isEmpty()
                }?.invoke(cap) as? String ?: ""
                normalizeCodecName(cType, cName, activeOutput.isGalaxyBuds)
            }.distinct()
        }.getOrDefault(emptyList())

        val normalizedName = normalizeCodecName(codecType, rawCodecName, activeOutput.isGalaxyBuds)
        val sampleRateHz = decodeSampleRateMask(sampleRateMask)
        val bitDepth = decodeBitsPerSampleMask(bitsPerSampleMask)
        val (bitrateLabel, isEstimated) = estimateBluetoothBitrate(
            codecName = normalizedName,
            sampleRateHz = sampleRateHz,
            codecSpecific1 = codecSpecific1
        )

        return BluetoothCodecSnapshot(
            codecName = normalizedName,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth,
            bitrateLabel = bitrateLabel,
            isEstimated = isEstimated,
            rawCodecType = codecType,
            selectableCodecNames = selectableNames
        )
    }

    private fun normalizeCodecName(
        codecType: Int,
        rawName: String,
        isGalaxyBuds: Boolean
    ): String {
        val lower = rawName.lowercase(Locale.US)
        return when {
            lower.contains("uhq") -> "SSC UHQ"
            lower.contains("scalable") || lower.contains("ssc") -> "Samsung Scalable Codec (SSC)"
            lower.contains("ldac") -> "LDAC"
            lower.contains("aptx hd") || lower.contains("aptx_hd") -> "aptX HD"
            lower.contains("aptx adaptive") || lower.contains("aptx_adaptive") -> "aptX Adaptive"
            lower.contains("aptx") -> "aptX"
            lower.contains("aac") -> "AAC"
            lower.contains("sbc") -> "SBC"
            lower.contains("lc3") -> "LC3"
            lower.contains("opus") -> "Opus"
            codecType == 0 -> "SBC"
            codecType == 1 -> "AAC"
            codecType == 2 -> "aptX"
            codecType == 3 -> "aptX HD"
            codecType == 4 -> "LDAC"
            codecType == 5 -> "LC3"
            codecType == 6 -> "Opus"
            codecType >= 1_000_000 && isGalaxyBuds -> "Samsung Scalable Codec (SSC)"
            rawName.isNotBlank() && !lower.contains("invalid") -> rawName
            else -> "Bluetooth"
        }
    }

    private fun decodeSampleRateMask(mask: Int): Int = when {
        mask and 0x20 != 0 -> 192_000
        mask and 0x10 != 0 -> 176_400
        mask and 0x08 != 0 -> 96_000
        mask and 0x04 != 0 -> 88_200
        mask and 0x02 != 0 -> 48_000
        mask and 0x01 != 0 -> 44_100
        else -> 0
    }

    private fun decodeBitsPerSampleMask(mask: Int): Int = when {
        mask and 0x04 != 0 -> 32
        mask and 0x02 != 0 -> 24
        mask and 0x01 != 0 -> 16
        else -> 0
    }

    private fun estimateBluetoothBitrate(
        codecName: String,
        sampleRateHz: Int,
        codecSpecific1: Long
    ): Pair<String, Boolean> {
        return when {
            codecName.equals("LDAC", ignoreCase = true) -> when (codecSpecific1) {
                1000L -> "990 kbps" to false
                1001L -> "660 kbps" to false
                1002L -> "330 kbps" to false
                1003L -> "~330–990 kbps (ปรับอัตโนมัติ)" to true
                else -> "~330–990 kbps (ปรับอัตโนมัติ)" to true
            }
            codecName.equals("SSC UHQ", ignoreCase = true) ->
                "~900–2304 kbps (ปรับอัตโนมัติ)" to true
            codecName.contains("SSC", ignoreCase = true) ||
                codecName.contains("Scalable", ignoreCase = true) ->
                "~88–512 kbps (ปรับอัตโนมัติ)" to true
            codecName.equals("aptX HD", ignoreCase = true) -> "576 kbps" to false
            codecName.equals("aptX Adaptive", ignoreCase = true) ->
                "~279–420 kbps (ปรับอัตโนมัติ)" to true
            codecName.equals("aptX", ignoreCase = true) ->
                (if (sampleRateHz == 48_000) "384 kbps" else "352 kbps") to false
            codecName.equals("AAC", ignoreCase = true) -> "~256 kbps" to true
            codecName.equals("SBC", ignoreCase = true) -> "~328 kbps" to true
            codecName.equals("LC3", ignoreCase = true) -> "~160–320 kbps" to true
            codecName.equals("Opus", ignoreCase = true) -> "~160–510 kbps" to true
            else -> "" to true
        }
    }

    private fun mapMimeToCodec(mimeType: String?): String {
        val m = mimeType?.lowercase(Locale.US).orEmpty()
        return when {
            m.contains("flac") -> "FLAC"
            m.contains("alac") -> "ALAC"
            m.contains("mpeg") -> "MP3"
            m.contains("mp4a") || m.contains("aac") -> "AAC"
            m.contains("opus") -> "OPUS"
            m.contains("vorbis") -> "OGG"
            m.contains("raw") || m.contains("wav") -> "PCM"
            m.contains("eac3") || m.contains("ac3") -> "AC3"
            else -> ""
        }
    }

    private fun emitState() {
        _uiState.value = buildUiState(deviceMonitor.currentDevice.value)
    }

    private fun buildUiState(device: OutputDeviceInfo): OutputMonitorUiState {
        val bt = _btCodec.value
        val dec = _decoderInfo.value
        val hasPerm = _hasBtPermission.value
        val shortName = shortenDeviceName(device)
        val capability = buildCapabilitySummary(device, bt, hasPerm)
        val needsPrompt = device.kind == OutputDeviceKind.BLUETOOTH &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !hasPerm

        return OutputMonitorUiState(
            device = device,
            decoder = dec,
            bluetoothCodec = bt,
            hasBluetoothPermission = hasPerm,
            isBluetoothReadingSupported = _btReadingSupported.value,
            isPlaying = dec.isPlaying,
            shortDeviceName = shortName,
            compactOutputLabel = shortName,
            sourceSummary = "",
            outputSummary = "",
            capabilitySummary = capability,
            statusHint = "",
            needsBluetoothPermissionPrompt = needsPrompt,
            isDirectLossless = false
        )
    }

    private fun buildCapabilitySummary(
        device: OutputDeviceInfo,
        bt: BluetoothCodecSnapshot?,
        hasPerm: Boolean
    ): String {
        val hwMax = formatBitAndRate(device.maxBitDepth, device.maxSampleRateHz)
        return when (device.kind) {
            OutputDeviceKind.BLUETOOTH -> {
                val codecs = when {
                    bt != null && bt.selectableCodecNames.isNotEmpty() ->
                        bt.selectableCodecNames.joinToString(" / ") { shortCodecName(it) }
                    device.isGalaxyBudsCore -> "SBC / AAC / Samsung Scalable Codec"
                    else -> ""
                }
                when {
                    codecs.isNotBlank() && hwMax.isNotBlank() -> "$codecs • สูงสุด $hwMax"
                    codecs.isNotBlank() -> codecs
                    hwMax.isNotBlank() && !hasPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                        "สูงสุด $hwMax (เปิดสิทธิ์ BT เพื่อดู Codec)"
                    hwMax.isNotBlank() -> "สูงสุด $hwMax"
                    !hasPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                        "เปิดสิทธิ์ Bluetooth เพื่อตรวจสอบ Codec ที่รองรับ"
                    else -> "Bluetooth A2DP"
                }
            }
            OutputDeviceKind.USB, OutputDeviceKind.WIRED, OutputDeviceKind.SPEAKER -> {
                if (hwMax.isNotBlank()) "สูงสุด $hwMax" else "มาตรฐานระบบ Android (16-bit / 48 kHz)"
            }
        }
    }

    private fun shortenDeviceName(device: OutputDeviceInfo): String {
        val raw = device.displayName
        return when {
            device.isGalaxyBudsCore -> "Buds Core"
            raw.length <= 18 -> raw
            else -> raw.take(16).trimEnd() + "…"
        }
    }

    fun release() {
        pollingJob?.cancel()
        pollingJob = null
        val proxy = a2dpProxy
        if (proxy != null) {
            runCatching {
                getBluetoothAdapter()?.closeProfileProxy(BluetoothProfile.A2DP, proxy)
            }
            a2dpProxy = null
        }
        proxyRequested = false
    }
}

private fun shortCodecName(name: String): String {
    return when {
        name.contains("SSC UHQ", ignoreCase = true) -> "SSC UHQ"
        name.contains("Scalable", ignoreCase = true) || name.contains("SSC", ignoreCase = true) -> "SSC"
        else -> name
    }
}

private fun formatSampleRate(hz: Int): String {
    if (hz <= 0) return ""
    return if (hz % 1000 == 0) {
        "${hz / 1000} kHz"
    } else {
        String.format(Locale.US, "%.1f kHz", hz / 1000.0)
    }
}

private fun formatBitAndRate(bitDepth: Int, sampleRateHz: Int): String {
    val rate = formatSampleRate(sampleRateHz)
    return when {
        bitDepth > 0 && rate.isNotBlank() -> "$bitDepth-bit/$rate"
        rate.isNotBlank() -> rate
        bitDepth > 0 -> "$bitDepth-bit"
        else -> ""
    }
}
