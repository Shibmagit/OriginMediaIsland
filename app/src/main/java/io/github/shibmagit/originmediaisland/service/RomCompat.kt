package io.github.shibmagit.originmediaisland.service

import android.content.Context
import android.os.Build
import android.provider.Settings
import io.github.shibmagit.originmediaisland.data.RomWhitelistReport
import org.json.JSONArray

/**
 * Read-only OriginOS region & whitelist inspector.
 * Uses only public Build fields, safe SystemProperties reflection, and standard
 * non-restricted Settings reads — zero root, zero ADB, zero extra permissions.
 */
object RomCompat {

    private val PACKAGE_TO_FLAVOR: Map<String, String> = mapOf(
        "com.google.android.apps.youtube.music" to "youtubeMusic",
        "com.spotify.music" to "spotify",
        "com.apple.android.music" to "appleMusic",
        "com.tencent.ibg.joox" to "joox",
        "com.kugou.android.lite" to "kugouLite",
        "com.luna.music" to "luna",
        "cn.kuwo.player" to "kuwo"
    )

    private val SECURE_KEYS = listOf(
        "sharedpref_default_music_supported_list",
        "musicwidget_list_pkg_type_key",
        "musicwidget_list_other_type_key"
    )

    private val SYSTEM_KEYS = listOf(
        "musicwidget_list_pkg_type_key",
        "musicwidget_list_other_type_key"
    )

    fun isGlobalRom(): Boolean {
        val overseasProp = readSystemProperty("ro.vivo.product.overseas")
        if (overseasProp.equals("yes", ignoreCase = true) || overseasProp == "1") {
            return true
        }
        if (overseasProp.equals("no", ignoreCase = true) || overseasProp == "0") {
            return false
        }
        val display = Build.DISPLAY.orEmpty()
        return display.contains("_EX_", ignoreCase = true)
    }

    fun inspect(context: Context): RomWhitelistReport {
        val global = isGlobalRom()
        val regionLabel = if (global) "Global / Overseas ROM" else "China ROM"
        val resolver = context.contentResolver

        val discovered = linkedSetOf<String>()
        var sourceKey: String? = null

        for (key in SECURE_KEYS) {
            val raw = runCatching { Settings.Secure.getString(resolver, key) }.getOrNull()
            val pkgs = parsePackageList(raw)
            if (pkgs.isNotEmpty()) {
                discovered.addAll(pkgs)
                if (sourceKey == null) sourceKey = "secure:$key"
            }
        }

        if (discovered.isEmpty()) {
            for (key in SYSTEM_KEYS) {
                val raw = runCatching { Settings.System.getString(resolver, key) }.getOrNull()
                val pkgs = parsePackageList(raw)
                if (pkgs.isNotEmpty()) {
                    discovered.addAll(pkgs)
                    if (sourceKey == null) sourceKey = "system:$key"
                }
            }
        }

        val currentPkg = context.packageName
        val currentMatches = if (discovered.isNotEmpty()) {
            currentPkg in discovered
        } else {
            null
        }

        val recommended = if (discovered.isNotEmpty()) {
            discovered.mapNotNull { PACKAGE_TO_FLAVOR[it] }.distinct()
        } else if (global) {
            listOf("youtubeMusic", "spotify", "appleMusic", "joox")
        } else {
            listOf("luna", "kugouLite", "kuwo")
        }

        return RomWhitelistReport(
            isGlobalRom = global,
            regionLabel = regionLabel,
            sourceKey = sourceKey,
            supportedPackages = discovered.toList(),
            currentFlavorMatches = currentMatches,
            recommendedFlavors = recommended
        )
    }

    private fun parsePackageList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val trimmed = raw.trim()
        // JSON array format (e.g. ["com.android.bbkmusic","com.spotify.music"])
        if (trimmed.startsWith("[")) {
            val parsed = runCatching {
                val arr = JSONArray(trimmed)
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optString(i).trim()
                        if (isValidPackageName(item)) add(item)
                    }
                }
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) return parsed
        }
        // Fallback: comma/semicolon/whitespace separated tokens
        return trimmed
            .split(",", ";", " ", "\n", "\t", "[", "]", "\"", "'")
            .map { it.trim() }
            .filter { isValidPackageName(it) }
            .distinct()
    }

    private fun isValidPackageName(value: String): Boolean {
        return value.length >= 5 &&
            value.contains(".") &&
            !value.contains("/") &&
            value.all { it.isLetterOrDigit() || it == '.' || it == '_' }
    }

    private fun readSystemProperty(key: String): String {
        return runCatching {
            val clazz = Class.forName("android.os.SystemProperties")
            val getter = clazz.getMethod("get", String::class.java, String::class.java)
            (getter.invoke(null, key, "") as? String).orEmpty()
        }.getOrDefault("")
    }
}
