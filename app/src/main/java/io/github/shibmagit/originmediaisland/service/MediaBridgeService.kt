package io.github.shibmagit.originmediaisland.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.KeyEvent
import io.github.shibmagit.originmediaisland.OriginMediaIslandApp
import io.github.shibmagit.originmediaisland.R
import io.github.shibmagit.originmediaisland.data.ActiveMirroredMedia
import io.github.shibmagit.originmediaisland.ui.MainActivity

class MediaBridgeService : Service() {

    private val engine: BridgeEngine
        get() = (application as OriginMediaIslandApp).bridgeEngine

    private lateinit var notificationManager: NotificationManager
    private lateinit var mediaSession: MediaSession
    private var isInForeground = false
    private var lastNotificationKey: String? = null
    private var lastSourcePkgForActivity: String? = null

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()
        engine.registerOriginScenes()

        mediaSession = MediaSession(this, SESSION_TAG).apply {
            setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            setExtras(
                Bundle().apply {
                    putBoolean(BridgeEngine.EXTRA_BRIDGE_MARKER, true)
                }
            )
            setSessionActivity(createSourceOrAppIntent(null))
            setMediaButtonReceiver(createMediaButtonReceiverIntent())
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    engine.dispatchPlay()
                }

                override fun onPause() {
                    engine.dispatchPause()
                }

                override fun onStop() {
                    engine.dispatchStop()
                }

                override fun onSkipToNext() {
                    engine.dispatchNext()
                }

                override fun onSkipToPrevious() {
                    engine.dispatchPrevious()
                }

                override fun onSeekTo(pos: Long) {
                    engine.dispatchSeekTo(pos)
                }

                override fun onFastForward() {
                    engine.dispatchFastForward()
                }

                override fun onRewind() {
                    engine.dispatchRewind()
                }
            })
        }
        engine.setServiceRunning(true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PREV -> engine.dispatchPrevious()
            ACTION_PLAY_PAUSE -> engine.dispatchPlayPause()
            ACTION_NEXT -> engine.dispatchNext()
            ACTION_STOP -> {
                deactivateAndStop()
                return START_NOT_STICKY
            }
            ACTION_HIDE_FOR_FOREGROUND -> {
                hideForSourceForeground()
                return START_STICKY
            }
            ACTION_FORCE_REANNOUNCE -> {
                lastNotificationKey = null
                val media = engine.uiState.value.mirroredMedia
                if (media != null) {
                    syncMediaSessionAndNotification(media, forceNotify = true)
                }
            }
            ACTION_UPDATE, null -> {
                val media = engine.uiState.value.mirroredMedia
                if (media == null) {
                    deactivateAndStop()
                    return START_NOT_STICKY
                }
                syncMediaSessionAndNotification(media, forceNotify = false)
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        engine.setMediaSessionActive(false)
        engine.setServiceRunning(false)
        runCatching {
            mediaSession.setPlaybackState(
                PlaybackState.Builder()
                    .setState(PlaybackState.STATE_STOPPED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0f)
                    .build()
            )
            mediaSession.setMetadata(null)
            mediaSession.isActive = false
            mediaSession.release()
        }
        super.onDestroy()
    }

    private fun syncMediaSessionAndNotification(
        media: ActiveMirroredMedia,
        forceNotify: Boolean
    ) {
        if (media.sourcePackage != lastSourcePkgForActivity) {
            lastSourcePkgForActivity = media.sourcePackage
            mediaSession.setSessionActivity(createSourceOrAppIntent(media.sourcePackage))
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

        val playbackState = PlaybackState.Builder()
            .setActions(media.actions)
            .setState(
                media.playbackState,
                media.positionMs,
                media.playbackSpeed,
                media.lastUpdateTimeMs
            )
            .build()

        mediaSession.setMetadata(metadataBuilder.build())
        mediaSession.setPlaybackState(playbackState)
        mediaSession.isActive = true
        engine.setMediaSessionActive(true)

        val notifyKey = "${media.sourcePackage}|${media.title}|${media.artist}|${media.isPlaying}|${media.albumArt != null}"
        if (!forceNotify && isInForeground && notifyKey == lastNotificationKey) {
            return
        }
        lastNotificationKey = notifyKey

        val notification = buildMediaNotification(media)
        if (!isInForeground) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isInForeground = true
        } else {
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildMediaNotification(media: ActiveMirroredMedia): Notification {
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
            .setMediaSession(mediaSession.sessionToken)
            .setShowActionsInCompactView(0, 1, 2)

        val subtitle = buildString {
            if (media.artist.isNotBlank()) {
                append(media.artist)
            }
            if (media.sourceAppLabel.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(media.sourceAppLabel)
            }
        }

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_media_bridge)
            .setContentTitle(media.title)
            .setContentText(subtitle)
            .setSubText(media.sourceAppLabel)
            .setContentIntent(mediaSession.controller.sessionActivity)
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
            .setClass(this, MediaButtonReceiver::class.java)
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        val pending = PendingIntent.getBroadcast(
            this,
            keyCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(
            Icon.createWithResource(this, iconRes),
            getString(labelRes),
            pending
        ).build()
    }

    private fun hideForSourceForeground() {
        // Keep the service and MediaSession allocated so re-showing on app exit is instant.
        lastNotificationKey = null
        runCatching {
            mediaSession.isActive = false
        }
        engine.setMediaSessionActive(false)
        if (isInForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isInForeground = false
        } else {
            notificationManager.cancel(NOTIFICATION_ID)
        }
    }

    private fun deactivateAndStop() {
        lastNotificationKey = null
        lastSourcePkgForActivity = null
        runCatching {
            mediaSession.setPlaybackState(
                PlaybackState.Builder()
                    .setState(PlaybackState.STATE_STOPPED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0f)
                    .build()
            )
            mediaSession.setMetadata(null)
            mediaSession.isActive = false
        }
        engine.setMediaSessionActive(false)
        if (isInForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isInForeground = false
        } else {
            notificationManager.cancel(NOTIFICATION_ID)
        }
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_bridge_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_bridge_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun createSourceOrAppIntent(sourcePackage: String?): PendingIntent {
        val launchIntent = sourcePackage?.let {
            packageManager.getLaunchIntentForPackage(it)
        } ?: Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val reqCode = sourcePackage?.hashCode() ?: 0
        return PendingIntent.getActivity(
            this,
            reqCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createMediaButtonReceiverIntent(): PendingIntent {
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setClass(this, MediaButtonReceiver::class.java)
        return PendingIntent.getBroadcast(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val CHANNEL_ID = "origin_media_island_playback"
        private const val SESSION_TAG = "OriginMediaIslandSession"
        private const val NOTIFICATION_ID = 4107

        const val ACTION_UPDATE = "io.github.shibmagit.originmediaisland.ACTION_UPDATE"
        const val ACTION_FORCE_REANNOUNCE = "io.github.shibmagit.originmediaisland.ACTION_FORCE_REANNOUNCE"
        const val ACTION_HIDE_FOR_FOREGROUND = "io.github.shibmagit.originmediaisland.ACTION_HIDE_FOR_FOREGROUND"
        const val ACTION_STOP = "io.github.shibmagit.originmediaisland.ACTION_STOP"
        const val ACTION_PREV = "io.github.shibmagit.originmediaisland.ACTION_PREV"
        const val ACTION_PLAY_PAUSE = "io.github.shibmagit.originmediaisland.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "io.github.shibmagit.originmediaisland.ACTION_NEXT"
    }
}
