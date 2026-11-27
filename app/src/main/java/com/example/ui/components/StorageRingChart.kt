package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceStorageInfo
import com.example.data.model.formatBytes
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.SkyCyan

@Composable
fun StorageRingChart(
    storageInfo: DeviceStorageInfo,
    isScanning: Boolean,
    usedLabel: String,
    freeLabel: String,
    modifier: Modifier = Modifier,
    ringSize: Dp = 196.dp
) {
    val animatedFraction by animateFloatAsState(
        targetValue = storageInfo.usedFraction,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "storage_fraction"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "scan_pulse")
    val sweepRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600),
            repeatMode = RepeatMode.Restart
        ),
        label = "scan_rotation"
    )

    val usedPercent = (animatedFraction * 100f).toInt()
    val trackColor = Color.White.copy(alpha = 0.22f)
    val primaryArcStart = Color(0xFFFFFFFF)
    val primaryArcEnd = Color(0xFF7DD3FC)

    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 18.dp.toPx()
            val inset = strokeWidth / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Outer subtle halo
            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )

            // Track ring
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Real used storage arc
            val usedSweep = 270f * animatedFraction
            if (usedSweep > 1f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(primaryArcStart, primaryArcEnd, Color(0xFF38BDF8), primaryArcStart)
                    ),
                    startAngle = 135f,
                    sweepAngle = usedSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }

            // Category accents along inner ring when scanned bytes exist
            val total = storageInfo.totalBytes.coerceAtLeast(1L).toFloat()
            val innerInset = inset + strokeWidth * 0.85f
            val innerSize = Size(size.width - innerInset * 2, size.height - innerInset * 2)
            val innerTopLeft = Offset(innerInset, innerInset)
            val segments = listOf(
                storageInfo.scannedPhotosBytes to AccentViolet,
                storageInfo.scannedVideosBytes to AccentCoral,
                storageInfo.scannedDocsBytes to AccentAmber,
                storageInfo.scannedJunkBytes to AccentEmerald
            )
            var currentAngle = 135f
            segments.forEach { (bytes, color) ->
                val segSweep = ((bytes / total) * 270f).coerceAtMost(270f - (currentAngle - 135f))
                if (segSweep >= 2f) {
                    drawArc(
                        color = color,
                        startAngle = currentAngle,
                        sweepAngle = segSweep,
                        useCenter = false,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                    )
                    currentAngle += segSweep + 2f
                }
            }

            // Animated scan radar arc
            if (isScanning) {
                drawArc(
                    color = SkyCyan,
                    startAngle = sweepRotation,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$usedPercent%",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "$usedLabel ${formatBytes(storageInfo.usedBytes)}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.92f)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "$freeLabel ${formatBytes(storageInfo.freeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFBAE6FD)
                )
                Spacer(modifier = Modifier.width(2.dp))
            }
        }
    }
}
