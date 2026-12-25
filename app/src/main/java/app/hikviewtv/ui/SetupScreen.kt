package app.hikviewtv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hikviewtv.nvr.formatAutoCycleSeconds
import app.hikviewtv.nvr.nextAutoCyclePreset
import app.hikviewtv.setup.QrCodeGenerator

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
            .padding(horizontal = 36.dp, vertical = 26.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.activeProfile != null && state.activeProfile.host.isNotBlank()) {
                    TvPillButton(
                        label = "Back to Live",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        onClick = { viewModel.openLiveGrid() }
                    )
                    Spacer(Modifier.width(16.dp))
                }
                Column {
                    Text(
                        text = "HikView TV Setup",
                        color = TvPalette.TextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Connect to your Hikvision NVR on the local network, VPN, or DDNS",
                        color = TvPalette.TextSecondary,
                        fontSize = 14.sp
                    )
                }
            }

            if (state.profiles.isNotEmpty()) {
                TvPillButton(
                    label = "New NVR",
                    icon = Icons.Default.Add,
                    onClick = { viewModel.createNewProfile() }
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // Saved NVR profiles row (if user has 1+ saved)
        if (state.profiles.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Saved NVRs:",
                    color = TvPalette.TextSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                state.profiles.forEach { prof ->
                    TvPillButton(
                        label = "${prof.name} (${prof.host})",
                        selected = prof.id == draft.id,
                        onClick = { viewModel.openSetup(prof) }
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // Main two-column TV layout
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Left column: Phone QR Setup + Auto-discovered local NVRs
            Column(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Phone QR setup card
                Surface(
                    color = TvPalette.Surface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (qrBitmap != null) {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "Phone setup QR code",
                                    modifier = Modifier
                                        .size(124.dp)
                                        .padding(6.dp)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(110.dp)
                                    .background(TvPalette.SurfaceHigh, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCode2,
                                    contentDescription = null,
                                    tint = TvPalette.TextSecondary,
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Quick Phone Setup",
                                color = TvPalette.Accent,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (state.phoneSetupUrl != null) {
                                    "Scan with your phone on the same Wi-Fi to type NVR details easily:"
                                } else {
                                    "Connect the TV to Wi-Fi or Ethernet to enable phone QR setup."
                                },
                                color = TvPalette.TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                            if (state.phoneSetupUrl != null) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = state.phoneSetupUrl,
                                    color = TvPalette.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Auto-discovery card
                Surface(
                    color = TvPalette.Surface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.WifiFind,
                                    contentDescription = null,
                                    tint = TvPalette.Accent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "NVRs on This Network",
                                    color = TvPalette.TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TvPillButton(
                                label = if (state.isScanningLan) "Scanning..." else "Scan",
                                icon = Icons.Default.Search,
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
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Listening for Hikvision SADP and ONVIF devices...",
                                    color = TvPalette.TextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        } else if (state.discoveredNvrs.isEmpty()) {
                            Text(
                                text = "No NVRs answered yet. Press Scan, or enter the IP address on the right.",
                                color = TvPalette.TextSecondary,
                                fontSize = 13.sp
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
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Router,
                                            contentDescription = null,
                                            tint = TvPalette.Accent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = nvr.displayTitle,
                                                color = TvPalette.TextPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "${nvr.ip}:${nvr.httpPort} • ${nvr.source}",
                                                color = TvPalette.TextSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Right column: Direct D-pad configuration form
            Surface(
                color = TvPalette.Surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            modifier = Modifier.weight(1.3f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SetupTextField(
                            value = draft.httpPort.toString(),
                            onValueChange = { v ->
                                val num = v.filter { it.isDigit() }.toIntOrNull()
                                if (num != null) viewModel.updateDraft { it.copy(httpPort = num.coerceIn(1, 65535)) }
                            },
                            label = "HTTP Port",
                            placeholder = "80",
                            keyboardType = KeyboardType.Number,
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
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Toggle pills (TCP / HTTPS / Full-screen stream quality)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvPillButton(
                            label = if (draft.useTcpTransport) "RTSP: TCP" else "RTSP: UDP",
                            selected = draft.useTcpTransport,
                            onClick = { viewModel.updateDraft { it.copy(useTcpTransport = !it.useTcpTransport) } }
                        )
                        TvPillButton(
                            label = if (draft.useHttps) "Login: HTTPS" else "Login: HTTP",
                            selected = draft.useHttps,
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
                            label = if (draft.preferSubStreamInFullScreen) "Full Screen: SD (Fast)" else "Full Screen: HD",
                            selected = draft.preferSubStreamInFullScreen,
                            onClick = {
                                viewModel.updateDraft {
                                    it.copy(preferSubStreamInFullScreen = !it.preferSubStreamInFullScreen)
                                }
                            }
                        )
                    }

                    // Floating PiP toggles
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvPillButton(
                            label = "PiP Corner: ${draft.pipCorner.label}",
                            compact = true,
                            onClick = {
                                viewModel.updateDraft { it.copy(pipCorner = it.pipCorner.next()) }
                            }
                        )
                        TvPillButton(
                            label = "PiP Size: ${draft.pipSize.label}",
                            compact = true,
                            onClick = {
                                viewModel.updateDraft { it.copy(pipSize = it.pipSize.next()) }
                            }
                        )
                    }

                    // Multi-page grid auto-cycle toggles
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvPillButton(
                            label = if (draft.autoCycleEnabled) "Auto-Cycle: On" else "Auto-Cycle: Off",
                            selected = draft.autoCycleEnabled,
                            compact = true,
                            onClick = {
                                viewModel.updateDraft { it.copy(autoCycleEnabled = !it.autoCycleEnabled) }
                            }
                        )
                        TvPillButton(
                            label = "Cycle Time: ${formatAutoCycleSeconds(draft.autoCycleIntervalSeconds)}",
                            compact = true,
                            onClick = {
                                viewModel.updateDraft {
                                    it.copy(autoCycleIntervalSeconds = nextAutoCyclePreset(it.autoCycleIntervalSeconds))
                                }
                            }
                        )
                    }

                    // Status banner
                    if (state.testStatusMessage != null) {
                        val bannerColor = if (state.testStatusIsError) {
                            TvPalette.DangerRed.copy(alpha = 0.2f)
                        } else {
                            TvPalette.LiveGreen.copy(alpha = 0.2f)
                        }
                        val textColor = if (state.testStatusIsError) Color(0xFFFCA5A5) else Color(0xFF86EFAC)
                        Surface(
                            color = bannerColor,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.testStatusMessage,
                                color = textColor,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // Action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvPillButton(
                            label = if (state.isTestingConnection) "Testing..." else "Test Connection",
                            icon = Icons.Default.CheckCircle,
                            enabled = !state.isTestingConnection && draft.host.isNotBlank(),
                            onClick = { viewModel.testDraftConnection() }
                        )
                        TvPillButton(
                            label = "Save & View Cameras",
                            icon = Icons.Default.PlayArrow,
                            primary = true,
                            enabled = draft.host.isNotBlank(),
                            onClick = { viewModel.saveDraftAndConnect() }
                        )
                        Spacer(Modifier.weight(1f))
                        if (state.profiles.any { it.id == draft.id }) {
                            TvPillButton(
                                label = "Remove",
                                icon = Icons.Default.Delete,
                                danger = true,
                                onClick = { viewModel.deleteProfile(draft.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 13.sp) },
        placeholder = { Text(placeholder, color = TvPalette.TextSecondary.copy(alpha = 0.6f)) },
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = TvPalette.Accent,
            unfocusedBorderColor = TvPalette.Border,
            focusedLabelColor = TvPalette.Accent,
            unfocusedLabelColor = TvPalette.TextSecondary,
            focusedTextColor = TvPalette.TextPrimary,
            unfocusedTextColor = TvPalette.TextPrimary,
            cursorColor = TvPalette.Accent,
            focusedContainerColor = TvPalette.Bg,
            unfocusedContainerColor = TvPalette.Bg
        ),
        modifier = modifier
    )
}
