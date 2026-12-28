package com.hellomusic.app.data.scanner

import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import com.hellomusic.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class AudioQualityInfo(
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0
)

class AudioQualityInspector(private val context: Context) {

    private val cache = ConcurrentHashMap<String, AudioQualityInfo>()

    fun estimateFast(sizeBytes: Long, durationMs: Long): AudioQualityInfo {
        val approxKbps = if (sizeBytes > 0L && durationMs >= 1_000L) {
            ((sizeBytes * 8L) / durationMs).toInt().coerceIn(8, 20_000)
        } else 0
        return AudioQualityInfo(bitrateKbps = approxKbps)
    }

    suspend fun inspect(song: Song): AudioQualityInfo = withContext(Dispatchers.IO) {
        val key = "${song.id}_${song.sizeBytes}"
        cache[key]?.let { return@withContext it }

        var bitrateKbps = 0
        var sampleRateHz = 0
        var bitDepth = 0

        // 1) Fast exact header parse for lossless FLAC / WAV
        when (song.formatLabel) {
            "FLAC" -> {
                val parsed = parseFlacHeader(song)
                if (parsed != null) {
                    sampleRateHz = parsed.sampleRateHz
                    bitDepth = parsed.bitDepth
                }
            }
            "WAV" -> {
                val parsed = parseWavHeader(song)
                if (parsed != null) {
                    sampleRateHz = parsed.sampleRateHz
                    bitDepth = parsed.bitDepth
                    bitrateKbps = parsed.bitrateKbps
                }
            }
        }

        // 2) MediaExtractor for exact bitrate / sample rate / PCM encoding across formats
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, song.contentUri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (!mime.startsWith("audio/")) continue

                if (sampleRateHz <= 0 && format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    sampleRateHz = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                }
                if (bitrateKbps <= 0 && format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    val bps = format.getInteger(MediaFormat.KEY_BIT_RATE)
                    if (bps > 0) bitrateKbps = (bps / 1000).coerceAtLeast(1)
                }
                if (bitDepth <= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                    format.containsKey(MediaFormat.KEY_PCM_ENCODING)
                ) {
                    bitDepth = when (format.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                        AudioFormat.ENCODING_PCM_16BIT -> 16
                        AudioFormat.ENCODING_PCM_FLOAT -> 32
                        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            when (format.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                                AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                                AudioFormat.ENCODING_PCM_32BIT -> 32
                                else -> 0
                            }
                        } else 0
                    }
                }
                break
            }
        } catch (_: Exception) {
            // Fallback to size/duration estimate below
        } finally {
            runCatching { extractor.release() }
        }

        // 3) Fallback bitrate calculation from file size & duration
        if (bitrateKbps <= 0 && song.sizeBytes > 0L && song.durationMs >= 1_000L) {
            bitrateKbps = ((song.sizeBytes * 8L) / song.durationMs).toInt().coerceIn(8, 20_000)
        }

        // Standard MP3/AAC/OGG lossless check: never artificially report bitDepth > 0 for lossy formats
        if (!song.isLossless) {
            bitDepth = 0
        }

        val info = AudioQualityInfo(
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth
        )
        cache[key] = info
        info
    }

    private fun parseFlacHeader(song: Song): AudioQualityInfo? {
        return try {
            context.contentResolver.openInputStream(song.contentUri)?.use { input ->
                val header = ByteArray(42)
                val read = readFully(input, header)
                if (read < 26) return null
                // Check "fLaC" magic bytes
                if (header[0] != 'f'.code.toByte() ||
                    header[1] != 'L'.code.toByte() ||
                    header[2] != 'a'.code.toByte() ||
                    header[3] != 'C'.code.toByte()
                ) return null
                // Metadata block type 0 = STREAMINFO (masked with 0x7F to ignore last-metadata flag)
                val blockType = header[4].toInt() and 0x7F
                if (blockType != 0) return null

                val sampleRate = ((header[18].toInt() and 0xFF) shl 12) or
                    ((header[19].toInt() and 0xFF) shl 4) or
                    ((header[20].toInt() and 0xF0) ushr 4)
                val bitsPerSample = (((header[20].toInt() and 0x01) shl 4) or
                    ((header[21].toInt() and 0xF0) ushr 4)) + 1

                if (sampleRate > 0) {
                    AudioQualityInfo(
                        sampleRateHz = sampleRate,
                        bitDepth = if (bitsPerSample in 8..32) bitsPerSample else 0
                    )
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseWavHeader(song: Song): AudioQualityInfo? {
        return try {
            context.contentResolver.openInputStream(song.contentUri)?.use { input ->
                val riff = ByteArray(12)
                if (readFully(input, riff) < 12) return null
                if (String(riff, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                    String(riff, 8, 4, Charsets.US_ASCII) != "WAVE"
                ) return null

                val chunkHeader = ByteArray(8)
                repeat(12) {
                    if (readFully(input, chunkHeader) < 8) return null
                    val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                    val chunkSize = readLeInt(chunkHeader, 4).toLong() and 0xFFFFFFFFL
                    if (chunkId == "fmt " && chunkSize >= 16L) {
                        val fmt = ByteArray(16)
                        if (readFully(input, fmt) < 16) return null
                        val sampleRate = readLeInt(fmt, 4)
                        val byteRate = readLeInt(fmt, 8)
                        val bitsPerSample = readLeShort(fmt, 14)
                        return AudioQualityInfo(
                            bitrateKbps = if (byteRate > 0) (byteRate * 8) / 1000 else 0,
                            sampleRateHz = if (sampleRate > 0) sampleRate else 0,
                            bitDepth = if (bitsPerSample in 8..64) bitsPerSample else 0
                        )
                    } else {
                        val toSkip = chunkSize + (chunkSize and 1L)
                        var skipped = 0L
                        while (skipped < toSkip) {
                            val s = input.skip(toSkip - skipped)
                            if (s <= 0L) return null
                            skipped += s
                        }
                    }
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readFully(input: java.io.InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read <= 0) break
            total += read
        }
        return total
    }

    private fun readLeInt(b: ByteArray, offset: Int): Int {
        return (b[offset].toInt() and 0xFF) or
            ((b[offset + 1].toInt() and 0xFF) shl 8) or
            ((b[offset + 2].toInt() and 0xFF) shl 16) or
            ((b[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun readLeShort(b: ByteArray, offset: Int): Int {
        return (b[offset].toInt() and 0xFF) or
            ((b[offset + 1].toInt() and 0xFF) shl 8)
    }
}
