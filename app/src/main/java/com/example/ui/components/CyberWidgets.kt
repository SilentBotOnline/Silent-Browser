package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors

@Composable
fun CyberCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.silentColors.cardBorder,
    backgroundColor: Color = MaterialTheme.silentColors.cardBackground,
    content: @Composable () -> Unit
) {
    val isDark = MaterialTheme.silentColors.isDark
    Card(
        modifier = modifier.testTag("cyber_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = backgroundColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDark) 0.dp else 1.dp),
        border = BorderStroke(1.dp, borderColor)
    ) {
        content()
    }
}

@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.silentColors.accentSuccess,
    isPulsing: Boolean = true,
    isActivePulse: Boolean = false
) {
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "status_badge_color"
    )
    val activePulseWeight by animateFloatAsState(
        targetValue = if (isActivePulse) 1f else 0f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "status_badge_active_weight"
    )
    val ambientPulseWeight by animateFloatAsState(
        targetValue = if (isPulsing || isActivePulse) 1f else 0f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "status_badge_ambient_weight"
    )

    val runTransition = isPulsing || isActivePulse || activePulseWeight > 0.005f || ambientPulseWeight > 0.005f
    val pulseFraction: Float
    val haloProgress: Float
    if (runTransition) {
        val transition = rememberInfiniteTransition(label = "status_badge_pulse")
        val animatedWave by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_fraction"
        )
        val animatedHalo by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pulse_halo"
        )
        pulseFraction = animatedWave
        haloProgress = animatedHalo
    } else {
        pulseFraction = 1f
        haloProgress = 0f
    }

    val dotAlpha = 1f - (ambientPulseWeight * (1f - pulseFraction) * 0.52f)
    val pillScale = 1f + (activePulseWeight * pulseFraction * 0.036f)
    val dotScale = 1f + (activePulseWeight * ((pulseFraction * 0.36f) - 0.06f))
    val bgAlpha = 0.12f + (activePulseWeight * pulseFraction * 0.11f)
    val borderAlpha = 0.42f + (activePulseWeight * pulseFraction * 0.46f)
    val haloAlpha = activePulseWeight * (1f - haloProgress) * 0.42f

    Row(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .graphicsLayer {
                scaleX = pillScale
                scaleY = pillScale
            }
            .clip(CircleShape)
            .background(animatedColor.copy(alpha = bgAlpha))
            .border(1.dp, animatedColor.copy(alpha = borderAlpha), CircleShape)
            .animateContentSize(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .drawBehind {
                    if (haloAlpha > 0.005f) {
                        val baseRadius = size.minDimension / 2f
                        drawCircle(
                            color = animatedColor.copy(alpha = haloAlpha),
                            radius = baseRadius * (1f + haloProgress * 1.9f)
                        )
                    }
                }
                .graphicsLayer {
                    scaleX = dotScale
                    scaleY = dotScale
                }
                .clip(CircleShape)
                .background(animatedColor.copy(alpha = dotAlpha))
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            color = animatedColor,
            fontFamily = SilentSans,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
