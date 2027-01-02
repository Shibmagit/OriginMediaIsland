package io.github.shibmagit.originmediaisland.service

import android.app.Notification
import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSession
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.shibmagit.originmediaisland.OriginMediaIslandApp
import io.github.shibmagit.originmediaisland.data.ActiveMirroredMedia
import io.github.shibmagit.originmediaisland.data.AudioKeepAliveMode

class MediaBridgeNotificationListener : NotificationListenerService(), BridgeEngine.IslandHost {

    private val engine: BridgeEngine
        get() = (application as OriginMediaIslandApp).bridgeEngine

    private var publisher: IslandSessionPublisher? = null

    override fun onListenerConnected() {
        super.onListenerConnected()
        val pub = IslandSessionPublisher(this, engine).also { it.create() }
        publisher = pub
        engine.attachHost(this)
        engine.setListenerConnected(true)
        engine.refreshPermissionsAndSettings()
    }

    override fun onListenerDisconnected() {
        engine.setListenerConnected(false)
        engine.detachHost(this)
        publisher?.release()
        publisher = null
        // Self-heal transient disconnects automatically.
        runCatching {
            requestRebind(ComponentName(this, MediaBridgeNotificationListener::class.java))
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val token = extractMediaSessionToken(sbn.notification) ?: return
        val controller = runCatching { MediaController(this, token) }.getOrNull() ?: return
        engine.onDirectMediaControllerEvent(controller)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        if (sbn.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
            engine.onSourceNotificationRemoved(sbn.packageName)
        }
    }

    override fun onPublish(
        media: ActiveMirroredMedia,
        audioMode: AudioKeepAliveMode,
        useNotification: Boolean,
        forceNotify: Boolean,
        forceAudio: Boolean
    ) {
        publisher?.publish(media, audioMode, useNotification, forceNotify, forceAudio)
    }

    override fun onHideTemporarily() {
        publisher?.hideTemporarily()
    }

    override fun onClear() {
        publisher?.clear()
    }

    private fun extractMediaSessionToken(notification: Notification): MediaSession.Token? {
        val extras = notification.extras ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)
        }
    }
}
