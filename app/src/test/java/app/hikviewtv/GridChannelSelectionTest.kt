package app.hikviewtv

import app.hikviewtv.nvr.CameraChannel
import app.hikviewtv.nvr.NvrProfile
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
}
