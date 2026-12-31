package io.github.shibmagit.originmediaisland.data

import android.graphics.Bitmap

enum class SourceFilterMode {
    ANY_UNSUPPORTED,
    SPECIFIC_APPS
}

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isNativeSupported: Boolean
)

data class SessionSummary(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val artist: String,
    val album: String,
    val isPlaying: Boolean,
    val playbackState: Int,
    val durationMs: Long,
    val positionMs: Long,
    val isNativeSupported: Boolean,
    val isSkipped: Boolean,
    val skipReason: String? = null
)

data class ActiveMirroredMedia(
    val sourcePackage: String,
    val sourceAppLabel: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArt: Bitmap?,
    val durationMs: Long,
    val positionMs: Long,
    val playbackSpeed: Float,
    val playbackState: Int,
    val actions: Long,
    val isPlaying: Boolean,
    val lastUpdateTimeMs: Long
)

data class BridgeUiState(
    val bridgeEnabled: Boolean = true,
    val filterMode: SourceFilterMode = SourceFilterMode.ANY_UNSUPPORTED,
    val autoSkipNative: Boolean = true,
    val selectedPackages: Set<String> = emptySet(),
    val excludedPackages: Set<String> = emptySet(),
    val listenerConnected: Boolean = false,
    val listenerPermissionGranted: Boolean = false,
    val notificationPermissionGranted: Boolean = true,
    val usageAccessGranted: Boolean = false,
    val hideWhenSourceInForeground: Boolean = true,
    val sourceAppInForeground: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val serviceRunning: Boolean = false,
    val mediaSessionActive: Boolean = false,
    val sceneRegistrationStatus: String = "Pending",
    val lastPulseStatus: String = "Not fired yet",
    val pulseCount: Int = 0,
    val mirroredMedia: ActiveMirroredMedia? = null,
    val detectedSessions: List<SessionSummary> = emptyList(),
    val lastError: String? = null
)

object NativeSupportedApps {
    /**
     * Packages that Origin Island / OriginPlayer supports natively or are used as
     * spoof-target package IDs by Origin Media Island flavors.
     */
    val KNOWN_NATIVE_PACKAGES: Set<String> = setOf(
        // Spoof-target whitelisted package IDs
        "com.apple.android.music",
        "com.tencent.ibg.joox",
        "com.kugou.android.lite",
        "com.luna.music",
        // Commonly pre-whitelisted global & CN players on OriginOS
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.tencent.qqmusic",
        "com.netease.cloudmusic",
        "com.kugou.android",
        "cn.kuwo.player",
        "com.vivo.music",
        "com.android.bbkmusic"
    )
}
