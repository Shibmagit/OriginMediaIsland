package io.github.shibmagit.originmediaisland.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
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

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()

        mediaSession = MediaSession(this, SESSION_TAG).apply {
            setExtras(
                Bundle().apply {
                    putBoolean(BridgeEngine.EXTRA_BRIDGE_MARKER, true)
                }
            )
            setSessionActivity(createOpenAppIntent())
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
            ACTION_UPDATE, null -> {
                val media = engine.uiState.value.mirroredMedia
                if (media == null) {
                    deactivateAndStop()
                    return START_NOT_STICKY
                }
                syncMediaSessionAndNotification(media)
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        engine.setServiceRunning(false)
        runCatching {
            mediaSession.isActive = false
            mediaSession.release()
        }
        super.onDestroy()
    }

    private fun syncMediaSessionAndNotification(media: ActiveMirroredMedia) {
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
        val prevAction = Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_ctrl_prev),
            getString(R.string.action_previous),
            createServiceActionIntent(ACTION_PREV, 1)
        ).build()

        val playPauseAction = Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(
                this,
                if (media.isPlaying) R.drawable.ic_ctrl_pause else R.drawable.ic_ctrl_play
            ),
            getString(if (media.isPlaying) R.string.action_pause else R.string.action_play),
            createServiceActionIntent(ACTION_PLAY_PAUSE, 2)
        ).build()

        val nextAction = Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_ctrl_next),
            getString(R.string.action_next),
            createServiceActionIntent(ACTION_NEXT, 3)
        ).build()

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
            .setContentIntent(createOpenAppIntent())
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

    private fun deactivateAndStop() {
        runCatching {
            mediaSession.isActive = false
        }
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

    private fun createOpenAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createServiceActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, MediaBridgeService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val CHANNEL_ID = "origin_media_island_playback"
        private const val SESSION_TAG = "OriginMediaIslandSession"
        private const val NOTIFICATION_ID = 4107

        const val ACTION_UPDATE = "io.github.shibmagit.originmediaisland.ACTION_UPDATE"
        const val ACTION_STOP = "io.github.shibmagit.originmediaisland.ACTION_STOP"
        const val ACTION_PREV = "io.github.shibmagit.originmediaisland.ACTION_PREV"
        const val ACTION_PLAY_PAUSE = "io.github.shibmagit.originmediaisland.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "io.github.shibmagit.originmediaisland.ACTION_NEXT"
    }
}
