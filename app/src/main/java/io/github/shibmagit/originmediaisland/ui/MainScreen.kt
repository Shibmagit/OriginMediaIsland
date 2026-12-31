package io.github.shibmagit.originmediaisland.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.shibmagit.originmediaisland.BuildConfig
import io.github.shibmagit.originmediaisland.data.ActiveMirroredMedia
import io.github.shibmagit.originmediaisland.data.BridgeUiState
import io.github.shibmagit.originmediaisland.data.SessionSummary
import io.github.shibmagit.originmediaisland.data.SourceFilterMode
import io.github.shibmagit.originmediaisland.ui.theme.IslandAccent
import io.github.shibmagit.originmediaisland.ui.theme.IslandAccentSoft
import io.github.shibmagit.originmediaisland.ui.theme.IslandCyan
import io.github.shibmagit.originmediaisland.ui.theme.IslandError
import io.github.shibmagit.originmediaisland.ui.theme.IslandSuccess
import io.github.shibmagit.originmediaisland.ui.theme.IslandSurface
import io.github.shibmagit.originmediaisland.ui.theme.IslandSurfaceVariant
import io.github.shibmagit.originmediaisland.ui.theme.IslandTextPrimary
import io.github.shibmagit.originmediaisland.ui.theme.IslandTextSecondary
import io.github.shibmagit.originmediaisland.ui.theme.IslandVoid
import io.github.shibmagit.originmediaisland.ui.theme.IslandWarning

@Composable
fun MainScreen(
    uiState: BridgeUiState,
    onToggleBridge: (Boolean) -> Unit,
    onSelectFilterMode: (SourceFilterMode) -> Unit,
    onToggleAutoSkipNative: (Boolean) -> Unit,
    onToggleHideInForeground: (Boolean) -> Unit,
    onOpenAppPicker: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onRefresh: () -> Unit,
    onForceReannounce: () -> Unit,
    onDismissError: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = IslandVoid
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HeaderSection(
                    bridgeEnabled = uiState.bridgeEnabled,
                    isReady = uiState.listenerPermissionGranted && uiState.notificationPermissionGranted,
                    onRefresh = onRefresh
                )
            }

            uiState.lastError?.let { errorText ->
                item {
                    ErrorBanner(message = errorText, onDismiss = onDismissError)
                }
            }

            item {
                BridgeControlCard(
                    enabled = uiState.bridgeEnabled,
                    listenerConnected = uiState.listenerConnected,
                    listenerGranted = uiState.listenerPermissionGranted,
                    serviceRunning = uiState.serviceRunning,
                    onToggle = onToggleBridge
                )
            }

            item {
                NowMirroringCard(
                    media = uiState.mirroredMedia,
                    onPrevious = onPrevious,
                    onPlayPause = onPlayPause,
                    onNext = onNext
                )
            }

            item {
                SourceFilterCard(
                    filterMode = uiState.filterMode,
                    autoSkipNative = uiState.autoSkipNative,
                    hideInForeground = uiState.hideWhenSourceInForeground,
                    usageAccessGranted = uiState.usageAccessGranted,
                    selectedCount = uiState.selectedPackages.size,
                    excludedCount = uiState.excludedPackages.size,
                    onSelectFilterMode = onSelectFilterMode,
                    onToggleAutoSkipNative = onToggleAutoSkipNative,
                    onToggleHideInForeground = onToggleHideInForeground,
                    onOpenAppPicker = onOpenAppPicker
                )
            }

            item {
                SetupChecklistCard(
                    listenerGranted = uiState.listenerPermissionGranted,
                    notificationGranted = uiState.notificationPermissionGranted,
                    usageAccessGranted = uiState.usageAccessGranted,
                    batteryUnrestricted = uiState.batteryUnrestricted,
                    onOpenNotificationAccess = onOpenNotificationAccess,
                    onOpenUsageAccess = onOpenUsageAccess,
                    onRequestNotifications = onRequestNotifications,
                    onRequestBatteryUnrestricted = onRequestBatteryUnrestricted,
                    onOpenAppDetails = onOpenAppDetails
                )
            }

            item {
                Text(
                    text = "Active Media Sessions (${uiState.detectedSessions.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = IslandTextSecondary,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            if (uiState.detectedSessions.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = IslandSurface)
                    ) {
                        Text(
                            text = if (uiState.listenerPermissionGranted) {
                                "No active media sessions detected right now. Start playing audio or video in any app."
                            } else {
                                "Grant Notification Access above to discover active media sessions."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = IslandTextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(
                    items = uiState.detectedSessions,
                    key = { "${it.packageName}:${it.title}:${it.playbackState}" }
                ) { session ->
                    SessionRowCard(
                        session = session,
                        isMirrored = uiState.mirroredMedia?.sourcePackage == session.packageName,
                        isHiddenForForeground = uiState.sourceAppInForeground &&
                            uiState.mirroredMedia?.sourcePackage == session.packageName
                    )
                }
            }

            item {
                PrivacyGuaranteeCard()
            }

            item {
                FlavorIdentityCard(
                    mediaSessionActive = uiState.mediaSessionActive,
                    sceneRegistrationStatus = uiState.sceneRegistrationStatus,
                    lastPulseStatus = uiState.lastPulseStatus,
                    pulseCount = uiState.pulseCount,
                    onForceReannounce = onForceReannounce
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun HeaderSection(
    bridgeEnabled: Boolean,
    isReady: Boolean,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                !bridgeEnabled -> IslandTextSecondary
                                isReady -> IslandSuccess
                                else -> IslandWarning
                            }
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Origin Media Island",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = IslandTextPrimary
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Universal media bridge • ${BuildConfig.FLAVOR_DISPLAY_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = IslandTextSecondary
            )
        }
        IconButton(onClick = onRefresh) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Refresh status",
                tint = IslandTextPrimary
            )
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = IslandError.copy(alpha = 0.16f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = IslandError
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = IslandTextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = IslandTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun BridgeControlCard(
    enabled: Boolean,
    listenerConnected: Boolean,
    listenerGranted: Boolean,
    serviceRunning: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val gradient = Brush.linearGradient(
        colors = if (enabled && listenerGranted) {
            listOf(Color(0xFF132A4F), Color(0xFF0E1B33))
        } else {
            listOf(IslandSurface, IslandSurface)
        }
    )

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (enabled) IslandAccent.copy(alpha = 0.18f) else IslandSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (enabled) IslandCyan else IslandTextSecondary
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (enabled) "Bridge Active" else "Bridge Paused",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = IslandTextPrimary
                )
                val statusText = when {
                    !enabled -> "Mirroring is turned off"
                    !listenerGranted -> "Waiting for Notification Access"
                    serviceRunning -> "Mirroring live to Origin Island"
                    listenerConnected -> "Listening for any media playback"
                    else -> "Ready — listener connecting"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = IslandTextSecondary
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle
            )
        }
    }
}

@Composable
private fun NowMirroringCard(
    media: ActiveMirroredMedia?,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = IslandSurface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NOW MIRRORING",
                    style = MaterialTheme.typography.labelSmall,
                    color = IslandCyan,
                    fontWeight = FontWeight.SemiBold
                )
                if (media != null) {
                    Text(
                        text = media.sourceAppLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = IslandTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (media == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(IslandSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = IslandTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Waiting for playback",
                            style = MaterialTheme.typography.titleSmall,
                            color = IslandTextPrimary
                        )
                        Text(
                            text = "Play any audio, music, podcast, or video app to mirror it here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = IslandTextSecondary
                        )
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (media.albumArt != null) {
                        Image(
                            bitmap = media.albumArt.asImageBitmap(),
                            contentDescription = "Album art",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(IslandAccentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = IslandAccent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = media.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = IslandTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (media.artist.isNotBlank()) {
                            Text(
                                text = media.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = IslandTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (media.album.isNotBlank()) {
                            Text(
                                text = media.album,
                                style = MaterialTheme.typography.labelSmall,
                                color = IslandTextSecondary.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPrevious) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = IslandTextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(IslandAccent)
                            .clickable(onClick = onPlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (media.isPlaying) "Pause" else "Play",
                            tint = Color(0xFF06162E),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    IconButton(onClick = onNext) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = IslandTextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceFilterCard(
    filterMode: SourceFilterMode,
    autoSkipNative: Boolean,
    hideInForeground: Boolean,
    usageAccessGranted: Boolean,
    selectedCount: Int,
    excludedCount: Int,
    onSelectFilterMode: (SourceFilterMode) -> Unit,
    onToggleAutoSkipNative: (Boolean) -> Unit,
    onToggleHideInForeground: (Boolean) -> Unit,
    onOpenAppPicker: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = IslandSurface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Source Filtering",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = IslandTextPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterMode == SourceFilterMode.ANY_UNSUPPORTED,
                    onClick = { onSelectFilterMode(SourceFilterMode.ANY_UNSUPPORTED) },
                    label = { Text("Any unsupported app") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = IslandAccentSoft,
                        selectedLabelColor = Color(0xFFD6E8FF)
                    )
                )
                FilterChip(
                    selected = filterMode == SourceFilterMode.SPECIFIC_APPS,
                    onClick = { onSelectFilterMode(SourceFilterMode.SPECIFIC_APPS) },
                    label = { Text("Selected apps") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = IslandAccentSoft,
                        selectedLabelColor = Color(0xFFD6E8FF)
                    )
                )
            }

            if (filterMode == SourceFilterMode.ANY_UNSUPPORTED) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-skip natively supported apps",
                            style = MaterialTheme.typography.bodyMedium,
                            color = IslandTextPrimary
                        )
                        Text(
                            text = "Avoids duplicating apps Origin Island already handles.",
                            style = MaterialTheme.typography.bodySmall,
                            color = IslandTextSecondary
                        )
                    }
                    Switch(
                        checked = autoSkipNative,
                        onCheckedChange = onToggleAutoSkipNative
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hide island when player is open",
                        style = MaterialTheme.typography.bodyMedium,
                        color = IslandTextPrimary
                    )
                    Text(
                        text = if (usageAccessGranted) {
                            "Auto-hides while the active media app is on screen."
                        } else {
                            "Enable Usage Access below to auto-hide in-app."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = IslandTextSecondary
                    )
                }
                Switch(
                    checked = hideInForeground,
                    onCheckedChange = onToggleHideInForeground
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = IslandSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenAppPicker)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = IslandAccent
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (filterMode == SourceFilterMode.SPECIFIC_APPS) {
                            "Choose apps to bridge"
                        } else {
                            "Exclude specific apps"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = IslandTextPrimary
                    )
                    Text(
                        text = if (filterMode == SourceFilterMode.SPECIFIC_APPS) {
                            if (selectedCount == 0) "No apps selected yet" else "$selectedCount app(s) selected"
                        } else {
                            if (excludedCount == 0) "All other media apps included" else "$excludedCount app(s) excluded"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = IslandTextSecondary
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = IslandTextSecondary
                )
            }
        }
    }
}

@Composable
private fun SetupChecklistCard(
    listenerGranted: Boolean,
    notificationGranted: Boolean,
    usageAccessGranted: Boolean,
    batteryUnrestricted: Boolean,
    onOpenNotificationAccess: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    onOpenAppDetails: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = IslandSurface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Permissions & OriginOS Setup",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = IslandTextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))

            ChecklistRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "Notification Access",
                subtitle = if (listenerGranted) "Enabled" else "Required to read active MediaSessions",
                done = listenerGranted,
                onClick = onOpenNotificationAccess
            )
            ChecklistRow(
                icon = Icons.Rounded.MusicNote,
                title = "Post Notifications",
                subtitle = if (notificationGranted) "Allowed" else "Needed for Origin Island media card",
                done = notificationGranted,
                onClick = onRequestNotifications
            )
            ChecklistRow(
                icon = Icons.Rounded.BatterySaver,
                title = "Unrestricted Battery",
                subtitle = if (batteryUnrestricted) "Unrestricted" else "Recommended to prevent background kills",
                done = batteryUnrestricted,
                onClick = onRequestBatteryUnrestricted
            )
            ChecklistRow(
                icon = Icons.Rounded.Apps,
                title = "Usage Access (Optional)",
                subtitle = if (usageAccessGranted) "Enabled — auto-hides island inside player" else "Lets island hide when source app is open",
                done = usageAccessGranted,
                onClick = onOpenUsageAccess
            )
            ChecklistRow(
                icon = Icons.Rounded.Settings,
                title = "OriginOS Background & Autostart",
                subtitle = "Open App Info to allow High Background Power Usage",
                done = false,
                showNeutralIcon = true,
                onClick = onOpenAppDetails
            )
        }
    }
}

@Composable
private fun ChecklistRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    done: Boolean,
    showNeutralIcon: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = when {
                showNeutralIcon -> icon
                done -> Icons.Rounded.CheckCircle
                else -> Icons.Rounded.WarningAmber
            },
            contentDescription = null,
            tint = when {
                showNeutralIcon -> IslandCyan
                done -> IslandSuccess
                else -> IslandWarning
            }
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = IslandTextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = IslandTextSecondary
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = IslandTextSecondary
        )
    }
}

@Composable
private fun SessionRowCard(
    session: SessionSummary,
    isMirrored: Boolean,
    isHiddenForForeground: Boolean
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMirrored) IslandAccentSoft.copy(alpha = 0.55f) else IslandSurface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.appLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = IslandTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val trackInfo = listOf(session.title, session.artist)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                    .ifBlank { session.packageName }
                Text(
                    text = trackInfo,
                    style = MaterialTheme.typography.bodySmall,
                    color = IslandTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            val badgeText = when {
                isMirrored && isHiddenForForeground -> "Hidden (in app)"
                isMirrored -> "Mirrored"
                session.isSkipped -> session.skipReason ?: "Skipped"
                session.isPlaying -> "Playing"
                else -> "Paused"
            }
            val badgeColor = when {
                isMirrored && isHiddenForForeground -> IslandTextSecondary
                isMirrored -> IslandCyan
                session.isSkipped -> IslandTextSecondary
                session.isPlaying -> IslandSuccess
                else -> IslandWarning
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor
                )
            }
        }
    }
}

@Composable
private fun PrivacyGuaranteeCard() {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = IslandSurface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(IslandSuccess.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = IslandSuccess,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "100% On-Device Privacy",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = IslandTextPrimary
                    )
                    Text(
                        text = "No INTERNET permission • Zero tracking or cloud",
                        style = MaterialTheme.typography.labelSmall,
                        color = IslandSuccess
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Every permission is used strictly on your phone to mirror playback to Origin Island and OriginPlayer. Nothing is stored externally, collected, or sent anywhere.",
                style = MaterialTheme.typography.bodySmall,
                color = IslandTextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            PrivacyBullet(
                title = "Notification Access",
                detail = "Reads active MediaSession controls only — message and notification text is never read or saved."
            )
            PrivacyBullet(
                title = "Usage Access (Optional)",
                detail = "Checks only whether the active player is open on screen so Origin Island can auto-hide — no history is recorded."
            )
            PrivacyBullet(
                title = "Post Notifications & App List",
                detail = "Shows the mirrored media card and lists installed apps locally for your source filter."
            )
        }
    }
}

@Composable
private fun PrivacyBullet(
    title: String,
    detail: String
) {
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(IslandSuccess)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = IslandTextPrimary
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = IslandTextSecondary
            )
        }
    }
}

@Composable
private fun FlavorIdentityCard(
    mediaSessionActive: Boolean,
    sceneRegistrationStatus: String,
    lastPulseStatus: String,
    pulseCount: Int,
    onForceReannounce: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = IslandSurface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Build Identity & OriginOS Diagnostics",
                style = MaterialTheme.typography.labelSmall,
                color = IslandTextSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${BuildConfig.FLAVOR_DISPLAY_NAME} • ${BuildConfig.FLAVOR_REGION_TAG}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = IslandTextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = BuildConfig.APPLICATION_ID,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = IslandCyan
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "MediaSession active: $mediaSessionActive",
                style = MaterialTheme.typography.labelSmall,
                color = if (mediaSessionActive) IslandSuccess else IslandTextSecondary
            )
            Text(
                text = "Audio output pulse: $lastPulseStatus ($pulseCount sent)",
                style = MaterialTheme.typography.labelSmall,
                color = IslandTextSecondary
            )
            Text(
                text = "Origin scene hook: $sceneRegistrationStatus",
                style = MaterialTheme.typography.labelSmall,
                color = IslandTextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = IslandAccentSoft,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onForceReannounce)
            ) {
                Text(
                    text = "Re-announce to Origin Island",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFD6E8FF),
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 14.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = IslandTextSecondary
            )
        }
    }
}
