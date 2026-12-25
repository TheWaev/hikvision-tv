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
import androidx.compose.material3.darkColorScheme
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

object TvPalette {
    val Bg = Color(0xFF0A0E17)
    val Surface = Color(0xFF121A2B)
    val SurfaceHigh = Color(0xFF1C2740)
    val SurfaceFocused = Color(0xFF233554)
    val Border = Color(0xFF2B3B59)
    val Accent = Color(0xFF38BDF8)
    val AccentDark = Color(0xFF041422)
    val LiveGreen = Color(0xFF22C55E)
    val WarningAmber = Color(0xFFF59E0B)
    val DangerRed = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
}

private val HikViewDarkColorScheme = darkColorScheme(
    primary = TvPalette.Accent,
    onPrimary = TvPalette.AccentDark,
    background = TvPalette.Bg,
    onBackground = TvPalette.TextPrimary,
    surface = TvPalette.Surface,
    onSurface = TvPalette.TextPrimary,
    surfaceVariant = TvPalette.SurfaceHigh,
    onSurfaceVariant = TvPalette.TextSecondary,
    error = TvPalette.DangerRed
)

@Composable
fun HikViewTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HikViewDarkColorScheme,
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
    compact: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "pillScale")
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> TvPalette.Surface.copy(alpha = 0.5f)
            dimmed && focused -> TvPalette.SurfaceFocused
            dimmed -> TvPalette.Surface.copy(alpha = 0.65f)
            focused && danger -> TvPalette.DangerRed
            focused -> TvPalette.Accent
            primary -> TvPalette.Accent.copy(alpha = 0.22f)
            selected -> TvPalette.SurfaceFocused
            else -> TvPalette.SurfaceHigh
        },
        label = "pillBg"
    )
    val contentColor = when {
        !enabled -> TvPalette.TextSecondary
        dimmed && focused -> TvPalette.TextPrimary.copy(alpha = 0.85f)
        dimmed -> TvPalette.TextSecondary.copy(alpha = 0.45f)
        focused && danger -> Color.White
        focused -> TvPalette.AccentDark
        selected || primary -> TvPalette.Accent
        else -> TvPalette.TextPrimary
    }
    val borderColor = when {
        focused -> Color.White
        dimmed -> TvPalette.Border.copy(alpha = 0.5f)
        selected -> TvPalette.Accent
        primary -> TvPalette.Accent.copy(alpha = 0.7f)
        danger -> TvPalette.DangerRed.copy(alpha = 0.6f)
        else -> TvPalette.Border
    }

    val iconOnly = label.isBlank()

    Surface(
        modifier = modifier
            .scale(scale)
            .defaultMinSize(minHeight = if (compact) 36.dp else 44.dp)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(if (focused) 2.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = when {
                    iconOnly && compact -> 8.dp
                    iconOnly -> 12.dp
                    compact -> 9.dp
                    else -> 16.dp
                },
                vertical = if (compact) 7.dp else 10.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (iconOnly) null else null,
                    tint = contentColor,
                    modifier = Modifier.size(if (compact) 16.dp else 19.dp)
                )
                if (!iconOnly) {
                    Spacer(Modifier.width(if (compact) 5.dp else 8.dp))
                }
            }
            if (!iconOnly) {
                Text(
                    text = label,
                    color = contentColor,
                    fontSize = if (compact) 13.sp else 15.sp,
                    fontWeight = if (focused || selected || primary) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailingIcon != null) {
                if (!iconOnly) {
                    Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
                }
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(if (compact) 16.dp else 19.dp)
                )
            }
        }
    }
}

@Composable
fun TvFocusableCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    selected: Boolean = false,
    focusScale: Float = 1.02f,
    containerColor: Color = TvPalette.Surface,
    content: @Composable BoxScope.(Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) focusScale else 1f, label = "cardScale")
    val borderColor = when {
        focused -> TvPalette.Accent
        selected -> TvPalette.Accent.copy(alpha = 0.65f)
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
        color = if (focused) TvPalette.SurfaceFocused else containerColor,
        border = BorderStroke(if (focused) 3.dp else 1.dp, borderColor)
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
