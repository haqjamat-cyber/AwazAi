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
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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

object AwazColors {
    val PureWhite = Color(0xFFFFFFFF)
    val CanvasLight = Color(0xFFF8FAFC)
    val SurfaceMuted = Color(0xFFF1F5F9)
    val BorderLight = Color(0xFFE2E8F0)

    val AccentPrimary = Color(0xFF4F46E5)     // Executive Royal Indigo
    val AccentDeep = Color(0xFF3730A3)
    val AccentSoft = Color(0xFFEEF2FF)
    val AccentBorder = Color(0xFFC7D2FE)

    val TextPrimary = Color(0xFF0F172A)       // Crisp Slate 900
    val TextSecondary = Color(0xFF475569)     // Slate 600
    val TextMuted = Color(0xFF94A3B8)         // Slate 400

    val Emerald = Color(0xFF059669)
    val EmeraldSoft = Color(0xFFECFDF5)
    val RoseError = Color(0xFFE11D48)
    val RoseSoft = Color(0xFFFFF1F2)

    val FemaleAccent = Color(0xFFDB2777)
    val MaleAccent = Color(0xFF2563EB)

    val PrimaryGradient = Brush.horizontalGradient(
        colors = listOf(Color(0xFF4338CA), Color(0xFF4F46E5), Color(0xFF6366F1))
    )

    val BrandIconGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF1E1B4B), Color(0xFF3730A3), Color(0xFF4F46E5))
    )
}

private val AwazLightScheme = lightColorScheme(
    primary = AwazColors.AccentPrimary,
    onPrimary = AwazColors.PureWhite,
    secondary = AwazColors.AccentDeep,
    onSecondary = AwazColors.PureWhite,
    background = AwazColors.PureWhite,
    onBackground = AwazColors.TextPrimary,
    surface = AwazColors.PureWhite,
    onSurface = AwazColors.TextPrimary,
    surfaceVariant = AwazColors.CanvasLight,
    onSurfaceVariant = AwazColors.TextSecondary,
    outline = AwazColors.BorderLight,
    error = AwazColors.RoseError
)

@Composable
fun AwazPremiumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AwazLightScheme,
        content = content
    )
}

@Composable
fun CleanCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    highlightAccent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = AwazColors.PureWhite,
        shadowElevation = if (highlightAccent) 3.dp else 1.dp,
        border = BorderStroke(
            width = if (highlightAccent) 1.5.dp else 1.dp,
            color = if (highlightAccent) AwazColors.AccentBorder else AwazColors.BorderLight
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
fun PrimaryStudioButton(
    text: String,
    enabled: Boolean = true,
    loading: Boolean = false,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val bgBrush = if (enabled && !loading) {
        AwazColors.PrimaryGradient
    } else {
        Brush.horizontalGradient(listOf(Color(0xFFCBD5E1), Color(0xFFCBD5E1)))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = shape,
        shadowElevation = if (enabled && !loading) 4.dp else 0.dp,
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
                    color = if (enabled && !loading) AwazColors.PureWhite else AwazColors.TextSecondary,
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
    color: Color = AwazColors.AccentPrimary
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
    color: Color = AwazColors.AccentPrimary
) {
    Surface(
        color = color.copy(alpha = 0.10f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.22f))
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
