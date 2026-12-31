package io.github.shibmagit.originmediaisland.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap
import java.util.concurrent.ConcurrentHashMap

/**
 * Off-main-thread cached catalog of installed apps and their icons so opening
 * the source app picker is instantaneous (0ms UI block).
 */
class AppCatalogRepository(private val context: Context) {

    private val lock = Any()
    @Volatile
    private var cachedApps: List<InstalledAppInfo>? = null
    private val iconCache = ConcurrentHashMap<String, Bitmap>()

    fun getCachedApps(): List<InstalledAppInfo>? = cachedApps

    fun loadApps(forceRefresh: Boolean = false): List<InstalledAppInfo> {
        cachedApps?.let { if (!forceRefresh) return it }
        synchronized(lock) {
            cachedApps?.let { if (!forceRefresh) return it }
            val pm = context.packageManager
            val mediaPackages = detectLikelyMediaPackages(pm)

            val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(launchIntent, 0)
            val list = resolved
                .map { it.activityInfo.packageName }
                .distinct()
                .filter { it != context.packageName }
                .map { pkg ->
                    val label = runCatching {
                        val info = pm.getApplicationInfo(pkg, 0)
                        pm.getApplicationLabel(info).toString()
                    }.getOrDefault(pkg)
                    val isNative = pkg in NativeSupportedApps.KNOWN_NATIVE_PACKAGES
                    InstalledAppInfo(
                        packageName = pkg,
                        label = label,
                        isNativeSupported = isNative,
                        isLikelyMediaApp = isNative || pkg in mediaPackages
                    )
                }
                .sortedBy { it.label.lowercase() }
            cachedApps = list
            return list
        }
    }

    fun loadIcon(packageName: String): Bitmap? {
        iconCache[packageName]?.let { return it }
        val bitmap = runCatching {
            val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
            drawable.toBitmap(width = ICON_SIZE_PX, height = ICON_SIZE_PX)
        }.getOrNull() ?: return null
        iconCache[packageName] = bitmap
        return bitmap
    }

    private fun detectLikelyMediaPackages(pm: PackageManager): Set<String> {
        val packages = mutableSetOf<String>()
        val queries = listOf(
            Intent("android.media.browse.MediaBrowserService"),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC),
            Intent("android.media.action.MEDIA_PLAY_FROM_SEARCH")
        )
        for (intent in queries) {
            runCatching {
                pm.queryIntentServices(intent, 0).forEach { packages += it.serviceInfo.packageName }
            }
            runCatching {
                pm.queryIntentActivities(intent, 0).forEach { packages += it.activityInfo.packageName }
            }
        }
        return packages
    }

    companion object {
        private const val ICON_SIZE_PX = 96
    }
}
