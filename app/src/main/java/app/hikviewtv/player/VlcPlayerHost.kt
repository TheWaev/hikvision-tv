package app.hikviewtv.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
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

    /**
     * Multi-threaded background executor so closing 4+ grid MediaPlayers
     * concurrently never blocks the UI thread or serialises behind one slow RTSP teardown.
     */
    val releaseExecutor = Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "hikview-vlc-teardown").apply { isDaemon = true }
    }

    fun get(context: Context): LibVLC? {
        return instance ?: synchronized(this) {
            instance ?: runCatching {
                LibVLC(
                    context.applicationContext,
                    arrayListOf(
                        "--drop-late-frames",
                        "--skip-frames",
                        "--rtsp-tcp",
                        "--rtsp-frame-buffer-size=800000",
                        "--network-caching=600",
                        "--live-caching=400",
                        "--clock-jitter=0",
                        "--no-video-title-show",
                        "--no-stats",
                        "--avcodec-fast",
                        "--avcodec-threads=2"
                    )
                )
            }.getOrNull()?.also { instance = it }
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
        runCatching {
            if (mp.isPlaying) {
                mp.pause()
                isPaused = true
            } else {
                mp.play()
                isPaused = false
            }
        }
    }

    fun seekByMs(deltaMs: Long) {
        val mp = mediaPlayer ?: return
        runCatching {
            val target = (mp.time + deltaMs).coerceAtLeast(0L)
            mp.time = target
            currentTimeMs = target
        }
    }

    fun setRate(rate: Float) {
        val mp = mediaPlayer ?: return
        runCatching {
            mp.rate = rate
            playbackRate = rate
        }
    }
}

/**
 * Safe, lifecycle-aware LibVLC video surface tuned for Android TV OS (including Google TV Streamer 4K).
 *
 * Key stability guarantees:
 * - Each retry / URL / surface mode gets its own fresh VLCVideoLayout via Compose `key(...)`,
 *   preventing a new MediaPlayer from ever racing an asynchronously stopping MediaPlayer on the same view.
 * - Multi-camera grid tiles use TextureView + software decode of small sub-streams so hardware
 *   MediaCodec decoders on MediaTek/Amlogic TV SoCs are never exhausted or deadlocked.
 * - PiP mode also uses TextureView + software decode on sub-streams so 4K foreground apps
 *   (YouTube, Netflix, etc.) keep uninterrupted access to the TV's primary hardware decoder.
 * - Stops cleanly on Lifecycle ON_STOP (backgrounded/dismissed) while staying alive in ON_PAUSE (PiP).
 */
@Composable
fun VlcVideoSurface(
    rtspUrl: String,
    modifier: Modifier = Modifier,
    useTcp: Boolean = true,
    muted: Boolean = true,
    dropAudioTrack: Boolean = false,
    isLiveStream: Boolean = true,
    useTextureView: Boolean = false,
    enableHardwareDecoding: Boolean = true,
    startupDelayMs: Long = 0L,
    reconnectKey: Int = 0,
    controller: VlcPlaybackController? = null,
    onStatusChanged: (StreamStatus) -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }

    // Stay active in PiP (ON_PAUSE still >= STARTED), release cleanly when backgrounded (ON_STOP)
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

    if (!isStarted || rtspUrl.isBlank()) {
        Box(modifier = modifier.background(Color.Black))
        return
    }

    var retryTick by remember(rtspUrl, reconnectKey, useTextureView, enableHardwareDecoding) { mutableIntStateOf(0) }
    var status by remember(rtspUrl, reconnectKey, useTextureView, enableHardwareDecoding) { mutableStateOf(StreamStatus.CONNECTING) }
    var readyToStart by remember(rtspUrl, reconnectKey, retryTick) { mutableStateOf(startupDelayMs <= 0L) }

    LaunchedEffect(rtspUrl, reconnectKey, retryTick, startupDelayMs) {
        if (startupDelayMs > 0L) {
            readyToStart = false
            delay(startupDelayMs)
            readyToStart = true
        }
    }

    LaunchedEffect(status) {
        onStatusChanged(status)
    }

    // Gentle auto-reconnect loop for live camera streams if Wi-Fi or NVR hiccups
    LaunchedEffect(status, isLiveStream, retryTick, rtspUrl, reconnectKey) {
        if (isLiveStream && (status == StreamStatus.RECONNECTING || status == StreamStatus.ERROR)) {
            val waitMs = when (retryTick) {
                0 -> 3_500L
                1 -> 6_000L
                else -> 10_000L
            }
            delay(waitMs)
            retryTick++
        }
    }

    if (!readyToStart) {
        Box(modifier = modifier.background(Color.Black))
        return
    }

    // Key the entire surface + MediaPlayer together so two MediaPlayers NEVER share a VLCVideoLayout
    key(rtspUrl, reconnectKey, retryTick, useTextureView, enableHardwareDecoding, dropAudioTrack) {
        VlcSingleInstancePlayer(
            rtspUrl = rtspUrl,
            modifier = modifier,
            useTcp = useTcp,
            muted = muted,
            dropAudioTrack = dropAudioTrack,
            isLiveStream = isLiveStream,
            useTextureView = useTextureView,
            enableHardwareDecoding = enableHardwareDecoding,
            isRetry = retryTick > 0,
            controller = controller,
            onStatusChanged = { newStatus -> status = newStatus }
        )
    }
}

@Composable
private fun VlcSingleInstancePlayer(
    rtspUrl: String,
    modifier: Modifier,
    useTcp: Boolean,
    muted: Boolean,
    dropAudioTrack: Boolean,
    isLiveStream: Boolean,
    useTextureView: Boolean,
    enableHardwareDecoding: Boolean,
    isRetry: Boolean,
    controller: VlcPlaybackController?,
    onStatusChanged: (StreamStatus) -> Unit
) {
    val context = LocalContext.current
    val libVlc = remember(context) { VlcEngine.get(context) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    if (libVlc == null) {
        LaunchedEffect(Unit) { onStatusChanged(StreamStatus.ERROR) }
        Box(modifier = modifier.background(Color.Black))
        return
    }

    var localStatus by remember { mutableStateOf(if (isRetry) StreamStatus.RECONNECTING else StreamStatus.CONNECTING) }
    var videoLayout by remember { mutableStateOf<VLCVideoLayout?>(null) }

    val mediaPlayer = remember(libVlc) {
        runCatching { MediaPlayer(libVlc) }.getOrNull()
    }

    if (mediaPlayer == null) {
        LaunchedEffect(Unit) { onStatusChanged(StreamStatus.ERROR) }
        Box(modifier = modifier.background(Color.Black))
        return
    }

    LaunchedEffect(mediaPlayer, muted) {
        runCatching { mediaPlayer.volume = if (muted) 0 else 100 }
    }

    DisposableEffect(mediaPlayer, videoLayout) {
        val layout = videoLayout
        if (layout != null) {
            controller?.mediaPlayer = mediaPlayer

            mediaPlayer.setEventListener { event ->
                val type = event.type
                val timeChanged = event.timeChanged
                val lengthChanged = event.lengthChanged
                mainHandler.post {
                    when (type) {
                        MediaPlayer.Event.Opening,
                        MediaPlayer.Event.Buffering -> {
                            if (localStatus != StreamStatus.PLAYING) {
                                localStatus = if (isRetry) StreamStatus.RECONNECTING else StreamStatus.CONNECTING
                                onStatusChanged(localStatus)
                            }
                        }
                        MediaPlayer.Event.Playing -> {
                            localStatus = StreamStatus.PLAYING
                            onStatusChanged(StreamStatus.PLAYING)
                            controller?.isPaused = false
                            runCatching { mediaPlayer.volume = if (muted) 0 else 100 }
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
                            val next = if (isLiveStream) StreamStatus.RECONNECTING else StreamStatus.ERROR
                            localStatus = next
                            onStatusChanged(next)
                        }
                        MediaPlayer.Event.EndReached -> {
                            if (isLiveStream) {
                                localStatus = StreamStatus.RECONNECTING
                                onStatusChanged(StreamStatus.RECONNECTING)
                            }
                        }
                    }
                }
            }

            val startedOk = runCatching {
                mediaPlayer.attachViews(layout, null, false, useTextureView)
                mediaPlayer.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
                val media = Media(libVlc, Uri.parse(rtspUrl)).apply {
                    setHWDecoderEnabled(enableHardwareDecoding, false)
                    if (useTcp) {
                        addOption(":rtsp-tcp")
                    }
                    if (!enableHardwareDecoding) {
                        // Lighter memory & thread budget for LQ multi-cam grid & PiP on 2 GB Android TV devices
                        addOption(":avcodec-threads=1")
                        addOption(":rtsp-frame-buffer-size=250000")
                    } else {
                        addOption(":rtsp-frame-buffer-size=800000")
                    }
                    if (isLiveStream) {
                        addOption(":network-caching=500")
                        addOption(":live-caching=350")
                    } else {
                        addOption(":network-caching=1200")
                    }
                    if (dropAudioTrack) {
                        addOption(":no-audio")
                    }
                }
                mediaPlayer.media = media
                media.release()
                mediaPlayer.volume = if (muted) 0 else 100
                mediaPlayer.play()
            }.isSuccess

            if (!startedOk) {
                localStatus = StreamStatus.ERROR
                onStatusChanged(StreamStatus.ERROR)
            }
        }

        onDispose {
            if (controller?.mediaPlayer === mediaPlayer) {
                controller.mediaPlayer = null
            }
            runCatching { mediaPlayer.setEventListener(null) }
            // Detach views on main thread, then tear down native player off-thread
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
