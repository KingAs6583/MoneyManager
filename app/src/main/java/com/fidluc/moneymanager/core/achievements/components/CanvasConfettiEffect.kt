package com.fidluc.moneymanager.core.achievements.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.fidluc.moneymanager.core.achievements.BadgeTier
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class ParticleShape {
    STARBURST,
    DIAMOND,
    RIBBON,
    DOT
}

private class ConfettiParticle(
    val initialAngle: Float,
    val speed: Float,
    val size: Float,
    val color: Color,
    val rotationSpeed: Float,
    val shape: ParticleShape
)

/**
 * High-performance, zero-asset Compose Canvas particle emitter.
 * Pre-allocates unit geometry paths once and translates/scales on GPU draw passes.
 * Automatically stops drawing once the 1.45-second burst finishes.
 */
@Composable
fun CanvasConfettiEffect(
    modifier: Modifier = Modifier,
    tier: BadgeTier = BadgeTier.GOLD,
    particleCount: Int = 38,
    originYFraction: Float = 0.36f,
    burstKey: Any = tier,
    onAnimationFinished: () -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    val palette = remember(finColors, tier) {
        when (tier) {
            BadgeTier.GOLD -> listOf(
                Color(0xFFFFD700),
                Color(0xFFFFA000),
                finColors.gold,
                Color(0xFFFFE082),
                Color(0xFFFFF8E1),
                Color(0xFFFDE68A)
            )

            BadgeTier.SILVER -> listOf(
                Color(0xFFECEFF1),
                Color(0xFFCFD8DC),
                Color(0xFF90A4AE),
                Color(0xFF81D4FA),
                finColors.walletBlue,
                Color(0xFFFFFFFF)
            )

            BadgeTier.BRONZE -> listOf(
                Color(0xFFCD7F32),
                Color(0xFFD7CCC8),
                Color(0xFFBCAAA4),
                finColors.coral,
                Color(0xFF8D5524),
                Color(0xFFFFCCBC)
            )

            BadgeTier.TITANIUM -> listOf(
                Color(0xFF38BDF8),
                Color(0xFF0284C7),
                Color(0xFFBAE6FD),
                Color(0xFF34D399),
                finColors.transfer,
                Color(0xFFE0F2FE)
            )

            BadgeTier.STARTER -> listOf(
                finColors.gold,
                finColors.income,
                finColors.walletBlue,
                finColors.transfer,
                finColors.coral,
                Color(0xFF26A69A)
            )
        }
    }

    val particles = remember(palette, particleCount, burstKey) {
        val rand = Random(burstKey.hashCode())
        val shapes = ParticleShape.entries
        List(particleCount) { index ->
            ConfettiParticle(
                initialAngle = rand.nextFloat() * 2f * Math.PI.toFloat(),
                speed = rand.nextFloat() * 440f + 180f,
                size = rand.nextFloat() * 7f + 6f,
                color = palette[rand.nextInt(palette.size)],
                rotationSpeed = (rand.nextFloat() - 0.5f) * 620f,
                shape = shapes[index % shapes.size]
            )
        }
    }

    val unitStarPath = remember {
        Path().apply {
            moveTo(0f, -1f)
            lineTo(0.26f, -0.26f)
            lineTo(1f, 0f)
            lineTo(0.26f, 0.26f)
            lineTo(0f, 1f)
            lineTo(-0.26f, 0.26f)
            lineTo(-1f, 0f)
            lineTo(-0.26f, -0.26f)
            close()
        }
    }

    val unitDiamondPath = remember {
        Path().apply {
            moveTo(0f, -1f)
            lineTo(0.65f, 0f)
            lineTo(0f, 1f)
            lineTo(-0.65f, 0f)
            close()
        }
    }

    val progress = remember(burstKey) { Animatable(0f) }

    LaunchedEffect(burstKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1450, easing = FastOutSlowInEasing)
        )
        onAnimationFinished()
    }

    if (progress.value < 1f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val originX = size.width / 2f
            val originY = size.height * originYFraction
            val t = progress.value
            val alpha = (1f - t).coerceIn(0f, 1f)
            val gravity = t * t * 220f

            particles.forEach { p ->
                val distance = p.speed * t
                val x = originX + cos(p.initialAngle) * distance
                val y = originY + sin(p.initialAngle) * distance + gravity
                val s = p.size

                translate(left = x, top = y) {
                    rotate(degrees = p.rotationSpeed * t, pivot = Offset.Zero) {
                        when (p.shape) {
                            ParticleShape.STARBURST -> {
                                scale(scale = s, pivot = Offset.Zero) {
                                    drawPath(path = unitStarPath, color = p.color, alpha = alpha)
                                }
                            }

                            ParticleShape.DIAMOND -> {
                                scale(scale = s, pivot = Offset.Zero) {
                                    drawPath(path = unitDiamondPath, color = p.color, alpha = alpha)
                                }
                            }

                            ParticleShape.RIBBON -> {
                                drawRect(
                                    color = p.color,
                                    topLeft = Offset(-s / 2f, -s / 3f),
                                    size = Size(s, s * 0.58f),
                                    alpha = alpha
                                )
                            }

                            ParticleShape.DOT -> {
                                drawCircle(
                                    color = p.color,
                                    radius = s * 0.42f,
                                    center = Offset.Zero,
                                    alpha = alpha
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
