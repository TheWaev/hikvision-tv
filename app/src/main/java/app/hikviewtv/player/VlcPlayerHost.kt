package app.hikviewtv.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.concurrent.Executors

enum class StreamStatus {
    CONNECTING,
    PLAYING,
    RECONNECTING,
    ERROR
}

object VlcEngine {
    @Volatile
    private var instance: LibVLC? = null

    val releaseExecutor = Executors.newSingleThreadExecutor()

    fun get(context: Context): LibVLC {
        return instance ?: synchronized(this) {
            instance ?: LibVLC(
                context.applicationContext,
                arrayListOf(
                    "--no-drop-late-frames",
                    "--no-skip-frames",
                    "--rtsp-tcp",
                    "--network-caching=400",
                    "--live-caching=300",
                    "--clock-jitter=0",
                    "--no-video-title-show",
                    "--no-stats",
                    "--avcodec-fast"
                )
            ).also { instance = it }
        }
    }
}

@Stable
class VlcPlaybackController {
    internal var mediaPlayer: MediaPlayer? = null
    var isPaused by mutableStateOf(false)
        internal set
    var playbackRate by mutableFloatStateOf(1f)
        internal set
    var currentTimeMs by mutableLongStateOf(0L)
        internal set
    var durationMs by mutableLongStateOf(0L)
        internal set

    fun togglePause() {
        val mp = mediaPlayer ?: return
        if (mp.isPlaying) {
            mp.pause()
            isPaused = true
        } else {
            mp.play()
            isPaused = false
        }
    }

    fun seekByMs(deltaMs: Long) {
        val mp = mediaPlayer ?: return
        val target = (mp.time + deltaMs).coerceAtLeast(0L)
        mp.time = target
        currentTimeMs = target
    }

    fun setRate(rate: Float) {
        val mp = mediaPlayer ?: return
        mp.rate = rate
        playbackRate = rate
    }
}

@Composable
fun VlcVideoSurface(
    rtspUrl: String,
    modifier: Modifier = Modifier,
    useTcp: Boolean = true,
    muted: Boolean = true,
    dropAudioTrack: Boolean = false,
    isLiveStream: Boolean = true,
    reconnectKey: Int = 0,
    controller: VlcPlaybackController? = null,
    onStatusChanged: (StreamStatus) -> Unit = {}
) {
    val context = LocalContext.current
    val libVlc = remember(context) { VlcEngine.get(context) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var retryTick by remember(rtspUrl, reconnectKey) { mutableIntStateOf(0) }
    var status by remember(rtspUrl, reconnectKey) { mutableStateOf(StreamStatus.CONNECTING) }
    var videoLayout by remember { mutableStateOf<VLCVideoLayout?>(null) }

    LaunchedEffect(status) {
        onStatusChanged(status)
    }

    // Gentle auto-reconnect loop for live camera streams if Wi-Fi or NVR hiccups
    LaunchedEffect(status, isLiveStream, retryTick, rtspUrl, reconnectKey) {
        if (isLiveStream && (status == StreamStatus.RECONNECTING || status == StreamStatus.ERROR)) {
            val waitMs = when (retryTick) {
                0 -> 3_000L
                1 -> 6_000L
                else -> 10_000L
            }
            delay(waitMs)
            retryTick++
        }
    }

    val mediaPlayer = remember(libVlc, rtspUrl, useTcp, isLiveStream, dropAudioTrack, reconnectKey, retryTick) {
        MediaPlayer(libVlc).apply {
            setEventListener { event ->
                val type = event.type
                val timeChanged = event.timeChanged
                val lengthChanged = event.lengthChanged
                mainHandler.post {
                    when (type) {
                        MediaPlayer.Event.Opening,
                        MediaPlayer.Event.Buffering -> {
                            if (status != StreamStatus.PLAYING) {
                                status = if (retryTick > 0) StreamStatus.RECONNECTING else StreamStatus.CONNECTING
                            }
                        }
                        MediaPlayer.Event.Playing -> {
                            status = StreamStatus.PLAYING
                            controller?.isPaused = false
                            volume = if (muted) 0 else 100
                        }
                        MediaPlayer.Event.Paused -> {
                            controller?.isPaused = true
                        }
                        MediaPlayer.Event.TimeChanged -> {
                            controller?.currentTimeMs = timeChanged
                        }
                        MediaPlayer.Event.LengthChanged -> {
                            controller?.durationMs = lengthChanged
                        }
                        MediaPlayer.Event.EncounteredError -> {
                            status = if (isLiveStream) StreamStatus.RECONNECTING else StreamStatus.ERROR
                        }
                        MediaPlayer.Event.EndReached -> {
                            if (isLiveStream) {
                                status = StreamStatus.RECONNECTING
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(mediaPlayer, muted) {
        mediaPlayer.volume = if (muted) 0 else 100
    }

    DisposableEffect(mediaPlayer, videoLayout, rtspUrl) {
        controller?.mediaPlayer = mediaPlayer
        val layout = videoLayout
        if (layout != null && rtspUrl.isNotBlank()) {
            mediaPlayer.attachViews(layout, null, false, false)
            mediaPlayer.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
            val media = Media(libVlc, Uri.parse(rtspUrl)).apply {
                setHWDecoderEnabled(true, false)
                if (useTcp) {
                    addOption(":rtsp-tcp")
                }
                if (isLiveStream) {
                    addOption(":network-caching=350")
                    addOption(":live-caching=250")
                } else {
                    addOption(":network-caching=1000")
                }
                if (dropAudioTrack) {
                    addOption(":no-audio")
                }
            }
            mediaPlayer.media = media
            media.release()
            mediaPlayer.volume = if (muted) 0 else 100
            mediaPlayer.play()
        }

        onDispose {
            if (controller?.mediaPlayer === mediaPlayer) {
                controller.mediaPlayer = null
            }
            mediaPlayer.setEventListener(null)
            runCatching { mediaPlayer.detachViews() }
            VlcEngine.releaseExecutor.execute {
                runCatching { mediaPlayer.stop() }
                runCatching { mediaPlayer.release() }
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            VLCVideoLayout(ctx).also { layout ->
                videoLayout = layout
            }
        },
        update = { layout ->
            if (videoLayout !== layout) {
                videoLayout = layout
            }
        }
    )
}
