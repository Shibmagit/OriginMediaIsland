package io.github.shibmagit.originmediaisland.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import io.github.shibmagit.originmediaisland.OriginMediaIslandApp

class MediaButtonReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MEDIA_BUTTON) return
        val event = extractKeyEvent(intent) ?: return
        if (event.action != KeyEvent.ACTION_DOWN) return

        val engine = (context.applicationContext as? OriginMediaIslandApp)?.bridgeEngine ?: return
        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> engine.dispatchPlay()
            KeyEvent.KEYCODE_MEDIA_PAUSE -> engine.dispatchPause()
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_HEADSETHOOK -> engine.dispatchPlayPause()
            KeyEvent.KEYCODE_MEDIA_NEXT -> engine.dispatchNext()
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> engine.dispatchPrevious()
            KeyEvent.KEYCODE_MEDIA_STOP -> engine.dispatchStop()
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> engine.dispatchFastForward()
            KeyEvent.KEYCODE_MEDIA_REWIND -> engine.dispatchRewind()
        }
    }

    private fun extractKeyEvent(intent: Intent): KeyEvent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
    }
}
