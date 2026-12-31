package io.github.shibmagit.originmediaisland.service

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process

/**
 * Lightweight foreground-app tracker backed by UsageStatsManager.
 * Runs only while a media session is actively mirrored, so battery overhead is negligible
 * when idle. Lets the bridge hide Origin Island while the real source player is open on
 * screen and show it immediately when the user switches away.
 */
class ForegroundAppMonitor(
    private val context: Context,
    private val onForegroundPackageChanged: (String?) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    private var monitoring = false
    private var lastForegroundPackage: String? = null

    private val checkRunnable = object : Runnable {
        override fun run() {
            if (!monitoring) return
            pollOnce()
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
            pollOnce(initialLookbackMs = INITIAL_LOOKBACK_MS)
            mainHandler.postDelayed(checkRunnable, POLL_INTERVAL_MS)
        } else {
            mainHandler.removeCallbacks(checkRunnable)
            if (lastForegroundPackage != null) {
                lastForegroundPackage = null
                onForegroundPackageChanged(null)
            }
        }
    }

    fun currentPackage(): String? = lastForegroundPackage

    private fun pollOnce(initialLookbackMs: Long = INCREMENTAL_LOOKBACK_MS) {
        val usm = usageStatsManager ?: return
        if (!hasUsageStatsPermission()) return

        val now = System.currentTimeMillis()
        val events = runCatching {
            usm.queryEvents(now - initialLookbackMs, now)
        }.getOrNull() ?: return

        val event = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTime = 0L

        val resumedEventType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            @Suppress("DEPRECATION")
            UsageEvents.Event.MOVE_TO_FOREGROUND
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == resumedEventType && event.timeStamp >= latestTime) {
                val pkg = event.packageName ?: continue
                // Ignore transient shade / overlay UI so pulling down notifications doesn't flicker the pill.
                if (pkg == SYSTEM_UI_PACKAGE) continue
                latestPkg = pkg
                latestTime = event.timeStamp
            }
        }

        if (latestPkg != null && latestPkg != lastForegroundPackage) {
            lastForegroundPackage = latestPkg
            onForegroundPackageChanged(latestPkg)
        }
    }

    companion object {
        private const val POLL_INTERVAL_MS = 250L
        private const val INCREMENTAL_LOOKBACK_MS = 2_500L
        private const val INITIAL_LOOKBACK_MS = 60_000L
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}
