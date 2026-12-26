package app.hikviewtv

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.hikviewtv.nvr.formatAutoCycleSeconds
import app.hikviewtv.player.FloatingPipService
import app.hikviewtv.ui.AppScreen
import app.hikviewtv.ui.FullScreenCameraScreen
import app.hikviewtv.ui.HikViewTvTheme
import app.hikviewtv.ui.HikViewViewModel
import app.hikviewtv.ui.LiveGridScreen
import app.hikviewtv.ui.PipCameraScreen
import app.hikviewtv.ui.PlaybackScreen
import app.hikviewtv.ui.SetupScreen
import app.hikviewtv.ui.TvPalette
import app.hikviewtv.ui.TvPillButton

class MainActivity : ComponentActivity() {

    private val viewModel: HikViewViewModel by viewModels()
    private var showGridControls by mutableStateOf(false)
    private var inPipMode by mutableStateOf(false)
    private var showOverlayPermissionDialog by mutableStateOf(false)
    private var pendingOverlayChannelIndex by mutableIntStateOf(0)

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PREV -> {
                    viewModel.stepFullScreenChannel(-1)
                    updatePipParams()
                }
                ACTION_PIP_NEXT -> {
                    viewModel.stepFullScreenChannel(1)
                    updatePipParams()
                }
                ACTION_PIP_TOGGLE_MUTE -> {
                    viewModel.toggleLiveMuted()
                    updatePipParams()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep Android TV awake while monitoring live cameras
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
        inPipMode = isInPictureInPictureMode

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PREV)
            addAction(ACTION_PIP_NEXT)
            addAction(ACTION_PIP_TOGGLE_MUTE)
        }
        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setContent {
            HikViewTvTheme {
                val state by viewModel.uiState.collectAsState()

                val canHandleBack = !inPipMode && (
                    showOverlayPermissionDialog ||
                        state.screen is AppScreen.Playback ||
                        (state.screen is AppScreen.Setup && state.activeProfile?.host?.isNotBlank() == true)
                    )
                BackHandler(enabled = canHandleBack) {
                    if (showOverlayPermissionDialog) {
                        showOverlayPermissionDialog = false
                    } else {
                        viewModel.openLiveGrid()
                    }
                }

                // Keep Android 12+ auto-PiP params synced with current screen and camera
                LaunchedEffect(state.screen, state.channels.size, state.liveMuted, state.focusedGridChannelIndex) {
                    updatePipParams()
                }

                if (inPipMode && state.channels.isNotEmpty()) {
                    val pipIdx = viewModel.currentSingleCameraIndex()
                    PipCameraScreen(
                        state = state,
                        channelIndex = pipIdx,
                        viewModel = viewModel
                    )
                } else {
                    when (val screen = state.screen) {
                        AppScreen.Loading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(TvPalette.Bg),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = TvPalette.Accent)
                            }
                        }
                        AppScreen.Setup -> {
                            SetupScreen(state = state, viewModel = viewModel)
                        }
                        AppScreen.LiveGrid -> {
                            LiveGridScreen(
                                state = state,
                                viewModel = viewModel,
                                showControlsOverlay = showGridControls,
                                onDismissControls = { showGridControls = false },
                                onEnterPip = { idx -> enterCameraPip(idx) }
                            )
                        }
                        is AppScreen.FullScreen -> {
                            FullScreenCameraScreen(
                                state = state,
                                channelIndex = screen.channelIndex,
                                viewModel = viewModel,
                                onEnterPip = { idx -> enterCameraPip(idx) }
                            )
                        }
                        is AppScreen.Playback -> {
                            PlaybackScreen(state = state, viewModel = viewModel)
                        }
                    }

                    if (showOverlayPermissionDialog) {
                        Dialog(
                            onDismissRequest = { showOverlayPermissionDialog = false },
                            properties = DialogProperties(
                                usePlatformDefaultWidth = false,
                                dismissOnBackPress = true,
                                dismissOnClickOutside = false
                            )
                        ) {
                            val openBtnFocus = remember { FocusRequester() }
                            LaunchedEffect(Unit) {
                                kotlinx.coroutines.delay(60L)
                                runCatching { openBtnFocus.requestFocus() }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.56f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = TvPalette.Surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.5.dp, TvPalette.BorderStrong),
                                    shadowElevation = 10.dp,
                                    modifier = Modifier
                                        .widthIn(max = 640.dp)
                                        .padding(32.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(28.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Enable Floating Camera (PiP)",
                                            color = TvPalette.TextPrimary,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Chromecast with Google TV 4K does not include built-in PiP, so HikView TV floats a corner camera window using the Display over other apps permission.",
                                            color = TvPalette.TextSecondary,
                                            fontSize = 15.sp,
                                            lineHeight = 21.sp
                                        )
                                        Surface(
                                            color = TvPalette.SurfaceHigh,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "One-time setup:\nSettings → Apps → Special app access → Display over other apps → HikView TV → Allow",
                                                color = TvPalette.TextPrimary,
                                                fontSize = 14.sp,
                                                lineHeight = 20.sp,
                                                modifier = Modifier.padding(14.dp)
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TvPillButton(
                                                label = "Open Overlay Settings",
                                                icon = Icons.Default.Settings,
                                                primary = true,
                                                modifier = Modifier.focusRequester(openBtnFocus),
                                                onClick = { openOverlayPermissionSettings() }
                                            )
                                            TvPillButton(
                                                label = "I Enabled It — Start PiP",
                                                icon = Icons.Default.PictureInPictureAlt,
                                                onClick = {
                                                    if (Settings.canDrawOverlays(this@MainActivity)) {
                                                        showOverlayPermissionDialog = false
                                                        startFloatingOverlayPip(pendingOverlayChannelIndex)
                                                    } else {
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            "Display over other apps is still off for HikView TV.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            )
                                            TvPillButton(
                                                label = "Cancel",
                                                onClick = { showOverlayPermissionDialog = false }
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
    }

    override fun onResume() {
        super.onResume()
        // If user returns from Overlay Settings after granting permission, launch floating PiP automatically
        if (showOverlayPermissionDialog && Settings.canDrawOverlays(this)) {
            showOverlayPermissionDialog = false
            startFloatingOverlayPip(pendingOverlayChannelIndex)
            return
        }
        // Reopening HikView TV cleanly closes any active floating overlay so RAM stays free for the grid
        if (FloatingPipService.isRunning &&
            SystemClock.elapsedRealtime() - FloatingPipService.lastStartElapsedMs > 1_500L
        ) {
            FloatingPipService.stop(this)
            Toast.makeText(this, "Floating camera closed", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        super.onDestroy()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipMode = isInPictureInPictureMode
        if (!isInPictureInPictureMode) {
            hideSystemBars()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Fallback for Android TV 8-11 where setAutoEnterEnabled is unavailable
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val state = viewModel.uiState.value
            if (state.screen is AppScreen.FullScreen && state.channels.isNotEmpty()) {
                enterCameraPip(state.screen.channelIndex)
            }
        }
    }

    private fun enterCameraPip(channelIndex: Int) {
        val state = viewModel.uiState.value
        if (state.channels.isEmpty()) return

        // Use native Android TV PiP when the device supports it; otherwise fall back to
        // a floating corner camera overlay (works on Chromecast with Google TV 4K).
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            viewModel.openFullScreen(channelIndex)
            val params = buildPipParams(autoEnter = true)
            val entered = runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
            if (entered) return
        }

        if (Settings.canDrawOverlays(this)) {
            startFloatingOverlayPip(channelIndex)
        } else {
            pendingOverlayChannelIndex = channelIndex
            showOverlayPermissionDialog = true
        }
    }

    private fun startFloatingOverlayPip(channelIndex: Int) {
        val state = viewModel.uiState.value
        val visible = state.gridChannels
        if (visible.isEmpty()) return
        val safeIdx = channelIndex.coerceIn(0, visible.lastIndex)
        val selectedChannel = visible[safeIdx]
        val selectedProfile = state.resolveProfileFor(selectedChannel) ?: return
        val pipPrefsProfile = state.activeProfile ?: selectedProfile

        val urls = mutableListOf<String>()
        val labels = mutableListOf<String>()
        val tcpFlags = mutableListOf<Boolean>()
        var mappedStartIndex = 0

        visible.forEachIndexed { idx, ch ->
            val chProfile = state.resolveProfileFor(ch) ?: return@forEachIndexed
            val url = viewModel.buildLiveRtspUrl(ch, subStream = true)
            if (url.isBlank()) return@forEachIndexed
            if (idx == safeIdx) {
                mappedStartIndex = urls.size
            }
            urls += url
            labels += if (state.isMultiNvrMode && ch.profileName.isNotBlank()) {
                "${ch.profileName} · ${ch.displayNumber} ${ch.name}"
            } else {
                "${ch.displayNumber} ${ch.name}"
            }
            tcpFlags += chProfile.useTcpTransport
        }
        if (urls.isEmpty()) return

        val cycleEnabled = state.activeAutoCycleEnabled && urls.size > 1
        val cycleSecs = state.activeAutoCycleIntervalSeconds

        FloatingPipService.start(
            context = this,
            rtspUrls = urls,
            cameraLabels = labels,
            useTcpFlags = tcpFlags,
            startIndex = mappedStartIndex,
            autoCycleEnabled = cycleEnabled,
            cycleIntervalSeconds = cycleSecs,
            muted = state.liveMuted,
            corner = pipPrefsProfile.pipCorner,
            size = pipPrefsProfile.pipSize
        )
        val toastText = if (cycleEnabled) {
            "Floating ${selectedChannel.name} (cycling ${urls.size} cams every ${formatAutoCycleSeconds(cycleSecs)}) — reopen HikView TV to close"
        } else {
            "Floating ${selectedChannel.name} — reopen HikView TV to close"
        }
        Toast.makeText(this, toastText, Toast.LENGTH_LONG).show()
        moveTaskToBack(true)
    }

    private fun openOverlayPermissionSettings() {
        val intents = listOf(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            val launched = runCatching { startActivity(intent) }.isSuccess
            if (launched) return
        }
        Toast.makeText(
            this,
            "Open Settings → Apps → Special app access → Display over other apps",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun updatePipParams() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val state = viewModel.uiState.value
        val allowAutoEnter = state.screen is AppScreen.FullScreen && state.channels.isNotEmpty()
        runCatching {
            setPictureInPictureParams(buildPipParams(autoEnter = allowAutoEnter))
        }
    }

    private fun buildPipParams(autoEnter: Boolean): PictureInPictureParams {
        val state = viewModel.uiState.value
        val channel = state.gridChannels.getOrNull(viewModel.currentSingleCameraIndex())
        val title = channel?.let { "${it.displayNumber} ${it.name}" } ?: "HikView TV"

        val actions = listOf(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_previous),
                "Previous",
                "Previous camera",
                PendingIntent.getBroadcast(
                    this,
                    101,
                    Intent(ACTION_PIP_PREV).setPackage(packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            ),
            RemoteAction(
                Icon.createWithResource(
                    this,
                    if (state.liveMuted) android.R.drawable.ic_lock_silent_mode else android.R.drawable.ic_lock_silent_mode_off
                ),
                if (state.liveMuted) "Unmute" else "Mute",
                if (state.liveMuted) "Turn sound on" else "Turn sound off",
                PendingIntent.getBroadcast(
                    this,
                    102,
                    Intent(ACTION_PIP_TOGGLE_MUTE).setPackage(packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            ),
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_next),
                "Next",
                "Next camera",
                PendingIntent.getBroadcast(
                    this,
                    103,
                    Intent(ACTION_PIP_NEXT).setPackage(packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(actions)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(false)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            builder.setTitle(title)
            builder.setExpandedAspectRatio(Rational(16, 9))
        }
        return builder.build()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (inPipMode) return super.onKeyDown(keyCode, event)
        val screen = viewModel.uiState.value.screen

        // Number keys 1..9 jump directly to cameras in Live Grid or Full Screen
        if (screen is AppScreen.LiveGrid || screen is AppScreen.FullScreen) {
            val digit = when (keyCode) {
                KeyEvent.KEYCODE_1 -> 1
                KeyEvent.KEYCODE_2 -> 2
                KeyEvent.KEYCODE_3 -> 3
                KeyEvent.KEYCODE_4 -> 4
                KeyEvent.KEYCODE_5 -> 5
                KeyEvent.KEYCODE_6 -> 6
                KeyEvent.KEYCODE_7 -> 7
                KeyEvent.KEYCODE_8 -> 8
                KeyEvent.KEYCODE_9 -> 9
                else -> null
            }
            if (digit != null) {
                viewModel.openChannelByNumber(digit)
                return true
            }
        }

        if (screen is AppScreen.LiveGrid || screen is AppScreen.FullScreen) {
            when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    val ui = viewModel.uiState.value
                    val canCycle = if (screen is AppScreen.FullScreen) {
                        ui.gridChannels.size > 1
                    } else {
                        ui.totalGridPages > 1
                    }
                    if (canCycle) {
                        val enabled = when (keyCode) {
                            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                                viewModel.setAutoCycleEnabled(false)
                                false
                            }
                            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                                viewModel.setAutoCycleEnabled(true)
                                true
                            }
                            else -> viewModel.toggleAutoCycle()
                        }
                        val secs = ui.activeAutoCycleIntervalSeconds
                        Toast.makeText(
                            this,
                            if (enabled) "Auto-cycle on (every ${formatAutoCycleSeconds(secs)})" else "Auto-cycle paused",
                            Toast.LENGTH_SHORT
                        ).show()
                        return true
                    }
                }
            }
        }

        if (screen is AppScreen.LiveGrid) {
            when (keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> {
                    viewModel.stepGridPage(1, manual = true)
                    return true
                }
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> {
                    viewModel.stepGridPage(-1, manual = true)
                    return true
                }
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> {
                    showGridControls = !showGridControls
                    return true
                }
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    companion object {
        private const val ACTION_PIP_PREV = "app.hikviewtv.ACTION_PIP_PREV"
        private const val ACTION_PIP_NEXT = "app.hikviewtv.ACTION_PIP_NEXT"
        private const val ACTION_PIP_TOGGLE_MUTE = "app.hikviewtv.ACTION_PIP_TOGGLE_MUTE"
    }
}
