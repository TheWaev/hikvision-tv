package app.hikviewtv.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.hikviewtv.MainActivity
import app.hikviewtv.R
import app.hikviewtv.nvr.DEFAULT_AUTO_CYCLE_SECONDS
import app.hikviewtv.nvr.PipCorner
import app.hikviewtv.nvr.PipSize
import app.hikviewtv.nvr.clampAutoCycleSeconds
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Floating corner camera overlay for Android TV devices where native Picture-in-Picture is
 * disabled by the manufacturer (such as Chromecast with Google TV 4K).
 *
 * Uses TYPE_APPLICATION_OVERLAY with FLAG_NOT_FOCUSABLE so the TV remote continues controlling
 * Netflix, YouTube, iPlayer, or the Google TV home screen uninterrupted.
 * Plays the lightweight LQ sub-stream in software decode on TextureView so foreground 4K apps
 * keep uninterrupted access to the Chromecast's hardware video decoder.
 */
class FloatingPipService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayRoot: FrameLayout? = null
    private var videoContainer: FrameLayout? = null
    private var statusDot: View? = null
    private var labelView: TextView? = null
    private var statusView: TextView? = null

    private data class FloatingCameraEntry(
        val rtspUrl: String,
        val label: String,
        val useTcp: Boolean
    )

    private var mediaPlayer: MediaPlayer? = null
    private var playlist: List<FloatingCameraEntry> = emptyList()
    private var currentIndex: Int = 0
    private var autoCycleEnabled: Boolean = false
    private var cycleIntervalSeconds: Int = DEFAULT_AUTO_CYCLE_SECONDS
    private var currentRtspUrl: String = ""
    private var currentLabel: String = ""
    private var currentUseTcp: Boolean = true
    private var currentMuted: Boolean = true
    private var currentCorner: PipCorner = PipCorner.BOTTOM_RIGHT
    private var currentSize: PipSize = PipSize.MEDIUM
    private var retryCount: Int = 0
    private var reconnectRunnable: Runnable? = null
    private var cycleRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val urlList = intent?.getStringArrayListExtra(EXTRA_RTSP_URLS)
        val labelList = intent?.getStringArrayListExtra(EXTRA_CAMERA_LABELS)
        val tcpFlags = intent?.getBooleanArrayExtra(EXTRA_USE_TCP_LIST)

        val builtPlaylist = if (!urlList.isNullOrEmpty()) {
            urlList.mapIndexedNotNull { idx, url ->
                if (url.isBlank()) null else FloatingCameraEntry(
                    rtspUrl = url,
                    label = labelList?.getOrNull(idx).orEmpty().ifBlank { "Camera ${idx + 1}" },
                    useTcp = tcpFlags?.getOrNull(idx) ?: true
                )
            }
        } else {
            val singleUrl = intent?.getStringExtra(EXTRA_RTSP_URL).orEmpty()
            if (singleUrl.isBlank()) {
                emptyList()
            } else {
                listOf(
                    FloatingCameraEntry(
                        rtspUrl = singleUrl,
                        label = intent?.getStringExtra(EXTRA_CAMERA_LABEL).orEmpty().ifBlank { "Camera" },
                        useTcp = intent?.getBooleanExtra(EXTRA_USE_TCP, true) ?: true
                    )
                )
            }
        }

        if (builtPlaylist.isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }

        playlist = builtPlaylist
        currentIndex = (intent?.getIntExtra(EXTRA_START_INDEX, 0) ?: 0)
            .coerceIn(0, playlist.lastIndex)
        autoCycleEnabled = (intent?.getBooleanExtra(EXTRA_AUTO_CYCLE_ENABLED, false) ?: false) &&
            playlist.size > 1
        cycleIntervalSeconds = clampAutoCycleSeconds(
            intent?.getIntExtra(EXTRA_CYCLE_INTERVAL_SECONDS, DEFAULT_AUTO_CYCLE_SECONDS)
                ?: DEFAULT_AUTO_CYCLE_SECONDS
        )
        applyCurrentPlaylistEntry()

        currentMuted = intent?.getBooleanExtra(EXTRA_MUTED, true) ?: true
        currentCorner = intent?.getStringExtra(EXTRA_CORNER)
            ?.let { name -> PipCorner.entries.firstOrNull { it.name == name } }
            ?: PipCorner.BOTTOM_RIGHT
        currentSize = intent?.getStringExtra(EXTRA_SIZE)
            ?.let { name -> PipSize.entries.firstOrNull { it.name == name } }
            ?: PipSize.MEDIUM
        retryCount = 0

        startAsForeground()
        isRunning = true
        lastStartElapsedMs = SystemClock.elapsedRealtime()

        ensureOverlayWindow()
        updateOverlayMetadata()
        overlayRoot?.post {
            startStream()
            scheduleNextCycleIfEnabled()
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        cancelAutoCycle()
        cancelReconnect()
        tearDownPlayer()
        removeOverlayWindow()
        isRunning = false
        super.onDestroy()
    }

    private fun applyCurrentPlaylistEntry() {
        val entry = playlist.getOrNull(currentIndex) ?: return
        currentRtspUrl = entry.rtspUrl
        currentLabel = entry.label
        currentUseTcp = entry.useTcp
    }

    private fun scheduleNextCycleIfEnabled() {
        cancelAutoCycle()
        if (!autoCycleEnabled || playlist.size <= 1) return
        val runnable = Runnable {
            if (!isRunning || overlayRoot == null || playlist.size <= 1) return@Runnable
            currentIndex = (currentIndex + 1) % playlist.size
            retryCount = 0
            applyCurrentPlaylistEntry()
            updateOverlayMetadata()
            updateNotificationTitle()
            startStream()
            scheduleNextCycleIfEnabled()
        }
        cycleRunnable = runnable
        mainHandler.postDelayed(runnable, cycleIntervalSeconds * 1_000L)
    }

    private fun cancelAutoCycle() {
        cycleRunnable?.let { mainHandler.removeCallbacks(it) }
        cycleRunnable = null
    }

    private fun updateNotificationTitle() {
        runCatching { startAsForeground() }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            201,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            202,
            Intent(this, FloatingPipService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cycleNote = if (autoCycleEnabled && playlist.size > 1) {
            "Cycling ${playlist.size} cameras every ${cycleIntervalSeconds}s. Open HikView TV to close."
        } else {
            "Floating camera active. Open HikView TV to close."
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("HikView TV • $currentLabel")
            .setContentText(cycleNote)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Close PiP", stopIntent)
            .build()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Floating Camera PiP",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the floating security camera visible over other TV apps"
                setShowBadge(false)
            }
            nm?.createNotificationChannel(channel)
        }

        val notification = buildNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureOverlayWindow() {
        val wm = windowManager ?: (getSystemService(WINDOW_SERVICE) as WindowManager).also {
            windowManager = it
        }

        val widthPx = dpToPx(currentSize.widthDp)
        val heightPx = dpToPx(currentSize.heightDp)
        val marginPx = dpToPx(24)

        val params = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = when (currentCorner) {
                PipCorner.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.END
                PipCorner.TOP_RIGHT -> Gravity.TOP or Gravity.END
                PipCorner.BOTTOM_LEFT -> Gravity.BOTTOM or Gravity.START
                PipCorner.TOP_LEFT -> Gravity.TOP or Gravity.START
            }
            x = marginPx
            y = marginPx
        }

        val existing = overlayRoot
        if (existing != null) {
            runCatching { wm.updateViewLayout(existing, params) }
            return
        }

        val themedCtx = ContextThemeWrapper(this, R.style.Theme_HikViewTV)
        val radiusPx = dpToPx(12).toFloat()

        val root = FrameLayout(themedCtx).apply {
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = radiusPx
                setStroke(dpToPx(2), Color.parseColor("#D71820"))
            }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
            clipToOutline = true
            elevation = dpToPx(10).toFloat()
        }

        val videoHost = FrameLayout(themedCtx).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.BLACK)
        }
        root.addView(videoHost)

        // Centered connecting/reconnecting status label
        val statusText = TextView(themedCtx).apply {
            text = "Connecting..."
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dpToPx(10), dpToPx(5), dpToPx(10), dpToPx(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#B00A0E17"))
                cornerRadius = dpToPx(8).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        root.addView(statusText)

        // Compact camera label pill in bottom-left of the floating window
        val pill = LinearLayout(themedCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(8), dpToPx(3), dpToPx(8), dpToPx(3))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#B8000000"))
                cornerRadius = dpToPx(6).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.START
            ).apply {
                setMargins(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8))
            }
        }

        val dot = View(themedCtx).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(7), dpToPx(7)).apply {
                marginEnd = dpToPx(6)
            }
            background = dotDrawable(Color.parseColor("#F59E0B"))
        }
        val label = TextView(themedCtx).apply {
            text = "$currentLabel  LQ"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
        }
        pill.addView(dot)
        pill.addView(label)
        root.addView(pill)

        overlayRoot = root
        videoContainer = videoHost
        statusDot = dot
        labelView = label
        statusView = statusText

        val added = runCatching {
            wm.addView(root, params)
        }.isSuccess

        if (!added) {
            overlayRoot = null
            videoContainer = null
            stopSelf()
        }
    }

    private fun formattedOverlayLabel(): String {
        return if (autoCycleEnabled && playlist.size > 1) {
            "$currentLabel  LQ · ${currentIndex + 1}/${playlist.size} ↻"
        } else {
            "$currentLabel  LQ"
        }
    }

    private fun updateOverlayMetadata() {
        labelView?.text = formattedOverlayLabel()
        setOverlayState(connecting = true, message = "Connecting...")
    }

    private fun setOverlayState(playing: Boolean = false, connecting: Boolean = false, error: Boolean = false, message: String = "") {
        val color = when {
            playing -> Color.parseColor("#22C55E")
            error -> Color.parseColor("#EF4444")
            else -> Color.parseColor("#F59E0B")
        }
        statusDot?.background = dotDrawable(color)
        statusView?.apply {
            if (playing) {
                visibility = View.GONE
            } else {
                text = message.ifBlank { if (connecting) "Connecting..." else "Reconnecting..." }
                visibility = View.VISIBLE
            }
        }
    }

    private fun startStream() {
        cancelReconnect()
        tearDownPlayer()

        val container = videoContainer ?: return
        val libVlc = VlcEngine.get(applicationContext)
        if (libVlc == null) {
            setOverlayState(error = true, message = "Player error")
            scheduleReconnect()
            return
        }

        val themedCtx = ContextThemeWrapper(this, R.style.Theme_HikViewTV)
        val vlcLayout = VLCVideoLayout(themedCtx).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        container.removeAllViews()
        container.addView(vlcLayout)

        val mp = runCatching { MediaPlayer(libVlc) }.getOrNull()
        if (mp == null) {
            setOverlayState(error = true, message = "Player error")
            scheduleReconnect()
            return
        }
        mediaPlayer = mp

        mp.setEventListener { event ->
            val type = event.type
            mainHandler.post {
                if (mediaPlayer !== mp) return@post
                when (type) {
                    MediaPlayer.Event.Opening,
                    MediaPlayer.Event.Buffering -> {
                        if (statusView?.visibility == View.VISIBLE) {
                            setOverlayState(
                                connecting = retryCount == 0,
                                message = if (retryCount > 0) "Reconnecting..." else "Connecting..."
                            )
                        }
                    }
                    MediaPlayer.Event.Playing -> {
                        retryCount = 0
                        setOverlayState(playing = true)
                        runCatching { mp.volume = if (currentMuted) 0 else 100 }
                    }
                    MediaPlayer.Event.EncounteredError,
                    MediaPlayer.Event.EndReached -> {
                        setOverlayState(connecting = false, message = "Reconnecting...")
                        scheduleReconnect()
                    }
                }
            }
        }

        val started = runCatching {
            val attached = runCatching { mp.attachViews(vlcLayout, null, false, true) }
            if (attached.isFailure) {
                mp.attachViews(vlcLayout, null, false, false)
            }
            mp.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
            val media = Media(libVlc, Uri.parse(currentRtspUrl)).apply {
                // Software decode LQ sub-stream so YouTube/Netflix keep the TV hardware decoder free
                setHWDecoderEnabled(false, false)
                addOption(":drop-late-frames")
                addOption(":skip-frames")
                addOption(":clock-jitter=0")
                addOption(":avcodec-fast")
                addOption(":avcodec-threads=1")
                addOption(":avcodec-skiploopfilter=4")
                addOption(":rtsp-frame-buffer-size=250000")
                addOption(":network-caching=600")
                addOption(":live-caching=400")
                if (currentUseTcp) {
                    addOption(":rtsp-tcp")
                }
                if (currentMuted) {
                    addOption(":no-audio")
                }
            }
            mp.media = media
            media.release()
            mp.volume = if (currentMuted) 0 else 100
            mp.play()
        }.isSuccess

        if (!started) {
            setOverlayState(error = true, message = "Stream unavailable")
            scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        cancelReconnect()
        val delayMs = when (retryCount) {
            0 -> 3_500L
            1 -> 6_000L
            else -> 10_000L
        }
        retryCount++
        val runnable = Runnable {
            if (isRunning && overlayRoot != null) {
                startStream()
            }
        }
        reconnectRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelReconnect() {
        reconnectRunnable?.let { mainHandler.removeCallbacks(it) }
        reconnectRunnable = null
    }

    private fun tearDownPlayer() {
        val mp = mediaPlayer ?: return
        mediaPlayer = null
        runCatching { mp.setEventListener(null) }
        runCatching { mp.detachViews() }
        videoContainer?.removeAllViews()
        VlcEngine.releaseExecutor.execute {
            runCatching { mp.stop() }
            runCatching { mp.release() }
        }
    }

    private fun removeOverlayWindow() {
        val root = overlayRoot ?: return
        overlayRoot = null
        videoContainer = null
        statusDot = null
        labelView = null
        statusView = null
        runCatching { windowManager?.removeViewImmediate(root) }
    }

    private fun dotDrawable(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun dpToPx(dp: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp.toFloat(),
        resources.displayMetrics
    ).toInt()

    companion object {
        private const val CHANNEL_ID = "hikview_floating_pip"
        private const val NOTIFICATION_ID = 4401
        private const val ACTION_START = "app.hikviewtv.FLOATING_PIP_START"
        private const val ACTION_STOP = "app.hikviewtv.FLOATING_PIP_STOP"
        private const val EXTRA_RTSP_URL = "rtsp_url"
        private const val EXTRA_CAMERA_LABEL = "camera_label"
        private const val EXTRA_USE_TCP = "use_tcp"
        private const val EXTRA_RTSP_URLS = "rtsp_urls"
        private const val EXTRA_CAMERA_LABELS = "camera_labels"
        private const val EXTRA_USE_TCP_LIST = "use_tcp_list"
        private const val EXTRA_START_INDEX = "start_index"
        private const val EXTRA_AUTO_CYCLE_ENABLED = "auto_cycle_enabled"
        private const val EXTRA_CYCLE_INTERVAL_SECONDS = "cycle_interval_seconds"
        private const val EXTRA_MUTED = "muted"
        private const val EXTRA_CORNER = "corner"
        private const val EXTRA_SIZE = "size"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var lastStartElapsedMs: Long = 0L
            private set

        fun start(
            context: Context,
            rtspUrls: List<String>,
            cameraLabels: List<String>,
            useTcpFlags: List<Boolean>,
            startIndex: Int,
            autoCycleEnabled: Boolean,
            cycleIntervalSeconds: Int,
            muted: Boolean,
            corner: PipCorner,
            size: PipSize
        ) {
            if (rtspUrls.isEmpty()) return
            val safeIdx = startIndex.coerceIn(0, rtspUrls.lastIndex)
            val intent = Intent(context, FloatingPipService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RTSP_URL, rtspUrls[safeIdx])
                putExtra(EXTRA_CAMERA_LABEL, cameraLabels.getOrElse(safeIdx) { "Camera" })
                putExtra(EXTRA_USE_TCP, useTcpFlags.getOrElse(safeIdx) { true })
                putStringArrayListExtra(EXTRA_RTSP_URLS, ArrayList(rtspUrls))
                putStringArrayListExtra(EXTRA_CAMERA_LABELS, ArrayList(cameraLabels))
                putExtra(EXTRA_USE_TCP_LIST, useTcpFlags.toBooleanArray())
                putExtra(EXTRA_START_INDEX, safeIdx)
                putExtra(EXTRA_AUTO_CYCLE_ENABLED, autoCycleEnabled)
                putExtra(EXTRA_CYCLE_INTERVAL_SECONDS, clampAutoCycleSeconds(cycleIntervalSeconds))
                putExtra(EXTRA_MUTED, muted)
                putExtra(EXTRA_CORNER, corner.name)
                putExtra(EXTRA_SIZE, size.name)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            if (!isRunning) return
            val intent = Intent(context, FloatingPipService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }
    }
}
