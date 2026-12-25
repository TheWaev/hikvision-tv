package app.hikviewtv.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ControlCamera
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sd
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hikviewtv.player.StreamStatus
import app.hikviewtv.player.VlcVideoSurface
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun FullScreenCameraScreen(
    state: HikViewUiState,
    channelIndex: Int,
    viewModel: HikViewViewModel,
    onEnterPip: (Int) -> Unit
) {
    val profile = state.activeProfile ?: return
    val visibleChannels = state.gridChannels
    val channel = visibleChannels.getOrNull(channelIndex) ?: return

    var useSubStream by remember(channel.id) { mutableStateOf(profile.preferSubStreamInFullScreen) }
    var showHud by remember { mutableStateOf(true) }
    var ptzMode by remember(channel.id) { mutableStateOf(false) }
    var hudPing by remember { mutableIntStateOf(0) }
    var localRefresh by remember { mutableIntStateOf(0) }
    var status by remember(channel.id, useSubStream, localRefresh) { mutableStateOf(StreamStatus.CONNECTING) }
    var errorDetail by remember(channel.id, useSubStream, localRefresh) { mutableStateOf<String?>(null) }
    var clockText by remember { mutableStateOf(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))) }

    val canvasFocus = remember { FocusRequester() }
    val firstHudButtonFocus = remember { FocusRequester() }

    val rtspUrl = remember(profile, channel, useSubStream) {
        viewModel.buildLiveRtspUrl(channel, subStream = useSubStream)
    }

    LaunchedEffect(Unit) {
        while (true) {
            clockText = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
            delay(1_000L)
        }
    }

    // Auto-hide HUD after 5.5 seconds when not in PTZ mode
    LaunchedEffect(showHud, hudPing, ptzMode) {
        if (showHud && !ptzMode) {
            delay(5_500L)
            showHud = false
        }
    }

    LaunchedEffect(showHud) {
        if (showHud) {
            runCatching { firstHudButtonFocus.requestFocus() }
        } else {
            runCatching { canvasFocus.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    ptzMode -> {
                        when (event.key) {
                            Key.DirectionUp -> {
                                viewModel.sendPtzPulse(channel.id, 0, 50, 0); true
                            }
                            Key.DirectionDown -> {
                                viewModel.sendPtzPulse(channel.id, 0, -50, 0); true
                            }
                            Key.DirectionLeft -> {
                                viewModel.sendPtzPulse(channel.id, -50, 0, 0); true
                            }
                            Key.DirectionRight -> {
                                viewModel.sendPtzPulse(channel.id, 50, 0, 0); true
                            }
                            Key.ChannelUp, Key.PageUp -> {
                                viewModel.sendPtzPulse(channel.id, 0, 0, 50); true
                            }
                            Key.ChannelDown, Key.PageDown -> {
                                viewModel.sendPtzPulse(channel.id, 0, 0, -50); true
                            }
                            Key.Back, Key.Escape -> {
                                ptzMode = false; true
                            }
                            else -> false
                        }
                    }
                    !showHud -> {
                        when (event.key) {
                            Key.DirectionLeft, Key.ChannelDown -> {
                                viewModel.stepFullScreenChannel(-1); true
                            }
                            Key.DirectionRight, Key.ChannelUp -> {
                                viewModel.stepFullScreenChannel(1); true
                            }
                            Key.DirectionCenter, Key.Enter, Key.DirectionUp, Key.DirectionDown, Key.Menu -> {
                                showHud = true
                                hudPing++
                                true
                            }
                            Key.Back, Key.Escape -> {
                                viewModel.openLiveGrid(); true
                            }
                            else -> false
                        }
                    }
                    else -> {
                        hudPing++
                        when (event.key) {
                            Key.Back, Key.Escape -> {
                                showHud = false; true
                            }
                            Key.ChannelDown -> {
                                viewModel.stepFullScreenChannel(-1); true
                            }
                            Key.ChannelUp -> {
                                viewModel.stepFullScreenChannel(1); true
                            }
                            else -> false
                        }
                    }
                }
            }
    ) {
        // Full-screen video canvas
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(canvasFocus)
                .focusable()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    showHud = !showHud
                    hudPing++
                }
        ) {
            VlcVideoSurface(
                rtspUrl = rtspUrl,
                modifier = Modifier.fillMaxSize(),
                useTcp = profile.useTcpTransport,
                muted = state.liveMuted,
                dropAudioTrack = false,
                isLiveStream = true,
                // Keep TextureView consistent with LiveGridScreen so returning to the grid never leaves black tiles
                useTextureView = true,
                enableHardwareDecoding = true,
                reconnectKey = state.streamRefreshNonce + localRefresh,
                onStatusChanged = { status = it },
                onErrorDetail = { errorDetail = it }
            )
        }

        // Loading / reconnecting indicator
        if (status != StreamStatus.PLAYING) {
            Surface(
                color = TvPalette.Bg.copy(alpha = 0.85f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        color = if (status == StreamStatus.ERROR) TvPalette.DangerRed else TvPalette.Accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = when (status) {
                                StreamStatus.RECONNECTING -> "Reconnecting to ${channel.name}..."
                                StreamStatus.ERROR -> "Could not open ${channel.name}"
                                else -> "Opening ${channel.name} (${if (useSubStream) "SD" else "HD"})..."
                            },
                            color = TvPalette.TextPrimary,
                            fontSize = 17.sp
                        )
                        if (!errorDetail.isNullOrBlank() && status != StreamStatus.CONNECTING) {
                            Text(
                                text = errorDetail.orEmpty(),
                                color = TvPalette.TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        // PTZ Mode active banner
        AnimatedVisibility(
            visible = ptzMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
        ) {
            Surface(
                color = TvPalette.Accent,
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "PTZ CONTROL ACTIVE • Use Arrow Keys to Pan/Tilt • CH+/− to Zoom • Press Back to Exit",
                        color = TvPalette.AccentDark,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Auto-hiding HUD overlay (top info + bottom remote controls)
        AnimatedVisibility(
            visible = showHud && !ptzMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top gradient bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)
                            )
                        )
                        .padding(horizontal = 36.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatusDot(
                            color = if (status == StreamStatus.PLAYING) TvPalette.LiveGreen else TvPalette.WarningAmber,
                            size = 11.dp
                        )
                        Text(
                            text = "${channel.displayNumber} • ${channel.name}",
                            color = TvPalette.TextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = TvPalette.SurfaceHigh,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (useSubStream) "SD SUB" else "HD MAIN",
                                color = TvPalette.Accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = clockText,
                        color = TvPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Bottom controls bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                            )
                        )
                        .padding(horizontal = 36.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvPillButton(
                            label = "Grid",
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            compact = true,
                            modifier = Modifier.focusRequester(firstHudButtonFocus),
                            onClick = { viewModel.openLiveGrid() }
                        )
                        TvPillButton(
                            label = "PiP",
                            icon = Icons.Default.PictureInPictureAlt,
                            primary = true,
                            compact = true,
                            onClick = { onEnterPip(channelIndex) }
                        )
                        TvPillButton(
                            label = "Prev",
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            compact = true,
                            onClick = { viewModel.stepFullScreenChannel(-1); hudPing++ }
                        )
                        TvPillButton(
                            label = "Next",
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            compact = true,
                            onClick = { viewModel.stepFullScreenChannel(1); hudPing++ }
                        )
                        TvPillButton(
                            label = if (useSubStream) "HD" else "SD",
                            icon = if (useSubStream) Icons.Default.Hd else Icons.Default.Sd,
                            compact = true,
                            onClick = { useSubStream = !useSubStream; hudPing++ }
                        )
                        TvPillButton(
                            label = if (state.liveMuted) "Sound Off" else "Sound On",
                            icon = if (state.liveMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            selected = !state.liveMuted,
                            compact = true,
                            onClick = { viewModel.toggleLiveMuted(); hudPing++ }
                        )
                        TvPillButton(
                            label = "PTZ",
                            icon = Icons.Default.ControlCamera,
                            compact = true,
                            onClick = { ptzMode = true }
                        )
                        TvPillButton(
                            label = "Recordings",
                            icon = Icons.Default.History,
                            compact = true,
                            onClick = { viewModel.openPlayback(channel.id) }
                        )
                        TvPillButton(
                            label = "Reconnect",
                            icon = Icons.Default.Refresh,
                            compact = true,
                            onClick = { localRefresh++; hudPing++ }
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Camera ${channelIndex + 1} of ${visibleChannels.size}  •  Press Home or PiP to float this camera over other apps",
                            color = TvPalette.TextSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        TvPillButton(
                            label = "Zoom +",
                            icon = Icons.Default.ZoomIn,
                            onClick = { viewModel.sendPtzPulse(channel.id, 0, 0, 50); hudPing++ }
                        )
                        TvPillButton(
                            label = "Zoom −",
                            icon = Icons.Default.ZoomOut,
                            onClick = { viewModel.sendPtzPulse(channel.id, 0, 0, -50); hudPing++ }
                        )
                    }
                }
            }
        }
    }
}
