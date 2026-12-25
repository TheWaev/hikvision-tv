package app.hikviewtv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.hikviewtv.nvr.CameraChannel
import app.hikviewtv.nvr.ConnectionTestResult
import app.hikviewtv.nvr.DeviceInfo
import app.hikviewtv.nvr.DiscoveredNvr
import app.hikviewtv.nvr.GridLayout
import app.hikviewtv.nvr.HikvisionIsapiClient
import app.hikviewtv.nvr.LanDiscovery
import app.hikviewtv.nvr.NvrProfile
import app.hikviewtv.nvr.ProfileStore
import app.hikviewtv.nvr.RecordingClip
import app.hikviewtv.nvr.clampAutoCycleSeconds
import app.hikviewtv.setup.PhoneSetupServer
import app.hikviewtv.setup.QrCodeGenerator
import kotlinx.coroutines.Job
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
    data class Playback(val channelId: Int) : AppScreen()
}

data class HikViewUiState(
    val screen: AppScreen = AppScreen.Loading,
    val profiles: List<NvrProfile> = emptyList(),
    val activeProfile: NvrProfile? = null,
    val deviceInfo: DeviceInfo? = null,
    val channels: List<CameraChannel> = emptyList(),
    val isLoadingChannels: Boolean = false,
    val channelError: String? = null,
    val gridPage: Int = 0,
    val autoCycleResetNonce: Int = 0,
    val spotlightChannelId: Int? = null,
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
    val isSearchingRecordings: Boolean = false,
    val recordings: List<RecordingClip> = emptyList(),
    val playbackError: String? = null,
    val selectedClip: RecordingClip? = null
) {
    /**
     * Cameras to display in the Live Grid, Full Screen cycling, and PiP.
     * Respects the user's custom selection & order saved on the active NVR profile.
     */
    val gridChannels: List<CameraChannel>
        get() {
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
            val heroId = spotlightChannelId ?: return base
            if (activeProfile?.gridLayout != GridLayout.SPOTLIGHT_1_PLUS_7) return base
            val hero = base.firstOrNull { it.id == heroId } ?: return base
            return listOf(hero) + base.filterNot { it.id == heroId }
        }

    val totalGridPages: Int
        get() {
            val pageSize = activeProfile?.gridLayout?.pageSize ?: GridLayout.GRID_2X2.pageSize
            return ((displayGridChannels.size + pageSize - 1) / pageSize).coerceAtLeast(1)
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

    init {
        if (startBackgroundTasks) {
            viewModelScope.launch {
                val initial = store.stateFlow.first()
                val active = initial.activeProfile
                _uiState.update {
                    it.copy(
                        profiles = initial.profiles,
                        activeProfile = active,
                        draftProfile = active ?: NvrProfile(),
                        screen = if (active != null && active.host.isNotBlank()) {
                            AppScreen.LiveGrid
                        } else {
                            AppScreen.Setup
                        }
                    )
                }
                if (active != null && active.host.isNotBlank()) {
                    loadChannelsFor(active)
                } else {
                    startSetupHelpers()
                }
            }

            // Observe ongoing profile changes
            viewModelScope.launch {
                store.stateFlow.collect { stored ->
                    _uiState.update { state ->
                        state.copy(
                            profiles = stored.profiles,
                            activeProfile = stored.activeProfile
                        )
                    }
                }
            }
        }
    }

    override fun onCleared() {
        stopPhoneSetupServer()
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

    fun openFullScreenForChannel(channelId: Int) {
        val channels = _uiState.value.gridChannels
        val idx = channels.indexOfFirst { it.id == channelId }.takeIf { it >= 0 } ?: 0
        openFullScreen(idx)
    }

    fun promoteToSpotlight(channelId: Int) {
        val channels = _uiState.value.gridChannels
        val idx = channels.indexOfFirst { it.id == channelId }.takeIf { it >= 0 } ?: 0
        _uiState.update {
            it.copy(
                spotlightChannelId = channelId,
                gridPage = 0,
                focusedGridChannelIndex = idx,
                autoCycleResetNonce = it.autoCycleResetNonce + 1
            )
        }
    }

    fun onGridChannelFocused(channelId: Int) {
        val idx = _uiState.value.gridChannels.indexOfFirst { it.id == channelId }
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

    fun stepFullScreenChannel(delta: Int) {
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
                screen = AppScreen.FullScreen(next)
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

    fun openPlayback(channelId: Int? = null) {
        stopPhoneSetupServer()
        val chosenChannelId = channelId
            ?: _uiState.value.gridChannels.getOrNull(_uiState.value.focusedGridChannelIndex)?.id
            ?: _uiState.value.channels.firstOrNull()?.id
            ?: 1
        _uiState.update {
            it.copy(
                screen = AppScreen.Playback(chosenChannelId),
                playbackChannelId = chosenChannelId,
                playbackDate = LocalDate.now(),
                selectedClip = null,
                playbackError = null
            )
        }
        searchRecordings()
    }

    fun selectPlaybackChannel(channelId: Int) {
        _uiState.update {
            it.copy(
                screen = AppScreen.Playback(channelId),
                playbackChannelId = channelId,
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
        val profile = _uiState.value.activeProfile ?: return
        val channelId = _uiState.value.playbackChannelId
        val channel = _uiState.value.channels.firstOrNull { it.id == channelId }
            ?: CameraChannel(id = channelId, name = "Camera $channelId")
        val date = _uiState.value.playbackDate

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
                    name = if (state.draftProfile.name.isBlank() || state.draftProfile.name == "Hikvision NVR") {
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
                    val rtspNote = if (res.rtspReachable) {
                        "RTSP port ${draft.rtspPort} OK"
                    } else {
                        "RTSP port ${draft.rtspPort} unreachable — check NVR RTSP port"
                    }
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            deviceInfo = res.deviceInfo,
                            testStatusMessage = "Connected to ${res.deviceInfo.model} (${res.channelCount} cameras, $rtspNote).",
                            testStatusIsError = !res.rtspReachable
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
                    gridPage = 0,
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
                    gridPage = 0,
                    focusedGridChannelIndex = 0,
                    screen = AppScreen.LiveGrid
                )
            }
            loadChannelsFor(profile)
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
                _uiState.update { it.copy(draftProfile = nextActive) }
            }
        }
    }

    fun setGridLayout(layout: GridLayout) {
        viewModelScope.launch {
            store.updateActiveGridLayout(layout)
            _uiState.update { state ->
                state.copy(
                    activeProfile = state.activeProfile?.copy(gridLayout = layout),
                    gridPage = 0,
                    autoCycleResetNonce = state.autoCycleResetNonce + 1
                )
            }
        }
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
                    focusedGridChannelIndex = 0,
                    autoCycleResetNonce = state.autoCycleResetNonce + 1
                )
            }
        }
    }

    fun toggleAutoCycle(): Boolean {
        val next = !(_uiState.value.activeProfile?.autoCycleEnabled ?: false)
        setAutoCycleEnabled(next)
        return next
    }

    fun setAutoCycleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            store.updateActiveAutoCycle(enabled = enabled)
            _uiState.update { state ->
                state.copy(
                    activeProfile = state.activeProfile?.copy(autoCycleEnabled = enabled),
                    autoCycleResetNonce = state.autoCycleResetNonce + 1
                )
            }
        }
    }

    fun setAutoCycleIntervalSeconds(seconds: Int) {
        val clamped = clampAutoCycleSeconds(seconds)
        viewModelScope.launch {
            store.updateActiveAutoCycle(intervalSeconds = clamped)
            _uiState.update { state ->
                state.copy(
                    activeProfile = state.activeProfile?.copy(autoCycleIntervalSeconds = clamped),
                    autoCycleResetNonce = state.autoCycleResetNonce + 1
                )
            }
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
        val active = _uiState.value.activeProfile ?: return
        _uiState.update { it.copy(streamRefreshNonce = it.streamRefreshNonce + 1) }
        loadChannelsFor(active)
    }

    fun sendPtzPulse(channelId: Int, pan: Int, tilt: Int, zoom: Int) {
        val profile = _uiState.value.activeProfile ?: return
        ptzStopJob?.cancel()
        ptzStopJob = viewModelScope.launch {
            isapi.ptzContinuous(profile, channelId, pan, tilt, zoom)
            delay(450L)
            isapi.ptzContinuous(profile, channelId, 0, 0, 0)
        }
    }

    fun buildLiveRtspUrl(channel: CameraChannel, subStream: Boolean): String {
        val profile = _uiState.value.activeProfile ?: return ""
        return HikvisionIsapiClient.buildLiveRtspUrl(profile, channel, subStream)
    }

    private fun loadChannelsFor(profile: NvrProfile) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingChannels = true,
                    channelError = null
                )
            }
            val channels = isapi.discoverChannels(profile)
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
