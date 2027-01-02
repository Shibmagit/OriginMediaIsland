package io.github.shibmagit.originmediaisland.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.shibmagit.originmediaisland.OriginMediaIslandApp
import io.github.shibmagit.originmediaisland.data.InstalledAppInfo
import io.github.shibmagit.originmediaisland.ui.theme.OriginMediaIslandTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val app by lazy { application as OriginMediaIslandApp }
    private val engine by lazy { app.bridgeEngine }
    private val appCatalog by lazy { app.appCatalog }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        engine.refreshPermissionsAndSettings()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (maybeRedirectToActivePlayer()) return

        enableEdgeToEdge()
        engine.refreshPermissionsAndSettings()

        setContent {
            val uiState by engine.uiState.collectAsStateWithLifecycle()
            var showAppPicker by remember { mutableStateOf(false) }
            var installedApps by remember {
                mutableStateOf<List<InstalledAppInfo>>(appCatalog.getCachedApps().orEmpty())
            }
            var appsLoading by remember { mutableStateOf(appCatalog.getCachedApps() == null) }

            // Pre-load installed app catalog off the UI thread so picker opens in 0ms.
            LaunchedEffect(Unit) {
                if (installedApps.isEmpty()) {
                    appsLoading = true
                    installedApps = withContext(Dispatchers.IO) { appCatalog.loadApps() }
                    appsLoading = false
                }
            }

            OriginMediaIslandTheme(themeMode = uiState.themeMode) {
                MainScreen(
                    uiState = uiState,
                    onToggleBridge = { engine.setBridgeEnabled(it) },
                    onSelectFilterMode = { engine.setFilterMode(it) },
                    onToggleAutoSkipNative = { engine.setAutoSkipNative(it) },
                    onToggleHideInForeground = { engine.setHideWhenSourceInForeground(it) },
                    onToggleTapOpensPlayer = { engine.setTapIslandOpensPlayer(it) },
                    onSelectAudioMode = { engine.setAudioMode(it) },
                    onSelectThemeMode = { engine.setThemeMode(it) },
                    onSelectRomDeliveryMode = { engine.setRomDeliveryMode(it) },
                    onOpenAppPicker = {
                        // Open immediately with cached data (or spinner if still warming up).
                        appCatalog.getCachedApps()?.let {
                            installedApps = it
                            appsLoading = false
                        }
                        showAppPicker = true
                    },
                    onOpenNotificationAccess = {
                        openSettingsSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onOpenUsageAccess = {
                        val specific = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                            data = Uri.parse("package:$packageName")
                        }
                        if (!openSettingsSafely(specific)) {
                            openSettingsSafely(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        }
                    },
                    onRequestNotifications = {
                        requestNotificationPermission()
                    },
                    onRequestBatteryUnrestricted = {
                        requestIgnoreBatteryOptimizations()
                    },
                    onOpenAppDetails = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", packageName, null)
                        }
                        openSettingsSafely(intent)
                    },
                    onRefresh = {
                        engine.refreshPermissionsAndSettings()
                        engine.refreshNow()
                    },
                    onSendTestIsland = { engine.sendTestIsland() },
                    onForceReannounce = { engine.forceReannounce() },
                    onCheckUpdates = {
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/Shibmagit/OriginMediaIsland/releases/latest")
                        )
                        openSettingsSafely(intent)
                    },
                    onClearLog = { engine.clearEventLog() },
                    onDismissError = { engine.clearError() },
                    onPlayPause = { engine.dispatchPlayPause() },
                    onNext = { engine.dispatchNext() },
                    onPrevious = { engine.dispatchPrevious() },
                    onSeekTo = { engine.dispatchSeekTo(it) },
                    onTogglePinSession = { engine.togglePinPackage(it) },
                    onToggleExcludeSession = { engine.toggleExcludedPackage(it) },
                    onToggleSelectSession = { engine.toggleSelectedPackage(it) }
                )

                if (showAppPicker) {
                    AppPickerSheet(
                        filterMode = uiState.filterMode,
                        apps = installedApps,
                        isLoading = appsLoading,
                        appCatalog = appCatalog,
                        selectedPackages = uiState.selectedPackages,
                        excludedPackages = uiState.excludedPackages,
                        onToggleSelected = { engine.toggleSelectedPackage(it) },
                        onToggleExcluded = { engine.toggleExcludedPackage(it) },
                        onDismiss = { showAppPicker = false }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        maybeRedirectToActivePlayer()
    }

    override fun onResume() {
        super.onResume()
        engine.refreshPermissionsAndSettings()
        engine.refreshNow()
    }

    /**
     * OriginPlayer's tap handler often launches the owning package's launcher Activity
     * directly rather than honoring MediaSession.setSessionActivity(). When launched
     * by SystemUI / OriginPlayer while media is mirrored, jump straight to the real
     * source player instead of showing Origin Media Island's UI.
     */
    private fun maybeRedirectToActivePlayer(): Boolean {
        if (!app.preferences.tapIslandOpensPlayer) return false
        val sourcePkg = engine.currentMirroredSourcePackage() ?: return false
        val refHost = referrer?.host ?: return false
        val isFromSystemSurface = refHost in SYSTEM_ISLAND_REFERRERS
        if (!isFromSystemSurface) return false

        val target = packageManager.getLaunchIntentForPackage(sourcePkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        } ?: return false

        val launched = runCatching {
            startActivity(target)
            true
        }.getOrDefault(false)
        if (launched) {
            finish()
            return true
        }
        return false
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        openSettingsSafely(intent)
    }

    private fun requestIgnoreBatteryOptimizations() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        if (!openSettingsSafely(intent)) {
            openSettingsSafely(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun openSettingsSafely(intent: Intent): Boolean {
        return runCatching {
            startActivity(intent)
            true
        }.getOrDefault(false)
    }

    companion object {
        private val SYSTEM_ISLAND_REFERRERS = setOf(
            "com.android.systemui",
            "com.vivo.musicwidgetmix",
            "com.vivo.island",
            "android"
        )
    }
}
