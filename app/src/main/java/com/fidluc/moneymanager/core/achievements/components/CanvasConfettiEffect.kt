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
 * Runs a smooth 1.8-second burst animation featuring rotating starburst flares,
 * diamond sparkles, metallic ribbons, and shimmer dots.
 * Strictly enforces zero heap allocation during draw passes and zero emojis.
 */
@Composable
fun CanvasConfettiEffect(
    modifier: Modifier = Modifier,
    tier: BadgeTier = BadgeTier.GOLD,
    particleCount: Int = 54
) {
    val finColors = MaterialTheme.financialColors
    val palette = remember(finColors, tier) {
        when (tier) {
            BadgeTier.GOLD -> listOf(
                Color(0xFFFFD700), // Pure Gold
                Color(0xFFFFA000), // Amber Gold
                finColors.gold,
                Color(0xFFFFE082), // Light Gold
                Color(0xFFFFF8E1), // Shimmer White-Gold
                Color(0xFFB45309), // Bronze Shadow
                Color(0xFFFDE68A)  // Pale Gold Flare
            )

            BadgeTier.SILVER -> listOf(
                Color(0xFFECEFF1),
                Color(0xFFCFD8DC),
                Color(0xFF90A4AE),
                Color(0xFF81D4FA),
                finColors.walletBlue,
                Color(0xFFB0BEC5),
                Color(0xFFFFFFFF)
            )

            BadgeTier.BRONZE -> listOf(
                Color(0xFFCD7F32),
                Color(0xFFD7CCC8),
                Color(0xFFBCAAA4),
                Color(0xFFA1887F),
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
                Color(0xFF0C4A6E),
                Color(0xFFE0F2FE)
            )

            BadgeTier.STARTER -> listOf(
                finColors.gold,
                finColors.income,
                finColors.walletBlue,
                finColors.transfer,
                finColors.coral,
                Color(0xFFFFB300),
                Color(0xFF26A69A)
            )
        }
    }

    val particles = remember(palette, particleCount) {
        val rand = Random(42)
        val shapes = ParticleShape.entries
        List(particleCount) { index ->
            ConfettiParticle(
                initialAngle = rand.nextFloat() * 2f * Math.PI.toFloat(),
                speed = rand.nextFloat() * 320f + 160f,
                size = rand.nextFloat() * 7f + 7f,
                color = palette[rand.nextInt(palette.size)],
                rotationSpeed = (rand.nextFloat() - 0.5f) * 720f,
                shape = shapes[index % shapes.size]
            )
        }
    }

    val progress = remember { Animatable(0f) }
    val starPath = remember { Path() }
    val diamondPath = remember { Path() }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1800, easing = FastOutSlowInEasing)
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val t = progress.value
        val alpha = (1f - t).coerceIn(0f, 1f)

        particles.forEach { p ->
            val distance = p.speed * t
            val x = center.x + cos(p.initialAngle) * distance
            val y = center.y + sin(p.initialAngle) * distance + (t * t * 140f) // gravity pull
            val currentRotation = p.rotationSpeed * t
            val pivot = Offset(x, y)
            val s = p.size

            rotate(degrees = currentRotation, pivot = pivot) {
                when (p.shape) {
                    ParticleShape.STARBURST -> {
                        starPath.reset()
                        starPath.moveTo(x, y - s)
                        starPath.lineTo(x + s * 0.25f, y - s * 0.25f)
                        starPath.lineTo(x + s, y)
                        starPath.lineTo(x + s * 0.25f, y + s * 0.25f)
                        starPath.lineTo(x, y + s)
                        starPath.lineTo(x - s * 0.25f, y + s * 0.25f)
                        starPath.lineTo(x - s, y)
                        starPath.lineTo(x - s * 0.25f, y - s * 0.25f)
                        starPath.close()
                        drawPath(path = starPath, color = p.color, alpha = alpha)
                    }

                    ParticleShape.DIAMOND -> {
                        diamondPath.reset()
                        diamondPath.moveTo(x, y - s)
                        diamondPath.lineTo(x + s * 0.65f, y)
                        diamondPath.lineTo(x, y + s)
                        diamondPath.lineTo(x - s * 0.65f, y)
                        diamondPath.close()
                        drawPath(path = diamondPath, color = p.color, alpha = alpha)
                    }

                    ParticleShape.RIBBON -> {
                        drawRect(
                            color = p.color,
                            topLeft = Offset(x - s / 2f, y - s / 3f),
                            size = Size(s, s * 0.60f),
                            alpha = alpha
                        )
                    }

                    ParticleShape.DOT -> {
                        drawCircle(
                            color = p.color,
                            radius = s * 0.45f,
                            center = pivot,
                            alpha = alpha
                        )
                    }
                }
            }
        }
    }
}
