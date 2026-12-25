package app.hikviewtv.nvr

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class GridLayout(val columns: Int, val rows: Int, val label: String) {
    SINGLE(1, 1, "1×1"),
    GRID_2X2(2, 2, "2×2"),
    GRID_3X3(3, 3, "3×3"),
    GRID_4X4(4, 4, "4×4");

    val pageSize: Int get() = columns * rows
}

@Serializable
enum class PipCorner(val label: String) {
    BOTTOM_RIGHT("Bottom-Right"),
    TOP_RIGHT("Top-Right"),
    BOTTOM_LEFT("Bottom-Left"),
    TOP_LEFT("Top-Left");

    fun next(): PipCorner = entries[(ordinal + 1) % entries.size]
}

@Serializable
enum class PipSize(val label: String, val widthDp: Int, val heightDp: Int) {
    SMALL("Small", 256, 144),
    MEDIUM("Medium", 320, 180),
    LARGE("Large", 400, 225);

    fun next(): PipSize = entries[(ordinal + 1) % entries.size]
}

@Serializable
data class NvrProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Hikvision NVR",
    val host: String = "",
    val httpPort: Int = 80,
    val rtspPort: Int = 554,
    val useHttps: Boolean = false,
    val username: String = "admin",
    val password: String = "",
    val fallbackChannelCount: Int = 4,
    val useTcpTransport: Boolean = true,
    val preferSubStreamInFullScreen: Boolean = false,
    val gridLayout: GridLayout = GridLayout.GRID_2X2,
    val gridChannelIds: List<Int> = emptyList(),
    val pipCorner: PipCorner = PipCorner.BOTTOM_RIGHT,
    val pipSize: PipSize = PipSize.MEDIUM
) {
    val httpScheme: String get() = if (useHttps) "https" else "http"

    val baseHttpUrl: String
        get() = "$httpScheme://${host.trim()}:$httpPort"
}

data class CameraChannel(
    val id: Int,
    val name: String,
    val online: Boolean = true,
    val mainStreamId: Int = id * 100 + 1,
    val subStreamId: Int = id * 100 + 2,
    val supportsPtz: Boolean = true
) {
    val displayNumber: String get() = id.toString().padStart(2, '0')
}

data class DeviceInfo(
    val deviceName: String,
    val model: String,
    val serialNumber: String,
    val firmwareVersion: String
)

data class RecordingClip(
    val trackId: Int,
    val channelId: Int,
    val startTimeIso: String,
    val endTimeIso: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val playbackUri: String
) {
    val durationSeconds: Long
        get() = ((endEpochMs - startEpochMs) / 1000L).coerceAtLeast(0L)
}

data class DiscoveredNvr(
    val ip: String,
    val httpPort: Int = 80,
    val model: String = "Hikvision NVR",
    val deviceName: String = "",
    val serialNumber: String = "",
    val source: String = "Hikvision SADP"
) {
    val displayTitle: String
        get() = listOf(deviceName, model)
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: "Hikvision NVR"
}
