package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.example.data.model.SessionType
import com.example.data.model.TimerSnapshot
import com.example.data.model.TimerStatus
import com.example.domain.StatisticsCalculator
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SoftGreen
import com.example.ui.theme.SoftPurple
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun PomodoroTimerRing(
    snapshot: TimerSnapshot,
    sessionsBeforeLongBreak: Int,
    modifier: Modifier = Modifier
) {
    val total = snapshot.totalDurationSeconds.coerceAtLeast(1)
    val targetProgress = (snapshot.remainingSeconds.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(stiffness = 280f, dampingRatio = 0.85f),
        label = "timer_progress"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val primaryArcColor = when (snapshot.sessionType) {
        SessionType.FOCUS -> ElectricBlue
        SessionType.SHORT_BREAK -> SoftGreen
        SessionType.LONG_BREAK -> SoftPurple
    }
    val secondaryArcColor = when (snapshot.sessionType) {
        SessionType.FOCUS -> SoftPurple
        SessionType.SHORT_BREAK -> ElectricBlue
        SessionType.LONG_BREAK -> ElectricBlue
    }
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val surfaceGlow = if (snapshot.status == TimerStatus.RUNNING) {
        primaryArcColor.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val dialSize = min(maxWidth, 300.dp)
        Box(
            modifier = Modifier.size(dialSize),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = size.minDimension * 0.055f
                val padding = strokeWidth * 1.4f
                val arcDiameter = size.minDimension - padding * 2
                val topLeft = Offset(padding, padding)
                val arcSize = Size(arcDiameter, arcDiameter)
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = arcDiameter / 2f

                // Subtle pulsing aura when running
                if (snapshot.status == TimerStatus.RUNNING) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(surfaceGlow, Color.Transparent),
                            center = center,
                            radius = (size.minDimension / 2f) * pulseScale
                        ),
                        radius = (size.minDimension / 2f) * pulseScale,
                        center = center
                    )
                }

                // Precision dial ticks
                val tickCount = 60
                for (i in 0 until tickCount) {
                    val angleRad = Math.toRadians((i * 6.0) - 90.0)
                    val isMajor = i % 5 == 0
                    val innerR = radius - strokeWidth * (if (isMajor) 1.45f else 1.2f)
                    val outerR = radius - strokeWidth * 0.85f
                    drawLine(
                        color = trackColor.copy(alpha = if (isMajor) 0.7f else 0.35f),
                        start = Offset(
                            x = center.x + (innerR * cos(angleRad)).toFloat(),
                            y = center.y + (innerR * sin(angleRad)).toFloat()
                        ),
                        end = Offset(
                            x = center.x + (outerR * cos(angleRad)).toFloat(),
                            y = center.y + (outerR * sin(angleRad)).toFloat()
                        ),
                        strokeWidth = if (isMajor) 2.5f else 1.5f,
                        cap = StrokeCap.Round
                    )
                }

                // Background ring track
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Active gradient sweep arc
                val sweep = 360f * animatedProgress
                if (sweep > 0.5f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(primaryArcColor, secondaryArcColor, primaryArcColor),
                            center = center
                        ),
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )

                    // Glowing tip indicator
                    val endAngleRad = Math.toRadians((sweep - 90f).toDouble())
                    val tipOffset = Offset(
                        x = center.x + (radius * cos(endAngleRad)).toFloat(),
                        y = center.y + (radius * sin(endAngleRad)).toFloat()
                    )
                    drawCircle(
                        color = Color.White,
                        radius = strokeWidth * 0.38f,
                        center = tipOffset
                    )
                }
            }

            // Center readout
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = snapshot.sessionType.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = primaryArcColor,
                    letterSpacing = 1.8.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("timer_session_label")
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = StatisticsCalculator.formatTimerClock(snapshot.remainingSeconds),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.testTag("timer_clock_text")
                )

                Spacer(modifier = Modifier.height(8.dp))

                val statusLabel = when (snapshot.status) {
                    TimerStatus.IDLE -> "Ready"
                    TimerStatus.RUNNING -> "In Progress"
                    TimerStatus.PAUSED -> "Paused"
                    TimerStatus.COMPLETED -> "Completed"
                }
                val statusColor = when (snapshot.status) {
                    TimerStatus.PAUSED -> AmberWarning
                    TimerStatus.COMPLETED -> SoftGreen
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Cycle progress dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val count = sessionsBeforeLongBreak.coerceIn(1, 10)
                    for (i in 0 until count) {
                        val filled = i < snapshot.completedFocusInCycle
                        Box(
                            modifier = Modifier
                                .size(if (filled) 9.dp else 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) primaryArcColor
                                    else MaterialTheme.colorScheme.outline
                                )
                        )
                    }
                }
            }
        }
    }
}
