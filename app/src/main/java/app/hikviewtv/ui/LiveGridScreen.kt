package app.hikviewtv.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.hikviewtv.nvr.AUTO_CYCLE_PRESETS_SECONDS
import app.hikviewtv.nvr.CameraChannel
import app.hikviewtv.nvr.GridLayout
import app.hikviewtv.nvr.MAX_AUTO_CYCLE_SECONDS
import app.hikviewtv.nvr.MIN_AUTO_CYCLE_SECONDS
import app.hikviewtv.nvr.NvrProfile
import app.hikviewtv.nvr.formatAutoCycleSeconds
import app.hikviewtv.player.StreamStatus
import app.hikviewtv.player.VlcVideoSurface
import kotlinx.coroutines.delay

@Composable
fun LiveGridScreen(
    state: HikViewUiState,
    viewModel: HikViewViewModel,
    showControlsOverlay: Boolean,
    onDismissControls: () -> Unit,
    onEnterPip: (Int) -> Unit
) {
    val profile = state.activeProfile
    val layout = state.activeGridLayout
    val allChannels = state.channels
    val channels = state.displayGridChannels
    val pageSize = layout.pageSize
    val totalPages = state.totalGridPages
    val safePage = state.gridPage.coerceIn(0, totalPages - 1)
    val pageStart = safePage * pageSize
    val visibleChannels = channels.drop(pageStart).take(pageSize)

    val autoCycleEnabled = state.activeAutoCycleEnabled
    val autoCycleIntervalSeconds = state.activeAutoCycleIntervalSeconds

    val firstTileFocus = remember { FocusRequester() }
    var showHintBar by remember { mutableStateOf(true) }
    var showCameraPicker by remember { mutableStateOf(false) }
    var showCycleDialog by remember { mutableStateOf(false) }
    var showNvrSwitcher by remember { mutableStateOf(false) }
    var isTopBarFocused by remember { mutableStateOf(false) }
    var hasGridTileFocus by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            isStarted = true
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                isStarted = false
            }
        }
    }

    val anyDialogOpen = showCameraPicker || showCycleDialog || showNvrSwitcher
    val autoCycleActive = isStarted &&
        totalPages > 1 &&
        autoCycleEnabled &&
        !anyDialogOpen &&
        channels.isNotEmpty()

    var secondsRemaining by remember(autoCycleIntervalSeconds) {
        mutableIntStateOf(autoCycleIntervalSeconds)
    }

    LaunchedEffect(autoCycleActive, safePage, autoCycleIntervalSeconds, state.autoCycleResetNonce) {
        secondsRemaining = autoCycleIntervalSeconds
        if (!autoCycleActive) return@LaunchedEffect
        while (secondsRemaining > 0) {
            delay(1_000L)
            secondsRemaining -= 1
        }
        viewModel.stepGridPage(1, manual = false)
    }

    LaunchedEffect(Unit) {
        delay(6_000L)
        showHintBar = false
    }

    LaunchedEffect(visibleChannels.size, showControlsOverlay, anyDialogOpen) {
        if (!showControlsOverlay && !anyDialogOpen && visibleChannels.isNotEmpty() && !isTopBarFocused) {
            delay(40L)
            runCatching { firstTileFocus.requestFocus() }
        }
    }

    LaunchedEffect(safePage) {
        if (!anyDialogOpen && !isTopBarFocused && visibleChannels.isNotEmpty()) {
            delay(60L)
            if (!isTopBarFocused && !hasGridTileFocus) {
                runCatching { firstTileFocus.requestFocus() }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvPalette.Bg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Crisp white Swiss top bar with Hikvision Lava Red brand accent line
            Surface(
                color = TvPalette.Surface,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isTopBarFocused = it.hasFocus }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(TvPalette.Accent)
                    )

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val isCompactWidth = maxWidth < 910.dp
                        val ultraTight = isCompactWidth && totalPages > 1

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (isCompactWidth) 10.dp else 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Brand + clickable NVR / Multi-NVR switcher (keeps readable width across 720p, 1080p, 4K)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusDot(
                                    color = if (state.isMultiNvrMode) TvPalette.Accent else TvPalette.LiveGreen,
                                    size = 8.dp
                                )
                                TvPillButton(
                                    label = state.activeHeaderTitle,
                                    icon = if (state.isMultiNvrMode) Icons.Default.Layers else null,
                                    trailingIcon = Icons.Default.KeyboardArrowDown,
                                    selected = state.isMultiNvrMode,
                                    compact = true,
                                    modifier = Modifier.weight(1f, fill = false),
                                    onClick = { showNvrSwitcher = true }
                                )
                                if (allChannels.isNotEmpty() && !ultraTight) {
                                    val countText = if (channels.size != allChannels.size) {
                                        "${channels.size}/${allChannels.size}"
                                    } else {
                                        "${channels.size} ch"
                                    }
                                    Surface(
                                        color = TvPalette.SurfaceHigh,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = countText,
                                            color = TvPalette.TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            // Controls strip
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(if (ultraTight) 3.dp else 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Segmented layout selector
                                Surface(
                                    color = TvPalette.SurfaceHigh,
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, TvPalette.Border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        GridLayout.entries.forEach { gridOption ->
                                            TvPillButton(
                                                label = gridOption.label,
                                                selected = layout == gridOption,
                                                compact = true,
                                                onClick = {
                                                    viewModel.setGridLayout(gridOption)
                                                    onDismissControls()
                                                }
                                            )
                                        }
                                    }
                                }

                                if (totalPages > 1) {
                                    TvPillButton(
                                        label = "",
                                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        compact = true,
                                        onClick = { viewModel.stepGridPage(-1, manual = true) }
                                    )
                                    TvPillButton(
                                        label = "${safePage + 1}/$totalPages",
                                        trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        compact = true,
                                        onClick = { viewModel.stepGridPage(1, manual = true) }
                                    )
                                    TvPillButton(
                                        label = if (autoCycleEnabled) "${secondsRemaining}s" else if (ultraTight) "" else "Cycle",
                                        icon = if (autoCycleEnabled) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        selected = autoCycleEnabled,
                                        compact = true,
                                        onClick = { viewModel.toggleAutoCycle() }
                                    )
                                    TvPillButton(
                                        label = formatAutoCycleSeconds(autoCycleIntervalSeconds),
                                        icon = if (ultraTight) null else Icons.Default.Timer,
                                        compact = true,
                                        onClick = { showCycleDialog = true }
                                    )
                                }

                                if (allChannels.size > 1) {
                                    TvPillButton(
                                        label = if (ultraTight) "" else "Cams",
                                        icon = Icons.Default.GridView,
                                        selected = state.hasCustomGridSelection,
                                        compact = true,
                                        onClick = { showCameraPicker = true }
                                    )
                                }
                                if (channels.isNotEmpty()) {
                                    TvPillButton(
                                        label = if (ultraTight) "" else "PiP",
                                        icon = Icons.Default.PictureInPictureAlt,
                                        compact = true,
                                        onClick = { onEnterPip(viewModel.currentSingleCameraIndex()) }
                                    )
                                }
                                TvPillButton(
                                    label = if (ultraTight) "" else "Clips",
                                    icon = Icons.Default.History,
                                    compact = true,
                                    onClick = { viewModel.openPlayback() }
                                )
                                TvPillButton(
                                    label = if (totalPages > 1 || isCompactWidth) "" else "Refresh",
                                    icon = Icons.Default.Refresh,
                                    compact = true,
                                    onClick = { viewModel.refreshLiveStreams() }
                                )
                                TvPillButton(
                                    label = if (ultraTight) "" else "NVR",
                                    icon = Icons.Default.Settings,
                                    compact = true,
                                    onClick = { viewModel.openSetup(profile) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = TvPalette.Border)
                }
            }

            if (!state.partialNvrWarning.isNullOrBlank()) {
                Surface(
                    color = Color(0xFFFFFBEB),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.partialNvrWarning,
                        color = TvPalette.WarningAmber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
            }

            // Camera Grid Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(6.dp)
                    .onFocusChanged { hasGridTileFocus = it.hasFocus }
            ) {
                when {
                    state.isLoadingChannels && channels.isEmpty() -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(color = TvPalette.Accent)
                            Text(
                                text = if (state.isMultiNvrMode) {
                                    "Connecting to ${state.configuredProfiles.size} NVRs..."
                                } else {
                                    "Connecting to ${profile?.host.orEmpty()}..."
                                },
                                color = TvPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    channels.isEmpty() -> {
                        Surface(
                            color = TvPalette.Surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, TvPalette.Border),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VideocamOff,
                                    contentDescription = null,
                                    tint = TvPalette.TextSecondary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = state.channelError ?: "No cameras available.",
                                    color = TvPalette.TextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TvPillButton(
                                        label = "Retry",
                                        icon = Icons.Default.Refresh,
                                        onClick = { viewModel.refreshLiveStreams() }
                                    )
                                    TvPillButton(
                                        label = "Open Setup",
                                        icon = Icons.Default.Settings,
                                        primary = true,
                                        onClick = { viewModel.openSetup(profile) }
                                    )
                                }
                            }
                        }
                    }
                    layout == GridLayout.SPOTLIGHT_1_PLUS_7 -> {
                        val heroChannel = visibleChannels.getOrNull(0)
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(3f)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (heroChannel != null) {
                                    CameraGridTile(
                                        channel = heroChannel,
                                        rtspUrl = viewModel.buildLiveRtspUrl(heroChannel, subStream = true),
                                        useTcp = viewModel.useTcpFor(heroChannel),
                                        reconnectKey = state.streamRefreshNonce,
                                        isMultiCamera = true,
                                        showNvrTag = state.isMultiNvrMode,
                                        startupDelayMs = 0L,
                                        focusActionLabel = "OK • Full Screen",
                                        modifier = Modifier
                                            .weight(3f)
                                            .fillMaxHeight()
                                            .onFocusChanged { focusState ->
                                                if (focusState.isFocused) {
                                                    viewModel.onGridChannelFocused(heroChannel)
                                                }
                                            }
                                            .focusRequester(firstTileFocus),
                                        onClick = { viewModel.openFullScreenForChannel(heroChannel) }
                                    )
                                } else {
                                    EmptyCameraSlot(
                                        modifier = Modifier
                                            .weight(3f)
                                            .fillMaxHeight()
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (slotIdx in 1..3) {
                                        val ch = visibleChannels.getOrNull(slotIdx)
                                        if (ch != null) {
                                            CameraGridTile(
                                                channel = ch,
                                                rtspUrl = viewModel.buildLiveRtspUrl(ch, subStream = true),
                                                useTcp = viewModel.useTcpFor(ch),
                                                reconnectKey = state.streamRefreshNonce,
                                                isMultiCamera = true,
                                                showNvrTag = state.isMultiNvrMode,
                                                compactTile = true,
                                                startupDelayMs = slotIdx * 280L,
                                                focusActionLabel = "OK • Make Main",
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                                    .onFocusChanged { focusState ->
                                                        if (focusState.isFocused) {
                                                            viewModel.onGridChannelFocused(ch)
                                                        }
                                                    },
                                                onClick = { viewModel.promoteToSpotlight(ch) }
                                            )
                                        } else {
                                            EmptyCameraSlot(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (slotIdx in 4..7) {
                                    val ch = visibleChannels.getOrNull(slotIdx)
                                    if (ch != null) {
                                        CameraGridTile(
                                            channel = ch,
                                            rtspUrl = viewModel.buildLiveRtspUrl(ch, subStream = true),
                                            useTcp = viewModel.useTcpFor(ch),
                                            reconnectKey = state.streamRefreshNonce,
                                            isMultiCamera = true,
                                            showNvrTag = state.isMultiNvrMode,
                                            compactTile = true,
                                            startupDelayMs = slotIdx * 280L,
                                            focusActionLabel = "OK • Make Main",
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .onFocusChanged { focusState ->
                                                    if (focusState.isFocused) {
                                                        viewModel.onGridChannelFocused(ch)
                                                    }
                                                },
                                            onClick = { viewModel.promoteToSpotlight(ch) }
                                        )
                                    } else {
                                        EmptyCameraSlot(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        val isMultiCamera = layout != GridLayout.SINGLE
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (row in 0 until layout.rows) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (col in 0 until layout.columns) {
                                        val slotIdx = row * layout.columns + col
                                        val channel = visibleChannels.getOrNull(slotIdx)
                                        val channelProfile = state.resolveProfileFor(channel)
                                        if (channel != null && channelProfile != null) {
                                            val useSubStream = isMultiCamera || channelProfile.preferSubStreamInFullScreen
                                            val rtspUrl = viewModel.buildLiveRtspUrl(channel, subStream = useSubStream)
                                            CameraGridTile(
                                                channel = channel,
                                                rtspUrl = rtspUrl,
                                                useTcp = channelProfile.useTcpTransport,
                                                reconnectKey = state.streamRefreshNonce,
                                                isMultiCamera = isMultiCamera,
                                                showNvrTag = state.isMultiNvrMode,
                                                startupDelayMs = if (isMultiCamera) slotIdx * 280L else 0L,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .onFocusChanged { focusState ->
                                                        if (focusState.isFocused) {
                                                            viewModel.onGridChannelFocused(channel)
                                                        }
                                                    }
                                                    .then(if (slotIdx == 0) Modifier.focusRequester(firstTileFocus) else Modifier),
                                                onClick = { viewModel.openFullScreenForChannel(channel) }
                                            )
                                        } else {
                                            EmptyCameraSlot(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Brief auto-hiding remote hint at the bottom
        AnimatedVisibility(
            visible = showHintBar && channels.isNotEmpty() && !anyDialogOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
        ) {
            Surface(
                color = TvPalette.VideoOverlayBg,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Text(
                    text = when {
                        layout == GridLayout.SPOTLIGHT_1_PLUS_7 ->
                            "OK on Main: Full Screen   •   OK on Small Cam: Make Main   •   Up: Switch NVR, Layout & Cams"
                        totalPages > 1 ->
                            "OK: Full Screen   •   1–9: Jump to Camera   •   CH+/−: Page   •   Up: Switch NVR, Auto-Cycle & Cams"
                        else ->
                            "OK: Full Screen   •   1–9: Jump to Camera   •   Up: Switch NVR, Cams & PiP"
                    },
                    color = TvPalette.VideoOverlayText,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }

        if (showCameraPicker && allChannels.isNotEmpty()) {
            GridCamerasPickerDialog(
                allChannels = allChannels,
                initialSelectedKeys = state.gridChannels.map { it.uniqueKey },
                isMultiNvrMode = state.isMultiNvrMode,
                onSave = { orderedKeys ->
                    viewModel.updateGridChannelsByKeys(orderedKeys)
                    showCameraPicker = false
                },
                onDismiss = { showCameraPicker = false }
            )
        }

        if (showCycleDialog && totalPages > 1) {
            AutoCycleDialog(
                layoutLabel = layout.label,
                cameraCount = channels.size,
                totalPages = totalPages,
                enabled = autoCycleEnabled,
                intervalSeconds = autoCycleIntervalSeconds,
                onSetEnabled = { viewModel.setAutoCycleEnabled(it) },
                onSetInterval = { viewModel.setAutoCycleIntervalSeconds(it) },
                onDismiss = { showCycleDialog = false }
            )
        }

        if (showNvrSwitcher) {
            NvrSwitcherDialog(
                profiles = state.configuredProfiles,
                activeProfileId = state.activeProfile?.id,
                isMultiNvrMode = state.isMultiNvrMode,
                onSelectMultiNvr = {
                    showNvrSwitcher = false
                    viewModel.openMultiNvrView()
                },
                onSelectProfile = { chosen ->
                    showNvrSwitcher = false
                    viewModel.switchProfile(chosen)
                },
                onAddNvr = {
                    showNvrSwitcher = false
                    viewModel.createNewProfile()
                },
                onDismiss = { showNvrSwitcher = false }
            )
        }
    }
}

@Composable
private fun EmptyCameraSlot(modifier: Modifier = Modifier) {
    Surface(
        color = TvPalette.SurfaceHigh,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, TvPalette.Border),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.VideocamOff,
                contentDescription = null,
                tint = TvPalette.TextSecondary.copy(alpha = 0.28f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun NvrSwitcherDialog(
    profiles: List<NvrProfile>,
    activeProfileId: String?,
    isMultiNvrMode: Boolean,
    onSelectMultiNvr: () -> Unit,
    onSelectProfile: (NvrProfile) -> Unit,
    onAddNvr: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    val canMulti = profiles.size >= 2

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        LaunchedEffect(Unit) {
            delay(60L)
            runCatching { firstFocus.requestFocus() }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = TvPalette.Surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, TvPalette.BorderStrong),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .widthIn(min = 520.dp, max = 660.dp)
                    .heightIn(max = 460.dp)
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(TvPalette.Accent)
                    )

                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Switch NVR / Multi-NVR View",
                                color = TvPalette.TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (canMulti) {
                                    "Watch cameras from all ${profiles.size} NVRs in one grid, or focus on a single NVR."
                                } else {
                                    "Add a second NVR to combine cameras from multiple NVRs in the same view."
                                },
                                color = TvPalette.TextSecondary,
                                fontSize = 13.sp
                            )
                        }

                        if (canMulti) {
                            TvPillButton(
                                label = "All NVRs (${profiles.size})  •  Combined Multi-NVR View",
                                icon = Icons.Default.Layers,
                                selected = isMultiNvrMode,
                                primary = !isMultiNvrMode,
                                alignStart = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(firstFocus),
                                onClick = onSelectMultiNvr
                            )
                        }

                        HorizontalDivider(thickness = 1.dp, color = TvPalette.Border)

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = profiles,
                                key = { _, p -> p.id }
                            ) { index, prof ->
                                val isCurrent = !isMultiNvrMode && prof.id == activeProfileId
                                TvPillButton(
                                    label = "${prof.name}   (${prof.host})",
                                    icon = if (isCurrent) Icons.Default.Check else Icons.Default.Router,
                                    selected = isCurrent,
                                    alignStart = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (!canMulti && index == 0) {
                                                Modifier.focusRequester(firstFocus)
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    onClick = { onSelectProfile(prof) }
                                )
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = TvPalette.Border)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvPillButton(
                                label = "Add Another NVR",
                                icon = Icons.Default.Add,
                                primary = !canMulti,
                                compact = true,
                                onClick = onAddNvr
                            )
                            TvPillButton(
                                label = "Close",
                                compact = true,
                                onClick = onDismiss
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GridCamerasPickerDialog(
    allChannels: List<CameraChannel>,
    initialSelectedKeys: List<String>,
    isMultiNvrMode: Boolean = false,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val byKey = remember(allChannels) { allChannels.associateBy { it.uniqueKey } }
    var selectedKeys by remember(allChannels, initialSelectedKeys) {
        mutableStateOf(
            initialSelectedKeys.filter { it in byKey }.ifEmpty { allChannels.map { it.uniqueKey } }
        )
    }
    val saveFocus = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        LaunchedEffect(Unit) {
            delay(60L)
            runCatching { saveFocus.requestFocus() }
        }

        val selectedChannels = selectedKeys.mapNotNull { byKey[it] }
        val hiddenChannels = allChannels.filter { it.uniqueKey !in selectedKeys }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = TvPalette.Surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, TvPalette.BorderStrong),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .widthIn(min = 560.dp, max = 760.dp)
                    .heightIn(max = 490.dp)
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(TvPalette.Accent)
                    )

                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isMultiNvrMode) "Multi-NVR Cameras & Order" else "Grid Cameras & Order",
                                color = TvPalette.TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isMultiNvrMode) {
                                    "Pick cameras from any NVR and use Up / Down to arrange your grid (${selectedChannels.size} of ${allChannels.size} shown)"
                                } else {
                                    "Click a camera to hide or add it, and use Up / Down to reorder (${selectedChannels.size} of ${allChannels.size} shown)"
                                },
                                color = TvPalette.TextSecondary,
                                fontSize = 13.sp
                            )
                        }

                        // Action bar right above the list so Save Grid is always one press away
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvPillButton(
                                label = "Save Grid",
                                icon = Icons.Default.Check,
                                primary = true,
                                compact = true,
                                modifier = Modifier.focusRequester(saveFocus),
                                onClick = { onSave(selectedKeys) }
                            )
                            TvPillButton(
                                label = "Show All (Reset)",
                                compact = true,
                                onClick = { selectedKeys = allChannels.map { it.uniqueKey } }
                            )
                            Spacer(Modifier.weight(1f))
                            TvPillButton(
                                label = "Cancel",
                                compact = true,
                                onClick = onDismiss
                            )
                        }

                        HorizontalDivider(thickness = 1.dp, color = TvPalette.Border)

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = selectedChannels,
                                key = { _, ch -> "sel_${ch.uniqueKey}" }
                            ) { index, ch ->
                                val isLastOverall = hiddenChannels.isEmpty() && index == selectedChannels.lastIndex
                                val wrapDownModifier = if (isLastOverall) {
                                    Modifier.focusProperties { down = saveFocus }
                                } else {
                                    Modifier
                                }
                                val rowLabel = if (isMultiNvrMode && ch.profileName.isNotBlank()) {
                                    "#${index + 1}   [${ch.profileName}]  ${ch.displayNumber}  ${ch.name}"
                                } else {
                                    "#${index + 1}   ${ch.displayNumber}  ${ch.name}"
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TvPillButton(
                                        label = rowLabel,
                                        icon = Icons.Default.Check,
                                        selected = true,
                                        compact = true,
                                        alignStart = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .then(wrapDownModifier),
                                        onClick = {
                                            if (selectedKeys.size > 1) {
                                                selectedKeys = selectedKeys.filterNot { it == ch.uniqueKey }
                                                runCatching { saveFocus.requestFocus() }
                                            }
                                        }
                                    )
                                    TvPillButton(
                                        label = "Up",
                                        icon = Icons.Default.ArrowUpward,
                                        compact = true,
                                        dimmed = index == 0,
                                        modifier = wrapDownModifier,
                                        onClick = {
                                            if (index > 0) {
                                                val copy = selectedKeys.toMutableList()
                                                val item = copy.removeAt(index)
                                                copy.add(index - 1, item)
                                                selectedKeys = copy
                                            }
                                        }
                                    )
                                    TvPillButton(
                                        label = "Down",
                                        icon = Icons.Default.ArrowDownward,
                                        compact = true,
                                        dimmed = index == selectedChannels.lastIndex,
                                        modifier = wrapDownModifier,
                                        onClick = {
                                            if (index < selectedChannels.lastIndex) {
                                                val copy = selectedKeys.toMutableList()
                                                val item = copy.removeAt(index)
                                                copy.add(index + 1, item)
                                                selectedKeys = copy
                                            }
                                        }
                                    )
                                }
                            }

                            if (hiddenChannels.isNotEmpty()) {
                                item(key = "hidden_header") {
                                    Text(
                                        text = "Hidden from Grid (click to add back)",
                                        color = TvPalette.TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 6.dp, start = 2.dp)
                                    )
                                }
                                itemsIndexed(
                                    items = hiddenChannels,
                                    key = { _, ch -> "hid_${ch.uniqueKey}" }
                                ) { index, ch ->
                                    val isLastOverall = index == hiddenChannels.lastIndex
                                    val addLabel = if (isMultiNvrMode && ch.profileName.isNotBlank()) {
                                        "Add   [${ch.profileName}]  ${ch.displayNumber}  ${ch.name}"
                                    } else {
                                        "Add   ${ch.displayNumber}  ${ch.name}"
                                    }
                                    TvPillButton(
                                        label = addLabel,
                                        icon = Icons.Default.Add,
                                        compact = true,
                                        alignStart = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (isLastOverall) {
                                                    Modifier.focusProperties { down = saveFocus }
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        onClick = {
                                            selectedKeys = selectedKeys + ch.uniqueKey
                                            runCatching { saveFocus.requestFocus() }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AutoCycleDialog(
    layoutLabel: String,
    cameraCount: Int,
    totalPages: Int,
    enabled: Boolean,
    intervalSeconds: Int,
    onSetEnabled: (Boolean) -> Unit,
    onSetInterval: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val toggleFocus = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        LaunchedEffect(Unit) {
            delay(60L)
            runCatching { toggleFocus.requestFocus() }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = TvPalette.Surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, TvPalette.BorderStrong),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .widthIn(min = 540.dp, max = 660.dp)
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(TvPalette.Accent)
                    )

                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Auto-Cycle $layoutLabel Pages",
                                color = TvPalette.TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Cycles automatically across all $totalPages pages ($cameraCount cameras). Pause anytime from the top bar or remote Play/Pause.",
                                color = TvPalette.TextSecondary,
                                fontSize = 13.sp
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvPillButton(
                                label = if (enabled) "Pause Auto-Cycle" else "Start Auto-Cycle",
                                icon = if (enabled) Icons.Default.Pause else Icons.Default.PlayArrow,
                                primary = !enabled,
                                selected = enabled,
                                modifier = Modifier.focusRequester(toggleFocus),
                                onClick = { onSetEnabled(!enabled) }
                            )
                            Surface(
                                color = TvPalette.SurfaceHigh,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, TvPalette.Border)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Timer,
                                        contentDescription = null,
                                        tint = TvPalette.Accent,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Text(
                                        text = "Show each page for ${formatAutoCycleSeconds(intervalSeconds)}",
                                        color = TvPalette.TextPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Adjust time (${formatAutoCycleSeconds(MIN_AUTO_CYCLE_SECONDS)} – ${formatAutoCycleSeconds(MAX_AUTO_CYCLE_SECONDS)})",
                                color = TvPalette.TextSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(-10, -5, -1, 1, 5, 10).forEach { delta ->
                                    val label = if (delta > 0) "+${delta}s" else "${delta}s"
                                    val atEdge = (delta < 0 && intervalSeconds <= MIN_AUTO_CYCLE_SECONDS) ||
                                        (delta > 0 && intervalSeconds >= MAX_AUTO_CYCLE_SECONDS)
                                    TvPillButton(
                                        label = label,
                                        compact = true,
                                        dimmed = atEdge,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onSetInterval(intervalSeconds + delta) }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Quick presets",
                                color = TvPalette.TextSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            AUTO_CYCLE_PRESETS_SECONDS.chunked(5).forEach { rowPresets ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowPresets.forEach { seconds ->
                                        TvPillButton(
                                            label = formatAutoCycleSeconds(seconds),
                                            selected = intervalSeconds == seconds,
                                            compact = true,
                                            modifier = Modifier.weight(1f),
                                            onClick = { onSetInterval(seconds) }
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TvPillButton(
                                label = "Done",
                                icon = Icons.Default.Check,
                                primary = true,
                                onClick = onDismiss
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraGridTile(
    channel: CameraChannel,
    rtspUrl: String,
    useTcp: Boolean,
    reconnectKey: Int,
    isMultiCamera: Boolean,
    showNvrTag: Boolean,
    startupDelayMs: Long,
    modifier: Modifier = Modifier,
    compactTile: Boolean = false,
    focusActionLabel: String = "OK • Full Screen",
    onClick: () -> Unit
) {
    var status by remember(rtspUrl, reconnectKey) { mutableStateOf(StreamStatus.CONNECTING) }
    var errorDetail by remember(rtspUrl, reconnectKey) { mutableStateOf<String?>(null) }

    TvFocusableCard(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 8.dp,
        focusScale = 1.0f,
        containerColor = TvPalette.VideoCanvas,
        focusedContainerColor = TvPalette.VideoCanvas
    ) { focused ->
        Box(modifier = Modifier.fillMaxSize()) {
            VlcVideoSurface(
                rtspUrl = rtspUrl,
                modifier = Modifier.fillMaxSize(),
                useTcp = useTcp,
                muted = true,
                dropAudioTrack = isMultiCamera,
                isLiveStream = true,
                useTextureView = true,
                enableHardwareDecoding = !isMultiCamera,
                startupDelayMs = startupDelayMs,
                reconnectKey = reconnectKey,
                onStatusChanged = { status = it },
                onErrorDetail = { errorDetail = it }
            )

            // Connecting / reconnecting veil (high-contrast white text over dark scrim)
            if (status != StreamStatus.PLAYING) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(TvPalette.VideoOverlayBg),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        if (status == StreamStatus.ERROR) {
                            Icon(
                                imageVector = Icons.Default.VideocamOff,
                                contentDescription = null,
                                tint = TvPalette.Accent,
                                modifier = Modifier.size(26.dp)
                            )
                        } else {
                            CircularProgressIndicator(
                                color = if (status == StreamStatus.RECONNECTING) TvPalette.WarningAmber else TvPalette.Accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = when (status) {
                                StreamStatus.CONNECTING -> "Connecting..."
                                StreamStatus.RECONNECTING -> "Reconnecting..."
                                StreamStatus.ERROR -> "Stream unavailable"
                                StreamStatus.PLAYING -> ""
                            },
                            color = TvPalette.VideoOverlayText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (!errorDetail.isNullOrBlank() && status != StreamStatus.CONNECTING) {
                            Text(
                                text = errorDetail.orEmpty(),
                                color = TvPalette.VideoOverlaySecondary,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Camera label pill (top-left, crisp over video)
            Surface(
                color = if (focused) TvPalette.Accent else TvPalette.VideoOverlayBg,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(if (compactTile) 6.dp else 9.dp)
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = if (compactTile) 7.dp else 9.dp,
                        vertical = if (compactTile) 3.dp else 4.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compactTile) 5.dp else 6.dp)
                ) {
                    StatusDot(
                        color = when {
                            focused -> Color.White
                            status == StreamStatus.PLAYING -> TvPalette.VideoLiveGreen
                            status == StreamStatus.CONNECTING || status == StreamStatus.RECONNECTING -> TvPalette.WarningAmber
                            else -> TvPalette.Accent
                        },
                        size = if (compactTile) 6.dp else 7.dp
                    )
                    val titleText = if (showNvrTag && channel.profileName.isNotBlank()) {
                        "${channel.profileName} · ${channel.displayNumber} ${channel.name}"
                    } else {
                        "${channel.displayNumber}  ${channel.name}"
                    }
                    Text(
                        text = titleText,
                        color = TvPalette.VideoOverlayText,
                        fontSize = if (compactTile) 11.5.sp else 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isMultiCamera && !compactTile) {
                        Text(
                            text = "LQ",
                            color = if (focused) Color.White.copy(alpha = 0.85f) else TvPalette.VideoOverlaySecondary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Focused prompt badge (bottom-right, unmistakable Hikvision Red pill)
            if (focused) {
                Surface(
                    color = TvPalette.Accent,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (compactTile) 6.dp else 9.dp)
                ) {
                    Text(
                        text = focusActionLabel,
                        color = TvPalette.OnAccent,
                        fontSize = if (compactTile) 10.5.sp else 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(
                            horizontal = if (compactTile) 7.dp else 9.dp,
                            vertical = if (compactTile) 3.dp else 4.dp
                        )
                    )
                }
            }
        }
    }
}
