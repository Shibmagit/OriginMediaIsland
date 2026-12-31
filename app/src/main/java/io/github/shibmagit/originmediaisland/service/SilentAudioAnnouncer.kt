package io.github.shibmagit.originmediaisland.service

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import io.github.shibmagit.originmediaisland.data.AudioKeepAliveMode
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

/**
 * Registers this package in AudioManager's active playback configurations with
 * zero-volume PCM silence (NO audio focus request, so it never pauses or ducks
 * the real player). Uses generation tokens so an exiting stream thread can
 * never clobber a newly started stream thread.
 */
class SilentAudioAnnouncer {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val generation = AtomicLong(0L)

    @Volatile
    private var streamThread: Thread? = null
    private var lastPulseElapsedMs = 0L

    fun isStreamAlive(): Boolean {
        val t = streamThread ?: return false
        return t.isAlive
    }

    fun update(
        playing: Boolean,
        mode: AudioKeepAliveMode,
        force: Boolean = false,
        onResult: (ok: Boolean, detail: String) -> Unit
    ) {
        if (!playing) {
            stop(onResult)
            return
        }
        when (mode) {
            AudioKeepAliveMode.CONTINUOUS -> {
                if (!force && isStreamAlive()) return
                startStreaming(onResult)
            }
            AudioKeepAliveMode.PULSE -> {
                stopInternal()
                firePulseBurst(force = force, onResult = onResult)
            }
        }
    }

    fun stop(onResult: ((ok: Boolean, detail: String) -> Unit)? = null) {
        val wasActive = streamThread != null
        stopInternal()
        if (wasActive) {
            onResult?.invoke(false, "Idle")
        }
    }

    private fun startStreaming(onResult: (ok: Boolean, detail: String) -> Unit) {
        val myGen = generation.incrementAndGet()
        streamThread?.interrupt()

        val newThread = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    STREAM_SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(1024)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(STREAM_SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                track.setVolume(0f)
                track.play()

                if (generation.get() != myGen) return@Thread
                onResult(true, "Silent stream active")

                val silence = ByteArray(minBuf)
                while (generation.get() == myGen && !Thread.currentThread().isInterrupted) {
                    val written = track.write(silence, 0, silence.size)
                    if (written < 0) break
                }
            } catch (t: Throwable) {
                if (generation.get() == myGen) {
                    Log.w(TAG, "Silent stream stopped with error", t)
                    onResult(false, "Stream error: ${t.message ?: t.javaClass.simpleName}")
                }
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
                // Only clear reference if we are still the active generation.
                if (generation.get() == myGen) {
                    streamThread = null
                }
            }
        }, "OriginMediaIsland-SilentStream-$myGen").apply {
            isDaemon = true
        }
        streamThread = newThread
        newThread.start()
    }

    private fun firePulseBurst(
        force: Boolean,
        onResult: (ok: Boolean, detail: String) -> Unit
    ) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastPulseElapsedMs < MIN_PULSE_INTERVAL_MS) return
        lastPulseElapsedMs = now

        playSinglePulse(onResult)
        mainHandler.postDelayed({ playSinglePulse { _, _ -> } }, SECOND_PULSE_DELAY_MS)
    }

    private fun playSinglePulse(onResult: (ok: Boolean, detail: String) -> Unit) {
        runCatching {
            val sampleCount = (PULSE_SAMPLE_RATE * PULSE_DURATION_MS) / 1000
            val pcmSilence = ShortArray(sampleCount)
            val minBuf = AudioTrack.getMinBufferSize(
                PULSE_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) error("Invalid minBufferSize: $minBuf")
            val bufferBytes = max(minBuf, pcmSilence.size * 2)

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
                        .setSampleRate(PULSE_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.setVolume(0f)
            track.write(pcmSilence, 0, pcmSilence.size)
            track.play()
            mainHandler.postDelayed({
                runCatching { track.stop() }
                runCatching { track.release() }
            }, PULSE_DURATION_MS + 150L)
            "Pulse OK (${PULSE_DURATION_MS}ms)"
        }.onSuccess { detail ->
            onResult(true, detail)
        }.onFailure { err ->
            Log.w(TAG, "Silent pulse failed", err)
            onResult(false, "Pulse error: ${err.message ?: err.javaClass.simpleName}")
        }
    }

    private fun stopInternal() {
        generation.incrementAndGet()
        streamThread?.interrupt()
        streamThread = null
    }

    companion object {
        private const val TAG = "SilentAudioAnnouncer"
        private const val STREAM_SAMPLE_RATE = 8000
        private const val PULSE_SAMPLE_RATE = 44100
        private const val PULSE_DURATION_MS = 800
        private const val SECOND_PULSE_DELAY_MS = 1200L
        private const val MIN_PULSE_INTERVAL_MS = 2500L
    }
}
