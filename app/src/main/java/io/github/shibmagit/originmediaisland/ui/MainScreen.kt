package io.github.shibmagit.originmediaisland.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import io.github.shibmagit.originmediaisland.data.AppThemeMode
import io.github.shibmagit.originmediaisland.data.AudioKeepAliveMode
import io.github.shibmagit.originmediaisland.data.BridgeEventLog
import io.github.shibmagit.originmediaisland.data.BridgeUiState
import io.github.shibmagit.originmediaisland.data.RomDeliveryMode
import io.github.shibmagit.originmediaisland.data.RomWhitelistReport
import io.github.shibmagit.originmediaisland.data.SessionSummary
import io.github.shibmagit.originmediaisland.data.SourceFilterMode
import io.github.shibmagit.originmediaisland.ui.theme.IslandError
import io.github.shibmagit.originmediaisland.ui.theme.IslandSuccess
import io.github.shibmagit.originmediaisland.ui.theme.IslandWarning
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun MainScreen(
    uiState: BridgeUiState,
    onToggleBridge: (Boolean) -> Unit,
    onSelectFilterMode: (SourceFilterMode) -> Unit,
    onToggleAutoSkipNative: (Boolean) -> Unit,
    onToggleHideInForeground: (Boolean) -> Unit,
    onToggleTapOpensPlayer: (Boolean) -> Unit,
    onSelectAudioMode: (AudioKeepAliveMode) -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectRomDeliveryMode: (RomDeliveryMode) -> Unit,
    onOpenAppPicker: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onRefresh: () -> Unit,
    onSendTestIsland: () -> Unit,
    onForceReannounce: () -> Unit,
    onCheckUpdates: () -> Unit,
    onClearLog: () -> Unit,
    onDismissError: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePinSession: (String) -> Unit,
    onToggleExcludeSession: (String) -> Unit,
    onToggleSelectSession: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.background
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

            uiState.suppressedReason?.let { reason ->
                item {
                    InfoBanner(message = reason)
                }
            }

            item {
                BridgeControlCard(
                    enabled = uiState.bridgeEnabled,
                    listenerConnected = uiState.listenerConnected,
                    listenerGranted = uiState.listenerPermissionGranted,
                    mediaActive = uiState.mediaSessionActive,
                    hiddenInPlayer = uiState.sourceAppInForeground,
                    onToggle = onToggleBridge
                )
            }

            item {
                NowMirroringCard(
                    media = uiState.mirroredMedia,
                    hiddenInPlayer = uiState.sourceAppInForeground,
                    onPrevious = onPrevious,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onSeekTo = onSeekTo,
                    onSendTestIsland = onSendTestIsland
                )
            }

            item {
                SourceFilterCard(
                    filterMode = uiState.filterMode,
                    autoSkipNative = uiState.autoSkipNative,
                    hideInForeground = uiState.hideWhenSourceInForeground,
                    tapOpensPlayer = uiState.tapIslandOpensPlayer,
                    usageAccessGranted = uiState.usageAccessGranted,
                    selectedCount = uiState.selectedPackages.size,
                    excludedCount = uiState.excludedPackages.size,
                    onSelectFilterMode = onSelectFilterMode,
                    onToggleAutoSkipNative = onToggleAutoSkipNative,
                    onToggleHideInForeground = onToggleHideInForeground,
                    onToggleTapOpensPlayer = onToggleTapOpensPlayer,
                    onOpenAppPicker = onOpenAppPicker
                )
            }

            item {
                Text(
                    text = "Active Media Sessions (${uiState.detectedSessions.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            if (uiState.detectedSessions.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surface)
                    ) {
                        Text(
                            text = if (uiState.listenerPermissionGranted) {
                                "No active media sessions detected right now. Start playing audio or video in any app."
                            } else {
                                "Grant Notification Access below to discover active media sessions."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = uiState.detectedSessions,
                    key = { index, s -> "${s.packageName}:$index" }
                ) { _, session ->
                    SessionRowCard(
                        session = session,
                        filterMode = uiState.filterMode,
                        isMirrored = uiState.mirroredMedia?.sourcePackage == session.packageName,
                        isHiddenForForeground = uiState.sourceAppInForeground &&
                            uiState.mirroredMedia?.sourcePackage == session.packageName,
                        isExcluded = session.packageName in uiState.excludedPackages,
                        isSelected = session.packageName in uiState.selectedPackages,
                        onTogglePin = { onTogglePinSession(session.packageName) },
                        onToggleExclude = { onToggleExcludeSession(session.packageName) },
                        onToggleSelect = { onToggleSelectSession(session.packageName) }
                    )
                }
            }

            item {
                PreferencesCard(
                    audioMode = uiState.audioMode,
                    themeMode = uiState.themeMode,
                    romDeliveryMode = uiState.romDeliveryMode,
                    effectivePostNotification = uiState.effectivePostNotification,
                    onSelectAudioMode = onSelectAudioMode,
                    onSelectThemeMode = onSelectThemeMode,
                    onSelectRomDeliveryMode = onSelectRomDeliveryMode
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
                PrivacyGuaranteeCard()
            }

            item {
                DiagnosticsCard(
                    mediaSessionActive = uiState.mediaSessionActive,
                    listenerConnected = uiState.listenerConnected,
                    effectivePostNotification = uiState.effectivePostNotification,
                    romReport = uiState.romReport,
                    sceneRegistrationStatus = uiState.sceneRegistrationStatus,
                    lastAudioStatus = uiState.lastAudioStatus,
                    audioEventCount = uiState.audioEventCount,
                    eventLog = uiState.eventLog,
                    onForceReannounce = onForceReannounce,
                    onCheckUpdates = onCheckUpdates,
                    onClearLog = onClearLog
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
    val colors = MaterialTheme.colorScheme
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
                                !bridgeEnabled -> colors.onSurfaceVariant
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
                    color = colors.onBackground
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Universal media bridge • ${BuildConfig.FLAVOR_DISPLAY_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        IconButton(onClick = onRefresh) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Refresh status",
                tint = colors.onBackground
            )
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = IslandError.copy(alpha = 0.14f))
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
                color = colors.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun InfoBanner(message: String) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = IslandWarning.copy(alpha = 0.14f))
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
                tint = IslandWarning
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurface
            )
        }
    }
}

@Composable
private fun BridgeControlCard(
    enabled: Boolean,
    listenerConnected: Boolean,
    listenerGranted: Boolean,
    mediaActive: Boolean,
    hiddenInPlayer: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val gradient = Brush.linearGradient(
        colors = if (enabled && listenerGranted) {
            listOf(colors.primaryContainer.copy(alpha = 0.72f), colors.surface)
        } else {
            listOf(colors.surface, colors.surface)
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
                    .background(
                        if (enabled) colors.primary.copy(alpha = 0.18f)
                        else colors.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (enabled) colors.secondary else colors.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (enabled) "Bridge Active" else "Bridge Paused",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
                val statusText = when {
                    !enabled -> "Mirroring is turned off"
                    !listenerGranted -> "Waiting for Notification Access"
                    hiddenInPlayer -> "Hidden while active player is open"
                    mediaActive -> "Mirroring live to Origin Island"
                    listenerConnected -> "Bound & ready for any media playback"
                    else -> "Connecting listener..."
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Switch(checked = enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun NowMirroringCard(
    media: ActiveMirroredMedia?,
    hiddenInPlayer: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSendTestIsland: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (hiddenInPlayer && media != null) {
                        "HIDDEN (PLAYER OPEN)"
                    } else if (media?.isTestCard == true) {
                        "TEST CARD ACTIVE"
                    } else {
                        "NOW MIRRORING"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hiddenInPlayer) colors.onSurfaceVariant else colors.secondary,
                    fontWeight = FontWeight.SemiBold
                )
                if (media != null) {
                    Text(
                        text = media.sourceAppLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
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
                            .background(colors.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Waiting for playback",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface
                        )
                        Text(
                            text = "Play any audio, music, podcast, or video app to mirror it here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onSendTestIsland)
                ) {
                    Text(
                        text = "Send Test Island (6s preview)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onPrimaryContainer,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 14.dp)
                    )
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
                                .background(colors.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = colors.primary,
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
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (media.artist.isNotBlank()) {
                            Text(
                                text = media.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (media.album.isNotBlank()) {
                            Text(
                                text = media.album,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (media.durationMs > 0L) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LiveSeekSection(
                        media = media,
                        onSeekTo = onSeekTo
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPrevious) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = colors.onSurface,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(colors.primary)
                            .clickable(onClick = onPlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (media.isPlaying) "Pause" else "Play",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    IconButton(onClick = onNext) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = colors.onSurface,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSeekSection(
    media: ActiveMirroredMedia,
    onSeekTo: (Long) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var currentPosMs by remember(media.sourcePackage, media.title, media.positionMs, media.lastUpdateTimeMs) {
        mutableLongStateOf(media.positionMs.coerceIn(0L, media.durationMs))
    }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(media.isPlaying, media.positionMs, media.lastUpdateTimeMs, media.playbackSpeed, media.durationMs) {
        if (!media.isPlaying) {
            currentPosMs = media.positionMs.coerceIn(0L, media.durationMs)
            return@LaunchedEffect
        }
        while (true) {
            if (!isDragging) {
                val elapsed = (SystemClock.elapsedRealtime() - media.lastUpdateTimeMs).coerceAtLeast(0L)
                val speed = if (media.playbackSpeed > 0f) media.playbackSpeed else 1f
                currentPosMs = (media.positionMs + (elapsed * speed).toLong())
                    .coerceIn(0L, media.durationMs)
            }
            delay(500L)
        }
    }

    val fraction = if (isDragging) {
        dragFraction
    } else {
        (currentPosMs.toFloat() / media.durationMs.toFloat()).coerceIn(0f, 1f)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = fraction,
            onValueChange = {
                isDragging = true
                dragFraction = it
            },
            onValueChangeFinished = {
                val target = (dragFraction * media.durationMs).toLong()
                currentPosMs = target
                isDragging = false
                if (!media.isTestCard) {
                    onSeekTo(target)
                }
            },
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.surfaceVariant
            ),
            modifier = Modifier.height(28.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val displayMs = if (isDragging) (dragFraction * media.durationMs).toLong() else currentPosMs
            Text(
                text = formatTime(displayMs),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
            Text(
                text = formatTime(media.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SourceFilterCard(
    filterMode: SourceFilterMode,
    autoSkipNative: Boolean,
    hideInForeground: Boolean,
    tapOpensPlayer: Boolean,
    usageAccessGranted: Boolean,
    selectedCount: Int,
    excludedCount: Int,
    onSelectFilterMode: (SourceFilterMode) -> Unit,
    onToggleAutoSkipNative: (Boolean) -> Unit,
    onToggleHideInForeground: (Boolean) -> Unit,
    onToggleTapOpensPlayer: (Boolean) -> Unit,
    onOpenAppPicker: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Source Filtering & Behavior",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterMode == SourceFilterMode.ANY_UNSUPPORTED,
                    onClick = { onSelectFilterMode(SourceFilterMode.ANY_UNSUPPORTED) },
                    label = { Text("Any unsupported app") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = colors.onPrimaryContainer
                    )
                )
                FilterChip(
                    selected = filterMode == SourceFilterMode.SPECIFIC_APPS,
                    onClick = { onSelectFilterMode(SourceFilterMode.SPECIFIC_APPS) },
                    label = { Text("Selected apps") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = colors.onPrimaryContainer
                    )
                )
            }

            if (filterMode == SourceFilterMode.ANY_UNSUPPORTED) {
                Spacer(modifier = Modifier.height(8.dp))
                SettingSwitchRow(
                    title = "Auto-skip natively supported apps",
                    subtitle = "Avoids duplicating apps Origin Island already handles.",
                    checked = autoSkipNative,
                    onCheckedChange = onToggleAutoSkipNative
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            SettingSwitchRow(
                title = "Hide island while music player is open",
                subtitle = if (usageAccessGranted) {
                    "Auto-hides only inside the playing app (never inside Origin Media Island)."
                } else {
                    "Enable Usage Access below to hide while the playing app is open."
                },
                checked = hideInForeground,
                onCheckedChange = onToggleHideInForeground
            )

            Spacer(modifier = Modifier.height(6.dp))
            SettingSwitchRow(
                title = "Tap island opens active player",
                subtitle = "Jumps straight to the playing app when tapped from Origin Island.",
                checked = tapOpensPlayer,
                onCheckedChange = onToggleTapOpensPlayer
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = colors.surfaceVariant)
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
                    tint = colors.primary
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
                        color = colors.onSurface
                    )
                    Text(
                        text = if (filterMode == SourceFilterMode.SPECIFIC_APPS) {
                            if (selectedCount == 0) "No apps selected yet" else "$selectedCount app(s) selected"
                        } else {
                            if (excludedCount == 0) "All other media apps included" else "$excludedCount app(s) excluded"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PreferencesCard(
    audioMode: AudioKeepAliveMode,
    themeMode: AppThemeMode,
    romDeliveryMode: RomDeliveryMode,
    effectivePostNotification: Boolean,
    onSelectAudioMode: (AudioKeepAliveMode) -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectRomDeliveryMode: (RomDeliveryMode) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Appearance & Audio Mode",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Theme",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = themeMode == mode,
                        onClick = { onSelectThemeMode(mode) },
                        label = {
                            Text(
                                when (mode) {
                                    AppThemeMode.SYSTEM -> "System"
                                    AppThemeMode.DARK -> "Dark"
                                    AppThemeMode.LIGHT -> "Light"
                                }
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primaryContainer,
                            selectedLabelColor = colors.onPrimaryContainer
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Silent Audio Keep-Alive",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            Text(
                text = "Continuous gives best OriginOS stability; Pulse lowers audio-daemon overhead.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = audioMode == AudioKeepAliveMode.CONTINUOUS,
                    onClick = { onSelectAudioMode(AudioKeepAliveMode.CONTINUOUS) },
                    label = { Text("Continuous") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = colors.onPrimaryContainer
                    )
                )
                FilterChip(
                    selected = audioMode == AudioKeepAliveMode.PULSE,
                    onClick = { onSelectAudioMode(AudioKeepAliveMode.PULSE) },
                    label = { Text("Pulse (Saver)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = colors.onPrimaryContainer
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "ROM Compatibility Mode",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            Text(
                text = if (effectivePostNotification) {
                    "Active: MediaStyle notification + session (Global / India)."
                } else {
                    "Active: Bare MediaSession only (China ROM)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = romDeliveryMode == RomDeliveryMode.AUTO,
                    onClick = { onSelectRomDeliveryMode(RomDeliveryMode.AUTO) },
                    label = { Text("Auto") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = colors.onPrimaryContainer
                    )
                )
                FilterChip(
                    selected = romDeliveryMode == RomDeliveryMode.GLOBAL_NOTIFICATION,
                    onClick = { onSelectRomDeliveryMode(RomDeliveryMode.GLOBAL_NOTIFICATION) },
                    label = { Text("Global") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = colors.onPrimaryContainer
                    )
                )
                FilterChip(
                    selected = romDeliveryMode == RomDeliveryMode.CHINA_BARE_SESSION,
                    onClick = { onSelectRomDeliveryMode(RomDeliveryMode.CHINA_BARE_SESSION) },
                    label = { Text("China") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = colors.onPrimaryContainer
                    )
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
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Permissions & OriginOS Setup",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface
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
                icon = Icons.Rounded.OpenInNew,
                title = "Usage Access (Optional)",
                subtitle = if (usageAccessGranted) "Enabled — auto-hides inside playing app" else "Lets island hide while music player is open",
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
    val colors = MaterialTheme.colorScheme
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
                showNeutralIcon -> colors.secondary
                done -> IslandSuccess
                else -> IslandWarning
            }
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun SessionRowCard(
    session: SessionSummary,
    filterMode: SourceFilterMode,
    isMirrored: Boolean,
    isHiddenForForeground: Boolean,
    isExcluded: Boolean,
    isSelected: Boolean,
    onTogglePin: () -> Unit,
    onToggleExclude: () -> Unit,
    onToggleSelect: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMirrored) colors.primaryContainer.copy(alpha = 0.55f) else colors.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = session.appLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val badgeText = when {
                        isMirrored && isHiddenForForeground -> "Hidden"
                        isMirrored -> "Mirrored"
                        session.isSkipped -> session.skipReason ?: "Skipped"
                        session.isPlaying -> "Playing"
                        else -> "Paused"
                    }
                    val badgeColor = when {
                        isMirrored && isHiddenForForeground -> colors.onSurfaceVariant
                        isMirrored -> colors.secondary
                        session.isSkipped -> colors.onSurfaceVariant
                        session.isPlaying -> IslandSuccess
                        else -> IslandWarning
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor
                        )
                    }
                }
                val trackInfo = listOf(session.title, session.artist)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                    .ifBlank { session.packageName }
                Text(
                    text = trackInfo,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onTogglePin, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = if (session.isPinned) "Unpin" else "Pin priority",
                    tint = if (session.isPinned) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (filterMode == SourceFilterMode.ANY_UNSUPPORTED) {
                IconButton(onClick = onToggleExclude, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isExcluded) Icons.Rounded.Visibility else Icons.Rounded.Block,
                        contentDescription = if (isExcluded) "Include app" else "Exclude app",
                        tint = if (isExcluded) IslandWarning else colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                IconButton(onClick = onToggleSelect, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                        contentDescription = if (isSelected) "Remove from selected" else "Add to selected",
                        tint = if (isSelected) IslandSuccess else colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacyGuaranteeCard() {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)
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
                        color = colors.onSurface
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
                text = "Every permission is used strictly on your phone to mirror playback to Origin Island and OriginPlayer. Nothing is stored externally, collected, logged to disk, or sent anywhere.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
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
                detail = "Displays the mirrored media card and lists installed apps locally for your source filter."
            )
            PrivacyBullet(
                title = "No Foreground Service Bloat",
                detail = "Runs cleanly inside the bound notification listener — zero INTERNET, storage, or microphone permissions."
            )
        }
    }
}

@Composable
private fun PrivacyBullet(
    title: String,
    detail: String
) {
    val colors = MaterialTheme.colorScheme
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
                color = colors.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DiagnosticsCard(
    mediaSessionActive: Boolean,
    listenerConnected: Boolean,
    effectivePostNotification: Boolean,
    romReport: RomWhitelistReport,
    sceneRegistrationStatus: String,
    lastAudioStatus: String,
    audioEventCount: Int,
    eventLog: List<BridgeEventLog>,
    onForceReannounce: () -> Unit,
    onCheckUpdates: () -> Unit,
    onClearLog: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Build Identity & Diagnostics",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        text = "${BuildConfig.FLAVOR_DISPLAY_NAME} • v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurface
                    )
                    Text(
                        text = BuildConfig.APPLICATION_ID,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = colors.secondary
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = colors.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Text(
                        text = "Listener bound: $listenerConnected • MediaSession active: $mediaSessionActive",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (listenerConnected && mediaSessionActive) IslandSuccess else colors.onSurfaceVariant
                    )
                    Text(
                        text = "Audio keep-alive: $lastAudioStatus ($audioEventCount events)",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        text = "Origin scene hook: $sceneRegistrationStatus",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        text = "ROM: ${romReport.regionLabel} • ${if (effectivePostNotification) "Notification+Session" else "Bare Session"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    val whitelistSummary = when (romReport.currentFlavorMatches) {
                        true -> "Whitelist check: This flavor matches your ROM"
                        false -> "Whitelist check: Not in ROM list — try ${romReport.recommendedFlavors.joinToString(", ")}"
                        null -> "Whitelist: Not exposed by ROM (try: ${romReport.recommendedFlavors.joinToString(", ")})"
                    }
                    Text(
                        text = whitelistSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (romReport.currentFlavorMatches) {
                            true -> IslandSuccess
                            false -> IslandWarning
                            null -> colors.onSurfaceVariant
                        }
                    )
                    if (romReport.supportedPackages.isNotEmpty()) {
                        Text(
                            text = "ROM list: ${romReport.supportedPackages.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = colors.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.primaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onForceReannounce)
                        ) {
                            Text(
                                text = "Re-announce",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onPrimaryContainer,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.surfaceVariant,
                            modifier = Modifier.clickable(onClick = onClearLog)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Clear log",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onCheckUpdates)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = colors.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Check for updates",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "In-memory Event Log (never saved to disk)",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (eventLog.isEmpty()) {
                        Text(
                            text = "No events yet.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    } else {
                        eventLog.forEach { entry ->
                            Text(
                                text = "${entry.timestamp}  ${entry.message}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
