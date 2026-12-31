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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.shibmagit.originmediaisland.OriginMediaIslandApp
import io.github.shibmagit.originmediaisland.data.InstalledAppInfo
import io.github.shibmagit.originmediaisland.data.NativeSupportedApps
import io.github.shibmagit.originmediaisland.ui.theme.OriginMediaIslandTheme

class MainActivity : ComponentActivity() {

    private val engine by lazy { (application as OriginMediaIslandApp).bridgeEngine }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        engine.refreshPermissionsAndSettings()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        engine.refreshPermissionsAndSettings()

        setContent {
            OriginMediaIslandTheme {
                val uiState by engine.uiState.collectAsStateWithLifecycle()
                var showAppPicker by remember { mutableStateOf(false) }
                var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }

                MainScreen(
                    uiState = uiState,
                    onToggleBridge = { engine.setBridgeEnabled(it) },
                    onSelectFilterMode = { engine.setFilterMode(it) },
                    onToggleAutoSkipNative = { engine.setAutoSkipNative(it) },
                    onToggleHideInForeground = { engine.setHideWhenSourceInForeground(it) },
                    onOpenAppPicker = {
                        installedApps = loadLaunchableApps()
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
                    onForceReannounce = { engine.forceReannounce() },
                    onDismissError = { engine.clearError() },
                    onPlayPause = { engine.dispatchPlayPause() },
                    onNext = { engine.dispatchNext() },
                    onPrevious = { engine.dispatchPrevious() }
                )

                if (showAppPicker) {
                    AppPickerSheet(
                        filterMode = uiState.filterMode,
                        apps = installedApps,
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

    override fun onResume() {
        super.onResume()
        engine.refreshPermissionsAndSettings()
        engine.refreshNow()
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

    private fun loadLaunchableApps(): List<InstalledAppInfo> {
        val pm = packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(launchIntent, 0)
        return resolved
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != packageName }
            .map { pkg ->
                val label = runCatching {
                    val info = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(info).toString()
                }.getOrDefault(pkg)
                InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    isNativeSupported = pkg in NativeSupportedApps.KNOWN_NATIVE_PACKAGES
                )
            }
            .sortedBy { it.label.lowercase() }
    }
}
