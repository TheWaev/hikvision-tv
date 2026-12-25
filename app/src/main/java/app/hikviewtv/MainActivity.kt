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
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.hikviewtv.ui.AppScreen
import app.hikviewtv.ui.FullScreenCameraScreen
import app.hikviewtv.ui.HikViewTvTheme
import app.hikviewtv.ui.HikViewViewModel
import app.hikviewtv.ui.LiveGridScreen
import app.hikviewtv.ui.PipCameraScreen
import app.hikviewtv.ui.PlaybackScreen
import app.hikviewtv.ui.SetupScreen
import app.hikviewtv.ui.TvPalette

class MainActivity : ComponentActivity() {

    private val viewModel: HikViewViewModel by viewModels()
    private var showGridControls by mutableStateOf(false)
    private var inPipMode by mutableStateOf(false)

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
                }
            }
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
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            Toast.makeText(this, "Picture-in-Picture is not supported on this device.", Toast.LENGTH_SHORT).show()
            return
        }
        viewModel.openFullScreen(channelIndex)
        val params = buildPipParams(autoEnter = true)
        val entered = runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
        if (!entered) {
            Toast.makeText(this, "Could not start Picture-in-Picture.", Toast.LENGTH_SHORT).show()
        }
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
        val channel = state.channels.getOrNull(viewModel.currentSingleCameraIndex())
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

        if (screen is AppScreen.LiveGrid) {
            when (keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> {
                    viewModel.stepGridPage(1)
                    return true
                }
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> {
                    viewModel.stepGridPage(-1)
                    return true
                }
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> {
                    showGridControls = !showGridControls
                    return true
                }
            }
        }

        if (keyCode == KeyEvent.KEYCODE_BACK) {
            when (screen) {
                is AppScreen.Playback -> {
                    viewModel.openLiveGrid()
                    return true
                }
                is AppScreen.Setup -> {
                    if (viewModel.uiState.value.activeProfile?.host?.isNotBlank() == true) {
                        viewModel.openLiveGrid()
                        return true
                    }
                }
                else -> Unit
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
