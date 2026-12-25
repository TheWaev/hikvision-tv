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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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

/**
 * Optional renderer override used strictly by Compose previews & multi-resolution UI screenshot tests
 * so live camera screens can be inspected without native LibVLC binaries. Null in production.
 */
val LocalPreviewVideoRenderer = compositionLocalOf<(@Composable (rtspUrl: String, modifier: Modifier) -> Unit)?> { null }

object VlcEngine {
    @Volatile
    private var instance: LibVLC? = null

    @Volatile
    var lastInitError: String? = null
        private set

    /**
     * Multi-threaded background executor so closing 4+ grid MediaPlayers
     * concurrently never blocks the UI thread or serialises behind one slow RTSP teardown.
     */
    val releaseExecutor = Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "hikview-vlc-teardown").apply { isDaemon = true }
    }

    fun get(context: Context): LibVLC? {
        return instance ?: synchronized(this) {
            instance ?: createSafeInstance(context.applicationContext)?.also {
                instance = it
                lastInitError = null
            }
        }
    }

    /**
     * Keep global LibVLC constructor options minimal and universally accepted across Android TV
     * builds. Passing unsupported/module-specific flags to libvlc_new() causes it to return NULL
     * and throw IllegalStateException. All RTSP/decoder tuning options are applied per-Media instead.
     */
    private fun createSafeInstance(appContext: Context): LibVLC? {
        val firstAttempt = runCatching {
            LibVLC(
                appContext,
                arrayListOf(
                    "--no-video-title-show",
                    "--no-stats"
                )
            )
        }
        if (firstAttempt.isSuccess) return firstAttempt.getOrNull()

        val fallbackAttempt = runCatching {
            LibVLC(appContext)
        }
        if (fallbackAttempt.isSuccess) return fallbackAttempt.getOrNull()

        val err = fallbackAttempt.exceptionOrNull() ?: firstAttempt.exceptionOrNull()
        lastInitError = err?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}".trimEnd(':', ' ') }
            ?: "LibVLC failed to initialise"
        return null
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
    useTextureView: Boolean = true,
    enableHardwareDecoding: Boolean = true,
    startupDelayMs: Long = 0L,
    reconnectKey: Int = 0,
    controller: VlcPlaybackController? = null,
    onStatusChanged: (StreamStatus) -> Unit = {},
    onErrorDetail: (String?) -> Unit = {}
) {
    val previewRenderer = LocalPreviewVideoRenderer.current
    if (previewRenderer != null) {
        LaunchedEffect(rtspUrl) {
            onErrorDetail(null)
            onStatusChanged(StreamStatus.PLAYING)
        }
        previewRenderer(rtspUrl, modifier)
        return
    }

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
            onStatusChanged = { newStatus -> status = newStatus },
            onErrorDetail = onErrorDetail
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
    onStatusChanged: (StreamStatus) -> Unit,
    onErrorDetail: (String?) -> Unit
) {
    val context = LocalContext.current
    val libVlc = remember(context) { VlcEngine.get(context) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    if (libVlc == null) {
        LaunchedEffect(Unit) {
            onErrorDetail(VlcEngine.lastInitError ?: "Player engine failed to start")
            onStatusChanged(StreamStatus.ERROR)
        }
        Box(modifier = modifier.background(Color.Black))
        return
    }

    var localStatus by remember { mutableStateOf(if (isRetry) StreamStatus.RECONNECTING else StreamStatus.CONNECTING) }
    var videoLayout by remember { mutableStateOf<VLCVideoLayout?>(null) }
    var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    val currentMuted by rememberUpdatedState(muted)

    LaunchedEffect(activePlayer, muted) {
        val mp = activePlayer ?: return@LaunchedEffect
        runCatching { mp.volume = if (muted) 0 else 100 }
    }

    // Create MediaPlayer ONLY once videoLayout exists so the null -> layout transition
    // never disposes and releases a remembered MediaPlayer before it starts playing.
    DisposableEffect(libVlc, videoLayout) {
        val layout = videoLayout ?: return@DisposableEffect onDispose {}

        val mpResult = runCatching { MediaPlayer(libVlc) }
        val mediaPlayer = mpResult.getOrNull()
        if (mediaPlayer == null) {
            val err = mpResult.exceptionOrNull()
            localStatus = StreamStatus.ERROR
            onErrorDetail(err?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}".trimEnd(':', ' ') } ?: "Could not create player")
            onStatusChanged(StreamStatus.ERROR)
            return@DisposableEffect onDispose {}
        }

        var disposed = false
        activePlayer = mediaPlayer
        controller?.mediaPlayer = mediaPlayer

        mediaPlayer.setEventListener { event ->
            val type = event.type
            val timeChanged = event.timeChanged
            val lengthChanged = event.lengthChanged
            mainHandler.post {
                if (disposed) return@post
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
                        onErrorDetail(null)
                        onStatusChanged(StreamStatus.PLAYING)
                        controller?.isPaused = false
                        runCatching { mediaPlayer.volume = if (currentMuted) 0 else 100 }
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
                        onErrorDetail("RTSP stream rejected or unreachable")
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

        val startResult = runCatching {
            val attachedWithPreferred = runCatching {
                mediaPlayer.attachViews(layout, null, false, useTextureView)
            }
            if (attachedWithPreferred.isFailure && useTextureView) {
                mediaPlayer.attachViews(layout, null, false, false)
            } else {
                attachedWithPreferred.getOrThrow()
            }
            mediaPlayer.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
            val media = Media(libVlc, Uri.parse(rtspUrl)).apply {
                setHWDecoderEnabled(enableHardwareDecoding, false)
                addOption(":drop-late-frames")
                addOption(":skip-frames")
                addOption(":clock-jitter=0")
                addOption(":avcodec-fast")
                if (useTcp) {
                    addOption(":rtsp-tcp")
                }
                if (!enableHardwareDecoding) {
                    // Lightweight software decode budget for multi-cam LQ grid & PiP on 2 GB Android TV
                    addOption(":avcodec-threads=1")
                    addOption(":avcodec-skiploopfilter=4")
                    addOption(":rtsp-frame-buffer-size=250000")
                } else {
                    addOption(":rtsp-frame-buffer-size=800000")
                }
                if (isLiveStream) {
                    addOption(":network-caching=600")
                    addOption(":live-caching=400")
                } else {
                    addOption(":network-caching=1200")
                }
                if (dropAudioTrack) {
                    addOption(":no-audio")
                }
            }
            mediaPlayer.media = media
            media.release()
            mediaPlayer.volume = if (currentMuted) 0 else 100
            mediaPlayer.play()
        }

        if (startResult.isFailure) {
            val err = startResult.exceptionOrNull()
            localStatus = StreamStatus.ERROR
            onErrorDetail(err?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}".trimEnd(':', ' ') })
            onStatusChanged(StreamStatus.ERROR)
        }

        onDispose {
            disposed = true
            if (activePlayer === mediaPlayer) {
                activePlayer = null
            }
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
