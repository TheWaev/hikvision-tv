package app.hikviewtv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.hikviewtv.nvr.formatAutoCycleSeconds
import app.hikviewtv.nvr.nextAutoCyclePreset
import app.hikviewtv.setup.QrCodeGenerator
import kotlinx.coroutines.delay

@Composable
fun SetupScreen(
    state: HikViewUiState,
    viewModel: HikViewViewModel
) {
    val draft = state.draftProfile
    val qrBitmap = remember(state.phoneSetupUrl) {
        state.phoneSetupUrl?.let { QrCodeGenerator.generateBitmap(it, 280) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvPalette.Bg)
    ) {
        // Clean white top header bar with Hikvision Red accent line
        Surface(
            color = TvPalette.Surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(TvPalette.Accent)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (state.activeProfile != null && state.activeProfile.host.isNotBlank()) {
                            TvPillButton(
                                label = "Back to Live",
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                compact = true,
                                onClick = { viewModel.openLiveGrid() }
                            )
                        }
                        Column {
                            Text(
                                text = "HikView TV Setup",
                                color = TvPalette.TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Connect to your Hikvision NVR on LAN, VPN, or DDNS",
                                color = TvPalette.TextSecondary,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.canUseMultiNvr) {
                            TvPillButton(
                                label = "All NVRs",
                                icon = Icons.Default.GridView,
                                primary = true,
                                compact = true,
                                onClick = { viewModel.openMultiNvrView() }
                            )
                        }
                        state.profiles.take(3).forEach { prof ->
                            TvPillButton(
                                label = prof.name,
                                selected = prof.id == draft.id,
                                compact = true,
                                onClick = { viewModel.openSetup(prof) }
                            )
                        }
                        if (state.profiles.isNotEmpty()) {
                            TvPillButton(
                                label = "New NVR",
                                icon = Icons.Default.Add,
                                compact = true,
                                onClick = { viewModel.createNewProfile() }
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = TvPalette.Border)
            }
        }

        // Main two-column TV layout
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Left column: Phone QR Setup + Auto-discovered local NVRs
            Column(
                modifier = Modifier
                    .weight(0.41f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Phone QR setup card
                Surface(
                    color = TvPalette.Surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TvPalette.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (qrBitmap != null) {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, TvPalette.Border)
                            ) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "Phone setup QR code",
                                    modifier = Modifier
                                        .size(104.dp)
                                        .padding(5.dp)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .background(TvPalette.SurfaceHigh, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCode2,
                                    contentDescription = null,
                                    tint = TvPalette.TextSecondary,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Quick Phone Setup",
                                color = TvPalette.Accent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (state.phoneSetupUrl != null) {
                                    "Scan on the same Wi-Fi to enter NVR details from your phone:"
                                } else {
                                    "Connect the TV to Wi-Fi or Ethernet to enable phone QR setup."
                                },
                                color = TvPalette.TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                            if (state.phoneSetupUrl != null) {
                                Spacer(Modifier.height(6.dp))
                                Surface(
                                    color = TvPalette.SurfaceHigh,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = state.phoneSetupUrl,
                                        color = TvPalette.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Auto-discovery card
                Surface(
                    color = TvPalette.Surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TvPalette.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WifiFind,
                                    contentDescription = null,
                                    tint = TvPalette.Accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = "NVRs on Network",
                                    color = TvPalette.TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TvPillButton(
                                label = if (state.isScanningLan) "Scanning..." else "Scan",
                                icon = Icons.Default.Search,
                                compact = true,
                                enabled = !state.isScanningLan,
                                onClick = { viewModel.scanLocalNetwork() }
                            )
                        }

                        if (state.isScanningLan) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = TvPalette.Accent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Listening for Hikvision SADP and ONVIF...",
                                    color = TvPalette.TextSecondary,
                                    fontSize = 12.5.sp
                                )
                            }
                        } else if (state.discoveredNvrs.isEmpty()) {
                            Text(
                                text = "No NVRs answered yet. Press Scan, or enter the IP address on the right.",
                                color = TvPalette.TextSecondary,
                                fontSize = 12.5.sp
                            )
                        } else {
                            state.discoveredNvrs.forEach { nvr ->
                                TvFocusableCard(
                                    onClick = { viewModel.applyDiscoveredNvr(nvr) },
                                    modifier = Modifier.fillMaxWidth(),
                                    selected = draft.host == nvr.ip,
                                    containerColor = TvPalette.SurfaceHigh
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Router,
                                            contentDescription = null,
                                            tint = TvPalette.Accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = nvr.displayTitle,
                                                color = TvPalette.TextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${nvr.ip}:${nvr.httpPort} • ${nvr.source}",
                                                color = TvPalette.TextSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Right column: Direct D-pad configuration form with PINNED footer CTA bar
            Surface(
                color = TvPalette.Surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, TvPalette.Border),
                modifier = Modifier
                    .weight(0.59f)
                    .fillMaxHeight()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Scrollable fields area
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = "Use D-pad to move between fields · Press OK to edit",
                            color = TvPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SetupTextField(
                                value = draft.name,
                                onValueChange = { v -> viewModel.updateDraft { it.copy(name = v) } },
                                label = "NVR Name",
                                placeholder = "e.g. House NVR",
                                modifier = Modifier.weight(1f)
                            )
                            SetupTextField(
                                value = draft.host,
                                onValueChange = { v -> viewModel.updateDraft { it.copy(host = v) } },
                                label = "IP Address or Hostname",
                                placeholder = "e.g. 192.168.1.64",
                                modifier = Modifier.weight(1.25f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SetupTextField(
                                value = draft.username,
                                onValueChange = { v -> viewModel.updateDraft { it.copy(username = v) } },
                                label = "Username",
                                placeholder = "admin",
                                modifier = Modifier.weight(1f)
                            )
                            SetupTextField(
                                value = draft.password,
                                onValueChange = { v -> viewModel.updateDraft { it.copy(password = v) } },
                                label = "Password",
                                placeholder = "NVR password",
                                isPassword = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SetupTextField(
                                value = draft.httpPort.toString(),
                                onValueChange = { v ->
                                    val num = v.filter { it.isDigit() }.toIntOrNull()
                                    if (num != null) viewModel.updateDraft { it.copy(httpPort = num.coerceIn(1, 65535)) }
                                },
                                label = "HTTP Port",
                                placeholder = "80",
                                keyboardType = KeyboardType.Number,
                                digitsOnly = true,
                                modifier = Modifier.weight(1f)
                            )
                            SetupTextField(
                                value = draft.rtspPort.toString(),
                                onValueChange = { v ->
                                    val num = v.filter { it.isDigit() }.toIntOrNull()
                                    if (num != null) viewModel.updateDraft { it.copy(rtspPort = num.coerceIn(1, 65535)) }
                                },
                                label = "RTSP Port",
                                placeholder = "554",
                                keyboardType = KeyboardType.Number,
                                digitsOnly = true,
                                modifier = Modifier.weight(1f)
                            )
                            SetupTextField(
                                value = draft.fallbackChannelCount.toString(),
                                onValueChange = { v ->
                                    val num = v.filter { it.isDigit() }.toIntOrNull()
                                    if (num != null) viewModel.updateDraft { it.copy(fallbackChannelCount = num.coerceIn(1, 32)) }
                                },
                                label = "Fallback Cams",
                                placeholder = "4",
                                keyboardType = KeyboardType.Number,
                                digitsOnly = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Transport & stream quality toggles
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvPillButton(
                                label = if (draft.useTcpTransport) "RTSP: TCP" else "RTSP: UDP",
                                selected = draft.useTcpTransport,
                                compact = true,
                                onClick = { viewModel.updateDraft { it.copy(useTcpTransport = !it.useTcpTransport) } }
                            )
                            TvPillButton(
                                label = if (draft.useHttps) "Login: HTTPS" else "Login: HTTP",
                                selected = draft.useHttps,
                                compact = true,
                                onClick = {
                                    viewModel.updateDraft {
                                        val nextHttps = !it.useHttps
                                        val nextPort = when {
                                            nextHttps && it.httpPort == 80 -> 443
                                            !nextHttps && it.httpPort == 443 -> 80
                                            else -> it.httpPort
                                        }
                                        it.copy(useHttps = nextHttps, httpPort = nextPort)
                                    }
                                }
                            )
                            TvPillButton(
                                label = if (draft.preferSubStreamInFullScreen) "Full: SD" else "Full: HD",
                                selected = draft.preferSubStreamInFullScreen,
                                compact = true,
                                onClick = {
                                    viewModel.updateDraft {
                                        it.copy(preferSubStreamInFullScreen = !it.preferSubStreamInFullScreen)
                                    }
                                }
                            )
                        }

                        // Floating PiP toggles
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvPillButton(
                                label = "PiP: ${draft.pipCorner.label}",
                                compact = true,
                                onClick = {
                                    viewModel.updateDraft { it.copy(pipCorner = it.pipCorner.next()) }
                                }
                            )
                            TvPillButton(
                                label = "Size: ${draft.pipSize.label}",
                                compact = true,
                                onClick = {
                                    viewModel.updateDraft { it.copy(pipSize = it.pipSize.next()) }
                                }
                            )
                            TvPillButton(
                                label = if (draft.autoCycleEnabled) "Cycle: On" else "Cycle: Off",
                                selected = draft.autoCycleEnabled,
                                compact = true,
                                onClick = {
                                    viewModel.updateDraft { it.copy(autoCycleEnabled = !it.autoCycleEnabled) }
                                }
                            )
                            TvPillButton(
                                label = formatAutoCycleSeconds(draft.autoCycleIntervalSeconds),
                                compact = true,
                                onClick = {
                                    viewModel.updateDraft {
                                        it.copy(autoCycleIntervalSeconds = nextAutoCyclePreset(it.autoCycleIntervalSeconds))
                                    }
                                }
                            )
                        }
                    }

                    // Pinned status + action footer (always visible at 720p, 1080p, and 4K without scrolling)
                    HorizontalDivider(thickness = 1.dp, color = TvPalette.Border)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TvPalette.Bg.copy(alpha = 0.6f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (state.testStatusMessage != null) {
                            val bannerBg = if (state.testStatusIsError) Color(0xFFFDECEC) else Color(0xFFECFDF3)
                            val bannerBorder = if (state.testStatusIsError) TvPalette.DangerRed.copy(alpha = 0.4f) else TvPalette.LiveGreen.copy(alpha = 0.4f)
                            val textColor = if (state.testStatusIsError) TvPalette.AccentDark else TvPalette.LiveGreen
                            Surface(
                                color = bannerBg,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, bannerBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.testStatusMessage,
                                    color = textColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvPillButton(
                                label = if (state.isTestingConnection) "Testing..." else "Test Connection",
                                icon = Icons.Default.CheckCircle,
                                compact = true,
                                enabled = !state.isTestingConnection,
                                onClick = { viewModel.testDraftConnection() }
                            )
                            TvPillButton(
                                label = "Save & View Cameras",
                                icon = Icons.Default.PlayArrow,
                                primary = true,
                                compact = true,
                                onClick = { viewModel.saveDraftAndConnect() }
                            )
                            Spacer(Modifier.weight(1f))
                            if (state.profiles.any { it.id == draft.id }) {
                                TvPillButton(
                                    label = "Remove",
                                    icon = Icons.Default.Delete,
                                    danger = true,
                                    compact = true,
                                    onClick = { viewModel.deleteProfile(draft.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * TV-friendly input tile that lets D-pad focus glide freely across setup fields on Fire TV
 * and Android TV without automatically triggering edit mode or popping up the on-screen keyboard.
 * Editing only starts when the user explicitly presses OK / Select on the focused field.
 */
@Composable
private fun SetupTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    digitsOnly: Boolean = false
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var restoreFocusAfterEdit by remember { mutableStateOf(false) }
    val fieldFocusRequester = remember { FocusRequester() }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(showEditDialog) {
        if (!showEditDialog && restoreFocusAfterEdit) {
            restoreFocusAfterEdit = false
            delay(60L)
            runCatching { fieldFocusRequester.requestFocus() }
        }
    }

    val displayText = when {
        value.isBlank() -> placeholder
        isPassword -> "•".repeat(value.length.coerceAtMost(12))
        else -> value
    }

    Surface(
        modifier = modifier
            .focusRequester(fieldFocusRequester)
            .semantics { contentDescription = "$label field" }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    restoreFocusAfterEdit = true
                    showEditDialog = true
                }
            ),
        shape = RoundedCornerShape(8.dp),
        color = if (focused) TvPalette.SurfaceFocused else TvPalette.Bg,
        border = BorderStroke(
            width = if (focused) 2.5.dp else 1.dp,
            color = if (focused) TvPalette.Accent else TvPalette.BorderStrong
        ),
        shadowElevation = if (focused) 2.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = if (focused) TvPalette.Accent else TvPalette.TextSecondary,
                    fontSize = 10.5.sp,
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = displayText,
                    color = if (value.isBlank()) {
                        TvPalette.TextSecondary.copy(alpha = 0.65f)
                    } else {
                        TvPalette.TextPrimary
                    },
                    fontSize = 13.5.sp,
                    fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                tint = if (focused) TvPalette.Accent else TvPalette.TextSecondary.copy(alpha = 0.4f),
                modifier = Modifier.size(15.dp)
            )
        }
    }

    if (showEditDialog) {
        TvTextEditDialog(
            label = label,
            placeholder = placeholder,
            initialValue = value,
            isPassword = isPassword,
            keyboardType = keyboardType,
            digitsOnly = digitsOnly,
            onConfirm = { updated ->
                onValueChange(updated)
                showEditDialog = false
            },
            onDismiss = {
                showEditDialog = false
            }
        )
    }
}

@Composable
internal fun TvTextEditDialog(
    label: String,
    placeholder: String,
    initialValue: String,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    digitsOnly: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var textFieldValue by remember(initialValue) {
        mutableStateOf(
            TextFieldValue(
                text = initialValue,
                selection = TextRange(initialValue.length)
            )
        )
    }
    var passwordVisible by remember { mutableStateOf(false) }
    val inputFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    fun commit() {
        keyboardController?.hide()
        onConfirm(textFieldValue.text)
    }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { inputFocusRequester.requestFocus() }
        keyboardController?.show()
    }

    Dialog(
        onDismissRequest = {
            keyboardController?.hide()
            onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        // Align near the top so the input box and Done/Cancel buttons stay visible above
        // Fire TV / Android TV on-screen keyboards (which occupy the bottom half of the screen).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(top = 28.dp, start = 24.dp, end = 24.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                color = TvPalette.Surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, TvPalette.BorderStrong),
                shadowElevation = 10.dp,
                modifier = Modifier.widthIn(max = 560.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(TvPalette.Accent)
                    )
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Edit $label",
                                color = TvPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Enter the value and press Done on the keyboard or select Done below.",
                                color = TvPalette.TextSecondary,
                                fontSize = 12.5.sp
                            )
                        }

                        OutlinedTextField(
                            value = textFieldValue,
                            onValueChange = { incoming ->
                                textFieldValue = if (digitsOnly) {
                                    val filtered = incoming.text.filter { it.isDigit() }
                                    val cursor = incoming.selection.end.coerceIn(0, filtered.length)
                                    TextFieldValue(text = filtered, selection = TextRange(cursor))
                                } else {
                                    incoming
                                }
                            },
                            label = { Text(label, fontSize = 12.sp) },
                            placeholder = {
                                Text(
                                    placeholder,
                                    color = TvPalette.TextSecondary.copy(alpha = 0.65f),
                                    fontSize = 14.sp
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (isPassword && !passwordVisible) {
                                PasswordVisualTransformation()
                            } else {
                                VisualTransformation.None
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = keyboardType,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { commit() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TvPalette.Accent,
                                unfocusedBorderColor = TvPalette.BorderStrong,
                                focusedLabelColor = TvPalette.Accent,
                                unfocusedLabelColor = TvPalette.TextSecondary,
                                focusedTextColor = TvPalette.TextPrimary,
                                unfocusedTextColor = TvPalette.TextPrimary,
                                cursorColor = TvPalette.Accent,
                                focusedContainerColor = TvPalette.Surface,
                                unfocusedContainerColor = TvPalette.Bg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(inputFocusRequester)
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyUp &&
                                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                    ) {
                                        commit()
                                        true
                                    } else {
                                        false
                                    }
                                }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvPillButton(
                                label = "Done",
                                icon = Icons.Default.Check,
                                primary = true,
                                compact = true,
                                onClick = { commit() }
                            )
                            if (isPassword) {
                                TvPillButton(
                                    label = if (passwordVisible) "Hide" else "Show",
                                    icon = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    compact = true,
                                    onClick = { passwordVisible = !passwordVisible }
                                )
                            }
                            TvPillButton(
                                label = "Clear",
                                icon = Icons.AutoMirrored.Filled.Backspace,
                                compact = true,
                                onClick = {
                                    textFieldValue = TextFieldValue("")
                                    runCatching { inputFocusRequester.requestFocus() }
                                    keyboardController?.show()
                                }
                            )
                            Spacer(Modifier.weight(1f))
                            TvPillButton(
                                label = "Cancel",
                                compact = true,
                                onClick = {
                                    keyboardController?.hide()
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
