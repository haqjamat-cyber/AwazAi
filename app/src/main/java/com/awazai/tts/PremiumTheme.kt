package com.awazai.tts

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class AwazPalette(
    val isDark: Boolean,
    val background: Color,
    val cardSurface: Color,
    val canvasLight: Color,
    val surfaceMuted: Color,
    val borderLight: Color,
    val accentPrimary: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val onAccent: Color,
    val emerald: Color,
    val emeraldSoft: Color,
    val roseError: Color,
    val roseSoft: Color,
    val femaleAccent: Color,
    val maleAccent: Color,
    val disabledBg: Color
) {
    val primaryGradient: Brush
        get() = Brush.horizontalGradient(
            colors = if (isDark) {
                listOf(Color(0xFF4F46E5), Color(0xFF6366F1), Color(0xFF818CF8))
            } else {
                listOf(Color(0xFF4338CA), Color(0xFF4F46E5), Color(0xFF6366F1))
            }
        )

    val brandIconGradient: Brush
        get() = Brush.linearGradient(
            colors = listOf(Color(0xFF1E1B4B), Color(0xFF3730A3), Color(0xFF4F46E5))
        )
}

val LightAwazPalette = AwazPalette(
    isDark = false,
    background = Color(0xFFFFFFFF),
    cardSurface = Color(0xFFFFFFFF),
    canvasLight = Color(0xFFF8FAFC),
    surfaceMuted = Color(0xFFF1F5F9),
    borderLight = Color(0xFFE2E8F0),
    accentPrimary = Color(0xFF4F46E5),
    accentDeep = Color(0xFF3730A3),
    accentSoft = Color(0xFFEEF2FF),
    accentBorder = Color(0xFFC7D2FE),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF94A3B8),
    onAccent = Color(0xFFFFFFFF),
    emerald = Color(0xFF059669),
    emeraldSoft = Color(0xFFECFDF5),
    roseError = Color(0xFFE11D48),
    roseSoft = Color(0xFFFFF1F2),
    femaleAccent = Color(0xFFDB2777),
    maleAccent = Color(0xFF2563EB),
    disabledBg = Color(0xFFCBD5E1)
)

val DarkAwazPalette = AwazPalette(
    isDark = true,
    background = Color(0xFF090D16),
    cardSurface = Color(0xFF111827),
    canvasLight = Color(0xFF182234),
    surfaceMuted = Color(0xFF1E293B),
    borderLight = Color(0xFF293548),
    accentPrimary = Color(0xFF818CF8),
    accentDeep = Color(0xFF6366F1),
    accentSoft = Color(0xFF1E2448),
    accentBorder = Color(0xFF4F46E5),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    onAccent = Color(0xFFFFFFFF),
    emerald = Color(0xFF34D399),
    emeraldSoft = Color(0xFF062C22),
    roseError = Color(0xFFFB7185),
    roseSoft = Color(0xFF33111C),
    femaleAccent = Color(0xFFF472B6),
    maleAccent = Color(0xFF60A5FA),
    disabledBg = Color(0xFF334155)
)

val LocalAwazColors = staticCompositionLocalOf { LightAwazPalette }

object AwazTheme {
    val colors: AwazPalette
        @Composable
        get() = LocalAwazColors.current
}

@Composable
fun AwazPremiumTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkAwazPalette else LightAwazPalette
    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accentPrimary,
            onPrimary = palette.onAccent,
            secondary = palette.accentDeep,
            onSecondary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.cardSurface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.canvasLight,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderLight,
            error = palette.roseError
        )
    } else {
        lightColorScheme(
            primary = palette.accentPrimary,
            onPrimary = palette.onAccent,
            secondary = palette.accentDeep,
            onSecondary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.cardSurface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.canvasLight,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.borderLight,
            error = palette.roseError
        )
    }

    CompositionLocalProvider(LocalAwazColors provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            content = content
        )
    }
}

@Composable
fun CleanCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    highlightAccent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = AwazTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colors.cardSurface,
        shadowElevation = if (colors.isDark) 0.dp else (if (highlightAccent) 3.dp else 1.dp),
        border = BorderStroke(
            width = if (highlightAccent) 1.5.dp else 1.dp,
            color = if (highlightAccent) colors.accentBorder else colors.borderLight
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
fun PrimaryActionButton(
    text: String,
    enabled: Boolean = true,
    loading: Boolean = false,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = AwazTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val bgBrush = if (enabled && !loading) {
        colors.primaryGradient
    } else {
        Brush.horizontalGradient(listOf(colors.disabledBg, colors.disabledBg))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = shape,
        shadowElevation = if (enabled && !loading && !colors.isDark) 4.dp else 0.dp,
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(shape)
                .background(bgBrush)
                .clickable(enabled = enabled && !loading, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (leadingIcon != null) leadingIcon()
                Text(
                    text = text,
                    color = if (enabled && !loading) colors.onAccent else colors.textSecondary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    letterSpacing = 0.2.sp
                )
            }
        }
    }
}

@Composable
fun AnimatedWaveBars(
    isPlaying: Boolean,
    barCount: Int = 5,
    color: Color = AwazTheme.colors.accentPrimary
) {
    val transition = rememberInfiniteTransition(label = "wave")
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(22.dp)
    ) {
        for (i in 0 until barCount) {
            val animHeight by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 360 + (i * 95),
                        easing = LinearEasing
                    ),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "bar_$i"
            )
            val fraction = if (isPlaying) animHeight else 0.3f
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((20f * fraction).dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun CleanBadge(
    text: String,
    color: Color = AwazTheme.colors.accentPrimary
) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.26f))
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
