package io.github.shibmagit.originmediaisland.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import io.github.shibmagit.originmediaisland.R
import io.github.shibmagit.originmediaisland.data.ActiveMirroredMedia
import io.github.shibmagit.originmediaisland.data.AudioKeepAliveMode
import io.github.shibmagit.originmediaisland.ui.MainActivity

/**
 * Owns the mirrored MediaSession, MediaStyle notification, and SilentAudioAnnouncer
 * directly inside the bound NotificationListenerService so playback hooks and
 * hide/show toggles execute in milliseconds with zero background FGS cold-starts.
 */
class IslandSessionPublisher(
    private val context: Context,
    private val engine: BridgeEngine
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val silentAudio = SilentAudioAnnouncer()

    private var mediaSession: MediaSession? = null
    private var lastNotificationKey: String? = null
    private var lastSourcePkgForActivity: String? = null
    private var lastPlayingState: Boolean = false
    private var lastSourcePackage: String? = null
    private var lastAudioMode: AudioKeepAliveMode? = null
    private var lastUseNotification: Boolean = true
    private var currentlyHidden: Boolean = false
    private var hiddenAtElapsedMs: Long = 0L
    private var lastPublishedMedia: ActiveMirroredMedia? = null

    private val backupReannounceRunnable = Runnable {
        val media = lastPublishedMedia ?: return@Runnable
        if (currentlyHidden || !media.isPlaying) return@Runnable
        val session = mediaSession ?: return@Runnable
        val mode = lastAudioMode ?: return@Runnable
        // Follow-up kick for cold starts / rapid hide->show so OriginPlayer reliably attaches
        // without the user needing to manually pause and resume.
        session.isActive = true
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(media.actions)
                .setState(
                    media.playbackState,
                    computeFreshPosition(media),
                    media.playbackSpeed,
                    SystemClock.elapsedRealtime()
                )
                .build()
        )
        lastNotificationKey = null
        if (lastUseNotification) {
            runCatching {
                notificationManager.notify(NOTIFICATION_ID, buildMediaNotification(session, media))
            }
        }
        val shouldKickAudio = mode == AudioKeepAliveMode.PULSE || !silentAudio.isStreamAlive()
        if (shouldKickAudio) {
            silentAudio.update(playing = true, mode = mode, force = true) { ok, detail ->
                engine.updateAudioStatus(ok, detail)
            }
        }
    }

    fun create() {
        ensureNotificationChannel()
        if (mediaSession != null) return

        mediaSession = MediaSession(context, SESSION_TAG).apply {
            setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            setExtras(
                Bundle().apply {
                    putBoolean(BridgeEngine.EXTRA_BRIDGE_MARKER, true)
                }
            )
            setSessionActivity(createOpenIntent(null))
            setMediaButtonReceiver(createMediaButtonReceiverIntent())
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { engine.dispatchPlay() }
                override fun onPause() { engine.dispatchPause() }
                override fun onStop() { engine.dispatchStop() }
                override fun onSkipToNext() { engine.dispatchNext() }
                override fun onSkipToPrevious() { engine.dispatchPrevious() }
                override fun onSeekTo(pos: Long) { engine.dispatchSeekTo(pos) }
                override fun onFastForward() { engine.dispatchFastForward() }
                override fun onRewind() { engine.dispatchRewind() }
            })
        }
    }

    fun publish(
        media: ActiveMirroredMedia,
        audioMode: AudioKeepAliveMode,
        useNotification: Boolean = true,
        forceNotify: Boolean = false,
        forceAudio: Boolean = false
    ) {
        val session = mediaSession ?: run {
            create()
            mediaSession
        } ?: return

        if (media.sourcePackage != lastSourcePkgForActivity) {
            lastSourcePkgForActivity = media.sourcePackage
            session.setSessionActivity(createOpenIntent(media.sourcePackage))
        }

        val metadataBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, media.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, media.artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, media.album)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, media.title)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, media.artist)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION, media.sourceAppLabel)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, media.durationMs)

        if (media.albumArt != null) {
            metadataBuilder
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, media.albumArt)
                .putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, media.albumArt)
        }

        val wasHidden = currentlyHidden
        val rapidReshow = wasHidden && (SystemClock.elapsedRealtime() - hiddenAtElapsedMs < RAPID_RESHOW_WINDOW_MS)
        val coldStartPlaying = media.isPlaying && !lastPlayingState && !wasHidden
        val sourceChangedPlaying = media.isPlaying && media.sourcePackage != lastSourcePackage && !wasHidden
        val needsFreshAnnounce = wasHidden || coldStartPlaying || sourceChangedPlaying
        currentlyHidden = false
        lastPublishedMedia = media
        if (needsFreshAnnounce || !media.isPlaying) {
            mainHandler.removeCallbacks(backupReannounceRunnable)
        }

        val effectiveUpdateTime = if (needsFreshAnnounce) SystemClock.elapsedRealtime() else media.lastUpdateTimeMs
        val effectivePos = if (needsFreshAnnounce) computeFreshPosition(media) else media.positionMs

        val playbackState = PlaybackState.Builder()
            .setActions(media.actions)
            .setState(
                media.playbackState,
                effectivePos,
                media.playbackSpeed,
                effectiveUpdateTime
            )
            .build()

        session.setMetadata(metadataBuilder.build())
        session.setPlaybackState(playbackState)
        session.isActive = true
        engine.setMediaSessionActive(true)

        val notifyModeChanged = useNotification != lastUseNotification
        lastUseNotification = useNotification
        val notifyKey =
            "${media.sourcePackage}|${media.title}|${media.artist}|${media.isPlaying}|${media.albumArt != null}|${media.isTestCard}"
        if (!useNotification) {
            if (notifyModeChanged || lastNotificationKey != null) {
                lastNotificationKey = null
                runCatching { notificationManager.cancel(NOTIFICATION_ID) }
            }
        } else if (forceNotify || wasHidden || notifyModeChanged || needsFreshAnnounce || notifyKey != lastNotificationKey) {
            lastNotificationKey = notifyKey
            runCatching {
                notificationManager.notify(NOTIFICATION_ID, buildMediaNotification(session, media))
            }.onFailure { err ->
                engine.reportError("Notification error: ${err.message ?: err.javaClass.simpleName}")
            }
        }

        val modeChanged = audioMode != lastAudioMode
        val playChanged = media.isPlaying != lastPlayingState
        val streamDied = media.isPlaying &&
            audioMode == AudioKeepAliveMode.CONTINUOUS &&
            !silentAudio.isStreamAlive()
        if (forceAudio || wasHidden || sourceChangedPlaying || modeChanged || playChanged || streamDied) {
            lastAudioMode = audioMode
            lastPlayingState = media.isPlaying
            silentAudio.update(
                playing = media.isPlaying,
                mode = audioMode,
                force = forceAudio || wasHidden || streamDied
            ) { ok, detail ->
                engine.updateAudioStatus(ok, detail)
            }
        }
        lastSourcePackage = media.sourcePackage

        if (media.isPlaying && !media.isTestCard) {
            when {
                rapidReshow -> mainHandler.postDelayed(backupReannounceRunnable, RAPID_REANNOUNCE_DELAY_MS)
                coldStartPlaying || sourceChangedPlaying ->
                    mainHandler.postDelayed(backupReannounceRunnable, COLD_START_REANNOUNCE_DELAY_MS)
            }
        }
    }

    /**
     * Hides Origin Island while the real source app is open on screen.
     * On OriginOS 6, the pill is gated by MediaSession.isActive + active AudioTrack,
     * so all three are paused cleanly. Rapid hide->show transitions get a backup
     * re-announce inside publish() to bypass OriginOS's internal cooldown window.
     */
    fun hideTemporarily() {
        if (currentlyHidden) return
        currentlyHidden = true
        hiddenAtElapsedMs = SystemClock.elapsedRealtime()
        mainHandler.removeCallbacks(backupReannounceRunnable)
        lastNotificationKey = null
        lastPlayingState = false
        silentAudio.stop { _, detail -> engine.updateAudioStatus(false, detail) }
        runCatching { notificationManager.cancel(NOTIFICATION_ID) }
        // Push explicit STATE_STOPPED before isActive=false so OriginOS 6 reliably
        // dismisses the pill every time instead of leaving the last STATE_PLAYING stuck.
        mediaSession?.let { s ->
            runCatching {
                s.setPlaybackState(
                    PlaybackState.Builder()
                        .setState(
                            PlaybackState.STATE_STOPPED,
                            PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                            0f
                        )
                        .build()
                )
                s.isActive = false
            }
        }
        engine.setMediaSessionActive(false)
    }

    fun clear() {
        currentlyHidden = false
        lastPublishedMedia = null
        mainHandler.removeCallbacks(backupReannounceRunnable)
        lastNotificationKey = null
        lastSourcePkgForActivity = null
        lastSourcePackage = null
        lastPlayingState = false
        lastAudioMode = null
        silentAudio.stop { _, detail -> engine.updateAudioStatus(false, detail) }
        runCatching { notificationManager.cancel(NOTIFICATION_ID) }
        mediaSession?.let { s ->
            runCatching {
                s.setPlaybackState(
                    PlaybackState.Builder()
                        .setState(
                            PlaybackState.STATE_STOPPED,
                            PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                            0f
                        )
                        .build()
                )
                s.setMetadata(null)
                s.isActive = false
            }
        }
        engine.setMediaSessionActive(false)
    }

    fun release() {
        clear()
        runCatching { mediaSession?.release() }
        mediaSession = null
    }

    private fun buildMediaNotification(
        session: MediaSession,
        media: ActiveMirroredMedia
    ): Notification {
        val prevAction = buildMediaKeyAction(
            R.drawable.ic_ctrl_prev,
            R.string.action_previous,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS
        )
        val playPauseAction = if (media.isPlaying) {
            buildMediaKeyAction(
                R.drawable.ic_ctrl_pause,
                R.string.action_pause,
                KeyEvent.KEYCODE_MEDIA_PAUSE
            )
        } else {
            buildMediaKeyAction(
                R.drawable.ic_ctrl_play,
                R.string.action_play,
                KeyEvent.KEYCODE_MEDIA_PLAY
            )
        }
        val nextAction = buildMediaKeyAction(
            R.drawable.ic_ctrl_next,
            R.string.action_next,
            KeyEvent.KEYCODE_MEDIA_NEXT
        )

        val mediaStyle = Notification.MediaStyle()
            .setMediaSession(session.sessionToken)
            .setShowActionsInCompactView(0, 1, 2)

        val subtitle = buildString {
            if (media.artist.isNotBlank()) append(media.artist)
            if (media.sourceAppLabel.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(media.sourceAppLabel)
            }
        }

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_media_bridge)
            .setContentTitle(media.title)
            .setContentText(subtitle)
            .setSubText(media.sourceAppLabel)
            .setContentIntent(session.controller.sessionActivity)
            .setStyle(mediaStyle)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(media.isPlaying)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(prevAction)
            .addAction(playPauseAction)
            .addAction(nextAction)

        if (media.albumArt != null) {
            builder.setLargeIcon(media.albumArt)
        }

        return builder.build()
    }

    private fun buildMediaKeyAction(iconRes: Int, labelRes: Int, keyCode: Int): Notification.Action {
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setClass(context, MediaButtonReceiver::class.java)
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        val pending = PendingIntent.getBroadcast(
            context,
            keyCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(
            Icon.createWithResource(context, iconRes),
            context.getString(labelRes),
            pending
        ).build()
    }

    private fun ensureNotificationChannel() {
        if (notificationManager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.channel_bridge_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_bridge_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun createOpenIntent(sourcePackage: String?): PendingIntent {
        val launchIntent = sourcePackage
            ?.takeIf { it != context.packageName }
            ?.let { context.packageManager.getLaunchIntentForPackage(it) }
            ?: Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        val reqCode = sourcePackage?.hashCode() ?: 0
        return PendingIntent.getActivity(
            context,
            reqCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createMediaButtonReceiverIntent(): PendingIntent {
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setClass(context, MediaButtonReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun computeFreshPosition(media: ActiveMirroredMedia): Long {
        if (!media.isPlaying || media.lastUpdateTimeMs <= 0L) return media.positionMs
        val elapsed = (SystemClock.elapsedRealtime() - media.lastUpdateTimeMs).coerceAtLeast(0L)
        val speed = if (media.playbackSpeed > 0f) media.playbackSpeed else 1f
        val pos = media.positionMs + (elapsed * speed).toLong()
        return if (media.durationMs > 0L) pos.coerceIn(0L, media.durationMs) else pos
    }

    companion object {
        private const val CHANNEL_ID = "origin_media_island_playback"
        private const val SESSION_TAG = "OriginMediaIslandSession"
        private const val NOTIFICATION_ID = 4107
        private const val RAPID_RESHOW_WINDOW_MS = 2_500L
        private const val RAPID_REANNOUNCE_DELAY_MS = 650L
        private const val COLD_START_REANNOUNCE_DELAY_MS = 1_100L
    }
}
