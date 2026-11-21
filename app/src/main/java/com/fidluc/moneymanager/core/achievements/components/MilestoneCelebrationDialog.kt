package com.fidluc.moneymanager.core.achievements.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.achievements.BadgeTier
import kotlinx.coroutines.launch

/**
 * Centered modal dialog celebrating an unlocked financial milestone.
 * Features Executive Metallic Prestige styling, deferred graphicsLayer spring entrance,
 * tier-specific brushed metallic border, radiant glow, and strict zero-emoji typography.
 */
@Composable
fun MilestoneCelebrationDialog(
    modifier: Modifier = Modifier,
    badge: AchievementBadge,
    onDismiss: () -> Unit
) {
    val tier = badge.tier
    val isDarkTheme = isSystemInDarkTheme()

    val scaleAnim = remember { Animatable(0.5f) }
    val glowAnim = remember { Animatable(0.3f) }

    LaunchedEffect(Unit) {
        launch {
            scaleAnim.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
        launch {
            glowAnim.animateTo(
                targetValue = 0.85f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            // Background Canvas Confetti Emitter tailored to the milestone tier
            CanvasConfettiEffect(
                modifier = Modifier.matchParentSize(),
                tier = tier
            )

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = 2.dp,
                    brush = Brush.linearGradient(tier.borderGradientColors)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .graphicsLayer {
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                        alpha = scaleAnim.value.coerceIn(0f, 1f)
                    }
                    .padding(vertical = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Pulsating Radial Sunburst Glow & Double-Ring Metallic Medallion
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(96.dp)
                    ) {
                        // Outer Glow Ring (Deferred GraphicsLayer)
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .graphicsLayer {
                                    scaleX = glowAnim.value
                                    scaleY = glowAnim.value
                                    alpha = glowAnim.value.coerceIn(0f, 1f)
                                }
                                .background(
                                    color = tier.badgeGlowColor.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                        )

                        // Outer Metallic Bevel Ring
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .background(
                                    brush = Brush.sweepGradient(tier.borderGradientColors),
                                    shape = CircleShape
                                )
                                .padding(3.dp)
                        ) {
                            // Gleaming Inner Medallion Surface
                            Surface(
                                shape = CircleShape,
                                color = tier.containerColor(isDarkTheme),
                                border = BorderStroke(
                                    width = 1.5.dp,
                                    brush = Brush.linearGradient(tier.borderGradientColors)
                                ),
                                modifier = Modifier.size(76.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = badge.icon,
                                        contentDescription = badge.title,
                                        tint = tier.onContainerColor(isDarkTheme),
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Tier Chip & Subtitle
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = tier.badgeGlowColor.copy(alpha = 0.18f),
                            border = BorderStroke(
                                1.dp,
                                tier.borderGradientColors[0].copy(alpha = 0.5f)
                            )
                        ) {
                            Text(
                                text = tier.displayName.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tier.borderGradientColors[0],
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                letterSpacing = 1.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = badge.category.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = badge.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = badge.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Executive Tier-Themed Action Button
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tier.borderGradientColors[0]
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = "Proudly Achieved",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = if (tier == BadgeTier.SILVER) Color(0xFF1E293B) else Color.White
                        )
                    }
                }
            }
        }
    }
}
