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
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hikviewtv.nvr.CameraChannel
import app.hikviewtv.nvr.GridLayout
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
    val channels = state.gridChannels
    val pageSize = layout.pageSize
    val totalPages = ((channels.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = state.gridPage.coerceIn(0, totalPages - 1)
    val pageStart = safePage * pageSize
    val visibleChannels = channels.drop(pageStart).take(pageSize)

    val firstTileFocus = remember { FocusRequester() }
    var showHintBar by remember { mutableStateOf(true) }
    var showCameraPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(6_000L)
        showHintBar = false
    }

    LaunchedEffect(visibleChannels.size, safePage, showControlsOverlay, showCameraPicker) {
        if (!showControlsOverlay && !showCameraPicker && visibleChannels.isNotEmpty()) {
            runCatching { firstTileFocus.requestFocus() }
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
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Brand + NVR info (shrinks gracefully so right-side buttons never clip)
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusDot(color = TvPalette.LiveGreen, size = 9.dp)
                        Text(
                            text = profile?.name ?: "HikView TV",
                            color = TvPalette.TextPrimary,
                            fontSize = 16.sp,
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
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                    }

                    // Grid & action controls
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                                label = "${safePage + 1}/$totalPages",
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                compact = true,
                                onClick = { viewModel.stepGridPage(-1) }
                            )
                            TvPillButton(
                                label = "Next",
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                compact = true,
                                onClick = { viewModel.stepGridPage(1) }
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
                            label = "Refresh",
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
                                                            viewModel.onGridTileFocused(globalIndex)
                                                        }
                                                    }
                                                    .then(if (slotIdx == 0) Modifier.focusRequester(firstTileFocus) else Modifier),
                                                onClick = { viewModel.openFullScreen(globalIndex) }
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
            visible = showHintBar && channels.isNotEmpty() && !showCameraPicker,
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
                    text = "OK: Full Screen   •   1–9: Jump to Camera   •   CH+/−: Next Page   •   Up: Cams, PiP & Controls",
                    color = TvPalette.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
                )
            }
        }

        if (showCameraPicker && allChannels.isNotEmpty()) {
            GridCamerasPickerOverlay(
                allChannels = allChannels,
                initialSelectedIds = channels.map { it.id },
                onSave = { orderedIds ->
                    viewModel.updateGridChannels(orderedIds)
                    showCameraPicker = false
                },
                onDismiss = { showCameraPicker = false }
            )
        }
    }
}

@Composable
private fun GridCamerasPickerOverlay(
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

    LaunchedEffect(Unit) {
        runCatching { saveFocus.requestFocus() }
    }

    val selectedChannels = selectedIds.mapNotNull { byId[it] }
    val hiddenChannels = allChannels.filter { it.id !in selectedIds }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.Back || event.key == Key.Escape)
                ) {
                    onDismiss()
                    true
                } else {
                    false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = TvPalette.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.5.dp, TvPalette.Accent.copy(alpha = 0.6f)),
            modifier = Modifier
                .widthIn(min = 560.dp, max = 720.dp)
                .heightIn(max = 560.dp)
                .padding(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Grid Cameras & Order",
                            color = TvPalette.TextPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pick which cameras appear in the grid and use ↑ / ↓ to reorder slots (${selectedChannels.size} of ${allChannels.size} shown)",
                            color = TvPalette.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = selectedChannels,
                        key = { _, ch -> "sel_${ch.id}" }
                    ) { index, ch ->
                        Surface(
                            color = TvPalette.SurfaceHigh,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TvPalette.Accent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TvPillButton(
                                    label = "#${index + 1}  ${ch.displayNumber} ${ch.name}",
                                    icon = Icons.Default.Check,
                                    selected = true,
                                    compact = true,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (selectedIds.size > 1) {
                                            selectedIds = selectedIds.filterNot { it == ch.id }
                                        }
                                    }
                                )
                                TvPillButton(
                                    label = "Up",
                                    icon = Icons.Default.ArrowUpward,
                                    compact = true,
                                    enabled = index > 0,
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
                                    enabled = index < selectedChannels.lastIndex,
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
                        ) { _, ch ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TvPillButton(
                                    label = "Add  ${ch.displayNumber} ${ch.name}",
                                    icon = Icons.Default.Add,
                                    compact = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        selectedIds = selectedIds + ch.id
                                    }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvPillButton(
                        label = "Save Grid",
                        icon = Icons.Default.Check,
                        primary = true,
                        modifier = Modifier.focusRequester(saveFocus),
                        onClick = { onSave(selectedIds) }
                    )
                    TvPillButton(
                        label = "Show All (Reset)",
                        onClick = { selectedIds = allChannels.map { it.id } }
                    )
                    Spacer(Modifier.weight(1f))
                    TvPillButton(
                        label = "Cancel",
                        onClick = onDismiss
                    )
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
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    StatusDot(
                        color = when (status) {
                            StreamStatus.PLAYING -> TvPalette.LiveGreen
                            StreamStatus.CONNECTING, StreamStatus.RECONNECTING -> TvPalette.WarningAmber
                            StreamStatus.ERROR -> TvPalette.DangerRed
                        },
                        size = 8.dp
                    )
                    Text(
                        text = "${channel.displayNumber}  ${channel.name}",
                        color = if (focused) TvPalette.Accent else TvPalette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isMultiCamera) {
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
                        .padding(10.dp)
                ) {
                    Text(
                        text = "OK • Full Screen",
                        color = TvPalette.AccentDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
