package io.github.shibmagit.originmediaisland.service

import android.Manifest
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.content.ContextCompat
import io.github.shibmagit.originmediaisland.data.ActiveMirroredMedia
import io.github.shibmagit.originmediaisland.data.AppThemeMode
import io.github.shibmagit.originmediaisland.data.AudioKeepAliveMode
import io.github.shibmagit.originmediaisland.data.BridgeEventLog
import io.github.shibmagit.originmediaisland.data.BridgePreferences
import io.github.shibmagit.originmediaisland.data.BridgeUiState
import io.github.shibmagit.originmediaisland.data.NativeSupportedApps
import io.github.shibmagit.originmediaisland.data.RomDeliveryMode
import io.github.shibmagit.originmediaisland.data.SessionSummary
import io.github.shibmagit.originmediaisland.data.SourceFilterMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

class BridgeEngine(
    private val context: Context,
    private val prefs: BridgePreferences
) {
    interface IslandHost {
        fun onPublish(
            media: ActiveMirroredMedia,
            audioMode: AudioKeepAliveMode,
            useNotification: Boolean,
            forceNotify: Boolean,
            forceAudio: Boolean
        )
        fun onHideTemporarily()
        fun onClear()
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val artExecutor = Executors.newSingleThreadExecutor()
    private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val mediaSessionManager =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val uiModeManager =
        context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    private val powerManager =
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val listenerComponent =
        ComponentName(context, MediaBridgeNotificationListener::class.java)
    private val foregroundMonitor = ForegroundAppMonitor(context) { fgPkg ->
        onForegroundPackageChanged(fgPkg)
    }

    private val _uiState = MutableStateFlow(
        BridgeUiState(
            bridgeEnabled = prefs.bridgeEnabled,
            filterMode = prefs.filterMode,
            autoSkipNative = prefs.autoSkipNative,
            audioMode = prefs.audioMode,
            themeMode = prefs.themeMode,
            romDeliveryMode = prefs.romDeliveryMode,
            effectivePostNotification = shouldPostNotification(prefs.romDeliveryMode),
            tapIslandOpensPlayer = prefs.tapIslandOpensPlayer,
            selectedPackages = prefs.selectedPackages,
            excludedPackages = prefs.excludedPackages,
            hideWhenSourceInForeground = prefs.hideWhenSourceInForeground
        )
    )
    val uiState: StateFlow<BridgeUiState> = _uiState.asStateFlow()

    @Volatile
    private var host: IslandHost? = null

    private val trackedControllers = mutableMapOf<String, MediaController>()
    private val controllerCallbacks = mutableMapOf<String, MediaController.Callback>()
    private val lastActiveTimestamps = ConcurrentHashMap<String, Long>()

    private var activeSourceController: MediaController? = null
    private var pinnedPackage: String? = null
    private var unknownStateKey: String? = null
    private var unknownStateSinceMs: Long = 0L
    private var lastArtKey: String? = null
    private var cachedArt: Bitmap? = null
    private var sessionsListenerRegistered = false
    private var pollScheduled = false
    private var screenReceiverRegistered = false
    private var testCardActive = false
    private var cardHiddenForPlayer = false
    private var lastLoggedMirrorKey: String? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (!sessionsListenerRegistered || !_uiState.value.listenerConnected) return
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> stopPolling()
                Intent.ACTION_SCREEN_ON -> {
                    refreshNow()
                    ensurePolling()
                }
            }
        }
    }

    private val clearTestCardRunnable = Runnable {
        if (testCardActive) {
            testCardActive = false
            logEvent("Test card ended")
            clearMirroredSession()
            host?.onClear()
            refreshNow()
        }
    }

    private val pendingHideRunnable = Runnable {
        if (_uiState.value.sourceAppInForeground && _uiState.value.mirroredMedia != null && !cardHiddenForPlayer) {
            cardHiddenForPlayer = true
            host?.onHideTemporarily()
            logEvent("Hidden (player open >${HIDE_DEBOUNCE_MS}ms)")
        }
    }

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            mainHandler.post {
                onActiveSessionsChanged(controllers.orEmpty())
            }
        }

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (!sessionsListenerRegistered || !_uiState.value.listenerConnected || !isScreenInteractive()) {
                pollScheduled = false
                return
            }
            runCatching {
                mediaSessionManager.getActiveSessions(listenerComponent)
            }.onSuccess { list ->
                onActiveSessionsChanged(list)
            }
            val nextDelay = if (_uiState.value.mirroredMedia != null) {
                ACTIVE_POLL_INTERVAL_MS
            } else {
                IDLE_POLL_INTERVAL_MS
            }
            mainHandler.postDelayed(this, nextDelay)
        }
    }

    fun attachHost(islandHost: IslandHost) {
        host = islandHost
    }

    fun detachHost(islandHost: IslandHost) {
        if (host === islandHost) {
            host = null
        }
    }

    fun registerOriginScenes() {
        val result = OriginSceneRegistrar.registerBestEffort(context)
        _uiState.update { it.copy(sceneRegistrationStatus = result) }
        logEvent("Origin scene hook: $result")
    }

    fun refreshPermissionsAndSettings() {
        val listenerGranted = isNotificationListenerEnabled()
        val notificationGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val unrestricted = powerManager.isIgnoringBatteryOptimizations(context.packageName)
        val usageAccess = foregroundMonitor.hasUsageStatsPermission()
        val romReport = RomCompat.inspect(context)
        val useNotif = shouldPostNotification(prefs.romDeliveryMode, romReport.isGlobalRom)

        _uiState.update {
            it.copy(
                bridgeEnabled = prefs.bridgeEnabled,
                filterMode = prefs.filterMode,
                autoSkipNative = prefs.autoSkipNative,
                audioMode = prefs.audioMode,
                themeMode = prefs.themeMode,
                romDeliveryMode = prefs.romDeliveryMode,
                effectivePostNotification = useNotif,
                romReport = romReport,
                tapIslandOpensPlayer = prefs.tapIslandOpensPlayer,
                selectedPackages = prefs.selectedPackages,
                excludedPackages = prefs.excludedPackages,
                hideWhenSourceInForeground = prefs.hideWhenSourceInForeground,
                listenerPermissionGranted = listenerGranted,
                notificationPermissionGranted = notificationGranted,
                usageAccessGranted = usageAccess,
                batteryUnrestricted = unrestricted
            )
        }

        val shouldMonitor = prefs.bridgeEnabled &&
            prefs.hideWhenSourceInForeground &&
            usageAccess &&
            _uiState.value.mirroredMedia != null &&
            !testCardActive
        foregroundMonitor.setMonitoring(shouldMonitor)

        if (listenerGranted && host == null) {
            // Ask Android to rebind the listener automatically if OriginOS dropped it.
            runCatching { NotificationListenerService.requestRebind(listenerComponent) }
        }
        if (listenerGranted && !sessionsListenerRegistered && _uiState.value.listenerConnected) {
            startObservingSessions()
        }
    }

    fun setListenerConnected(connected: Boolean) {
        mainHandler.post {
            _uiState.update { it.copy(listenerConnected = connected, lastError = null) }
            if (connected) {
                logEvent("Listener connected")
                registerScreenReceiver()
                registerOriginScenes()
                startObservingSessions()
                ensurePolling()
            } else {
                logEvent("Listener disconnected — requesting rebind")
                stopPolling()
                unregisterScreenReceiver()
                stopObservingSessions()
                clearMirroredSession()
                host?.onClear()
            }
        }
    }

    fun setMediaSessionActive(active: Boolean) {
        _uiState.update { it.copy(mediaSessionActive = active) }
    }

    fun updateAudioStatus(ok: Boolean, detail: String) {
        _uiState.update { state ->
            state.copy(
                lastAudioStatus = detail,
                audioEventCount = if (ok) state.audioEventCount + 1 else state.audioEventCount
            )
        }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(lastError = message) }
        logEvent("Error: $message")
    }

    fun clearError() {
        _uiState.update { it.copy(lastError = null) }
    }

    fun clearEventLog() {
        _uiState.update { it.copy(eventLog = emptyList()) }
    }

    fun setBridgeEnabled(enabled: Boolean) {
        prefs.bridgeEnabled = enabled
        _uiState.update { it.copy(bridgeEnabled = enabled, lastError = null) }
        logEvent(if (enabled) "Bridge enabled" else "Bridge paused")
        if (!enabled) {
            cancelTestCard()
            clearMirroredSession()
            host?.onClear()
        } else {
            registerOriginScenes()
            refreshNow()
        }
    }

    fun setFilterMode(mode: SourceFilterMode) {
        prefs.filterMode = mode
        _uiState.update { it.copy(filterMode = mode) }
        logEvent("Filter mode: ${mode.name}")
        refreshNow()
    }

    fun setAutoSkipNative(autoSkip: Boolean) {
        prefs.autoSkipNative = autoSkip
        _uiState.update { it.copy(autoSkipNative = autoSkip) }
        refreshNow()
    }

    fun setAudioMode(mode: AudioKeepAliveMode) {
        prefs.audioMode = mode
        _uiState.update { it.copy(audioMode = mode) }
        logEvent("Audio mode: ${mode.name}")
        val media = _uiState.value.mirroredMedia
        if (media != null && !_uiState.value.sourceAppInForeground) {
            host?.onPublish(media, mode, shouldPostNotification(), forceNotify = false, forceAudio = true)
        }
    }

    fun setRomDeliveryMode(mode: RomDeliveryMode) {
        prefs.romDeliveryMode = mode
        val useNotif = shouldPostNotification(mode)
        _uiState.update {
            it.copy(
                romDeliveryMode = mode,
                effectivePostNotification = useNotif
            )
        }
        logEvent("ROM delivery mode: ${mode.name} (notif=$useNotif)")
        val media = _uiState.value.mirroredMedia
        if (media != null && !_uiState.value.sourceAppInForeground) {
            host?.onPublish(media, prefs.audioMode, useNotif, forceNotify = true, forceAudio = false)
        }
    }

    private fun shouldPostNotification(
        mode: RomDeliveryMode = prefs.romDeliveryMode,
        detectedGlobal: Boolean = RomCompat.isGlobalRom()
    ): Boolean {
        return when (mode) {
            RomDeliveryMode.AUTO -> detectedGlobal
            RomDeliveryMode.GLOBAL_NOTIFICATION -> true
            RomDeliveryMode.CHINA_BARE_SESSION -> false
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.themeMode = mode
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setTapIslandOpensPlayer(enabled: Boolean) {
        prefs.tapIslandOpensPlayer = enabled
        _uiState.update { it.copy(tapIslandOpensPlayer = enabled) }
    }

    fun setHideWhenSourceInForeground(hide: Boolean) {
        prefs.hideWhenSourceInForeground = hide
        _uiState.update { it.copy(hideWhenSourceInForeground = hide) }
        logEvent(if (hide) "Auto-hide in player: ON" else "Auto-hide in player: OFF")
        val shouldMonitor = prefs.bridgeEnabled &&
            hide &&
            foregroundMonitor.hasUsageStatsPermission() &&
            _uiState.value.mirroredMedia != null &&
            !testCardActive
        foregroundMonitor.setMonitoring(shouldMonitor)
        if (!hide) {
            _uiState.update { it.copy(sourceAppInForeground = false) }
        }
        applyForegroundVisibility()
    }

    fun toggleSelectedPackage(packageName: String) {
        val current = prefs.selectedPackages.toMutableSet()
        val added = current.add(packageName)
        if (!added) current.remove(packageName)
        prefs.selectedPackages = current
        _uiState.update { it.copy(selectedPackages = current.toSet()) }
        logEvent(if (added) "Selected $packageName" else "Unselected $packageName")
        refreshNow()
    }

    fun toggleExcludedPackage(packageName: String) {
        val current = prefs.excludedPackages.toMutableSet()
        val added = current.add(packageName)
        if (!added) current.remove(packageName)
        prefs.excludedPackages = current
        _uiState.update { it.copy(excludedPackages = current.toSet()) }
        logEvent(if (added) "Excluded $packageName" else "Included $packageName")
        refreshNow()
    }

    fun togglePinPackage(packageName: String) {
        pinnedPackage = if (pinnedPackage == packageName) null else packageName
        _uiState.update { it.copy(pinnedPackage = pinnedPackage) }
        logEvent(
            if (pinnedPackage != null) "Pinned $packageName"
            else "Unpinned $packageName"
        )
        refreshNow()
    }

    fun sendTestIsland() {
        mainHandler.post {
            if (host == null) {
                reportError("Enable Notification Access first so Origin Media Island can publish.")
                return@post
            }
            mainHandler.removeCallbacks(clearTestCardRunnable)
            testCardActive = true
            val testMedia = ActiveMirroredMedia(
                sourcePackage = context.packageName,
                sourceAppLabel = "Origin Media Island",
                title = "Origin Island Test",
                artist = "Playback bridge is ready",
                album = "Sample Card",
                albumArt = null,
                durationMs = 60_000L,
                positionMs = 12_000L,
                playbackSpeed = 1.0f,
                playbackState = PlaybackState.STATE_PLAYING,
                actions = DEFAULT_SAFE_ACTIONS,
                isPlaying = true,
                lastUpdateTimeMs = SystemClock.elapsedRealtime(),
                isTestCard = true
            )
            _uiState.update {
                it.copy(
                    mirroredMedia = testMedia,
                    sourceAppInForeground = false,
                    suppressedReason = null
                )
            }
            host?.onPublish(testMedia, prefs.audioMode, shouldPostNotification(), forceNotify = true, forceAudio = true)
            logEvent("Test island card sent (6s)")
            mainHandler.postDelayed(clearTestCardRunnable, TEST_CARD_DURATION_MS)
        }
    }

    fun forceReannounce() {
        mainHandler.post {
            registerOriginScenes()
            val media = _uiState.value.mirroredMedia
            if (media != null && host != null) {
                _uiState.update { it.copy(sourceAppInForeground = false) }
                host?.onPublish(media, prefs.audioMode, shouldPostNotification(), forceNotify = true, forceAudio = true)
                logEvent("Re-announced ${media.sourceAppLabel}")
            } else {
                refreshNow()
            }
        }
    }

    fun onDirectMediaControllerEvent(controller: MediaController) {
        mainHandler.post {
            if (isOwnSession(controller)) return@post
            val key = sessionKey(controller)
            if (key !in trackedControllers) {
                registerControllerCallback(key, controller)
            }
            if (isActiveOrPlayingState(controller.playbackState?.state)) {
                lastActiveTimestamps[controller.packageName] = SystemClock.elapsedRealtime()
            }
            // Cancel any active test card once real media starts playing.
            if (testCardActive && isPlayingState(controller.playbackState?.state)) {
                cancelTestCard()
            }
            evaluateBestSession()
        }
    }

    fun onSourceNotificationRemoved(packageName: String) {
        mainHandler.post {
            if (activeSourceController?.packageName == packageName) {
                refreshNow()
            }
        }
    }

    fun refreshNow() {
        mainHandler.post {
            if (!isNotificationListenerEnabled()) {
                refreshPermissionsAndSettings()
                return@post
            }
            if (!sessionsListenerRegistered) {
                startObservingSessions()
            } else {
                runCatching {
                    mediaSessionManager.getActiveSessions(listenerComponent)
                }.onSuccess { list ->
                    onActiveSessionsChanged(list)
                }.onFailure { err ->
                    reportError(err.message ?: "Unable to read media sessions")
                }
            }
        }
    }

    fun currentMirroredSourcePackage(): String? {
        val media = _uiState.value.mirroredMedia ?: return null
        if (media.isTestCard || media.sourcePackage == context.packageName) return null
        return media.sourcePackage
    }

    fun dispatchPlay() = activeSourceController?.transportControls?.play()
    fun dispatchPause() = activeSourceController?.transportControls?.pause()
    fun dispatchPlayPause() {
        if (testCardActive) {
            cancelTestCard()
            clearMirroredSession()
            host?.onClear()
            return
        }
        val state = activeSourceController?.playbackState?.state
        if (isPlayingState(state)) dispatchPause() else dispatchPlay()
    }
    fun dispatchStop() = activeSourceController?.transportControls?.stop()
    fun dispatchNext() = activeSourceController?.transportControls?.skipToNext()
    fun dispatchPrevious() = activeSourceController?.transportControls?.skipToPrevious()
    fun dispatchSeekTo(positionMs: Long) = activeSourceController?.transportControls?.seekTo(positionMs)
    fun dispatchFastForward() = activeSourceController?.transportControls?.fastForward()
    fun dispatchRewind() = activeSourceController?.transportControls?.rewind()

    private fun cancelTestCard() {
        if (!testCardActive) return
        mainHandler.removeCallbacks(clearTestCardRunnable)
        testCardActive = false
    }

    private fun ensurePolling() {
        if (pollScheduled || !isScreenInteractive()) return
        pollScheduled = true
        val initialDelay = if (_uiState.value.mirroredMedia != null) {
            ACTIVE_POLL_INTERVAL_MS
        } else {
            IDLE_POLL_INTERVAL_MS
        }
        mainHandler.postDelayed(pollRunnable, initialDelay)
    }

    private fun stopPolling() {
        if (!pollScheduled) return
        mainHandler.removeCallbacks(pollRunnable)
        pollScheduled = false
    }

    private fun isScreenInteractive(): Boolean {
        return powerManager?.isInteractive ?: true
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(screenReceiver, filter)
            }
            screenReceiverRegistered = true
        }
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { context.unregisterReceiver(screenReceiver) }
        screenReceiverRegistered = false
    }

    private fun startObservingSessions() {
        if (sessionsListenerRegistered) return
        try {
            mediaSessionManager.addOnActiveSessionsChangedListener(
                sessionsChangedListener,
                listenerComponent,
                mainHandler
            )
            sessionsListenerRegistered = true
            val initial = mediaSessionManager.getActiveSessions(listenerComponent)
            onActiveSessionsChanged(initial)
            ensurePolling()
            _uiState.update { it.copy(lastError = null) }
        } catch (se: SecurityException) {
            sessionsListenerRegistered = false
            reportError("Notification Access is required to observe active media sessions.")
        } catch (t: Throwable) {
            sessionsListenerRegistered = false
            reportError(t.message ?: t.javaClass.simpleName)
        }
    }

    private fun stopObservingSessions() {
        if (sessionsListenerRegistered) {
            runCatching {
                mediaSessionManager.removeOnActiveSessionsChangedListener(sessionsChangedListener)
            }
            sessionsListenerRegistered = false
        }
        clearTrackedControllers()
    }

    private fun clearTrackedControllers() {
        controllerCallbacks.forEach { (key, callback) ->
            runCatching { trackedControllers[key]?.unregisterCallback(callback) }
        }
        controllerCallbacks.clear()
        trackedControllers.clear()
    }

    private fun registerControllerCallback(key: String, controller: MediaController) {
        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) {
                if (isActiveOrPlayingState(state?.state)) {
                    lastActiveTimestamps[controller.packageName] = SystemClock.elapsedRealtime()
                    if (testCardActive) cancelTestCard()
                }
                evaluateBestSession()
            }

            override fun onMetadataChanged(metadata: MediaMetadata?) {
                evaluateBestSession()
            }

            override fun onSessionDestroyed() {
                evaluateBestSession()
            }
        }
        runCatching {
            controller.registerCallback(callback, mainHandler)
            trackedControllers[key] = controller
            controllerCallbacks[key] = callback
        }
    }

    private fun onActiveSessionsChanged(controllers: List<MediaController>) {
        val externalControllers = controllers.filterNot { isOwnSession(it) }
        val activeKeys = externalControllers.map { sessionKey(it) }.toSet()

        val staleKeys = trackedControllers.keys.filterNot { it in activeKeys }
        staleKeys.forEach { key ->
            controllerCallbacks.remove(key)?.let { cb ->
                runCatching { trackedControllers[key]?.unregisterCallback(cb) }
            }
            trackedControllers.remove(key)
        }

        externalControllers.forEach { controller ->
            val key = sessionKey(controller)
            if (key !in trackedControllers) {
                registerControllerCallback(key, controller)
            }
            if (isActiveOrPlayingState(controller.playbackState?.state)) {
                lastActiveTimestamps[controller.packageName] = SystemClock.elapsedRealtime()
            }
        }

        evaluateBestSession()
    }

    private fun evaluateBestSession() {
        if (testCardActive) return

        val suppression = when {
            isInCarMode() -> "Paused for Android Auto / Car mode"
            isInActiveCall() -> "Paused during active call"
            else -> null
        }
        if (suppression != null) {
            if (_uiState.value.suppressedReason != suppression) {
                logEvent(suppression)
                _uiState.update { it.copy(suppressedReason = suppression) }
            }
            clearMirroredSession(keepSuppressedReason = true)
            host?.onClear()
            return
        } else if (_uiState.value.suppressedReason != null) {
            _uiState.update { it.copy(suppressedReason = null) }
        }

        val allControllers = trackedControllers.values.toList()
        val summaries = mutableListOf<SessionSummary>()
        val candidates = mutableListOf<MediaController>()

        val currentMirroredPkg = activeSourceController?.packageName
        val mode = prefs.filterMode
        val autoSkipNative = prefs.autoSkipNative
        val selected = prefs.selectedPackages
        val excluded = prefs.excludedPackages
        val pinned = pinnedPackage

        for (controller in allControllers) {
            val pkg = controller.packageName
            val isNative = pkg in NativeSupportedApps.KNOWN_NATIVE_PACKAGES
            val metadata = controller.metadata
            val pbState = controller.playbackState
            val stateCode = pbState?.state ?: PlaybackState.STATE_NONE

            val skipReason = when {
                !prefs.bridgeEnabled -> "Bridge paused"
                mode == SourceFilterMode.SPECIFIC_APPS && pkg !in selected -> "Not in selected apps"
                mode == SourceFilterMode.ANY_UNSUPPORTED && pkg in excluded -> "Excluded by user"
                mode == SourceFilterMode.ANY_UNSUPPORTED && autoSkipNative && isNative -> "Supported natively"
                else -> null
            }

            if (skipReason == null) {
                candidates += controller
            }

            summaries += SessionSummary(
                packageName = pkg,
                appLabel = resolveAppLabel(pkg),
                title = extractTitle(metadata),
                artist = extractArtist(metadata),
                album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
                isPlaying = isPlayingState(stateCode),
                playbackState = stateCode,
                durationMs = max(0L, metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L),
                positionMs = max(0L, pbState?.position ?: 0L),
                isNativeSupported = isNative,
                isSkipped = skipReason != null,
                isPinned = pkg == pinned,
                skipReason = skipReason
            )
        }

        val chosen = if (!prefs.bridgeEnabled || candidates.isEmpty()) {
            null
        } else {
            val pinnedCandidate = pinned?.let { pin ->
                candidates.firstOrNull { it.packageName == pin }
            }
            val stickyPlaying = activeSourceController?.let { current ->
                candidates.firstOrNull { it.sessionToken == current.sessionToken }
                    ?.takeIf { isPlayingState(it.playbackState?.state) }
            }
            pinnedCandidate ?: stickyPlaying ?: candidates.maxWithOrNull(
                compareBy<MediaController>(
                    {
                        when {
                            isPlayingState(it.playbackState?.state) -> 3
                            isActiveOrPlayingState(it.playbackState?.state) -> 2
                            it.playbackState?.state == PlaybackState.STATE_PAUSED -> 1
                            else -> 0
                        }
                    },
                    { if (hasUsefulMetadata(it.metadata)) 1 else 0 },
                    { lastActiveTimestamps[it.packageName] ?: 0L },
                    { if (it.packageName == currentMirroredPkg) 1 else 0 }
                )
            )
        }

        val sortedSummaries = summaries.sortedWith(
            compareByDescending<SessionSummary> { it.isPinned }
                .thenByDescending { it.isPlaying }
                .thenBy { it.isSkipped }
                .thenBy { it.appLabel.lowercase() }
        )

        _uiState.update { it.copy(detectedSessions = sortedSummaries) }

        if (chosen == null || (chosen.playbackState?.state == PlaybackState.STATE_STOPPED && !hasUsefulMetadata(chosen.metadata))) {
            if (_uiState.value.mirroredMedia != null) {
                logEvent("Session cleared")
            }
            clearMirroredSession()
            host?.onClear()
            return
        }

        if (chosen.playbackState == null) {
            val md = chosen.metadata
            val metaKey = "${chosen.packageName}|${extractTitle(md)}|${extractArtist(md)}"
            val now = SystemClock.elapsedRealtime()
            if (metaKey != unknownStateKey) {
                unknownStateKey = metaKey
                unknownStateSinceMs = now
            } else if (now - unknownStateSinceMs > UNKNOWN_STATE_STALE_MS) {
                logEvent("Cleared stale session (${chosen.packageName})")
                clearMirroredSession()
                host?.onClear()
                return
            }
        } else {
            unknownStateKey = null
            unknownStateSinceMs = 0L
        }

        activeSourceController = chosen
        publishMirroredMedia(chosen)
    }

    private fun publishMirroredMedia(controller: MediaController) {
        val pkg = controller.packageName
        val appLabel = resolveAppLabel(pkg)
        val metadata = controller.metadata
        val pbState = controller.playbackState

        val title = extractTitle(metadata).ifBlank { appLabel }
        val artist = extractArtist(metadata)
        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        val durationMs = max(0L, metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L)
        val stateCode = pbState?.state ?: PlaybackState.STATE_PLAYING
        val positionMs = pbState?.position ?: PlaybackState.PLAYBACK_POSITION_UNKNOWN
        val speed = pbState?.playbackSpeed ?: if (isPlayingState(stateCode)) 1.0f else 0.0f
        val updateTimeMs = pbState?.lastPositionUpdateTime?.takeIf { it > 0L }
            ?: SystemClock.elapsedRealtime()
        val rawActions = pbState?.actions ?: 0L
        val mergedActions = rawActions or DEFAULT_SAFE_ACTIONS
        val playingNow = isPlayingState(stateCode)

        val artKey = buildArtKey(pkg, title, artist, album, metadata)
        val immediateArt = extractEmbeddedArt(metadata)
        if (immediateArt != null) {
            lastArtKey = artKey
            cachedArt = immediateArt
        } else if (artKey != lastArtKey) {
            cachedArt = null
            lastArtKey = artKey
            val uriString = extractArtUri(metadata)
            if (!uriString.isNullOrBlank()) {
                loadArtFromUriAsync(artKey, uriString, pkg)
            }
        }

        val mirrored = ActiveMirroredMedia(
            sourcePackage = pkg,
            sourceAppLabel = appLabel,
            title = title,
            artist = artist,
            album = album,
            albumArt = cachedArt,
            durationMs = durationMs,
            positionMs = max(0L, positionMs),
            playbackSpeed = speed,
            playbackState = stateCode,
            actions = mergedActions,
            isPlaying = playingNow,
            lastUpdateTimeMs = updateTimeMs
        )

        _uiState.update { it.copy(mirroredMedia = mirrored) }

        val mirrorLogKey = "$pkg|$title|$playingNow"
        if (mirrorLogKey != lastLoggedMirrorKey) {
            lastLoggedMirrorKey = mirrorLogKey
            logEvent("Mirrored $appLabel (${if (playingNow) "playing" else "paused"}): $title")
        }

        val shouldMonitorFg = prefs.bridgeEnabled &&
            prefs.hideWhenSourceInForeground &&
            foregroundMonitor.hasUsageStatsPermission()
        foregroundMonitor.setMonitoring(shouldMonitorFg)
        // Hide ONLY when the real source music player is open — never when Origin Media Island is open.
        val srcInFg = shouldMonitorFg &&
            foregroundMonitor.currentPackage() == pkg &&
            pkg != context.packageName
        _uiState.update { it.copy(sourceAppInForeground = srcInFg) }

        if (srcInFg) {
            if (!cardHiddenForPlayer) {
                mainHandler.removeCallbacks(pendingHideRunnable)
                mainHandler.postDelayed(pendingHideRunnable, HIDE_DEBOUNCE_MS)
            }
        } else {
            cardHiddenForPlayer = false
            mainHandler.removeCallbacks(pendingHideRunnable)
            host?.onPublish(mirrored, prefs.audioMode, shouldPostNotification(), forceNotify = false, forceAudio = false)
        }
    }

    private fun onForegroundPackageChanged(fgPkg: String?) {
        val mirrored = _uiState.value.mirroredMedia ?: return
        if (mirrored.isTestCard) return
        val shouldHide = prefs.hideWhenSourceInForeground &&
            foregroundMonitor.hasUsageStatsPermission() &&
            fgPkg == mirrored.sourcePackage &&
            fgPkg != context.packageName
        if (shouldHide == _uiState.value.sourceAppInForeground) return
        _uiState.update { it.copy(sourceAppInForeground = shouldHide) }
        logEvent(
            if (shouldHide) "Player entered foreground"
            else "Left player — re-posting card"
        )
        applyForegroundVisibility()
    }

    private fun applyForegroundVisibility() {
        val media = _uiState.value.mirroredMedia ?: return
        mainHandler.removeCallbacks(pendingHideRunnable)
        if (_uiState.value.sourceAppInForeground) {
            if (!cardHiddenForPlayer) {
                mainHandler.postDelayed(pendingHideRunnable, HIDE_DEBOUNCE_MS)
            }
        } else {
            cardHiddenForPlayer = false
            host?.onPublish(media, prefs.audioMode, shouldPostNotification(), forceNotify = true, forceAudio = true)
        }
    }

    private fun loadArtFromUriAsync(expectedKey: String, uriString: String, sourcePkg: String) {
        artExecutor.execute {
            val loaded = runCatching {
                val uri = Uri.parse(uriString)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.let { scaleBitmap(it, MAX_ART_PX) }
                }
            }.getOrNull()

            if (loaded != null) {
                mainHandler.post {
                    if (lastArtKey == expectedKey && activeSourceController?.packageName == sourcePkg) {
                        cachedArt = loaded
                        val updated = _uiState.value.mirroredMedia?.copy(albumArt = loaded)
                        _uiState.update { state -> state.copy(mirroredMedia = updated) }
                        if (updated != null && !_uiState.value.sourceAppInForeground) {
                            host?.onPublish(updated, prefs.audioMode, shouldPostNotification(), forceNotify = true, forceAudio = false)
                        }
                    }
                }
            }
        }
    }

    private fun clearMirroredSession(keepSuppressedReason: Boolean = false) {
        mainHandler.removeCallbacks(pendingHideRunnable)
        cardHiddenForPlayer = false
        foregroundMonitor.setMonitoring(false)
        activeSourceController = null
        unknownStateKey = null
        unknownStateSinceMs = 0L
        lastArtKey = null
        cachedArt = null
        lastLoggedMirrorKey = null
        _uiState.update {
            it.copy(
                mirroredMedia = null,
                sourceAppInForeground = false,
                suppressedReason = if (keepSuppressedReason) it.suppressedReason else null
            )
        }
    }

    private fun logEvent(message: String) {
        val ts = synchronized(timeFormatter) { timeFormatter.format(Date()) }
        val entry = BridgeEventLog(timestamp = ts, message = message)
        _uiState.update { state ->
            state.copy(eventLog = (listOf(entry) + state.eventLog).take(MAX_LOG_ENTRIES))
        }
    }

    private fun isInCarMode(): Boolean {
        return uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_CAR
    }

    private fun isInActiveCall(): Boolean {
        val am = audioManager ?: return false
        if (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION) {
            return true
        }
        return runCatching {
            am.activePlaybackConfigurations.any {
                it.audioAttributes.usage == AudioAttributes.USAGE_VOICE_COMMUNICATION
            }
        }.getOrDefault(false)
    }

    fun isNotificationListenerEnabled(): Boolean {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        return enabledListeners.split(":").any { raw ->
            ComponentName.unflattenFromString(raw) == listenerComponent
        }
    }

    private fun isOwnSession(controller: MediaController): Boolean {
        if (controller.packageName == context.packageName) return true
        return controller.extras?.getBoolean(EXTRA_BRIDGE_MARKER, false) == true
    }

    private fun sessionKey(controller: MediaController): String {
        return "${controller.packageName}:${controller.sessionToken.hashCode()}"
    }

    private fun resolveAppLabel(packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    private fun extractTitle(metadata: MediaMetadata?): String {
        if (metadata == null) return ""
        return metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?.takeIf { it.isNotBlank() }
            ?: ""
    }

    private fun extractArtist(metadata: MediaMetadata?): String {
        if (metadata == null) return ""
        return metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?.takeIf { it.isNotBlank() }
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?.takeIf { it.isNotBlank() }
            ?: metadata.getString(MediaMetadata.METADATA_KEY_AUTHOR)
                ?.takeIf { it.isNotBlank() }
            ?: ""
    }

    private fun hasUsefulMetadata(metadata: MediaMetadata?): Boolean {
        if (metadata == null) return false
        return extractTitle(metadata).isNotBlank() || extractArtist(metadata).isNotBlank()
    }

    private fun extractEmbeddedArt(metadata: MediaMetadata?): Bitmap? {
        if (metadata == null) return null
        val bitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: return null
        return scaleBitmap(bitmap, MAX_ART_PX)
    }

    private fun extractArtUri(metadata: MediaMetadata?): String? {
        if (metadata == null) return null
        return metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?.takeIf { it.isNotBlank() }
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ART_URI)
                ?.takeIf { it.isNotBlank() }
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
                ?.takeIf { it.isNotBlank() }
    }

    private fun buildArtKey(
        pkg: String,
        title: String,
        artist: String,
        album: String,
        metadata: MediaMetadata?
    ): String {
        val uri = extractArtUri(metadata).orEmpty()
        return "$pkg|$title|$artist|$album|$uri"
    }

    private fun scaleBitmap(source: Bitmap, maxEdge: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= maxEdge && height <= maxEdge) return source
        val ratio = maxEdge.toFloat() / max(width, height).toFloat()
        val targetW = max(1, (width * ratio).roundToInt())
        val targetH = max(1, (height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    companion object {
        const val EXTRA_BRIDGE_MARKER = "origin_media_island_bridge_session"
        private const val MAX_ART_PX = 512
        private const val ACTIVE_POLL_INTERVAL_MS = 1000L
        private const val IDLE_POLL_INTERVAL_MS = 5000L
        private const val UNKNOWN_STATE_STALE_MS = 3 * 60 * 1000L
        private const val TEST_CARD_DURATION_MS = 6_000L
        private const val HIDE_DEBOUNCE_MS = 450L
        private const val MAX_LOG_ENTRIES = 25

        private const val DEFAULT_SAFE_ACTIONS =
            PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or
                PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                PlaybackState.ACTION_SEEK_TO

        fun isPlayingState(state: Int?): Boolean {
            return state == PlaybackState.STATE_PLAYING ||
                state == PlaybackState.STATE_BUFFERING ||
                state == PlaybackState.STATE_FAST_FORWARDING ||
                state == PlaybackState.STATE_REWINDING ||
                state == PlaybackState.STATE_SKIPPING_TO_NEXT ||
                state == PlaybackState.STATE_SKIPPING_TO_PREVIOUS
        }

        private fun isActiveOrPlayingState(state: Int?): Boolean {
            return isPlayingState(state) || state == PlaybackState.STATE_CONNECTING
        }
    }
}
