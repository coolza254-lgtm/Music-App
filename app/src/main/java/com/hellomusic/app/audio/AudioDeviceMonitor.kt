package com.hellomusic.app.audio

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OutputDeviceKind {
    SPEAKER,
    WIRED,
    USB,
    BLUETOOTH
}

data class OutputDeviceInfo(
    val key: String,
    val displayName: String,
    val kind: OutputDeviceKind,
    val isGalaxyBuds: Boolean = false,
    val isGalaxyBudsCore: Boolean = false,
    val supportedSampleRates: List<Int> = emptyList(),
    val maxBitDepth: Int = 0
) {
    val maxSampleRateHz: Int
        get() = supportedSampleRates.maxOrNull() ?: 0
}

class AudioDeviceMonitor(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _currentDevice = MutableStateFlow(resolveActiveDevice())
    val currentDevice: StateFlow<OutputDeviceInfo> = _currentDevice.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevice()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevice()
        }
    }

    init {
        runCatching {
            audioManager.registerAudioDeviceCallback(deviceCallback, null)
        }
    }

    fun refreshDevice() {
        _currentDevice.value = resolveActiveDevice()
    }

    fun isGalaxyWearableInstalled(): Boolean {
        return findLaunchableGalaxyPackage() != null
    }

    fun openGalaxyWearable(): Boolean {
        val pm = context.packageManager
        val packageName = findLaunchableGalaxyPackage()
        if (packageName != null) {
            val intent = pm.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent != null) {
                return runCatching {
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
            }
        }
        return openBluetoothSettings()
    }

    fun openBluetoothSettings(): Boolean {
        return runCatching {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun findLaunchableGalaxyPackage(): String? {
        val pm = context.packageManager
        val candidates = listOf(
            "com.samsung.android.app.watchmanager",
            "com.samsung.accessory.budsunitemgr",
            "com.samsung.accessory.berrymgr",
            "com.samsung.accessory.zenithmgr"
        )
        return candidates.firstOrNull { pkg ->
            pm.getLaunchIntentForPackage(pkg) != null
        }
    }

    private fun extractCapabilities(info: AudioDeviceInfo): Pair<List<Int>, Int> {
        val sampleRates = runCatching {
            info.sampleRates.filter { it > 0 }.distinct().sorted()
        }.getOrDefault(emptyList())

        val encodings = runCatching { info.encodings }.getOrDefault(IntArray(0))
        val maxBitDepth = encodings.maxOfOrNull { enc ->
            when (enc) {
                AudioFormat.ENCODING_PCM_FLOAT -> 32
                AudioFormat.ENCODING_PCM_16BIT -> 16
                AudioFormat.ENCODING_PCM_8BIT -> 8
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    when (enc) {
                        AudioFormat.ENCODING_PCM_32BIT -> 32
                        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                        else -> 0
                    }
                } else 0
            }
        } ?: 0

        return sampleRates to maxBitDepth
    }

    private fun resolveActiveDevice(): OutputDeviceInfo {
        val devices = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrDefault(emptyArray())

        // 1. Prioritize Bluetooth A2DP / BLE Audio headphones (e.g. Samsung Galaxy Buds Core)
        val btDevice = devices.firstOrNull { info ->
            info.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (info.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        info.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        if (btDevice != null) {
            val rawName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                btDevice.productName?.toString()?.trim().orEmpty()
            } else ""
            val name = rawName.ifBlank { "หูฟัง Bluetooth" }
            val lower = name.lowercase()
            val isBudsCore = lower.contains("buds core") || lower.contains("sm-r410")
            val isGalaxyBuds = isBudsCore || lower.contains("galaxy buds") || lower.contains("buds")
            val (rates, maxBits) = extractCapabilities(btDevice)
            return OutputDeviceInfo(
                key = "bt:${lower}",
                displayName = name,
                kind = OutputDeviceKind.BLUETOOTH,
                isGalaxyBuds = isGalaxyBuds,
                isGalaxyBudsCore = isBudsCore,
                supportedSampleRates = rates,
                maxBitDepth = maxBits
            )
        }

        // 2. USB Headset / DAC
        val usbDevice = devices.firstOrNull { info ->
            info.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                info.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (usbDevice != null) {
            val rawName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                usbDevice.productName?.toString()?.trim().orEmpty()
            } else ""
            val name = rawName.ifBlank { "หูฟัง / DAC USB" }
            val (rates, maxBits) = extractCapabilities(usbDevice)
            return OutputDeviceInfo(
                key = "usb:${name.lowercase()}",
                displayName = name,
                kind = OutputDeviceKind.USB,
                supportedSampleRates = rates,
                maxBitDepth = maxBits
            )
        }

        // 3. Wired 3.5mm Headset / Headphones
        val wiredDevice = devices.firstOrNull { info ->
            info.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                info.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        }
        if (wiredDevice != null) {
            val (rates, maxBits) = extractCapabilities(wiredDevice)
            return OutputDeviceInfo(
                key = "wired",
                displayName = "หูฟังแบบมีสาย",
                kind = OutputDeviceKind.WIRED,
                supportedSampleRates = rates,
                maxBitDepth = maxBits
            )
        }

        // 4. Built-in Phone Speaker
        val speakerDevice = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        val (rates, maxBits) = speakerDevice?.let { extractCapabilities(it) } ?: (emptyList<Int>() to 0)
        return OutputDeviceInfo(
            key = "speaker",
            displayName = "ลำโพงเครื่อง",
            kind = OutputDeviceKind.SPEAKER,
            supportedSampleRates = rates,
            maxBitDepth = maxBits
        )
    }

    fun release() {
        runCatching {
            audioManager.unregisterAudioDeviceCallback(deviceCallback)
        }
    }
}
