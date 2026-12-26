package app.hikviewtv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.hikviewtv.nvr.CameraChannel
import app.hikviewtv.nvr.ConnectionTestResult
import app.hikviewtv.nvr.DEFAULT_AUTO_CYCLE_SECONDS
import app.hikviewtv.nvr.DeviceInfo
import app.hikviewtv.nvr.DiscoveredNvr
import app.hikviewtv.nvr.GridLayout
import app.hikviewtv.nvr.HikvisionIsapiClient
import app.hikviewtv.nvr.LanDiscovery
import app.hikviewtv.nvr.MultiNvrConfig
import app.hikviewtv.nvr.NvrProfile
import app.hikviewtv.nvr.ProfileStore
import app.hikviewtv.nvr.RecordingClip
import app.hikviewtv.nvr.RtspProbeStatus
import app.hikviewtv.nvr.clampAutoCycleSeconds
import app.hikviewtv.setup.PhoneSetupServer
import app.hikviewtv.setup.QrCodeGenerator
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed class AppScreen {
    data object Loading : AppScreen()
    data object Setup : AppScreen()
    data object LiveGrid : AppScreen()
    data class FullScreen(val channelIndex: Int) : AppScreen()
    data class Playback(val channelId: Int, val channelKey: String = "") : AppScreen()
}

data class HikViewUiState(
    val screen: AppScreen = AppScreen.Loading,
    val profiles: List<NvrProfile> = emptyList(),
    val activeProfile: NvrProfile? = null,
    val isMultiNvrMode: Boolean = false,
    val multiNvrConfig: MultiNvrConfig = MultiNvrConfig(),
    val deviceInfo: DeviceInfo? = null,
    val channels: List<CameraChannel> = emptyList(),
    val isLoadingChannels: Boolean = false,
    val channelError: String? = null,
    val partialNvrWarning: String? = null,
    val gridPage: Int = 0,
    val autoCycleResetNonce: Int = 0,
    val spotlightChannelId: Int? = null,
    val spotlightChannelKey: String? = null,
    val focusedGridChannelIndex: Int = 0,
    val streamRefreshNonce: Int = 0,
    val liveMuted: Boolean = true,
    // Setup state
    val draftProfile: NvrProfile = NvrProfile(),
    val isScanningLan: Boolean = false,
    val discoveredNvrs: List<DiscoveredNvr> = emptyList(),
    val isTestingConnection: Boolean = false,
    val testStatusMessage: String? = null,
    val testStatusIsError: Boolean = false,
    val phoneSetupUrl: String? = null,
    // Playback state
    val playbackDate: LocalDate = LocalDate.now(),
    val playbackChannelId: Int = 1,
    val playbackChannelKey: String = "",
    val isSearchingRecordings: Boolean = false,
    val recordings: List<RecordingClip> = emptyList(),
    val playbackError: String? = null,
    val selectedClip: RecordingClip? = null
) {
    val configuredProfiles: List<NvrProfile>
        get() = profiles.filter { it.host.isNotBlank() }

    val canUseMultiNvr: Boolean
        get() = configuredProfiles.size >= 2

    val activeGridLayout: GridLayout
        get() = if (isMultiNvrMode) {
            multiNvrConfig.gridLayout
        } else {
            activeProfile?.gridLayout ?: GridLayout.GRID_2X2
        }

    val activeAutoCycleEnabled: Boolean
        get() = if (isMultiNvrMode) {
            multiNvrConfig.autoCycleEnabled
        } else {
            activeProfile?.autoCycleEnabled == true
        }

    val activeAutoCycleIntervalSeconds: Int
        get() = clampAutoCycleSeconds(
            if (isMultiNvrMode) {
                multiNvrConfig.autoCycleIntervalSeconds
            } else {
                activeProfile?.autoCycleIntervalSeconds ?: DEFAULT_AUTO_CYCLE_SECONDS
            }
        )

    val hasCustomGridSelection: Boolean
        get() = if (isMultiNvrMode) {
            multiNvrConfig.selectedCameras.isNotEmpty()
        } else {
            !activeProfile?.gridChannelIds.isNullOrEmpty()
        }

    val activeHeaderTitle: String
        get() = if (isMultiNvrMode) {
            val nvrCount = configuredProfiles.size
            if (nvrCount > 0) "All NVRs ($nvrCount)" else "Multi-NVR"
        } else {
            activeProfile?.name ?: "HikView TV"
        }

    /**
     * Cameras to display in the Live Grid, Full Screen cycling, and PiP.
     * Respects custom selection & order for both single-NVR and Multi-NVR views.
     */
    val gridChannels: List<CameraChannel>
        get() {
            if (isMultiNvrMode) {
                val selectedRefs = multiNvrConfig.selectedCameras
                if (selectedRefs.isEmpty()) return channels
                val byKey = channels.associateBy { it.uniqueKey }
                val ordered = selectedRefs.mapNotNull { byKey[it.key] }
                return ordered.ifEmpty { channels }
            }
            val selectedIds = activeProfile?.gridChannelIds.orEmpty()
            if (selectedIds.isEmpty()) return channels
            val byId = channels.associateBy { it.id }
            val ordered = selectedIds.mapNotNull { byId[it] }
            return ordered.ifEmpty { channels }
        }

    /**
     * Channels in visual order for the active grid layout.
     * In 1+7 Spotlight view, the chosen main camera is placed in slot 0 with the rest around it.
     */
    val displayGridChannels: List<CameraChannel>
        get() {
            val base = gridChannels
            if (activeGridLayout != GridLayout.SPOTLIGHT_1_PLUS_7) return base
            val hero = when {
                !spotlightChannelKey.isNullOrBlank() ->
                    base.firstOrNull { it.uniqueKey == spotlightChannelKey }
                spotlightChannelId != null ->
                    base.firstOrNull { it.id == spotlightChannelId }
                else -> null
            } ?: return base
            return listOf(hero) + base.filterNot { it.uniqueKey == hero.uniqueKey }
        }

    val totalGridPages: Int
        get() {
            val pageSize = activeGridLayout.pageSize
            return ((displayGridChannels.size + pageSize - 1) / pageSize).coerceAtLeast(1)
        }

    fun resolveProfileFor(channel: CameraChannel?): NvrProfile? {
        if (channel != null && channel.profileId.isNotBlank()) {
            profiles.firstOrNull { it.id == channel.profileId }?.let { return it }
        }
        return activeProfile ?: profiles.firstOrNull()
    }

    fun resolvePlaybackChannel(): CameraChannel {
        if (playbackChannelKey.isNotBlank()) {
            channels.firstOrNull { it.uniqueKey == playbackChannelKey }?.let { return it }
        }
        return channels.firstOrNull { it.id == playbackChannelId }
            ?: channels.firstOrNull()
            ?: CameraChannel(id = playbackChannelId, name = "Camera $playbackChannelId")
    }
}

class HikViewViewModel internal constructor(
    application: Application,
    startBackgroundTasks: Boolean
) : AndroidViewModel(application) {

    constructor(application: Application) : this(application, startBackgroundTasks = true)

    private val store = ProfileStore(application)
    private val isapi = HikvisionIsapiClient()

    private val _uiState = MutableStateFlow(HikViewUiState())
    val uiState: StateFlow<HikViewUiState> = _uiState.asStateFlow()

    private var phoneSetupServer: PhoneSetupServer? = null
    private var ptzStopJob: Job? = null
    private var loadChannelsJob: Job? = null

    init {
        if (startBackgroundTasks) {
            viewModelScope.launch {
                val initial = store.stateFlow.first()
                val active = initial.activeProfile
                val startMulti = initial.effectiveMultiNvrMode
                _uiState.update {
                    it.copy(
                        profiles = initial.profiles,
                        activeProfile = active,
                        isMultiNvrMode = startMulti,
                        multiNvrConfig = initial.multiNvrConfig,
                        draftProfile = active ?: NvrProfile(),
                        screen = if (startMulti || (active != null && active.host.isNotBlank())) {
                            AppScreen.LiveGrid
                        } else {
                            AppScreen.Setup
                        }
                    )
                }
                when {
                    startMulti -> loadMultiNvrChannels(initial.profiles.filter { it.host.isNotBlank() })
                    active != null && active.host.isNotBlank() -> loadChannelsFor(active)
                    else -> startSetupHelpers()
                }
            }

            // Observe ongoing profile & multi-NVR config changes
            viewModelScope.launch {
                store.stateFlow.collect { stored ->
                    _uiState.update { state ->
                        state.copy(
                            profiles = stored.profiles,
                            activeProfile = stored.activeProfile,
                            isMultiNvrMode = stored.effectiveMultiNvrMode,
                            multiNvrConfig = stored.multiNvrConfig
                        )
                    }
                }
            }
        }
    }

    override fun onCleared() {
        stopPhoneSetupServer()
        loadChannelsJob?.cancel()
        super.onCleared()
    }

    fun openSetup(profileToEdit: NvrProfile? = _uiState.value.activeProfile) {
        _uiState.update {
            it.copy(
                screen = AppScreen.Setup,
                draftProfile = profileToEdit ?: NvrProfile(),
                testStatusMessage = null,
                testStatusIsError = false
            )
        }
        startSetupHelpers()
    }

    fun createNewProfile() {
        _uiState.update {
            it.copy(
                screen = AppScreen.Setup,
                draftProfile = NvrProfile(name = "NVR ${it.profiles.size + 1}"),
                testStatusMessage = null,
                testStatusIsError = false
            )
        }
        startSetupHelpers()
    }

    fun openLiveGrid() {
        stopPhoneSetupServer()
        _uiState.update { it.copy(screen = AppScreen.LiveGrid) }
    }

    fun onGridTileFocused(globalIndex: Int) {
        _uiState.update { it.copy(focusedGridChannelIndex = globalIndex.coerceAtLeast(0)) }
    }

    fun openFullScreen(channelIndex: Int) {
        val channels = _uiState.value.gridChannels
        if (channels.isEmpty()) return
        val safeIdx = channelIndex.coerceIn(0, channels.lastIndex)
        stopPhoneSetupServer()
        _uiState.update {
            it.copy(
                focusedGridChannelIndex = safeIdx,
                screen = AppScreen.FullScreen(safeIdx)
            )
        }
    }

    fun openFullScreenForChannel(channel: CameraChannel) {
        val channels = _uiState.value.gridChannels
        val idx = channels.indexOfFirst { it.uniqueKey == channel.uniqueKey }.takeIf { it >= 0 } ?: 0
        openFullScreen(idx)
    }

    fun openFullScreenForChannel(channelId: Int) {
        val channels = _uiState.value.gridChannels
        val idx = channels.indexOfFirst { it.id == channelId }.takeIf { it >= 0 } ?: 0
        openFullScreen(idx)
    }

    fun promoteToSpotlight(channel: CameraChannel) {
        val channels = _uiState.value.gridChannels
        val idx = channels.indexOfFirst { it.uniqueKey == channel.uniqueKey }.takeIf { it >= 0 } ?: 0
        _uiState.update {
            it.copy(
                spotlightChannelId = channel.id,
                spotlightChannelKey = channel.uniqueKey,
                gridPage = 0,
                focusedGridChannelIndex = idx,
                autoCycleResetNonce = it.autoCycleResetNonce + 1
            )
        }
    }

    fun onGridChannelFocused(channel: CameraChannel) {
        val idx = _uiState.value.gridChannels.indexOfFirst { it.uniqueKey == channel.uniqueKey }
        if (idx >= 0) {
            _uiState.update { it.copy(focusedGridChannelIndex = idx) }
        }
    }

    fun openChannelByNumber(channelNumber: Int) {
        val channels = _uiState.value.gridChannels
        val idx = (channelNumber - 1).takeIf { it in channels.indices }
            ?: channels.indexOfFirst { it.id == channelNumber }.takeIf { it >= 0 }
            ?: return
        openFullScreen(idx)
    }

    fun stepFullScreenChannel(delta: Int, manual: Boolean = true) {
        val channels = _uiState.value.gridChannels
        if (channels.isEmpty()) return
        val currentIdx = when (val s = _uiState.value.screen) {
            is AppScreen.FullScreen -> s.channelIndex
            else -> _uiState.value.focusedGridChannelIndex
        }
        val next = (currentIdx + delta + channels.size) % channels.size
        _uiState.update {
            it.copy(
                focusedGridChannelIndex = next,
                screen = AppScreen.FullScreen(next),
                autoCycleResetNonce = if (manual) it.autoCycleResetNonce + 1 else it.autoCycleResetNonce
            )
        }
    }

    fun toggleLiveMuted() {
        _uiState.update { it.copy(liveMuted = !it.liveMuted) }
    }

    fun currentSingleCameraIndex(): Int {
        val state = _uiState.value
        val maxIdx = (state.gridChannels.size - 1).coerceAtLeast(0)
        return when (val s = state.screen) {
            is AppScreen.FullScreen -> s.channelIndex.coerceIn(0, maxIdx)
            else -> state.focusedGridChannelIndex.coerceIn(0, maxIdx)
        }
    }

    fun openPlayback(channel: CameraChannel? = null) {
        stopPhoneSetupServer()
        val state = _uiState.value
        val chosen = channel
            ?: state.gridChannels.getOrNull(state.focusedGridChannelIndex)
            ?: state.channels.firstOrNull()
        val chosenId = chosen?.id ?: 1
        val chosenKey = chosen?.uniqueKey.orEmpty()
        _uiState.update {
            it.copy(
                screen = AppScreen.Playback(chosenId, chosenKey),
                playbackChannelId = chosenId,
                playbackChannelKey = chosenKey,
                playbackDate = LocalDate.now(),
                selectedClip = null,
                playbackError = null
            )
        }
        searchRecordings()
    }

    fun selectPlaybackChannel(channel: CameraChannel) {
        _uiState.update {
            it.copy(
                screen = AppScreen.Playback(channel.id, channel.uniqueKey),
                playbackChannelId = channel.id,
                playbackChannelKey = channel.uniqueKey,
                selectedClip = null
            )
        }
        searchRecordings()
    }

    fun selectPlaybackDate(date: LocalDate) {
        _uiState.update {
            it.copy(
                playbackDate = date,
                selectedClip = null
            )
        }
        searchRecordings()
    }

    fun selectRecordingClip(clip: RecordingClip?) {
        _uiState.update { it.copy(selectedClip = clip) }
    }

    fun searchRecordings() {
        val state = _uiState.value
        val channel = state.resolvePlaybackChannel()
        val profile = state.resolveProfileFor(channel) ?: return
        val date = state.playbackDate

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearchingRecordings = true,
                    playbackError = null,
                    recordings = emptyList()
                )
            }
            val result = isapi.searchRecordings(profile, channel, date)
            result.fold(
                onSuccess = { clips ->
                    _uiState.update {
                        it.copy(
                            isSearchingRecordings = false,
                            recordings = clips,
                            selectedClip = clips.firstOrNull(),
                            playbackError = if (clips.isEmpty()) {
                                "No recordings found for ${channel.name} on $date."
                            } else null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSearchingRecordings = false,
                            playbackError = err.message ?: "Could not search recordings."
                        )
                    }
                }
            )
        }
    }

    fun updateDraft(transform: (NvrProfile) -> NvrProfile) {
        _uiState.update { it.copy(draftProfile = transform(it.draftProfile)) }
    }

    fun applyDiscoveredNvr(nvr: DiscoveredNvr) {
        _uiState.update { state ->
            state.copy(
                draftProfile = state.draftProfile.copy(
                    name = if (state.draftProfile.name.isBlank() || state.draftProfile.name == "Hikvision NVR" || state.draftProfile.name.startsWith("NVR ")) {
                        nvr.displayTitle
                    } else state.draftProfile.name,
                    host = nvr.ip,
                    httpPort = nvr.httpPort
                ),
                testStatusMessage = "Selected ${nvr.displayTitle} (${nvr.ip}). Enter password and connect.",
                testStatusIsError = false
            )
        }
    }

    fun scanLocalNetwork() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningLan = true) }
            val found = LanDiscovery.discover(getApplication(), timeoutMs = 3_000L)
            _uiState.update {
                it.copy(
                    isScanningLan = false,
                    discoveredNvrs = found
                )
            }
        }
    }

    fun testDraftConnection() {
        val draft = _uiState.value.draftProfile
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTestingConnection = true,
                    testStatusMessage = "Connecting to ${draft.host}...",
                    testStatusIsError = false
                )
            }
            when (val res = isapi.testConnection(draft)) {
                is ConnectionTestResult.Success -> {
                    val (rtspNote, isError) = when (res.rtspStatus) {
                        RtspProbeStatus.OK ->
                            "RTSP port ${draft.rtspPort} OK" to false
                        RtspProbeStatus.DIGEST_ONLY_WARNING ->
                            "RTSP port ${draft.rtspPort} uses Digest-only auth (if video fails, set NVR RTSP Auth to digest/basic)" to true
                        RtspProbeStatus.AUTH_REJECTED ->
                            "RTSP login rejected on port ${draft.rtspPort} (set NVR RTSP Auth to digest/basic and check password)" to true
                        RtspProbeStatus.PORT_CLOSED ->
                            "RTSP port ${draft.rtspPort} unreachable — check NVR RTSP port" to true
                    }
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            deviceInfo = res.deviceInfo,
                            testStatusMessage = "Connected to ${res.deviceInfo.model} (${res.channelCount} cameras, $rtspNote).",
                            testStatusIsError = isError
                        )
                    }
                }
                is ConnectionTestResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            testStatusMessage = res.userMessage,
                            testStatusIsError = true
                        )
                    }
                }
            }
        }
    }

    fun saveDraftAndConnect(overrideProfile: NvrProfile? = null) {
        val toSave = (overrideProfile ?: _uiState.value.draftProfile).let {
            it.copy(
                name = it.name.trim().ifBlank { "Hikvision NVR" },
                host = it.host.trim(),
                username = it.username.trim().ifBlank { "admin" }
            )
        }
        if (toSave.host.isBlank()) {
            _uiState.update {
                it.copy(
                    testStatusMessage = "Please enter the NVR IP address or hostname.",
                    testStatusIsError = true
                )
            }
            return
        }

        viewModelScope.launch {
            store.saveProfile(toSave, makeActive = true)
            stopPhoneSetupServer()
            _uiState.update {
                it.copy(
                    activeProfile = toSave,
                    draftProfile = toSave,
                    isMultiNvrMode = false,
                    gridPage = 0,
                    spotlightChannelId = null,
                    spotlightChannelKey = null,
                    focusedGridChannelIndex = 0,
                    screen = AppScreen.LiveGrid
                )
            }
            loadChannelsFor(toSave)
        }
    }

    fun switchProfile(profile: NvrProfile) {
        viewModelScope.launch {
            store.setActiveProfile(profile.id)
            stopPhoneSetupServer()
            _uiState.update {
                it.copy(
                    activeProfile = profile,
                    draftProfile = profile,
                    isMultiNvrMode = false,
                    gridPage = 0,
                    spotlightChannelId = null,
                    spotlightChannelKey = null,
                    focusedGridChannelIndex = 0,
                    partialNvrWarning = null,
                    screen = AppScreen.LiveGrid
                )
            }
            loadChannelsFor(profile)
        }
    }

    fun openMultiNvrView() {
        val configured = _uiState.value.configuredProfiles
        if (configured.size < 2) return
        viewModelScope.launch {
            store.setMultiNvrMode(true)
            stopPhoneSetupServer()
            _uiState.update {
                it.copy(
                    isMultiNvrMode = true,
                    gridPage = 0,
                    spotlightChannelId = null,
                    spotlightChannelKey = null,
                    focusedGridChannelIndex = 0,
                    partialNvrWarning = null,
                    screen = AppScreen.LiveGrid
                )
            }
            loadMultiNvrChannels(configured)
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            store.deleteProfile(profileId)
            val remaining = store.stateFlow.first()
            val nextActive = remaining.activeProfile
            if (nextActive == null) {
                openSetup(NvrProfile())
            } else {
                _uiState.update {
                    it.copy(
                        draftProfile = nextActive,
                        isMultiNvrMode = remaining.effectiveMultiNvrMode,
                        multiNvrConfig = remaining.multiNvrConfig
                    )
                }
            }
        }
    }

    fun setGridLayout(layout: GridLayout) {
        val multiMode = _uiState.value.isMultiNvrMode
        viewModelScope.launch {
            store.updateActiveGridLayout(layout)
            _uiState.update { state ->
                if (multiMode) {
                    state.copy(
                        multiNvrConfig = state.multiNvrConfig.copy(gridLayout = layout),
                        gridPage = 0,
                        autoCycleResetNonce = state.autoCycleResetNonce + 1
                    )
                } else {
                    state.copy(
                        activeProfile = state.activeProfile?.copy(gridLayout = layout),
                        gridPage = 0,
                        autoCycleResetNonce = state.autoCycleResetNonce + 1
                    )
                }
            }
        }
    }

    fun updateGridChannelsByKeys(selectedOrderedKeys: List<String>) {
        val state = _uiState.value
        val byKey = state.channels.associateBy { it.uniqueKey }
        val allKeys = state.channels.map { it.uniqueKey }
        val validKeys = selectedOrderedKeys.distinct().filter { it in byKey }

        if (state.isMultiNvrMode) {
            val normalizedRefs = if (validKeys.isEmpty() || validKeys == allKeys) {
                emptyList()
            } else {
                validKeys.mapNotNull { key ->
                    byKey[key]?.toCameraRef(state.activeProfile?.id.orEmpty())
                }
            }
            viewModelScope.launch {
                store.updateMultiNvrSelectedCameras(normalizedRefs)
                _uiState.update { s ->
                    s.copy(
                        multiNvrConfig = s.multiNvrConfig.copy(selectedCameras = normalizedRefs),
                        gridPage = 0,
                        spotlightChannelId = null,
                        spotlightChannelKey = null,
                        focusedGridChannelIndex = 0,
                        autoCycleResetNonce = s.autoCycleResetNonce + 1
                    )
                }
            }
            return
        }

        val orderedIds = validKeys.mapNotNull { byKey[it]?.id }
        updateGridChannels(orderedIds)
    }

    fun updateGridChannels(selectedOrderedIds: List<Int>) {
        val allIds = _uiState.value.channels.map { it.id }
        val normalized = if (selectedOrderedIds.isEmpty() || selectedOrderedIds == allIds) {
            emptyList()
        } else {
            selectedOrderedIds.distinct().filter { it in allIds }
        }
        viewModelScope.launch {
            store.updateActiveGridChannels(normalized)
            _uiState.update { state ->
                state.copy(
                    activeProfile = state.activeProfile?.copy(gridChannelIds = normalized),
                    gridPage = 0,
                    spotlightChannelId = null,
                    spotlightChannelKey = null,
                    focusedGridChannelIndex = 0,
                    autoCycleResetNonce = state.autoCycleResetNonce + 1
                )
            }
        }
    }

    fun toggleAutoCycle(): Boolean {
        val next = !_uiState.value.activeAutoCycleEnabled
        setAutoCycleEnabled(next)
        return next
    }

    fun setAutoCycleEnabled(enabled: Boolean) {
        val multiMode = _uiState.value.isMultiNvrMode
        _uiState.update { state ->
            if (multiMode) {
                state.copy(
                    multiNvrConfig = state.multiNvrConfig.copy(autoCycleEnabled = enabled),
                    autoCycleResetNonce = state.autoCycleResetNonce + 1
                )
            } else {
                state.copy(
                    activeProfile = state.activeProfile?.copy(autoCycleEnabled = enabled),
                    autoCycleResetNonce = state.autoCycleResetNonce + 1
                )
            }
        }
        viewModelScope.launch {
            store.updateActiveAutoCycle(enabled = enabled)
        }
    }

    fun setAutoCycleIntervalSeconds(seconds: Int) {
        val clamped = clampAutoCycleSeconds(seconds)
        val multiMode = _uiState.value.isMultiNvrMode
        _uiState.update { state ->
            if (multiMode) {
                state.copy(
                    multiNvrConfig = state.multiNvrConfig.copy(autoCycleIntervalSeconds = clamped),
                    autoCycleResetNonce = state.autoCycleResetNonce + 1
                )
            } else {
                state.copy(
                    activeProfile = state.activeProfile?.copy(autoCycleIntervalSeconds = clamped),
                    autoCycleResetNonce = state.autoCycleResetNonce + 1
                )
            }
        }
        viewModelScope.launch {
            store.updateActiveAutoCycle(intervalSeconds = clamped)
        }
    }

    fun stepGridPage(delta: Int, manual: Boolean = true) {
        val state = _uiState.value
        val totalPages = state.totalGridPages
        val next = (state.gridPage + delta + totalPages) % totalPages
        _uiState.update {
            it.copy(
                gridPage = next,
                autoCycleResetNonce = if (manual) it.autoCycleResetNonce + 1 else it.autoCycleResetNonce
            )
        }
    }

    fun refreshLiveStreams() {
        val state = _uiState.value
        _uiState.update { it.copy(streamRefreshNonce = it.streamRefreshNonce + 1) }
        if (state.isMultiNvrMode) {
            loadMultiNvrChannels(state.configuredProfiles)
        } else {
            val active = state.activeProfile ?: return
            loadChannelsFor(active)
        }
    }

    fun sendPtzPulse(channel: CameraChannel, pan: Int, tilt: Int, zoom: Int) {
        val profile = _uiState.value.resolveProfileFor(channel) ?: return
        ptzStopJob?.cancel()
        ptzStopJob = viewModelScope.launch {
            isapi.ptzContinuous(profile, channel.id, pan, tilt, zoom)
            delay(450L)
            isapi.ptzContinuous(profile, channel.id, 0, 0, 0)
        }
    }

    fun buildLiveRtspUrl(channel: CameraChannel, subStream: Boolean): String {
        val profile = _uiState.value.resolveProfileFor(channel) ?: return ""
        return HikvisionIsapiClient.buildLiveRtspUrl(profile, channel, subStream)
    }

    fun useTcpFor(channel: CameraChannel): Boolean =
        _uiState.value.resolveProfileFor(channel)?.useTcpTransport ?: true

    internal fun setUiStateForTest(transform: (HikViewUiState) -> HikViewUiState) {
        _uiState.update(transform)
    }

    private fun loadChannelsFor(profile: NvrProfile) {
        loadChannelsJob?.cancel()
        loadChannelsJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingChannels = true,
                    channelError = null,
                    partialNvrWarning = null
                )
            }
            val channels = isapi.discoverChannels(profile).map { ch ->
                ch.copy(profileId = profile.id, profileName = profile.name)
            }
            val deviceInfo = isapi.fetchDeviceInfo(profile)
            _uiState.update {
                it.copy(
                    isLoadingChannels = false,
                    channels = channels,
                    deviceInfo = deviceInfo ?: it.deviceInfo,
                    channelError = if (channels.isEmpty()) "No cameras found on ${profile.host}." else null
                )
            }
        }
    }

    private fun loadMultiNvrChannels(profiles: List<NvrProfile>) {
        loadChannelsJob?.cancel()
        loadChannelsJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingChannels = true,
                    channelError = null,
                    partialNvrWarning = null
                )
            }
            val results = coroutineScope {
                profiles.map { profile ->
                    async {
                        val cams = runCatching { isapi.discoverChannels(profile) }
                            .getOrDefault(emptyList())
                            .map { ch -> ch.copy(profileId = profile.id, profileName = profile.name) }
                        profile to cams
                    }
                }.awaitAll()
            }
            val combined = results.flatMap { it.second }
            val offlineNvrs = results.filter { it.second.isEmpty() }.map { it.first.name }
            _uiState.update {
                it.copy(
                    isLoadingChannels = false,
                    channels = combined,
                    partialNvrWarning = if (combined.isNotEmpty() && offlineNvrs.isNotEmpty()) {
                        "No cameras reached on: ${offlineNvrs.joinToString(", ")}"
                    } else null,
                    channelError = if (combined.isEmpty()) {
                        "No cameras found across ${profiles.size} NVRs."
                    } else null
                )
            }
        }
    }

    private fun startSetupHelpers() {
        scanLocalNetwork()
        val ip = QrCodeGenerator.getLocalIpv4Address()
        val server = PhoneSetupServer(
            port = PhoneSetupServer.DEFAULT_PORT,
            currentProfileProvider = { _uiState.value.draftProfile },
            discoveredProvider = { _uiState.value.discoveredNvrs },
            onProfileSubmitted = { submitted ->
                viewModelScope.launch {
                    saveDraftAndConnect(submitted)
                }
            }
        )
        val started = server.start(viewModelScope)
        phoneSetupServer = if (started) server else null
        _uiState.update {
            it.copy(
                phoneSetupUrl = if (started && !ip.isNullOrBlank()) {
                    "http://$ip:${PhoneSetupServer.DEFAULT_PORT}"
                } else null
            )
        }
    }

    private fun stopPhoneSetupServer() {
        phoneSetupServer?.stop()
        phoneSetupServer = null
        _uiState.update { it.copy(phoneSetupUrl = null) }
    }
}
