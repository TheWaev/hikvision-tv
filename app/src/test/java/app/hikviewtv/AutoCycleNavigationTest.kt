package app.hikviewtv

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.hikviewtv.nvr.CameraChannel
import app.hikviewtv.nvr.NvrProfile
import app.hikviewtv.player.LocalPreviewVideoRenderer
import app.hikviewtv.ui.AppScreen
import app.hikviewtv.ui.FullScreenCameraScreen
import app.hikviewtv.ui.HikViewTvTheme
import app.hikviewtv.ui.HikViewViewModel
import app.hikviewtv.ui.PipCameraScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class AutoCycleNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val threeChannels = listOf(
        CameraChannel(id = 1, name = "Front Door"),
        CameraChannel(id = 2, name = "Driveway"),
        CameraChannel(id = 3, name = "Back Garden")
    )

    private val cyclingProfile = NvrProfile(
        id = "nvr-1",
        name = "House NVR",
        host = "192.168.1.64",
        username = "admin",
        password = "secret",
        autoCycleEnabled = true,
        autoCycleIntervalSeconds = 5
    )

    private fun createSeededViewModel(autoCycleEnabled: Boolean = true): HikViewViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        return HikViewViewModel(app, startBackgroundTasks = false).apply {
            setUiStateForTest {
                it.copy(
                    screen = AppScreen.FullScreen(0),
                    profiles = listOf(cyclingProfile.copy(autoCycleEnabled = autoCycleEnabled)),
                    activeProfile = cyclingProfile.copy(autoCycleEnabled = autoCycleEnabled),
                    channels = threeChannels,
                    focusedGridChannelIndex = 0
                )
            }
        }
    }

    @Test
    fun fullScreenAutoCycle_advancesCamerasAndWrapsAround() {
        val vm = createSeededViewModel(autoCycleEnabled = true)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalPreviewVideoRenderer provides { _, modifier -> Box(modifier) }) {
                HikViewTvTheme {
                    val state by vm.uiState.collectAsState()
                    val idx = (state.screen as? AppScreen.FullScreen)?.channelIndex ?: 0
                    FullScreenCameraScreen(
                        state = state,
                        channelIndex = idx,
                        viewModel = vm,
                        onEnterPip = {}
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("↻ 5s").assertIsDisplayed()
        composeRule.onNodeWithText("Cycle: 5s").assertIsDisplayed()
        assertEquals(AppScreen.FullScreen(0), vm.uiState.value.screen)

        // Advance 5 seconds -> moves to camera 2 (index 1)
        composeRule.mainClock.advanceTimeBy(5_100L)
        composeRule.waitForIdle()
        assertEquals(AppScreen.FullScreen(1), vm.uiState.value.screen)

        // Advance another 5 seconds -> moves to camera 3 (index 2)
        composeRule.mainClock.advanceTimeBy(5_100L)
        composeRule.waitForIdle()
        assertEquals(AppScreen.FullScreen(2), vm.uiState.value.screen)

        // Advance another 5 seconds -> wraps back to camera 1 (index 0)
        composeRule.mainClock.advanceTimeBy(5_100L)
        composeRule.waitForIdle()
        assertEquals(AppScreen.FullScreen(0), vm.uiState.value.screen)
    }

    @Test
    fun fullScreenAutoCycle_pausesWhenCycleButtonClicked() {
        val vm = createSeededViewModel(autoCycleEnabled = true)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalPreviewVideoRenderer provides { _, modifier -> Box(modifier) }) {
                HikViewTvTheme {
                    val state by vm.uiState.collectAsState()
                    val idx = (state.screen as? AppScreen.FullScreen)?.channelIndex ?: 0
                    FullScreenCameraScreen(
                        state = state,
                        channelIndex = idx,
                        viewModel = vm,
                        onEnterPip = {}
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cycle: 5s").performClick()
        composeRule.mainClock.advanceTimeBy(10_000L)
        composeRule.waitForIdle()

        assertEquals(false, vm.uiState.value.activeAutoCycleEnabled)
        assertEquals(AppScreen.FullScreen(0), vm.uiState.value.screen)
    }

    @Test
    fun pipCameraScreen_autoCyclesCamerasAndShowsCycleIndicator() {
        val vm = createSeededViewModel(autoCycleEnabled = true)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalPreviewVideoRenderer provides { _, modifier -> Box(modifier) }) {
                HikViewTvTheme {
                    val state by vm.uiState.collectAsState()
                    PipCameraScreen(
                        state = state,
                        channelIndex = vm.currentSingleCameraIndex(),
                        viewModel = vm
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("01 Front Door · 1/3 ↻").assertIsDisplayed()

        // After 5 seconds PiP automatically advances to camera 2
        composeRule.mainClock.advanceTimeBy(5_100L)
        composeRule.waitForIdle()
        assertEquals(1, vm.currentSingleCameraIndex())
        composeRule.onNodeWithText("02 Driveway · 2/3 ↻").assertIsDisplayed()
    }
}
