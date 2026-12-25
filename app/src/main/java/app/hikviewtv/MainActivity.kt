package app.hikviewtv

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.hikviewtv.ui.AppScreen
import app.hikviewtv.ui.FullScreenCameraScreen
import app.hikviewtv.ui.HikViewTvTheme
import app.hikviewtv.ui.HikViewViewModel
import app.hikviewtv.ui.LiveGridScreen
import app.hikviewtv.ui.PlaybackScreen
import app.hikviewtv.ui.SetupScreen
import app.hikviewtv.ui.TvPalette

class MainActivity : ComponentActivity() {

    private val viewModel: HikViewViewModel by viewModels()
    private var showGridControls by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep Android TV awake while monitoring live cameras
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        setContent {
            HikViewTvTheme {
                val state by viewModel.uiState.collectAsState()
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
                            onDismissControls = { showGridControls = false }
                        )
                    }
                    is AppScreen.FullScreen -> {
                        FullScreenCameraScreen(
                            state = state,
                            channelIndex = screen.channelIndex,
                            viewModel = viewModel
                        )
                    }
                    is AppScreen.Playback -> {
                        PlaybackScreen(state = state, viewModel = viewModel)
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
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
}
