package app.hikviewtv.ui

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hikviewtv.nvr.RecordingClip
import app.hikviewtv.player.StreamStatus
import app.hikviewtv.player.VlcPlaybackController
import app.hikviewtv.player.VlcVideoSurface
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun PlaybackScreen(
    state: HikViewUiState,
    viewModel: HikViewViewModel
) {
    val selectedChannel = state.resolvePlaybackChannel()
    val profile = state.resolveProfileFor(selectedChannel) ?: return
    val controller = remember { VlcPlaybackController() }
    var muted by remember { mutableStateOf(false) }
    var fullScreenPlayer by remember { mutableStateOf(false) }
    var status by remember(state.selectedClip?.playbackUri) { mutableStateOf(StreamStatus.CONNECTING) }

    val dates = remember {
        (0L..6L).map { LocalDate.now().minusDays(it) }
    }
    val dateLabelFormatter = remember { DateTimeFormatter.ofPattern("EEE d MMM") }
    val timeFormatter = remember {
        DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
    }

    if (fullScreenPlayer && state.selectedClip != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TvPalette.VideoCanvas)
        ) {
            VlcVideoSurface(
                rtspUrl = state.selectedClip.playbackUri,
                modifier = Modifier.fillMaxSize(),
                useTcp = profile.useTcpTransport,
                muted = muted,
                dropAudioTrack = false,
                isLiveStream = false,
                useTextureView = true,
                controller = controller,
                onStatusChanged = { status = it }
            )

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(TvPalette.VideoOverlayBg)
                    .padding(horizontal = 28.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvPillButton(
                    label = "Exit Full Screen",
                    icon = Icons.Default.FullscreenExit,
                    compact = true,
                    onDarkVideo = true,
                    onClick = { fullScreenPlayer = false }
                )
                PlaybackTransportControls(
                    controller = controller,
                    muted = muted,
                    onDarkVideo = true,
                    onToggleMute = { muted = !muted }
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvPalette.Bg)
    ) {
        // White Swiss header with Hikvision Red brand stripe
        Surface(
            color = TvPalette.Surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(TvPalette.Accent)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TvPillButton(
                        label = "Live Grid",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        compact = true,
                        onClick = { viewModel.openLiveGrid() }
                    )
                    Text(
                        text = "Recordings Playback",
                        color = TvPalette.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = profile.name,
                        color = TvPalette.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = TvPalette.Border)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Camera selector row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(state.channels, key = { it.uniqueKey }) { ch ->
                    val label = if (state.isMultiNvrMode && ch.profileName.isNotBlank()) {
                        "${ch.profileName} • ${ch.displayNumber} ${ch.name}"
                    } else {
                        "${ch.displayNumber} ${ch.name}"
                    }
                    TvPillButton(
                        label = label,
                        selected = ch.uniqueKey == selectedChannel.uniqueKey,
                        compact = true,
                        onClick = { viewModel.selectPlaybackChannel(ch) }
                    )
                }
            }

            // Date selector row (last 7 days)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(dates) { date ->
                    val label = when (date) {
                        LocalDate.now() -> "Today"
                        LocalDate.now().minusDays(1) -> "Yesterday"
                        else -> date.format(dateLabelFormatter)
                    }
                    TvPillButton(
                        label = label,
                        selected = date == state.playbackDate,
                        compact = true,
                        onClick = { viewModel.selectPlaybackDate(date) }
                    )
                }
            }

            // Two-pane body: Clip list on left, video player + compact transport controls on right
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Left pane: recordings list
                Surface(
                    color = TvPalette.Surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TvPalette.Border),
                    modifier = Modifier
                        .weight(0.35f)
                        .fillMaxHeight()
                ) {
                    Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                        when {
                            state.isSearchingRecordings -> {
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(color = TvPalette.Accent, strokeWidth = 2.5.dp)
                                    Text("Searching NVR recordings...", color = TvPalette.TextSecondary, fontSize = 13.5.sp)
                                }
                            }
                            state.recordings.isEmpty() -> {
                                Text(
                                    text = state.playbackError ?: "No recordings found for this date.",
                                    color = TvPalette.TextSecondary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.align(Alignment.Center).padding(14.dp)
                                )
                            }
                            else -> {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(state.recordings, key = { "${it.startEpochMs}_${it.playbackUri}" }) { clip ->
                                        RecordingClipCard(
                                            clip = clip,
                                            selected = clip.playbackUri == state.selectedClip?.playbackUri,
                                            timeFormatter = timeFormatter,
                                            onClick = { viewModel.selectRecordingClip(clip) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Right pane: player + compact transport bar (all buttons keep full labels even at 720p)
                Column(
                    modifier = Modifier
                        .weight(0.65f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = TvPalette.VideoCanvas,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TvPalette.Border),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            val clip = state.selectedClip
                            if (clip != null) {
                                VlcVideoSurface(
                                    rtspUrl = clip.playbackUri,
                                    modifier = Modifier.fillMaxSize(),
                                    useTcp = profile.useTcpTransport,
                                    muted = muted,
                                    dropAudioTrack = false,
                                    isLiveStream = false,
                                    controller = controller,
                                    onStatusChanged = { status = it }
                                )
                                if (status == StreamStatus.CONNECTING) {
                                    CircularProgressIndicator(
                                        color = TvPalette.Accent,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                } else if (status == StreamStatus.ERROR) {
                                    Text(
                                        text = "Could not play this recording clip.",
                                        color = Color(0xFFFCA5A5),
                                        fontSize = 15.sp,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                }
                            } else {
                                Text(
                                    text = "Select a recording on the left to play",
                                    color = TvPalette.VideoOverlaySecondary,
                                    fontSize = 15.sp,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }
                    }

                    // Transport buttons (compact so Full Screen never clips)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlaybackTransportControls(
                            controller = controller,
                            muted = muted,
                            onDarkVideo = false,
                            onToggleMute = { muted = !muted }
                        )
                        Spacer(Modifier.weight(1f))
                        TvPillButton(
                            label = "Full Screen",
                            icon = Icons.Default.Fullscreen,
                            primary = true,
                            compact = true,
                            enabled = state.selectedClip != null,
                            onClick = { fullScreenPlayer = true }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackTransportControls(
    controller: VlcPlaybackController,
    muted: Boolean,
    onDarkVideo: Boolean,
    onToggleMute: () -> Unit
) {
    TvPillButton(
        label = if (controller.isPaused) "Play" else "Pause",
        icon = if (controller.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
        compact = true,
        onDarkVideo = onDarkVideo,
        onClick = { controller.togglePause() }
    )
    TvPillButton(
        label = "−30s",
        icon = Icons.Default.FastRewind,
        compact = true,
        onDarkVideo = onDarkVideo,
        onClick = { controller.seekByMs(-30_000L) }
    )
    TvPillButton(
        label = "+30s",
        icon = Icons.Default.FastForward,
        compact = true,
        onDarkVideo = onDarkVideo,
        onClick = { controller.seekByMs(30_000L) }
    )
    TvPillButton(
        label = "${controller.playbackRate.toInt()}×",
        icon = Icons.Default.Speed,
        compact = true,
        onDarkVideo = onDarkVideo,
        onClick = {
            val next = when {
                controller.playbackRate < 1.5f -> 2f
                controller.playbackRate < 3f -> 4f
                else -> 1f
            }
            controller.setRate(next)
        }
    )
    TvPillButton(
        label = if (muted) "Muted" else "Sound",
        icon = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
        selected = !muted,
        compact = true,
        onDarkVideo = onDarkVideo,
        onClick = onToggleMute
    )
}

@Composable
private fun RecordingClipCard(
    clip: RecordingClip,
    selected: Boolean,
    timeFormatter: DateTimeFormatter,
    onClick: () -> Unit
) {
    val startStr = if (clip.startEpochMs > 0) {
        timeFormatter.format(Instant.ofEpochMilli(clip.startEpochMs))
    } else clip.startTimeIso
    val endStr = if (clip.endEpochMs > 0) {
        timeFormatter.format(Instant.ofEpochMilli(clip.endEpochMs))
    } else clip.endTimeIso
    val mins = clip.durationSeconds / 60
    val secs = clip.durationSeconds % 60
    val durationLabel = if (mins > 0) "${mins}m ${secs}s" else "${secs}s"

    TvFocusableCard(
        onClick = onClick,
        selected = selected,
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (selected) TvPalette.SurfaceFocused else TvPalette.SurfaceHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$startStr – $endStr",
                    color = if (selected) TvPalette.AccentDark else TvPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Duration $durationLabel",
                    color = TvPalette.TextSecondary,
                    fontSize = 11.5.sp
                )
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                StatusDot(color = TvPalette.Accent, size = 8.dp)
            }
        }
    }
}
