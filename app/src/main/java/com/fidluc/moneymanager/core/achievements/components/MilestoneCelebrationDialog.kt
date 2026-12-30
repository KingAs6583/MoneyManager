package com.fidluc.moneymanager.core.achievements.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.achievements.BadgeTier
import kotlinx.coroutines.launch

/**
 * Lightweight full-screen celebration overlay for unlocked milestones.
 * Keeps copy short and celebratory; full explanations live in the Trophy Cabinet screen.
 */
@Composable
fun MilestoneCelebrationDialog(
    modifier: Modifier = Modifier,
    badge: AchievementBadge,
    onDismiss: () -> Unit,
    onViewTrophy: (() -> Unit)? = null
) {
    val tier = badge.tier
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val haptic = LocalHapticFeedback.current

    val scrimAlpha = remember(badge) { Animatable(0f) }
    val cardScale = remember(badge) { Animatable(0.82f) }
    val medallionScale = remember(badge) { Animatable(0.35f) }
    val ringRotation = remember(badge) { Animatable(-45f) }
    val glowPulse = remember(badge) { Animatable(0.6f) }
    var showConfetti by remember(badge) { mutableStateOf(true) }

    BackHandler(onBack = onDismiss)

    LaunchedEffect(badge) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        launch {
            scrimAlpha.animateTo(0.58f, animationSpec = tween(180))
        }
        launch {
            cardScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            medallionScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(
                    dampingRatio = 0.55f,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
        launch {
            ringRotation.animateTo(
                targetValue = 360f,
                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
            )
        }
        launch {
            glowPulse.animateTo(
                targetValue = 1.08f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = scrimAlpha.value))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        if (showConfetti) {
            CanvasConfettiEffect(
                modifier = Modifier.fillMaxSize(),
                tier = tier,
                burstKey = badge,
                onAnimationFinished = { showConfetti = false }
            )
        }

        val tierBorderBrush = remember(tier) { Brush.linearGradient(tier.borderGradientColors) }
        val tierSweepBrush = remember(tier) { Brush.sweepGradient(tier.borderGradientColors) }
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                width = 1.5.dp,
                brush = tierBorderBrush
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .widthIn(max = 360.dp)
                .graphicsLayer {
                    scaleX = cardScale.value
                    scaleY = cardScale.value
                    alpha = cardScale.value.coerceIn(0f, 1f)
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MILESTONE UNLOCKED",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.1.sp,
                        maxLines = 1
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = tier.badgeGlowColor.copy(alpha = 0.18f),
                        border = BorderStroke(
                            1.dp,
                            tier.borderGradientColors[0].copy(alpha = 0.45f)
                        )
                    ) {
                        Text(
                            text = tier.displayName.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tier.accentTextColor(isDarkTheme),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            letterSpacing = 0.8.sp,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(96.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .graphicsLayer {
                                scaleX = glowPulse.value
                                scaleY = glowPulse.value
                                alpha = (glowPulse.value * 0.7f).coerceIn(0f, 1f)
                            }
                            .background(
                                color = tier.badgeGlowColor.copy(alpha = 0.24f),
                                shape = CircleShape
                            )
                    )

                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .graphicsLayer {
                                scaleX = medallionScale.value
                                scaleY = medallionScale.value
                                rotationZ = ringRotation.value
                            }
                            .background(
                                brush = tierSweepBrush,
                                shape = CircleShape
                            )
                    )

                    Surface(
                        shape = CircleShape,
                        color = tier.containerColor(isDarkTheme),
                        border = BorderStroke(
                            width = 1.5.dp,
                            brush = tierBorderBrush
                        ),
                        modifier = Modifier
                            .size(72.dp)
                            .graphicsLayer {
                                scaleX = medallionScale.value
                                scaleY = medallionScale.value
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = badge.icon,
                                contentDescription = badge.title,
                                tint = tier.onContainerColor(isDarkTheme),
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = badge.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = badge.celebrationTagline.ifBlank { badge.title },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tier.borderGradientColors[0]
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = "Continue",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (tier == BadgeTier.SILVER) Color(0xFF1E293B) else Color.White,
                        maxLines = 1
                    )
                }

                if (onViewTrophy != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = onViewTrophy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "View in Trophy Cabinet",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
