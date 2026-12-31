package io.github.shibmagit.originmediaisland.service

import android.media.browse.MediaBrowser
import android.os.Bundle
import android.service.media.MediaBrowserService

/**
 * Minimal MediaBrowserService declaration so system media-source scanners
 * (such as Origin Player) discover this package alongside native players.
 */
class BridgeMediaBrowserService : MediaBrowserService() {

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?
    ): BrowserRoot {
        return BrowserRoot(ROOT_ID, null)
    }

    override fun onLoadChildren(
        parentId: String,
        result: Result<MutableList<MediaBrowser.MediaItem>>
    ) {
        result.sendResult(mutableListOf())
    }

    companion object {
        private const val ROOT_ID = "origin_media_island_root"
    }
}
