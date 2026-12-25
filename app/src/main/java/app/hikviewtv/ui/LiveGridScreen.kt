package app.hikviewtv.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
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
import app.hikviewtv.nvr.DEFAULT_AUTO_CYCLE_SECONDS
import app.hikviewtv.nvr.GridLayout
import app.hikviewtv.nvr.MAX_AUTO_CYCLE_SECONDS
import app.hikviewtv.nvr.MIN_AUTO_CYCLE_SECONDS
import app.hikviewtv.nvr.clampAutoCycleSeconds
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
    val layout = profile?.gridLayout ?: GridLayout.GRID_2X2
    val allChannels = state.channels
    val channels = state.displayGridChannels
    val pageSize = layout.pageSize
    val totalPages = state.totalGridPages
    val safePage = state.gridPage.coerceIn(0, totalPages - 1)
    val pageStart = safePage * pageSize
    val visibleChannels = channels.drop(pageStart).take(pageSize)

    val autoCycleEnabled = profile?.autoCycleEnabled == true
    val autoCycleIntervalSeconds = clampAutoCycleSeconds(
        profile?.autoCycleIntervalSeconds ?: DEFAULT_AUTO_CYCLE_SECONDS
    )

    val firstTileFocus = remember { FocusRequester() }
    var showHintBar by remember { mutableStateOf(true) }
    var showCameraPicker by remember { mutableStateOf(false) }
    var showCycleDialog by remember { mutableStateOf(false) }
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

    val anyDialogOpen = showCameraPicker || showCycleDialog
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

    // Request focus on the first camera tile when the grid opens or a dialog closes,
    // without yanking focus away if the user is navigating the top bar during auto-cycling.
    LaunchedEffect(visibleChannels.size, showControlsOverlay, anyDialogOpen) {
        if (!showControlsOverlay && !anyDialogOpen && visibleChannels.isNotEmpty() && !isTopBarFocused) {
            delay(40L)
            runCatching { firstTileFocus.requestFocus() }
        }
    }

    // If auto-cycling switches to a shorter final page (e.g. 3 cams on page 2) while tile #4 had focus,
    // gently move focus to tile #1 instead of leaving focus nowhere.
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
            .background(Color.Black)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact top bar (always accessible via D-pad Up or Menu button)
            Surface(
                color = TvPalette.Bg.copy(alpha = 0.94f),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isTopBarFocused = it.hasFocus }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Brand + NVR info (shrinks gracefully so right-side buttons never clip)
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        StatusDot(color = TvPalette.LiveGreen, size = 9.dp)
                        Text(
                            text = profile?.name ?: "HikView TV",
                            color = TvPalette.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (allChannels.isNotEmpty()) {
                            val countText = if (channels.size != allChannels.size) {
                                "${channels.size}/${allChannels.size}"
                            } else {
                                "${channels.size} cams"
                            }
                            Text(
                                text = countText,
                                color = TvPalette.TextSecondary,
                                fontSize = 12.5.sp,
                                maxLines = 1
                            )
                        }
                    }

                    // Grid & action controls
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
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

                        if (totalPages > 1) {
                            Spacer(Modifier.width(2.dp))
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
                                label = if (autoCycleEnabled) "${secondsRemaining}s" else "Cycle",
                                icon = if (autoCycleEnabled) Icons.Default.Pause else Icons.Default.PlayArrow,
                                selected = autoCycleEnabled,
                                compact = true,
                                onClick = { viewModel.toggleAutoCycle() }
                            )
                            TvPillButton(
                                label = formatAutoCycleSeconds(autoCycleIntervalSeconds),
                                icon = Icons.Default.Timer,
                                compact = true,
                                onClick = { showCycleDialog = true }
                            )
                        }

                        Spacer(Modifier.width(2.dp))

                        if (allChannels.size > 1) {
                            TvPillButton(
                                label = "Cams",
                                icon = Icons.Default.GridView,
                                selected = !profile?.gridChannelIds.isNullOrEmpty(),
                                compact = true,
                                onClick = { showCameraPicker = true }
                            )
                        }
                        if (channels.isNotEmpty()) {
                            TvPillButton(
                                label = "PiP",
                                icon = Icons.Default.PictureInPictureAlt,
                                compact = true,
                                onClick = { onEnterPip(viewModel.currentSingleCameraIndex()) }
                            )
                        }
                        TvPillButton(
                            label = "Clips",
                            icon = Icons.Default.History,
                            compact = true,
                            onClick = { viewModel.openPlayback() }
                        )
                        TvPillButton(
                            label = if (totalPages > 1) "" else "Refresh",
                            icon = Icons.Default.Refresh,
                            compact = true,
                            onClick = { viewModel.refreshLiveStreams() }
                        )
                        TvPillButton(
                            label = "NVR",
                            icon = Icons.Default.Settings,
                            compact = true,
                            onClick = { viewModel.openSetup(profile) }
                        )
                    }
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
                                text = "Connecting to ${profile?.host.orEmpty()}...",
                                color = TvPalette.TextPrimary,
                                fontSize = 18.sp
                            )
                        }
                    }
                    channels.isEmpty() -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideocamOff,
                                contentDescription = null,
                                tint = TvPalette.TextSecondary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = state.channelError ?: "No cameras available.",
                                color = TvPalette.TextPrimary,
                                fontSize = 18.sp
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
                    layout == GridLayout.SPOTLIGHT_1_PLUS_7 && profile != null -> {
                        val heroChannel = visibleChannels.getOrNull(0)
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Top 3/4: Large main camera (3/4 width) + 3 stacked small cameras (1/4 width)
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
                                        useTcp = profile.useTcpTransport,
                                        reconnectKey = state.streamRefreshNonce,
                                        isMultiCamera = true,
                                        startupDelayMs = 0L,
                                        focusActionLabel = "OK • Full Screen",
                                        modifier = Modifier
                                            .weight(3f)
                                            .fillMaxHeight()
                                            .onFocusChanged { focusState ->
                                                if (focusState.isFocused) {
                                                    viewModel.onGridChannelFocused(heroChannel.id)
                                                }
                                            }
                                            .focusRequester(firstTileFocus),
                                        onClick = { viewModel.openFullScreenForChannel(heroChannel.id) }
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .weight(3f)
                                            .fillMaxHeight()
                                            .background(TvPalette.Bg.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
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
                                                useTcp = profile.useTcpTransport,
                                                reconnectKey = state.streamRefreshNonce,
                                                isMultiCamera = true,
                                                compactTile = true,
                                                startupDelayMs = slotIdx * 280L,
                                                focusActionLabel = "OK • Make Main",
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                                    .onFocusChanged { focusState ->
                                                        if (focusState.isFocused) {
                                                            viewModel.onGridChannelFocused(ch.id)
                                                        }
                                                    },
                                                onClick = { viewModel.promoteToSpotlight(ch.id) }
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                                    .background(TvPalette.Bg.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                            )
                                        }
                                    }
                                }
                            }

                            // Bottom 1/4: 4 small cameras across the bottom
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
                                            useTcp = profile.useTcpTransport,
                                            reconnectKey = state.streamRefreshNonce,
                                            isMultiCamera = true,
                                            compactTile = true,
                                            startupDelayMs = slotIdx * 280L,
                                            focusActionLabel = "OK • Make Main",
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .onFocusChanged { focusState ->
                                                    if (focusState.isFocused) {
                                                        viewModel.onGridChannelFocused(ch.id)
                                                    }
                                                },
                                            onClick = { viewModel.promoteToSpotlight(ch.id) }
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .background(TvPalette.Bg.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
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
                                        val globalIndex = pageStart + slotIdx
                                        if (channel != null && profile != null) {
                                            val useSubStream = isMultiCamera || profile.preferSubStreamInFullScreen
                                            val rtspUrl = viewModel.buildLiveRtspUrl(channel, subStream = useSubStream)
                                            CameraGridTile(
                                                channel = channel,
                                                rtspUrl = rtspUrl,
                                                useTcp = profile.useTcpTransport,
                                                reconnectKey = state.streamRefreshNonce,
                                                isMultiCamera = isMultiCamera,
                                                startupDelayMs = if (isMultiCamera) slotIdx * 280L else 0L,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .onFocusChanged { focusState ->
                                                        if (focusState.isFocused) {
                                                            viewModel.onGridChannelFocused(channel.id)
                                                        }
                                                    }
                                                    .then(if (slotIdx == 0) Modifier.focusRequester(firstTileFocus) else Modifier),
                                                onClick = { viewModel.openFullScreenForChannel(channel.id) }
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .background(TvPalette.Bg.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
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
                .padding(bottom = 16.dp)
        ) {
            Surface(
                color = TvPalette.Bg.copy(alpha = 0.85f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(
                    text = when {
                        layout == GridLayout.SPOTLIGHT_1_PLUS_7 ->
                            "OK on Main: Full Screen   •   OK on Small Cam: Make Main   •   Up: Layout, Cams & PiP"
                        totalPages > 1 ->
                            "OK: Full Screen   •   1–9: Jump to Camera   •   CH+/−: Page   •   Up: Auto-Cycle, Cams & PiP"
                        else ->
                            "OK: Full Screen   •   1–9: Jump to Camera   •   Up: Cams, PiP & Controls"
                    },
                    color = TvPalette.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
                )
            }
        }

        if (showCameraPicker && allChannels.isNotEmpty()) {
            GridCamerasPickerDialog(
                allChannels = allChannels,
                initialSelectedIds = state.gridChannels.map { it.id },
                onSave = { orderedIds ->
                    viewModel.updateGridChannels(orderedIds)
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
    }
}

@Composable
private fun GridCamerasPickerDialog(
    allChannels: List<CameraChannel>,
    initialSelectedIds: List<Int>,
    onSave: (List<Int>) -> Unit,
    onDismiss: () -> Unit
) {
    val byId = remember(allChannels) { allChannels.associateBy { it.id } }
    var selectedIds by remember(allChannels, initialSelectedIds) {
        mutableStateOf(
            initialSelectedIds.filter { it in byId }.ifEmpty { allChannels.map { it.id } }
        )
    }
    val saveFocus = remember { FocusRequester() }

    // Use a real Dialog window so Android TV D-pad focus is completely trapped inside the editor
    // and can never escape into the camera grid behind it.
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

        val selectedChannels = selectedIds.mapNotNull { byId[it] }
        val hiddenChannels = allChannels.filter { it.id !in selectedIds }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.84f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = TvPalette.Surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, TvPalette.Accent.copy(alpha = 0.65f)),
                modifier = Modifier
                    .widthIn(min = 580.dp, max = 760.dp)
                    .heightIn(max = 500.dp)
                    .padding(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Grid Cameras & Order",
                            color = TvPalette.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Select cameras for the grid and use Up / Down to reorder (${selectedChannels.size} of ${allChannels.size} shown)",
                            color = TvPalette.TextSecondary,
                            fontSize = 13.sp
                        )
                    }

                    // Keep Save / Reset / Cancel right above the list so Save Grid is always one press away
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvPillButton(
                            label = "Save Grid",
                            icon = Icons.Default.Check,
                            primary = true,
                            compact = true,
                            modifier = Modifier.focusRequester(saveFocus),
                            onClick = { onSave(selectedIds) }
                        )
                        TvPillButton(
                            label = "Show All (Reset)",
                            compact = true,
                            onClick = { selectedIds = allChannels.map { it.id } }
                        )
                        Spacer(Modifier.weight(1f))
                        TvPillButton(
                            label = "Cancel",
                            compact = true,
                            onClick = onDismiss
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(
                            items = selectedChannels,
                            key = { _, ch -> "sel_${ch.id}" }
                        ) { index, ch ->
                            val isLastOverall = hiddenChannels.isEmpty() && index == selectedChannels.lastIndex
                            val wrapDownModifier = if (isLastOverall) {
                                Modifier.focusProperties { down = saveFocus }
                            } else {
                                Modifier
                            }
                            Surface(
                                color = TvPalette.SurfaceHigh,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, TvPalette.Accent.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TvPillButton(
                                        label = "#${index + 1}  ${ch.displayNumber} ${ch.name}",
                                        icon = Icons.Default.Check,
                                        selected = true,
                                        compact = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .then(wrapDownModifier),
                                        onClick = {
                                            if (selectedIds.size > 1) {
                                                selectedIds = selectedIds.filterNot { it == ch.id }
                                                runCatching { saveFocus.requestFocus() }
                                            }
                                        }
                                    )
                                    // Keep Up/Down focusable (dimmed at edges) so moving an item to slot #1
                                    // or the last slot never disables the button and drops D-pad focus.
                                    TvPillButton(
                                        label = "Up",
                                        icon = Icons.Default.ArrowUpward,
                                        compact = true,
                                        dimmed = index == 0,
                                        modifier = wrapDownModifier,
                                        onClick = {
                                            if (index > 0) {
                                                val copy = selectedIds.toMutableList()
                                                val item = copy.removeAt(index)
                                                copy.add(index - 1, item)
                                                selectedIds = copy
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
                                                val copy = selectedIds.toMutableList()
                                                val item = copy.removeAt(index)
                                                copy.add(index + 1, item)
                                                selectedIds = copy
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        if (hiddenChannels.isNotEmpty()) {
                            item(key = "hidden_header") {
                                Text(
                                    text = "Hidden from Grid (click to add back)",
                                    color = TvPalette.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                                )
                            }
                            itemsIndexed(
                                items = hiddenChannels,
                                key = { _, ch -> "hid_${ch.id}" }
                            ) { index, ch ->
                                val isLastOverall = index == hiddenChannels.lastIndex
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TvPillButton(
                                        label = "Add  ${ch.displayNumber} ${ch.name}",
                                        icon = Icons.Default.Add,
                                        compact = true,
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
                                            selectedIds = selectedIds + ch.id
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
private fun AutoCycleDialog(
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
                .background(Color.Black.copy(alpha = 0.84f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = TvPalette.Surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, TvPalette.Accent.copy(alpha = 0.65f)),
                modifier = Modifier
                    .widthIn(min = 560.dp, max = 680.dp)
                    .padding(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Auto-Cycle $layoutLabel Pages",
                            color = TvPalette.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Cycles automatically across all $totalPages pages ($cameraCount cameras). You can pause anytime from the top bar or remote Play/Pause.",
                            color = TvPalette.TextSecondary,
                            fontSize = 13.sp
                        )
                    }

                    // Status toggle + current duration
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TvPalette.Border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = TvPalette.Accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Show each page for ${formatAutoCycleSeconds(intervalSeconds)}",
                                    color = TvPalette.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Fine-tune steppers
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Adjust time (${formatAutoCycleSeconds(MIN_AUTO_CYCLE_SECONDS)} – ${formatAutoCycleSeconds(MAX_AUTO_CYCLE_SECONDS)})",
                            color = TvPalette.TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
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

                    // Quick presets in two clean rows of 5
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Quick presets",
                            color = TvPalette.TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        AUTO_CYCLE_PRESETS_SECONDS.chunked(5).forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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

@Composable
private fun CameraGridTile(
    channel: CameraChannel,
    rtspUrl: String,
    useTcp: Boolean,
    reconnectKey: Int,
    isMultiCamera: Boolean,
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
        // Avoid scale transforms on live video surfaces on Android TV 14
        focusScale = 1.0f,
        containerColor = Color.Black
    ) { focused ->
        Box(modifier = Modifier.fillMaxSize()) {
            VlcVideoSurface(
                rtspUrl = rtspUrl,
                modifier = Modifier.fillMaxSize(),
                useTcp = useTcp,
                muted = true,
                dropAudioTrack = isMultiCamera,
                isLiveStream = true,
                // Always use TextureView inside Compose so switching between 1x1, grid, and full screen
                // never mixes SurfaceView hole-punching with TextureView compositing.
                useTextureView = true,
                enableHardwareDecoding = !isMultiCamera,
                startupDelayMs = startupDelayMs,
                reconnectKey = reconnectKey,
                onStatusChanged = { status = it },
                onErrorDetail = { errorDetail = it }
            )

            // Connecting / reconnecting veil
            if (status != StreamStatus.PLAYING) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(TvPalette.Bg.copy(alpha = 0.65f)),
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
                                tint = TvPalette.DangerRed,
                                modifier = Modifier.size(26.dp)
                            )
                        } else {
                            CircularProgressIndicator(
                                color = if (status == StreamStatus.RECONNECTING) TvPalette.WarningAmber else TvPalette.Accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = when (status) {
                                StreamStatus.CONNECTING -> "Connecting..."
                                StreamStatus.RECONNECTING -> "Reconnecting..."
                                StreamStatus.ERROR -> "Stream unavailable"
                                StreamStatus.PLAYING -> ""
                            },
                            color = TvPalette.TextPrimary,
                            fontSize = 13.sp
                        )
                        if (!errorDetail.isNullOrBlank() && status != StreamStatus.CONNECTING) {
                            Text(
                                text = errorDetail.orEmpty(),
                                color = TvPalette.TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Camera label pill (top-left)
            Surface(
                color = Color.Black.copy(alpha = if (focused) 0.85f else 0.65f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(if (compactTile) 6.dp else 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = if (compactTile) 7.dp else 10.dp,
                        vertical = if (compactTile) 3.dp else 5.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compactTile) 5.dp else 7.dp)
                ) {
                    StatusDot(
                        color = when (status) {
                            StreamStatus.PLAYING -> TvPalette.LiveGreen
                            StreamStatus.CONNECTING, StreamStatus.RECONNECTING -> TvPalette.WarningAmber
                            StreamStatus.ERROR -> TvPalette.DangerRed
                        },
                        size = if (compactTile) 6.dp else 8.dp
                    )
                    Text(
                        text = "${channel.displayNumber}  ${channel.name}",
                        color = if (focused) TvPalette.Accent else TvPalette.TextPrimary,
                        fontSize = if (compactTile) 11.5.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isMultiCamera && !compactTile) {
                        Text(
                            text = "LQ",
                            color = TvPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Focused prompt badge (bottom-right)
            if (focused) {
                Surface(
                    color = TvPalette.Accent,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (compactTile) 6.dp else 10.dp)
                ) {
                    Text(
                        text = focusActionLabel,
                        color = TvPalette.AccentDark,
                        fontSize = if (compactTile) 10.5.sp else 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(
                            horizontal = if (compactTile) 7.dp else 10.dp,
                            vertical = if (compactTile) 3.dp else 4.dp
                        )
                    )
                }
            }
        }
    }
}
