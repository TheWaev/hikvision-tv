package app.hikviewtv

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ApplicationProvider
import app.hikviewtv.nvr.NvrProfile
import app.hikviewtv.ui.HikViewTvTheme
import app.hikviewtv.ui.HikViewViewModel
import app.hikviewtv.ui.SetupScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class SetupNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createViewModel(): HikViewViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        return HikViewViewModel(app, startBackgroundTasks = false).apply {
            updateDraft {
                NvrProfile(
                    id = "test-nvr",
                    name = "House NVR",
                    host = "192.168.1.64",
                    httpPort = 80,
                    rtspPort = 554,
                    username = "admin",
                    password = "initialPassword"
                )
            }
        }
    }

    @Test
    fun focusingSetupFields_neverTriggersEditModeOrKeyboardInput() {
        val vm = createViewModel()
        composeRule.setContent {
            val state by vm.uiState.collectAsState()
            HikViewTvTheme {
                SetupScreen(state = state, viewModel = vm)
            }
        }

        // Before any click, no live TextField exists in the setup form
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)

        // Traversing D-pad focus across NVR Name -> IP -> Username -> Password must not enter edit mode
        val fields = listOf(
            "NVR Name field",
            "IP Address or Hostname field",
            "Username field",
            "Password field",
            "HTTP Port field"
        )
        for (field in fields) {
            composeRule.onNodeWithContentDescription(field).requestFocus()
            composeRule.waitForIdle()
            composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        }
    }

    @Test
    fun pressingOkOnPasswordField_opensEditDialog_andSavesOnDone() {
        val vm = createViewModel()
        composeRule.setContent {
            val state by vm.uiState.collectAsState()
            HikViewTvTheme {
                SetupScreen(state = state, viewModel = vm)
            }
        }

        composeRule.onNodeWithContentDescription("Password field").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Edit Password").assertIsDisplayed()
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(1)

        composeRule.onNode(hasSetTextAction()).performTextReplacement("newSecret123")
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()

        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        assertEquals("newSecret123", vm.uiState.value.draftProfile.password)
    }

    @Test
    fun editingPortField_allowsClearAndCommit_andCancelDiscardsChanges() {
        val vm = createViewModel()
        composeRule.setContent {
            val state by vm.uiState.collectAsState()
            HikViewTvTheme {
                SetupScreen(state = state, viewModel = vm)
            }
        }

        // Clear port 80 completely and enter 8080
        composeRule.onNodeWithContentDescription("HTTP Port field").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Edit HTTP Port").assertIsDisplayed()
        composeRule.onNodeWithText("Clear").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("8080")
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()
        assertEquals(8080, vm.uiState.value.draftProfile.httpPort)

        // Open again, edit to 9090, then Cancel -> keeps 8080
        composeRule.onNodeWithContentDescription("HTTP Port field").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Clear").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("9090")
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        assertEquals(8080, vm.uiState.value.draftProfile.httpPort)
    }
}
