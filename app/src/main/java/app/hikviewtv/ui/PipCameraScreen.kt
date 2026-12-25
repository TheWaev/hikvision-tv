package app.hikviewtv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import app.hikviewtv.player.StreamStatus
import app.hikviewtv.player.VlcVideoSurface

/**
 * Clean, lightweight Picture-in-Picture view for a single Hikvision camera.
 *
 * Uses the NVR's sub-stream with TextureView + software decode so the floating PiP window
 * stays smooth without competing for the Google TV Streamer 4K's primary 4K hardware decoder
 * while Netflix, YouTube, iPlayer, or live TV apps play in the background.
 */
@Composable
fun PipCameraScreen(
    state: HikViewUiState,
    channelIndex: Int,
    viewModel: HikViewViewModel
) {
    val profile = state.activeProfile ?: return
    val channel = state.gridChannels.getOrNull(channelIndex) ?: state.gridChannels.firstOrNull() ?: return
    var status by remember(channel.id, state.streamRefreshNonce) { mutableStateOf(StreamStatus.CONNECTING) }

    val rtspUrl = remember(profile, channel) {
        viewModel.buildLiveRtspUrl(channel, subStream = true)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        VlcVideoSurface(
            rtspUrl = rtspUrl,
            modifier = Modifier.fillMaxSize(),
            useTcp = profile.useTcpTransport,
            muted = state.liveMuted,
            dropAudioTrack = state.liveMuted,
            isLiveStream = true,
            useTextureView = true,
            enableHardwareDecoding = false,
            reconnectKey = state.streamRefreshNonce,
            onStatusChanged = { status = it }
        )

        if (status != StreamStatus.PLAYING) {
            CircularProgressIndicator(
                color = TvPalette.Accent,
                strokeWidth = 2.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(22.dp)
            )
        }

        // Compact corner label so you always know which camera is floating in PiP
        Surface(
            color = Color.Black.copy(alpha = 0.72f),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                StatusDot(
                    color = when (status) {
                        StreamStatus.PLAYING -> TvPalette.LiveGreen
                        StreamStatus.CONNECTING, StreamStatus.RECONNECTING -> TvPalette.WarningAmber
                        StreamStatus.ERROR -> TvPalette.DangerRed
                    },
                    size = 6.dp
                )
                Text(
                    text = "${channel.displayNumber} ${channel.name}",
                    color = TvPalette.TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
