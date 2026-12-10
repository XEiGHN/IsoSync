package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AgentOrbitalState
import com.example.data.PersonaAccentStyle
import com.example.ui.theme.LocalIsoSyncColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun IsoOrbitalAgentCore(
    state: AgentOrbitalState,
    modifier: Modifier = Modifier,
    coreSize: Dp = 88.dp,
    accentStyle: PersonaAccentStyle = PersonaAccentStyle.CYAN
) {
    val semantic = LocalIsoSyncColors.current
    val personaPrimary = when (accentStyle) {
        PersonaAccentStyle.CYAN -> MaterialTheme.colorScheme.primary
        PersonaAccentStyle.INDIGO -> semantic.theoryIndigo
        PersonaAccentStyle.EMERALD -> semantic.conceptEmerald
    }
    val targetAccent = when (state) {
        AgentOrbitalState.IDLE -> personaPrimary
        AgentOrbitalState.THINKING -> semantic.theoryIndigo
        AgentOrbitalState.STREAMING -> personaPrimary
        AgentOrbitalState.EXECUTING_ACTION -> semantic.conceptEmerald
        AgentOrbitalState.SUCCESS -> semantic.conceptEmerald
        AgentOrbitalState.ERROR -> MaterialTheme.colorScheme.error
    }
    val secondaryAccent = when (state) {
        AgentOrbitalState.ERROR -> MaterialTheme.colorScheme.errorContainer
        AgentOrbitalState.EXECUTING_ACTION -> MaterialTheme.colorScheme.primary
        else -> when (accentStyle) {
            PersonaAccentStyle.INDIGO -> MaterialTheme.colorScheme.primary
            PersonaAccentStyle.EMERALD -> MaterialTheme.colorScheme.primary
            PersonaAccentStyle.CYAN -> semantic.theoryIndigo
        }
    }
    val surfaceCore = MaterialTheme.colorScheme.surfaceContainerLowest

    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = spring(stiffness = 220f),
        label = "orbital_accent"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = secondaryAccent,
        animationSpec = spring(stiffness = 220f),
        label = "orbital_secondary"
    )

    val isActive = state == AgentOrbitalState.THINKING ||
        state == AgentOrbitalState.STREAMING ||
        state == AgentOrbitalState.EXECUTING_ACTION

    // Only run continuous GPU/Canvas animations while actively thinking, streaming, or sweeping.
    // When idle/resting, render a crisp zero-overhead prism state for smooth 60fps scrolling & battery life.
    val outerAngle: Float
    val innerAngle: Float
    val pulse: Float
    if (isActive) {
        val infiniteTransition = rememberInfiniteTransition(label = "orbital_core_transition")
        outerAngle = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "outer_orbit_angle"
        ).value
        innerAngle = infiniteTransition.animateFloat(
            initialValue = 360f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "inner_orbit_angle"
        ).value
        pulse = infiniteTransition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "core_pulse"
        ).value
    } else {
        outerAngle = 0f
        innerAngle = 24f
        pulse = 1.0f
    }

    Box(
        modifier = modifier.size(coreSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val minDim = min(size.width, size.height)
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = minDim * 0.48f

            // Atmospheric radial aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedAccent.copy(alpha = if (isActive) 0.34f else 0.18f),
                        animatedSecondary.copy(alpha = 0.08f),
                        animatedAccent.copy(alpha = 0f)
                    ),
                    center = center,
                    radius = maxRadius * pulse
                ),
                radius = maxRadius * pulse,
                center = center
            )

            // Outer dashed telemetry orbit
            val outerRingRadius = minDim * 0.42f
            rotate(degrees = outerAngle, pivot = center) {
                drawCircle(
                    color = animatedAccent.copy(alpha = 0.28f),
                    radius = outerRingRadius,
                    center = center,
                    style = Stroke(
                        width = minDim * 0.018f,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(minDim * 0.08f, minDim * 0.055f),
                            0f
                        )
                    )
                )
                drawArc(
                    color = animatedAccent,
                    startAngle = -35f,
                    sweepAngle = if (isActive) 130f else 85f,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRingRadius, center.y - outerRingRadius),
                    size = Size(outerRingRadius * 2f, outerRingRadius * 2f),
                    style = Stroke(width = minDim * 0.028f, cap = StrokeCap.Round)
                )
            }

            // Counter-rotating inner orbital ring + satellite nodes
            val innerRingRadius = minDim * 0.30f
            rotate(degrees = innerAngle, pivot = center) {
                drawCircle(
                    color = animatedSecondary.copy(alpha = 0.45f),
                    radius = innerRingRadius,
                    center = center,
                    style = Stroke(width = minDim * 0.016f)
                )

                val nodeAngles = listOf(0.0, 2.1, 4.2)
                nodeAngles.forEachIndexed { idx, rad ->
                    val nodeX = center.x + innerRingRadius * cos(rad).toFloat()
                    val nodeY = center.y + innerRingRadius * sin(rad).toFloat()
                    val nodeColor = if (idx == 0) animatedAccent else animatedSecondary
                    drawCircle(
                        color = nodeColor.copy(alpha = 0.35f),
                        radius = minDim * 0.048f,
                        center = Offset(nodeX, nodeY)
                    )
                    drawCircle(
                        color = nodeColor,
                        radius = minDim * 0.024f,
                        center = Offset(nodeX, nodeY)
                    )
                }
            }

            // Central recessed sphere + glowing isomorphic prism
            val coreRadius = minDim * 0.175f * (0.94f + (pulse - 0.88f) * 0.28f)
            drawCircle(
                color = surfaceCore,
                radius = coreRadius,
                center = center
            )
            drawCircle(
                color = animatedAccent.copy(alpha = 0.78f),
                radius = coreRadius,
                center = center,
                style = Stroke(width = minDim * 0.022f)
            )

            val prismR = coreRadius * 0.62f
            val prismPath = Path().apply {
                for (i in 0 until 6) {
                    val angle = (i * 60.0 - 90.0) * PI / 180.0
                    val px = center.x + prismR * cos(angle).toFloat()
                    val py = center.y + prismR * sin(angle).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(
                path = prismPath,
                brush = Brush.linearGradient(
                    colors = listOf(animatedAccent, animatedSecondary),
                    start = Offset(center.x - prismR, center.y - prismR),
                    end = Offset(center.x + prismR, center.y + prismR)
                )
            )
        }
    }
}
