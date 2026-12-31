package io.github.shibmagit.originmediaisland.service

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process

/**
 * Lightweight sticky foreground-app tracker backed by UsageStatsManager.
 * Keeps the most recently resumed non-SystemUI package sticky so staying inside
 * the player app for minutes never loses state, runs only while media is actively
 * mirrored, and pauses automatically while the screen is off.
 */
class ForegroundAppMonitor(
    private val context: Context,
    private val onForegroundPackageChanged: (String?) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
    private val powerManager =
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private var monitoring = false
    private var receiverRegistered = false
    private var lastForegroundPackage: String? = null
    private var lastEventTimestamp: Long = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (!monitoring) return
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    mainHandler.removeCallbacks(checkRunnable)
                }
                Intent.ACTION_SCREEN_ON -> {
                    mainHandler.removeCallbacks(checkRunnable)
                    pollOnce(INITIAL_LOOKBACK_MS)
                    mainHandler.postDelayed(checkRunnable, POLL_INTERVAL_MS)
                }
            }
        }
    }

    private val checkRunnable = object : Runnable {
        override fun run() {
            if (!monitoring || !isScreenInteractive()) return
            pollOnce(INCREMENTAL_LOOKBACK_MS)
            mainHandler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun setMonitoring(active: Boolean) {
        if (active == monitoring) return
        monitoring = active
        if (active && hasUsageStatsPermission()) {
            lastEventTimestamp = 0L
            registerScreenReceiver()
            if (isScreenInteractive()) {
                pollOnce(INITIAL_LOOKBACK_MS)
                mainHandler.postDelayed(checkRunnable, POLL_INTERVAL_MS)
            }
        } else {
            mainHandler.removeCallbacks(checkRunnable)
            unregisterScreenReceiver()
            lastEventTimestamp = 0L
            if (lastForegroundPackage != null) {
                lastForegroundPackage = null
                onForegroundPackageChanged(null)
            }
        }
    }

    fun currentPackage(): String? = lastForegroundPackage

    private fun isScreenInteractive(): Boolean {
        return powerManager?.isInteractive ?: true
    }

    private fun registerScreenReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(screenReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    private fun unregisterScreenReceiver() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(screenReceiver) }
        receiverRegistered = false
    }

    private fun pollOnce(lookbackMs: Long) {
        val usm = usageStatsManager ?: return
        if (!hasUsageStatsPermission()) return

        val now = System.currentTimeMillis()
        val start = if (lastEventTimestamp > 0L) {
            (lastEventTimestamp - 500L).coerceAtLeast(now - lookbackMs)
        } else {
            now - lookbackMs
        }

        val events = runCatching {
            usm.queryEvents(start, now)
        }.getOrNull() ?: return

        val event = UsageEvents.Event()
        var newestPkg: String? = null
        var newestTime = lastEventTimestamp

        val resumedEventType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            @Suppress("DEPRECATION")
            UsageEvents.Event.MOVE_TO_FOREGROUND
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == resumedEventType && event.timeStamp >= newestTime) {
                val pkg = event.packageName ?: continue
                if (pkg == SYSTEM_UI_PACKAGE || pkg == "android") continue
                newestPkg = pkg
                newestTime = event.timeStamp
            }
        }

        // Only update when we actually observe a newer non-SystemUI resume event.
        // Keeping lastForegroundPackage sticky prevents losing state during long playback.
        if (newestPkg != null) {
            lastEventTimestamp = newestTime
            if (newestPkg != lastForegroundPackage) {
                lastForegroundPackage = newestPkg
                onForegroundPackageChanged(newestPkg)
            }
        }
    }

    companion object {
        private const val POLL_INTERVAL_MS = 250L
        private const val INCREMENTAL_LOOKBACK_MS = 10_000L
        private const val INITIAL_LOOKBACK_MS = 300_000L
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}
