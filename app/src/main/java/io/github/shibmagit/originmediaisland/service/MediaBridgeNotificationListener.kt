package io.github.shibmagit.originmediaisland.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.shibmagit.originmediaisland.OriginMediaIslandApp

class MediaBridgeNotificationListener : NotificationListenerService() {

    private val engine: BridgeEngine
        get() = (application as OriginMediaIslandApp).bridgeEngine

    override fun onListenerConnected() {
        super.onListenerConnected()
        engine.setListenerConnected(true)
        engine.refreshPermissionsAndSettings()
    }

    override fun onListenerDisconnected() {
        engine.setListenerConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        // Lightweight nudge for players that attach media session after notification post.
        if (sbn.notification.extras.containsKey("android.mediaSession")) {
            engine.refreshNow()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        if (sbn.notification.extras.containsKey("android.mediaSession")) {
            engine.refreshNow()
        }
    }
}
