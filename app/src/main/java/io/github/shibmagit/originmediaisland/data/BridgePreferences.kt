package io.github.shibmagit.originmediaisland.data

import android.content.Context
import android.content.SharedPreferences

class BridgePreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var bridgeEnabled: Boolean
        get() = prefs.getBoolean(KEY_BRIDGE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_BRIDGE_ENABLED, value).apply()

    var filterMode: SourceFilterMode
        get() {
            val raw = prefs.getString(KEY_FILTER_MODE, SourceFilterMode.ANY_UNSUPPORTED.name)
            return runCatching { SourceFilterMode.valueOf(raw ?: "") }
                .getOrDefault(SourceFilterMode.ANY_UNSUPPORTED)
        }
        set(value) = prefs.edit().putString(KEY_FILTER_MODE, value.name).apply()

    var autoSkipNative: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SKIP_NATIVE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SKIP_NATIVE, value).apply()

    var audioMode: AudioKeepAliveMode
        get() {
            val raw = prefs.getString(KEY_AUDIO_MODE, AudioKeepAliveMode.CONTINUOUS.name)
            return runCatching { AudioKeepAliveMode.valueOf(raw ?: "") }
                .getOrDefault(AudioKeepAliveMode.CONTINUOUS)
        }
        set(value) = prefs.edit().putString(KEY_AUDIO_MODE, value.name).apply()

    var themeMode: AppThemeMode
        get() {
            val raw = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
            return runCatching { AppThemeMode.valueOf(raw ?: "") }
                .getOrDefault(AppThemeMode.SYSTEM)
        }
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value.name).apply()

    var romDeliveryMode: RomDeliveryMode
        get() {
            val raw = prefs.getString(KEY_ROM_DELIVERY_MODE, RomDeliveryMode.AUTO.name)
            return runCatching { RomDeliveryMode.valueOf(raw ?: "") }
                .getOrDefault(RomDeliveryMode.AUTO)
        }
        set(value) = prefs.edit().putString(KEY_ROM_DELIVERY_MODE, value.name).apply()

    var tapIslandOpensPlayer: Boolean
        get() = prefs.getBoolean(KEY_TAP_OPENS_PLAYER, true)
        set(value) = prefs.edit().putBoolean(KEY_TAP_OPENS_PLAYER, value).apply()

    var selectedPackages: Set<String>
        get() = prefs.getStringSet(KEY_SELECTED_PACKAGES, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_SELECTED_PACKAGES, value.toSet()).apply()

    var excludedPackages: Set<String>
        get() = prefs.getStringSet(KEY_EXCLUDED_PACKAGES, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_EXCLUDED_PACKAGES, value.toSet()).apply()

    var hideWhenSourceInForeground: Boolean
        get() = prefs.getBoolean(KEY_HIDE_WHEN_SOURCE_FG, true)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_WHEN_SOURCE_FG, value).apply()

    companion object {
        private const val PREFS_NAME = "origin_media_island_prefs"
        private const val KEY_BRIDGE_ENABLED = "bridge_enabled"
        private const val KEY_FILTER_MODE = "filter_mode"
        private const val KEY_AUTO_SKIP_NATIVE = "auto_skip_native"
        private const val KEY_AUDIO_MODE = "audio_mode"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ROM_DELIVERY_MODE = "rom_delivery_mode"
        private const val KEY_TAP_OPENS_PLAYER = "tap_opens_player"
        private const val KEY_SELECTED_PACKAGES = "selected_packages"
        private const val KEY_EXCLUDED_PACKAGES = "excluded_packages"
        private const val KEY_HIDE_WHEN_SOURCE_FG = "hide_when_source_foreground"
    }
}
