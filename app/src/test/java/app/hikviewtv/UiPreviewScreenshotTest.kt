package app.hikviewtv

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.hikviewtv.nvr.CameraChannel
import app.hikviewtv.nvr.CameraRef
import app.hikviewtv.nvr.DiscoveredNvr
import app.hikviewtv.nvr.GridLayout
import app.hikviewtv.nvr.MultiNvrConfig
import app.hikviewtv.nvr.NvrProfile
import app.hikviewtv.nvr.RecordingClip
import app.hikviewtv.player.LocalPreviewVideoRenderer
import app.hikviewtv.ui.AppScreen
import app.hikviewtv.ui.AutoCycleDialog
import app.hikviewtv.ui.FullScreenCameraScreen
import app.hikviewtv.ui.GridCamerasPickerDialog
import app.hikviewtv.ui.HikViewTvTheme
import app.hikviewtv.ui.HikViewUiState
import app.hikviewtv.ui.HikViewViewModel
import app.hikviewtv.ui.LiveGridScreen
import app.hikviewtv.ui.NvrSwitcherDialog
import app.hikviewtv.ui.PlaybackScreen
import app.hikviewtv.ui.SetupScreen
import app.hikviewtv.ui.TvPalette
import app.hikviewtv.ui.TvTextEditDialog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class UiPreviewScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val outputDir: File? by lazy {
        val dirPath = System.getenv("HIKVIEW_PREVIEW_DIR") ?: System.getProperty("hikview.preview.dir")
        if (dirPath.isNullOrBlank()) null else File(dirPath).apply { mkdirs() }
    }

    private val sampleChannels = listOf(
        CameraChannel(id = 1, name = "Front Door"),
        CameraChannel(id = 2, name = "Driveway"),
        CameraChannel(id = 3, name = "Side Gate"),
        CameraChannel(id = 4, name = "Back Garden"),
        CameraChannel(id = 5, name = "Garage"),
        CameraChannel(id = 6, name = "Patio"),
        CameraChannel(id = 7, name = "Rear Alley")
    )

    private val baseProfile = NvrProfile(
        id = "demo-nvr",
        name = "DS-7608NI-K2/8P",
        host = "192.168.1.64",
        httpPort = 80,
        rtspPort = 554,
        username = "admin",
        password = "demo-password",
        gridLayout = GridLayout.GRID_2X2,
        autoCycleEnabled = true,
        autoCycleIntervalSeconds = 15
    )

    private val sampleClips = listOf(
        RecordingClip(
            trackId = 101,
            channelId = 1,
            startTimeIso = "2026-12-25T08:12:00Z",
            endTimeIso = "2026-12-25T08:15:30Z",
            startEpochMs = Instant.parse("2026-12-25T08:12:00Z").toEpochMilli(),
            endEpochMs = Instant.parse("2026-12-25T08:15:30Z").toEpochMilli(),
            playbackUri = "rtsp://demo/tracks/101"
        ),
        RecordingClip(
            trackId = 101,
            channelId = 1,
            startTimeIso = "2026-12-25T09:40:10Z",
            endTimeIso = "2026-12-25T09:42:05Z",
            startEpochMs = Instant.parse("2026-12-25T09:40:10Z").toEpochMilli(),
            endEpochMs = Instant.parse("2026-12-25T09:42:05Z").toEpochMilli(),
            playbackUri = "rtsp://demo/tracks/102"
        ),
        RecordingClip(
            trackId = 101,
            channelId = 1,
            startTimeIso = "2026-12-25T11:05:00Z",
            endTimeIso = "2026-12-25T11:09:45Z",
            startEpochMs = Instant.parse("2026-12-25T11:05:00Z").toEpochMilli(),
            endEpochMs = Instant.parse("2026-12-25T11:09:45Z").toEpochMilli(),
            playbackUri = "rtsp://demo/tracks/103"
        )
    )

    private fun createSilentViewModel(): HikViewViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        return HikViewViewModel(app, startBackgroundTasks = false)
    }

    private fun captureIfEnabled(
        fileName: String,
        isModalDialog: Boolean = false,
        content: @Composable () -> Unit
    ) {
        val dir = outputDir ?: return
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalPreviewVideoRenderer provides { url, modifier ->
                SimulatedCameraScene(rtspUrl = url, modifier = modifier)
            }) {
                HikViewTvTheme {
                    content()
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(120L)
        composeRule.waitForIdle()
        val node = if (isModalDialog) composeRule.onNode(isDialog()) else composeRule.onRoot()
        val bitmap = node.captureToImage().asAndroidBitmap()
        val outFile = File(dir, fileName)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
    }

    // ---- 720p Compact TV (1280x720 @ hdpi = 853x480dp, tightest Android TV viewport) ----

    @Test
    @Config(qualifiers = "w853dp-h480dp-land-hdpi")
    fun capture_720p_compact_liveGrid2x2() {
        val vm = createSilentViewModel()
        val state = HikViewUiState(
            screen = AppScreen.LiveGrid,
            activeProfile = baseProfile.copy(gridLayout = GridLayout.GRID_2X2),
            channels = sampleChannels
        )
        captureIfEnabled("720p_compact_live_2x2.png") {
            LiveGridScreen(state = state, viewModel = vm, showControlsOverlay = false, onDismissControls = {}, onEnterPip = {})
        }
    }

    @Test
    @Config(qualifiers = "w853dp-h480dp-land-hdpi")
    fun capture_720p_compact_setup() {
        val vm = createSilentViewModel()
        val state = HikViewUiState(
            screen = AppScreen.Setup,
            profiles = listOf(baseProfile),
            activeProfile = baseProfile,
            draftProfile = baseProfile,
            phoneSetupUrl = "http://192.168.1.42:8765",
            discoveredNvrs = listOf(
                DiscoveredNvr(ip = "192.168.1.64", httpPort = 80, model = "DS-7608NI-K2/8P", source = "Hikvision SADP")
            ),
            testStatusMessage = "Connected to DS-7608NI-K2/8P (7 cameras, RTSP port 554 OK)."
        )
        captureIfEnabled("720p_compact_setup.png") {
            SetupScreen(state = state, viewModel = vm)
        }
    }

    // ---- 1080p Standard Android TV / Chromecast 4K (1920x1080 @ xhdpi = 960x540dp) ----

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_1080p_liveGrid2x2() {
        val vm = createSilentViewModel()
        val state = HikViewUiState(
            screen = AppScreen.LiveGrid,
            activeProfile = baseProfile.copy(gridLayout = GridLayout.GRID_2X2),
            channels = sampleChannels
        )
        captureIfEnabled("1080p_live_2x2.png") {
            LiveGridScreen(state = state, viewModel = vm, showControlsOverlay = false, onDismissControls = {}, onEnterPip = {})
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_1080p_liveSpotlight1Plus7() {
        val vm = createSilentViewModel()
        val state = HikViewUiState(
            screen = AppScreen.LiveGrid,
            activeProfile = baseProfile.copy(gridLayout = GridLayout.SPOTLIGHT_1_PLUS_7),
            channels = sampleChannels
        )
        captureIfEnabled("1080p_live_1plus7.png") {
            LiveGridScreen(state = state, viewModel = vm, showControlsOverlay = false, onDismissControls = {}, onEnterPip = {})
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_1080p_setup() {
        val vm = createSilentViewModel()
        val state = HikViewUiState(
            screen = AppScreen.Setup,
            profiles = listOf(baseProfile),
            activeProfile = baseProfile,
            draftProfile = baseProfile,
            phoneSetupUrl = "http://192.168.1.42:8765",
            discoveredNvrs = listOf(
                DiscoveredNvr(ip = "192.168.1.64", httpPort = 80, model = "DS-7608NI-K2/8P", source = "Hikvision SADP")
            ),
            testStatusMessage = "Connected to DS-7608NI-K2/8P (7 cameras, RTSP port 554 OK)."
        )
        captureIfEnabled("1080p_setup.png") {
            SetupScreen(state = state, viewModel = vm)
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_1080p_setupEditDialog() {
        captureIfEnabled("1080p_setup_edit_dialog.png", isModalDialog = true) {
            TvTextEditDialog(
                label = "Password",
                placeholder = "NVR password",
                initialValue = "demo-password",
                isPassword = true,
                onConfirm = {},
                onDismiss = {}
            )
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_1080p_playback() {
        val vm = createSilentViewModel()
        val state = HikViewUiState(
            screen = AppScreen.Playback(1),
            activeProfile = baseProfile,
            channels = sampleChannels,
            playbackChannelId = 1,
            playbackDate = LocalDate.of(2026, 12, 25),
            recordings = sampleClips,
            selectedClip = sampleClips.first()
        )
        captureIfEnabled("1080p_playback.png") {
            PlaybackScreen(state = state, viewModel = vm)
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_1080p_fullScreen() {
        val vm = createSilentViewModel()
        val state = HikViewUiState(
            screen = AppScreen.FullScreen(0),
            activeProfile = baseProfile,
            channels = sampleChannels
        )
        captureIfEnabled("1080p_fullscreen.png") {
            FullScreenCameraScreen(state = state, channelIndex = 0, viewModel = vm, onEnterPip = {})
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_1080p_gridEditorDialog() {
        captureIfEnabled("1080p_grid_editor.png", isModalDialog = true) {
            GridCamerasPickerDialog(
                allChannels = sampleChannels,
                initialSelectedKeys = listOf("1", "2", "3", "4", "5", "6"),
                onSave = {},
                onDismiss = {}
            )
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_1080p_multiNvrLiveGrid() {
        val vm = createSilentViewModel()
        val houseNvr = baseProfile.copy(id = "nvr-house", name = "House NVR", host = "192.168.1.64")
        val garageNvr = baseProfile.copy(id = "nvr-garage", name = "Garage NVR", host = "192.168.1.65")
        val mixedChannels = listOf(
            CameraChannel(id = 1, name = "Front Door", profileId = houseNvr.id, profileName = "House"),
            CameraChannel(id = 1, name = "Garage Bay", profileId = garageNvr.id, profileName = "Garage"),
            CameraChannel(id = 2, name = "Driveway", profileId = houseNvr.id, profileName = "House"),
            CameraChannel(id = 2, name = "Rear Gate", profileId = garageNvr.id, profileName = "Garage"),
            CameraChannel(id = 3, name = "Back Garden", profileId = houseNvr.id, profileName = "House")
        )
        val state = HikViewUiState(
            screen = AppScreen.LiveGrid,
            profiles = listOf(houseNvr, garageNvr),
            activeProfile = houseNvr,
            isMultiNvrMode = true,
            multiNvrConfig = MultiNvrConfig(
                gridLayout = GridLayout.GRID_2X2,
                selectedCameras = listOf(
                    CameraRef(houseNvr.id, 1),
                    CameraRef(garageNvr.id, 1),
                    CameraRef(houseNvr.id, 2),
                    CameraRef(garageNvr.id, 2),
                    CameraRef(houseNvr.id, 3)
                ),
                autoCycleEnabled = true,
                autoCycleIntervalSeconds = 15
            ),
            channels = mixedChannels
        )
        captureIfEnabled("1080p_multi_nvr_grid.png") {
            LiveGridScreen(state = state, viewModel = vm, showControlsOverlay = false, onDismissControls = {}, onEnterPip = {})
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_1080p_nvrSwitcherDialog() {
        val houseNvr = baseProfile.copy(id = "nvr-house", name = "House NVR", host = "192.168.1.64")
        val garageNvr = baseProfile.copy(id = "nvr-garage", name = "Garage NVR", host = "192.168.1.65")
        captureIfEnabled("1080p_nvr_switcher.png", isModalDialog = true) {
            NvrSwitcherDialog(
                profiles = listOf(houseNvr, garageNvr),
                activeProfileId = houseNvr.id,
                isMultiNvrMode = true,
                onSelectMultiNvr = {},
                onSelectProfile = {},
                onAddNvr = {},
                onDismiss = {}
            )
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_1080p_autoCycleDialog() {
        captureIfEnabled("1080p_autocycle_dialog.png", isModalDialog = true) {
            AutoCycleDialog(
                layoutLabel = "2×2",
                cameraCount = 7,
                totalPages = 2,
                enabled = true,
                intervalSeconds = 15,
                onSetEnabled = {},
                onSetInterval = {},
                onDismiss = {}
            )
        }
    }

    @Test
    @Config(qualifiers = "w853dp-h480dp-land-hdpi")
    fun capture_720p_compact_playback() {
        val vm = createSilentViewModel()
        val state = HikViewUiState(
            screen = AppScreen.Playback(1),
            activeProfile = baseProfile,
            channels = sampleChannels,
            playbackChannelId = 1,
            playbackDate = LocalDate.of(2026, 12, 25),
            recordings = sampleClips,
            selectedClip = sampleClips.first()
        )
        captureIfEnabled("720p_compact_playback.png") {
            PlaybackScreen(state = state, viewModel = vm)
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun capture_brand_icon_and_banner() {
        captureIfEnabled("brand_icon_and_banner.png") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TvPalette.Bg)
                    .padding(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(36.dp),
                            border = BorderStroke(1.5.dp, TvPalette.Border),
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(164.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_background),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_foreground),
                                    contentDescription = "HikView TV App Icon",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Text(
                            text = "App Icon",
                            color = TvPalette.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.5.dp, TvPalette.Border),
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(width = 360.dp, height = 202.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.tv_banner),
                                contentDescription = "HikView TV Banner",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }
                        Text(
                            text = "Android TV Banner",
                            color = TvPalette.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // ---- Spacious 4K / High-density TV (1280x720dp @ tvdpi/hdpi) ----

    @Test
    @Config(qualifiers = "w1280dp-h720dp-land-mdpi")
    fun capture_spacious_liveSpotlight1Plus7() {
        val vm = createSilentViewModel()
        val state = HikViewUiState(
            screen = AppScreen.LiveGrid,
            activeProfile = baseProfile.copy(gridLayout = GridLayout.SPOTLIGHT_1_PLUS_7),
            channels = sampleChannels
        )
        captureIfEnabled("spacious_1280dp_live_1plus7.png") {
            LiveGridScreen(state = state, viewModel = vm, showControlsOverlay = false, onDismissControls = {}, onEnterPip = {})
        }
    }
}

@Composable
private fun SimulatedCameraScene(rtspUrl: String, modifier: Modifier = Modifier) {
    val seed = rtspUrl.hashCode().let { if (it < 0) -it else it }
    val palettes = listOf(
        Pair(Color(0xFF1E293B), Color(0xFF334155)),
        Pair(Color(0xFF1F2937), Color(0xFF374151)),
        Pair(Color(0xFF1C2434), Color(0xFF2D3A4F)),
        Pair(Color(0xFF1A262F), Color(0xFF2B4150)),
        Pair(Color(0xFF232531), Color(0xFF393E52)),
        Pair(Color(0xFF1D2824), Color(0xFF2D4039)),
        Pair(Color(0xFF25222C), Color(0xFF3A3548))
    )
    val (sky, ground) = palettes[seed % palettes.size]

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(sky, ground)))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Horizon line & subtle driveway/yard perspective geometry for realistic CCTV preview
            drawRect(
                color = Color.Black.copy(alpha = 0.28f),
                topLeft = Offset(0f, h * 0.56f),
                size = Size(w, h * 0.44f)
            )
            // Subtle architectural blocks
            drawRect(
                color = Color.White.copy(alpha = 0.06f),
                topLeft = Offset(w * 0.08f, h * 0.24f),
                size = Size(w * 0.34f, h * 0.32f)
            )
            drawRect(
                color = Color.White.copy(alpha = 0.04f),
                topLeft = Offset(w * 0.52f, h * 0.30f),
                size = Size(w * 0.38f, h * 0.26f)
            )
            // Subtle perspective lines
            drawLine(
                color = Color.White.copy(alpha = 0.08f),
                start = Offset(w * 0.35f, h * 0.56f),
                end = Offset(w * 0.05f, h),
                strokeWidth = 2f
            )
            drawLine(
                color = Color.White.copy(alpha = 0.08f),
                start = Offset(w * 0.65f, h * 0.56f),
                end = Offset(w * 0.95f, h),
                strokeWidth = 2f
            )
        }
    }
}
