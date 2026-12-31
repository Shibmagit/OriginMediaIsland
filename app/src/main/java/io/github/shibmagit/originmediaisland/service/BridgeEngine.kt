package io.github.shibmagit.originmediaisland.service

import android.Manifest
import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
import androidx.core.content.ContextCompat
import io.github.shibmagit.originmediaisland.data.ActiveMirroredMedia
import io.github.shibmagit.originmediaisland.data.BridgePreferences
import io.github.shibmagit.originmediaisland.data.BridgeUiState
import io.github.shibmagit.originmediaisland.data.NativeSupportedApps
import io.github.shibmagit.originmediaisland.data.SessionSummary
import io.github.shibmagit.originmediaisland.data.SourceFilterMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

class BridgeEngine(
    private val context: Context,
    private val prefs: BridgePreferences
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val artExecutor = Executors.newSingleThreadExecutor()
    private val mediaSessionManager =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val uiModeManager =
        context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    private val listenerComponent =
        ComponentName(context, MediaBridgeNotificationListener::class.java)
    private val silentAudioAnnouncer = SilentAudioAnnouncer()
    private val foregroundMonitor = ForegroundAppMonitor(context) { fgPkg ->
        onForegroundPackageChanged(fgPkg)
    }

    private val _uiState = MutableStateFlow(
        BridgeUiState(
            bridgeEnabled = prefs.bridgeEnabled,
            filterMode = prefs.filterMode,
            autoSkipNative = prefs.autoSkipNative,
            selectedPackages = prefs.selectedPackages,
            excludedPackages = prefs.excludedPackages,
            hideWhenSourceInForeground = prefs.hideWhenSourceInForeground
        )
    )
    val uiState: StateFlow<BridgeUiState> = _uiState.asStateFlow()

    private val trackedControllers = mutableMapOf<String, MediaController>()
    private val controllerCallbacks = mutableMapOf<String, MediaController.Callback>()
    private val lastActiveTimestamps = ConcurrentHashMap<String, Long>()

    private var activeSourceController: MediaController? = null
    private var lastMirroredTokenHash: Int = 0
    private var lastKnownPlaying: Boolean = false
    private var unknownStateKey: String? = null
    private var unknownStateSinceMs: Long = 0L
    private var lastArtKey: String? = null
    private var cachedArt: Bitmap? = null
    private var sessionsListenerRegistered = false
    private var pollScheduled = false

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            mainHandler.post {
                onActiveSessionsChanged(controllers.orEmpty())
            }
        }

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (!sessionsListenerRegistered || !_uiState.value.listenerConnected) {
                pollScheduled = false
                return
            }
            runCatching {
                mediaSessionManager.getActiveSessions(listenerComponent)
            }.onSuccess { list ->
                onActiveSessionsChanged(list)
            }
            mainHandler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    fun registerOriginScenes() {
        val result = OriginSceneRegistrar.registerBestEffort(context)
        _uiState.update { it.copy(sceneRegistrationStatus = result) }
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

        _uiState.update {
            it.copy(
                bridgeEnabled = prefs.bridgeEnabled,
                filterMode = prefs.filterMode,
                autoSkipNative = prefs.autoSkipNative,
                selectedPackages = prefs.selectedPackages,
                excludedPackages = prefs.excludedPackages,
                hideWhenSourceInForeground = prefs.hideWhenSourceInForeground,
                listenerPermissionGranted = listenerGranted,
                notificationPermissionGranted = notificationGranted,
                usageAccessGranted = usageAccess,
                batteryUnrestricted = unrestricted
            )
        }
        foregroundMonitor.setMonitoring(
            active = prefs.bridgeEnabled &&
                prefs.hideWhenSourceInForeground &&
                usageAccess &&
                _uiState.value.mirroredMedia != null
        )

        if (listenerGranted && !sessionsListenerRegistered) {
            startObservingSessions()
        }
    }

    fun setListenerConnected(connected: Boolean) {
        mainHandler.post {
            _uiState.update { it.copy(listenerConnected = connected, lastError = null) }
            if (connected) {
                registerOriginScenes()
                startObservingSessions()
                ensurePolling()
            } else {
                stopPolling()
                stopObservingSessions()
                clearMirroredSession()
            }
        }
    }

    fun setServiceRunning(running: Boolean) {
        _uiState.update { it.copy(serviceRunning = running) }
    }

    fun setMediaSessionActive(active: Boolean) {
        _uiState.update { it.copy(mediaSessionActive = active) }
    }

    fun setBridgeEnabled(enabled: Boolean) {
        prefs.bridgeEnabled = enabled
        _uiState.update { it.copy(bridgeEnabled = enabled, lastError = null) }
        if (!enabled) {
            clearMirroredSession()
            stopBridgeService()
        } else {
            registerOriginScenes()
            refreshNow()
        }
    }

    fun setFilterMode(mode: SourceFilterMode) {
        prefs.filterMode = mode
        _uiState.update { it.copy(filterMode = mode) }
        refreshNow()
    }

    fun setAutoSkipNative(autoSkip: Boolean) {
        prefs.autoSkipNative = autoSkip
        _uiState.update { it.copy(autoSkipNative = autoSkip) }
        refreshNow()
    }

    fun setHideWhenSourceInForeground(hide: Boolean) {
        prefs.hideWhenSourceInForeground = hide
        _uiState.update { it.copy(hideWhenSourceInForeground = hide) }
        val active = prefs.bridgeEnabled &&
            hide &&
            foregroundMonitor.hasUsageStatsPermission() &&
            _uiState.value.mirroredMedia != null
        foregroundMonitor.setMonitoring(active)
        if (!hide) {
            _uiState.update { it.copy(sourceAppInForeground = false) }
        }
        applyForegroundVisibility()
    }

    fun toggleSelectedPackage(packageName: String) {
        val current = prefs.selectedPackages.toMutableSet()
        if (!current.add(packageName)) {
            current.remove(packageName)
        }
        prefs.selectedPackages = current
        _uiState.update { it.copy(selectedPackages = current.toSet()) }
        refreshNow()
    }

    fun toggleExcludedPackage(packageName: String) {
        val current = prefs.excludedPackages.toMutableSet()
        if (!current.add(packageName)) {
            current.remove(packageName)
        }
        prefs.excludedPackages = current
        _uiState.update { it.copy(excludedPackages = current.toSet()) }
        refreshNow()
    }

    fun clearError() {
        _uiState.update { it.copy(lastError = null) }
    }

    fun forceReannounce() {
        mainHandler.post {
            registerOriginScenes()
            val media = _uiState.value.mirroredMedia
            if (media != null) {
                ensureBridgeServiceStarted(MediaBridgeService.ACTION_FORCE_REANNOUNCE)
                silentAudioAnnouncer.restartStreaming { ok, detail ->
                    _uiState.update { state ->
                        state.copy(
                            lastPulseStatus = detail,
                            pulseCount = if (ok) state.pulseCount + 1 else state.pulseCount
                        )
                    }
                }
            } else {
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
                    _uiState.update { it.copy(lastError = err.message ?: "Unable to read media sessions") }
                }
            }
        }
    }

    fun dispatchPlay() = activeSourceController?.transportControls?.play()
    fun dispatchPause() = activeSourceController?.transportControls?.pause()
    fun dispatchPlayPause() {
        val state = activeSourceController?.playbackState?.state
        if (isPlayingState(state)) {
            dispatchPause()
        } else {
            dispatchPlay()
        }
    }
    fun dispatchStop() = activeSourceController?.transportControls?.stop()
    fun dispatchNext() = activeSourceController?.transportControls?.skipToNext()
    fun dispatchPrevious() = activeSourceController?.transportControls?.skipToPrevious()
    fun dispatchSeekTo(positionMs: Long) = activeSourceController?.transportControls?.seekTo(positionMs)
    fun dispatchFastForward() = activeSourceController?.transportControls?.fastForward()
    fun dispatchRewind() = activeSourceController?.transportControls?.rewind()

    private fun ensurePolling() {
        if (pollScheduled) return
        pollScheduled = true
        mainHandler.postDelayed(pollRunnable, POLL_INTERVAL_MS)
    }

    private fun stopPolling() {
        if (!pollScheduled) return
        mainHandler.removeCallbacks(pollRunnable)
        pollScheduled = false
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
            _uiState.update {
                it.copy(lastError = "Notification Access is required to observe active media sessions.")
            }
        } catch (t: Throwable) {
            sessionsListenerRegistered = false
            _uiState.update { it.copy(lastError = t.message ?: t.javaClass.simpleName) }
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
                val callback = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) {
                        if (isActiveOrPlayingState(state?.state)) {
                            lastActiveTimestamps[controller.packageName] = SystemClock.elapsedRealtime()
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
            if (isActiveOrPlayingState(controller.playbackState?.state)) {
                lastActiveTimestamps[controller.packageName] = SystemClock.elapsedRealtime()
            }
        }

        evaluateBestSession()
    }

    private fun evaluateBestSession() {
        if (isInCarMode() || isInActiveCall()) {
            clearMirroredSession()
            stopBridgeService()
            return
        }

        val allControllers = trackedControllers.values.toList()
        val summaries = mutableListOf<SessionSummary>()
        val candidates = mutableListOf<MediaController>()

        val currentMirroredPkg = activeSourceController?.packageName
        val mode = prefs.filterMode
        val autoSkipNative = prefs.autoSkipNative
        val selected = prefs.selectedPackages
        val excluded = prefs.excludedPackages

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
                skipReason = skipReason
            )
        }

        val chosen = if (!prefs.bridgeEnabled || candidates.isEmpty()) {
            null
        } else {
            val stickyPlaying = activeSourceController?.let { current ->
                candidates.firstOrNull { it.sessionToken == current.sessionToken }
                    ?.takeIf { isPlayingState(it.playbackState?.state) }
            }
            stickyPlaying ?: candidates.maxWithOrNull(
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
            compareByDescending<SessionSummary> { it.isPlaying }
                .thenBy { it.isSkipped }
                .thenBy { it.appLabel.lowercase() }
        )

        _uiState.update { it.copy(detectedSessions = sortedSummaries) }

        if (chosen == null || (chosen.playbackState?.state == PlaybackState.STATE_STOPPED && !hasUsefulMetadata(chosen.metadata))) {
            clearMirroredSession()
            stopBridgeService()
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
                clearMirroredSession()
                stopBridgeService()
                return
            }
        } else {
            unknownStateKey = null
            unknownStateSinceMs = 0L
        }

        val tokenHash = chosen.sessionToken.hashCode()
        if (tokenHash != lastMirroredTokenHash) {
            lastMirroredTokenHash = tokenHash
            lastKnownPlaying = false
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
                loadArtFromUriAsync(artKey, uriString, controller.packageName)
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

        val shouldMonitorFg = prefs.bridgeEnabled &&
            prefs.hideWhenSourceInForeground &&
            foregroundMonitor.hasUsageStatsPermission()
        foregroundMonitor.setMonitoring(shouldMonitorFg)
        val srcInFg = shouldMonitorFg && foregroundMonitor.currentPackage() == pkg
        _uiState.update { it.copy(sourceAppInForeground = srcInFg) }

        if (srcInFg) {
            // Keep MediaBridgeService warm in memory while suppressing the island pill.
            updateSilentAudioState(false)
            ensureBridgeServiceStarted(MediaBridgeService.ACTION_HIDE_FOR_FOREGROUND)
        } else {
            ensureBridgeServiceStarted(MediaBridgeService.ACTION_UPDATE)
            if (playingNow != lastKnownPlaying) {
                updateSilentAudioState(playingNow)
            }
        }
        lastKnownPlaying = playingNow
    }

    private fun onForegroundPackageChanged(fgPkg: String?) {
        val mirrored = _uiState.value.mirroredMedia ?: return
        val shouldHide = prefs.hideWhenSourceInForeground &&
            foregroundMonitor.hasUsageStatsPermission() &&
            fgPkg == mirrored.sourcePackage
        if (shouldHide == _uiState.value.sourceAppInForeground) return
        _uiState.update { it.copy(sourceAppInForeground = shouldHide) }
        applyForegroundVisibility()
    }

    private fun applyForegroundVisibility() {
        val media = _uiState.value.mirroredMedia ?: return
        if (_uiState.value.sourceAppInForeground) {
            updateSilentAudioState(false)
            ensureBridgeServiceStarted(MediaBridgeService.ACTION_HIDE_FOR_FOREGROUND)
        } else {
            ensureBridgeServiceStarted(MediaBridgeService.ACTION_FORCE_REANNOUNCE)
            updateSilentAudioState(media.isPlaying)
        }
    }

    private fun updateSilentAudioState(playing: Boolean) {
        silentAudioAnnouncer.setPlaying(playing) { ok, detail ->
            _uiState.update { state ->
                state.copy(
                    lastPulseStatus = detail,
                    pulseCount = if (ok) state.pulseCount + 1 else state.pulseCount
                )
            }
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
                        _uiState.update { state ->
                            state.copy(mirroredMedia = state.mirroredMedia?.copy(albumArt = loaded))
                        }
                        ensureBridgeServiceStarted(MediaBridgeService.ACTION_UPDATE)
                    }
                }
            }
        }
    }

    private fun clearMirroredSession() {
        foregroundMonitor.setMonitoring(false)
        updateSilentAudioState(false)
        activeSourceController = null
        lastMirroredTokenHash = 0
        lastKnownPlaying = false
        unknownStateKey = null
        unknownStateSinceMs = 0L
        lastArtKey = null
        cachedArt = null
        _uiState.update { it.copy(mirroredMedia = null, sourceAppInForeground = false) }
    }

    private fun ensureBridgeServiceStarted(action: String) {
        val intent = Intent(context, MediaBridgeService::class.java).setAction(action)
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { err ->
            _uiState.update {
                it.copy(lastError = "Unable to start bridge service: ${err.message ?: err.javaClass.simpleName}")
            }
        }
    }

    private fun stopBridgeService() {
        if (!_uiState.value.serviceRunning) return
        val intent = Intent(context, MediaBridgeService::class.java)
            .setAction(MediaBridgeService.ACTION_STOP)
        runCatching {
            context.startService(intent)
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
        if (width <= maxEdge && height <= maxEdge) {
            return source
        }
        val ratio = maxEdge.toFloat() / max(width, height).toFloat()
        val targetW = max(1, (width * ratio).roundToInt())
        val targetH = max(1, (height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    companion object {
        const val EXTRA_BRIDGE_MARKER = "origin_media_island_bridge_session"
        private const val MAX_ART_PX = 512
        private const val POLL_INTERVAL_MS = 1000L
        private const val UNKNOWN_STATE_STALE_MS = 3 * 60 * 1000L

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
