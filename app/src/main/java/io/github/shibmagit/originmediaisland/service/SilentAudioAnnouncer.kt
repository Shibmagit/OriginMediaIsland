package io.github.shibmagit.originmediaisland.service

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import kotlin.math.max

/**
 * Registers this package briefly in AudioManager's active playback configurations
 * with zero-volume PCM silence and NO audio focus request. OriginOS OriginPlayer
 * watches active USAGE_MEDIA audio output before surfacing a MediaSession card.
 */
class SilentAudioAnnouncer {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastBurstElapsedMs = 0L

    fun announceBurst(
        force: Boolean = false,
        onResult: (ok: Boolean, detail: String) -> Unit
    ) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastBurstElapsedMs < MIN_BURST_INTERVAL_MS) {
            return
        }
        lastBurstElapsedMs = now

        playSinglePulse(PULSE_DURATION_MS, onResult)
        mainHandler.postDelayed({
            playSinglePulse(PULSE_DURATION_MS) { _, _ -> }
        }, SECOND_PULSE_DELAY_MS)
    }

    private fun playSinglePulse(
        durationMs: Int,
        onResult: (ok: Boolean, detail: String) -> Unit
    ) {
        runCatching {
            val sampleCount = (SAMPLE_RATE * durationMs) / 1000
            val pcmSilence = ShortArray(sampleCount)
            val minBufferBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufferBytes <= 0) {
                error("Invalid minBufferSize: $minBufferBytes")
            }
            val bufferBytes = max(minBufferBytes, pcmSilence.size * 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.setVolume(0f)
            track.write(pcmSilence, 0, pcmSilence.size)
            track.play()

            mainHandler.postDelayed(
                {
                    runCatching { track.stop() }
                    runCatching { track.release() }
                },
                durationMs + RELEASE_PADDING_MS
            )
            "Pulse OK (${durationMs}ms)"
        }.onSuccess { detail ->
            onResult(true, detail)
        }.onFailure { err ->
            Log.w(TAG, "Silent audio pulse failed", err)
            onResult(false, "Pulse failed: ${err.message ?: err.javaClass.simpleName}")
        }
    }

    companion object {
        private const val TAG = "SilentAudioAnnouncer"
        private const val SAMPLE_RATE = 44100
        private const val PULSE_DURATION_MS = 800
        private const val SECOND_PULSE_DELAY_MS = 1200L
        private const val RELEASE_PADDING_MS = 150L
        private const val MIN_BURST_INTERVAL_MS = 2500L
    }
}
