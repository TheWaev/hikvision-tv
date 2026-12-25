package app.hikviewtv.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Clean Swiss-style light palette built around Hikvision's official Lava Red (#D71820)
 * and corporate slate grey, tuned for >= 4.5:1 WCAG AA contrast on 10-foot Android TV screens.
 */
object TvPalette {
    // Light app chrome & cards
    val Bg = Color(0xFFF4F5F7)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceHigh = Color(0xFFEDF0F4)
    val SurfaceFocused = Color(0xFFFDECEC)
    val Border = Color(0xFFD5DCE6)
    val BorderStrong = Color(0xFFB5C0D0)

    // Hikvision brand reds
    val Accent = Color(0xFFD71820)
    val AccentDark = Color(0xFFA81117)
    val OnAccent = Color(0xFFFFFFFF)
    val FocusRing = Color(0xFF14181F)

    // Semantic status colours (AA-safe on light surfaces)
    val LiveGreen = Color(0xFF15803D)
    val WarningAmber = Color(0xFFB45309)
    val DangerRed = Color(0xFFC81E1E)

    // Typography on light surfaces
    val TextPrimary = Color(0xFF14181F)
    val TextSecondary = Color(0xFF525866)

    // Dedicated high-contrast tokens for overlays drawn directly on top of live CCTV video
    val VideoCanvas = Color(0xFF0E1116)
    val VideoOverlayBg = Color(0xD411151C)
    val VideoOverlayText = Color(0xFFFFFFFF)
    val VideoOverlaySecondary = Color(0xFFD5DCE6)
    val VideoLiveGreen = Color(0xFF22C55E)
}

private val HikViewLightColorScheme = lightColorScheme(
    primary = TvPalette.Accent,
    onPrimary = TvPalette.OnAccent,
    primaryContainer = TvPalette.SurfaceFocused,
    onPrimaryContainer = TvPalette.AccentDark,
    background = TvPalette.Bg,
    onBackground = TvPalette.TextPrimary,
    surface = TvPalette.Surface,
    onSurface = TvPalette.TextPrimary,
    surfaceVariant = TvPalette.SurfaceHigh,
    onSurfaceVariant = TvPalette.TextSecondary,
    outline = TvPalette.Border,
    error = TvPalette.DangerRed,
    onError = Color.White
)

@Composable
fun HikViewTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HikViewLightColorScheme,
        content = content
    )
}

@Composable
fun TvPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    selected: Boolean = false,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    dimmed: Boolean = false,
    compact: Boolean = false,
    onDarkVideo: Boolean = false,
    alignStart: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(if (focused) 1.04f else 1f, label = "pillScale")
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> if (onDarkVideo) Color(0xFF1F242D).copy(alpha = 0.55f) else TvPalette.SurfaceHigh.copy(alpha = 0.6f)
            dimmed && focused -> if (onDarkVideo) Color(0xFF333B48) else TvPalette.SurfaceFocused
            dimmed -> if (onDarkVideo) Color(0xFF1F242D).copy(alpha = 0.6f) else TvPalette.SurfaceHigh.copy(alpha = 0.7f)
            focused && danger -> TvPalette.DangerRed
            focused -> TvPalette.Accent
            primary -> TvPalette.Accent
            selected -> if (onDarkVideo) TvPalette.Accent.copy(alpha = 0.28f) else TvPalette.SurfaceFocused
            else -> if (onDarkVideo) Color(0xD91A202B) else TvPalette.Surface
        },
        label = "pillBg"
    )
    val contentColor = when {
        !enabled -> if (onDarkVideo) Color(0xFF94A3B8) else TvPalette.TextSecondary.copy(alpha = 0.6f)
        dimmed && focused -> if (onDarkVideo) Color.White else TvPalette.TextPrimary
        dimmed -> if (onDarkVideo) Color(0xFF94A3B8) else TvPalette.TextSecondary.copy(alpha = 0.55f)
        focused || primary -> TvPalette.OnAccent
        danger -> TvPalette.DangerRed
        selected -> if (onDarkVideo) Color(0xFFFFB4B7) else TvPalette.AccentDark
        else -> if (onDarkVideo) Color.White else TvPalette.TextPrimary
    }
    val borderColor = when {
        focused && onDarkVideo -> Color.White
        focused -> TvPalette.FocusRing
        dimmed -> if (onDarkVideo) Color(0xFF3A4352) else TvPalette.Border.copy(alpha = 0.6f)
        primary -> TvPalette.AccentDark
        selected -> TvPalette.Accent
        danger -> TvPalette.DangerRed.copy(alpha = 0.55f)
        else -> if (onDarkVideo) Color(0xFF3A4352) else TvPalette.Border
    }

    val iconOnly = label.isBlank()

    Surface(
        modifier = modifier
            .scale(scale)
            .defaultMinSize(minHeight = if (compact) 34.dp else 42.dp)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(if (focused) 2.5.dp else 1.dp, borderColor),
        shadowElevation = if (!onDarkVideo && !dimmed && enabled && (focused || primary)) 2.dp else 0.dp
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = when {
                    iconOnly && compact -> 7.dp
                    iconOnly -> 11.dp
                    compact -> 8.dp
                    else -> 14.dp
                },
                vertical = if (compact) 6.dp else 9.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (alignStart) Arrangement.Start else Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(if (compact) 15.dp else 18.dp)
                )
                if (!iconOnly) {
                    Spacer(Modifier.width(if (compact) 5.dp else 7.dp))
                }
            }
            if (!iconOnly) {
                Text(
                    text = label,
                    color = contentColor,
                    fontSize = if (compact) 12.5.sp else 14.5.sp,
                    fontWeight = if (focused || selected || primary) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailingIcon != null) {
                if (!iconOnly) {
                    Spacer(Modifier.width(if (compact) 3.dp else 5.dp))
                }
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(if (compact) 15.dp else 18.dp)
                )
            }
        }
    }
}

@Composable
fun TvFocusableCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    selected: Boolean = false,
    focusScale: Float = 1.02f,
    containerColor: Color = TvPalette.Surface,
    focusedContainerColor: Color = TvPalette.SurfaceFocused,
    content: @Composable BoxScope.(Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) focusScale else 1f, label = "cardScale")
    val borderColor = when {
        focused -> TvPalette.Accent
        selected -> TvPalette.Accent.copy(alpha = 0.75f)
        else -> TvPalette.Border
    }

    Surface(
        modifier = modifier
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(cornerRadius),
        color = if (focused) focusedContainerColor else containerColor,
        border = BorderStroke(if (focused) 3.dp else 1.dp, borderColor),
        shadowElevation = if (focused) 3.dp else 0.dp
    ) {
        Box {
            content(focused)
        }
    }
}

@Composable
fun StatusDot(color: Color, size: Dp = 8.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .background(color, RoundedCornerShape(50))
    )
}
