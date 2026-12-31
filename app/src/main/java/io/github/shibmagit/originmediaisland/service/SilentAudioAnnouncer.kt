package io.github.shibmagit.originmediaisland.service

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import android.util.Log

/**
 * Keeps a zero-volume silent USAGE_MEDIA AudioTrack stream active while mirrored
 * media is playing (with NO audio focus request, so it never pauses or ducks the
 * real player). OriginOS OriginPlayer checks active AudioPlaybackConfiguration
 * entries to keep its media card attached to the session.
 */
class SilentAudioAnnouncer {

    @Volatile
    private var streaming = false
    private var streamThread: Thread? = null

    fun setPlaying(
        playing: Boolean,
        onResult: (ok: Boolean, detail: String) -> Unit
    ) {
        if (playing) {
            startStreaming(onResult)
        } else {
            stopStreaming(onResult)
        }
    }

    fun restartStreaming(onResult: (ok: Boolean, detail: String) -> Unit) {
        stopStreamingInternal()
        startStreaming(onResult)
    }

    private fun startStreaming(onResult: (ok: Boolean, detail: String) -> Unit) {
        if (streaming) return
        streaming = true
        streamThread = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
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
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                track.setVolume(0f)
                track.play()
                onResult(true, "Silent stream active")

                val silence = ByteArray(minBuf)
                while (streaming) {
                    val written = track.write(silence, 0, silence.size)
                    if (written < 0) break
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Silent stream stopped with error", t)
                onResult(false, "Stream error: ${t.message ?: t.javaClass.simpleName}")
            } finally {
                streaming = false
                runCatching { track?.stop() }
                runCatching { track?.release() }
            }
        }, "OriginMediaIsland-SilentAudio").apply {
            isDaemon = true
            start()
        }
    }

    private fun stopStreaming(onResult: (ok: Boolean, detail: String) -> Unit) {
        if (!streaming && streamThread == null) return
        stopStreamingInternal()
        onResult(false, "Idle")
    }

    private fun stopStreamingInternal() {
        streaming = false
        streamThread?.interrupt()
        streamThread = null
    }

    companion object {
        private const val TAG = "SilentAudioAnnouncer"
        private const val SAMPLE_RATE = 8000
    }
}
