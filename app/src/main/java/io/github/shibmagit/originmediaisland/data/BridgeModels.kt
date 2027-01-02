package io.github.shibmagit.originmediaisland.data

import android.graphics.Bitmap

enum class SourceFilterMode {
    ANY_UNSUPPORTED,
    SPECIFIC_APPS
}

enum class AudioKeepAliveMode {
    CONTINUOUS,
    PULSE
}

enum class AppThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

enum class RomDeliveryMode {
    AUTO,
    GLOBAL_NOTIFICATION,
    CHINA_BARE_SESSION
}

data class RomWhitelistReport(
    val isGlobalRom: Boolean = true,
    val regionLabel: String = "Unknown",
    val sourceKey: String? = null,
    val supportedPackages: List<String> = emptyList(),
    val currentFlavorMatches: Boolean? = null,
    val recommendedFlavors: List<String> = emptyList()
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isNativeSupported: Boolean,
    val isLikelyMediaApp: Boolean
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
    val isPinned: Boolean = false,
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
    val lastUpdateTimeMs: Long,
    val isTestCard: Boolean = false
)

data class BridgeEventLog(
    val timestamp: String,
    val message: String
)

data class BridgeUiState(
    val bridgeEnabled: Boolean = true,
    val filterMode: SourceFilterMode = SourceFilterMode.ANY_UNSUPPORTED,
    val autoSkipNative: Boolean = true,
    val audioMode: AudioKeepAliveMode = AudioKeepAliveMode.CONTINUOUS,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val romDeliveryMode: RomDeliveryMode = RomDeliveryMode.AUTO,
    val effectivePostNotification: Boolean = true,
    val romReport: RomWhitelistReport = RomWhitelistReport(),
    val tapIslandOpensPlayer: Boolean = true,
    val selectedPackages: Set<String> = emptySet(),
    val excludedPackages: Set<String> = emptySet(),
    val pinnedPackage: String? = null,
    val listenerConnected: Boolean = false,
    val listenerPermissionGranted: Boolean = false,
    val notificationPermissionGranted: Boolean = true,
    val usageAccessGranted: Boolean = false,
    val hideWhenSourceInForeground: Boolean = true,
    val sourceAppInForeground: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val mediaSessionActive: Boolean = false,
    val suppressedReason: String? = null,
    val sceneRegistrationStatus: String = "Pending",
    val lastAudioStatus: String = "Idle",
    val audioEventCount: Int = 0,
    val mirroredMedia: ActiveMirroredMedia? = null,
    val detectedSessions: List<SessionSummary> = emptyList(),
    val eventLog: List<BridgeEventLog> = emptyList(),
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
