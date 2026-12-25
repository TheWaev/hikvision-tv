package app.hikviewtv.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
    val channels = state.channels
    val pageSize = layout.pageSize
    val totalPages = ((channels.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = state.gridPage.coerceIn(0, totalPages - 1)
    val pageStart = safePage * pageSize
    val visibleChannels = channels.drop(pageStart).take(pageSize)

    val firstTileFocus = remember { FocusRequester() }
    var showHintBar by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(6_000L)
        showHintBar = false
    }

    LaunchedEffect(visibleChannels.size, safePage, showControlsOverlay) {
        if (!showControlsOverlay && visibleChannels.isNotEmpty()) {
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
                        if (channels.isNotEmpty()) {
                            Text(
                                text = "${channels.size} cams",
                                color = TvPalette.TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                    }

                    // Grid & action controls
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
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

                        if (channels.isNotEmpty()) {
                            TvPillButton(
                                label = "PiP",
                                icon = Icons.Default.PictureInPictureAlt,
                                compact = true,
                                onClick = { onEnterPip(viewModel.currentSingleCameraIndex()) }
                            )
                        }
                        TvPillButton(
                            label = "Recordings",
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
            visible = showHintBar && channels.isNotEmpty(),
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
                    text = "OK: Full Screen   •   1–9: Jump to Camera   •   CH+/−: Next Page   •   Up: PiP & Controls",
                    color = TvPalette.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
                )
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
