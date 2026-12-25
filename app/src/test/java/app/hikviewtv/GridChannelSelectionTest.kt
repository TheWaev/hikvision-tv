package app.hikviewtv

import app.hikviewtv.nvr.CameraChannel
import app.hikviewtv.nvr.GridLayout
import app.hikviewtv.nvr.MAX_AUTO_CYCLE_SECONDS
import app.hikviewtv.nvr.MIN_AUTO_CYCLE_SECONDS
import app.hikviewtv.nvr.NvrProfile
import app.hikviewtv.nvr.clampAutoCycleSeconds
import app.hikviewtv.nvr.formatAutoCycleSeconds
import app.hikviewtv.nvr.nextAutoCyclePreset
import app.hikviewtv.ui.HikViewUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class GridChannelSelectionTest {

    private val sampleChannels = listOf(
        CameraChannel(id = 1, name = "2-Front Drive"),
        CameraChannel(id = 2, name = "3-Front Left"),
        CameraChannel(id = 3, name = "4-Side Alley"),
        CameraChannel(id = 7, name = "1-Front Door")
    )

    @Test
    fun emptyGridChannelIdsShowsAllInDefaultOrder() {
        val state = HikViewUiState(
            activeProfile = NvrProfile(gridChannelIds = emptyList()),
            channels = sampleChannels
        )
        assertEquals(listOf(1, 2, 3, 7), state.gridChannels.map { it.id })
    }

    @Test
    fun customGridChannelIdsFiltersAndReorders() {
        val state = HikViewUiState(
            activeProfile = NvrProfile(gridChannelIds = listOf(7, 1, 2)),
            channels = sampleChannels
        )
        assertEquals(listOf(7, 1, 2), state.gridChannels.map { it.id })
        assertEquals("1-Front Door", state.gridChannels.first().name)
    }

    @Test
    fun unknownSavedIdsAreIgnoredAndEmptyMatchFallsBackToAll() {
        val partial = HikViewUiState(
            activeProfile = NvrProfile(gridChannelIds = listOf(99, 7, 1)),
            channels = sampleChannels
        )
        assertEquals(listOf(7, 1), partial.gridChannels.map { it.id })

        val noneMatch = HikViewUiState(
            activeProfile = NvrProfile(gridChannelIds = listOf(98, 99)),
            channels = sampleChannels
        )
        assertEquals(listOf(1, 2, 3, 7), noneMatch.gridChannels.map { it.id })
    }

    @Test
    fun totalGridPagesCalculatesCorrectlyForSevenCameras() {
        val sevenCams = (1..7).map { CameraChannel(id = it, name = "Cam $it") }
        val twoByTwo = HikViewUiState(
            activeProfile = NvrProfile(gridLayout = GridLayout.GRID_2X2),
            channels = sevenCams
        )
        assertEquals(2, twoByTwo.totalGridPages)

        val threeByThree = HikViewUiState(
            activeProfile = NvrProfile(gridLayout = GridLayout.GRID_3X3),
            channels = sevenCams
        )
        assertEquals(1, threeByThree.totalGridPages)

        val single = HikViewUiState(
            activeProfile = NvrProfile(gridLayout = GridLayout.SINGLE),
            channels = sevenCams
        )
        assertEquals(7, single.totalGridPages)

        val spotlight = HikViewUiState(
            activeProfile = NvrProfile(gridLayout = GridLayout.SPOTLIGHT_1_PLUS_7),
            channels = sevenCams,
            spotlightChannelId = 5
        )
        assertEquals(1, spotlight.totalGridPages)
        assertEquals(listOf(5, 1, 2, 3, 4, 6, 7), spotlight.displayGridChannels.map { it.id })
    }

    @Test
    fun autoCycleDurationFormattingAndClamping() {
        assertEquals(MIN_AUTO_CYCLE_SECONDS, clampAutoCycleSeconds(1))
        assertEquals(MAX_AUTO_CYCLE_SECONDS, clampAutoCycleSeconds(999))
        assertEquals("15s", formatAutoCycleSeconds(15))
        assertEquals("1m", formatAutoCycleSeconds(60))
        assertEquals("1m 30s", formatAutoCycleSeconds(90))
        assertEquals("5m", formatAutoCycleSeconds(300))
        assertEquals(20, nextAutoCyclePreset(15))
        assertEquals(5, nextAutoCyclePreset(300))
    }
}
