package com.hellomusic.app.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.hellomusic.app.HelloMusicApplication
import com.hellomusic.app.MainActivity

@OptIn(UnstableApi::class)
class HelloMusicService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as HelloMusicApplication
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        // Attach Equalizer & BassBoost to ExoPlayer's audio session
        if (player.audioSessionId > 0) {
            app.audioEffectManager.attachAudioSession(player.audioSessionId)
        }
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId > 0) {
                    app.audioEffectManager.attachAudioSession(audioSessionId)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                app.outputAudioMonitor.updateIsPlaying(isPlaying)
                pushAudioFormat(app, player.audioFormat)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                pushAudioFormat(app, player.audioFormat)
            }
        })

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: DecoderReuseEvaluation?
            ) {
                pushAudioFormat(app, format)
            }

            override fun onAudioTrackInitialized(
                eventTime: AnalyticsListener.EventTime,
                audioTrackConfig: AudioSink.AudioTrackConfig
            ) {
                val bitDepth = pcmEncodingToBits(audioTrackConfig.encoding)
                val channels = Integer.bitCount(audioTrackConfig.channelConfig)
                app.outputAudioMonitor.updateAudioTrackOutput(
                    sampleRateHz = audioTrackConfig.sampleRate,
                    bitDepth = bitDepth,
                    channelCount = channels
                )
            }
        })

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    private fun pushAudioFormat(app: HelloMusicApplication, format: Format?) {
        if (format == null) return
        app.outputAudioMonitor.updateDecoderFormat(
            mimeType = format.sampleMimeType,
            bitrateBps = format.bitrate,
            sampleRateHz = format.sampleRate,
            bitDepth = pcmEncodingToBits(format.pcmEncoding),
            channelCount = format.channelCount
        )
    }

    private fun pcmEncodingToBits(encoding: Int): Int {
        return when (encoding) {
            C.ENCODING_PCM_8BIT -> 8
            C.ENCODING_PCM_16BIT -> 16
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
            else -> 0
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        val app = application as? HelloMusicApplication
        app?.outputAudioMonitor?.updateIsPlaying(false)
        app?.audioEffectManager?.releaseEffects()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
