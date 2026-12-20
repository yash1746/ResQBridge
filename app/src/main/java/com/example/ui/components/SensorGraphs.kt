package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.SensorGraphPoint
import com.example.ui.theme.ResQTheme
import com.example.ui.theme.TelemetryTextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Fixed-geometry live telemetry graph card supporting both Magnitude vs Threshold
 * and 3-Axis (X / Y / Z) waveforms without layout shifts during high-rate sensor updates.
 */
@Composable
fun LiveSensorGraphCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    available: Boolean,
    history: List<SensorGraphPoint>,
    liveMagnitude: Double,
    magnitudeUnit: String,
    magnitudeDecimals: Int,
    thresholdValue: Double,
    baseMaxMagnitude: Float,
    baseAxisRange: Float,
    axisUnit: String,
    xValue: Float,
    yValue: Float,
    zValue: Float,
    sessionPeak: Double,
    emptyHint: String,
    testTagPrefix: String,
    onResetPeak: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val safety = ResQTheme.safetyColors
    var showThreeAxis by remember { mutableStateOf(false) }

    val xColor = MaterialTheme.colorScheme.primary
    val yColor = MaterialTheme.colorScheme.tertiary
    val zColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val zeroLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    val thresholdColor = safety.critical

    val isAboveThreshold = available && liveMagnitude >= thresholdValue
    val isPeakAboveThreshold = sessionPeak >= thresholdValue

    val magFormat = if (magnitudeDecimals == 0) "%.0f" else "%.${magnitudeDecimals}f"
    val liveMagText = if (available) {
        "${String.format(Locale.US, magFormat, liveMagnitude)} $magnitudeUnit"
    } else {
        "N/A"
    }
    val peakText = if (sessionPeak > 0.0) {
        "${String.format(Locale.US, magFormat, sessionPeak)} $magnitudeUnit"
    } else {
        "--"
    }

    // Smooth stepped upper bounds so the Y-axis stays calm instead of bouncing every tick.
    val historyMaxMag = remember(history, thresholdValue, baseMaxMagnitude) {
        val rawMax = history.maxOfOrNull { it.magnitude } ?: 0f
        val minRequired = max(baseMaxMagnitude, (thresholdValue * 1.25).toFloat())
        steppedCeiling(max(rawMax * 1.1f, minRequired), baseMaxMagnitude)
    }
    val historyMaxAxis = remember(history, baseAxisRange) {
        val rawAbsMax = history.maxOfOrNull {
            max(abs(it.x), max(abs(it.y), abs(it.z)))
        } ?: 0f
        steppedCeiling(max(rawAbsMax * 1.15f, baseAxisRange), baseAxisRange)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isAboveThreshold) safety.critical.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Fixed-height header row: title + fixed-width right-aligned tabular readout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isAboveThreshold) safety.critical else accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = liveMagText,
                    style = TelemetryTextStyle,
                    color = if (isAboveThreshold) safety.critical else accentColor,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.width(104.dp)
                )
            }

            // Mode switch + Peak hold pill (fixed 48dp touch target row)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GraphModePill(
                        label = "Total",
                        selected = !showThreeAxis,
                        onClick = { showThreeAxis = false },
                        modifier = Modifier.testTag("${testTagPrefix}_mode_total")
                    )
                    GraphModePill(
                        label = "3-Axis",
                        selected = showThreeAxis,
                        onClick = { showThreeAxis = true },
                        modifier = Modifier.testTag("${testTagPrefix}_mode_axes")
                    )
                }

                Surface(
                    color = if (isPeakAboveThreshold) {
                        safety.criticalContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .then(
                            if (onResetPeak != null) {
                                Modifier
                                    .clickable(role = Role.Button, onClick = onResetPeak)
                                    .semantics { contentDescription = "Reset peak reading" }
                            } else {
                                Modifier
                            }
                        )
                        .testTag("${testTagPrefix}_peak_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Peak",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPeakAboveThreshold) safety.onCriticalContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            text = peakText,
                            style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = if (isPeakAboveThreshold) safety.onCriticalContainer else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }

            // Fixed-height live graph viewport (zero height jump when data starts/stops)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 8.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
                ) {
                    // Fixed-width Y-axis labels gutter
                    Column(
                        modifier = Modifier
                            .width(42.dp)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        val topLabel = if (showThreeAxis) {
                            String.format(Locale.US, "+%.0f", historyMaxAxis)
                        } else {
                            String.format(Locale.US, if (historyMaxMag < 10f) "%.1f" else "%.0f", historyMaxMag)
                        }
                        val midLabel = if (showThreeAxis) {
                            "0"
                        } else {
                            String.format(Locale.US, if (historyMaxMag < 10f) "%.1f" else "%.0f", historyMaxMag / 2f)
                        }
                        val bottomLabel = if (showThreeAxis) {
                            String.format(Locale.US, "-%.0f", historyMaxAxis)
                        } else {
                            "0"
                        }
                        AxisLabel(topLabel)
                        AxisLabel(midLabel)
                        AxisLabel(bottomLabel)
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            if (w <= 1f || h <= 1f) return@Canvas

                            val dashGrid = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                            val gridStops = if (showThreeAxis) listOf(0f, 0.25f, 0.5f, 0.75f, 1f) else listOf(0f, 0.5f, 1f)
                            gridStops.forEach { stop ->
                                val y = h * stop
                                drawLine(
                                    color = if (showThreeAxis && stop == 0.5f) zeroLineColor else gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(w, y),
                                    strokeWidth = if (showThreeAxis && stop == 0.5f) 2f else 1.2f,
                                    pathEffect = if (showThreeAxis && stop == 0.5f) null else dashGrid
                                )
                            }

                            if (!showThreeAxis) {
                                // Threshold reference line
                                val thrNorm = (thresholdValue.toFloat() / historyMaxMag).coerceIn(0f, 1f)
                                val thrY = h * (1f - thrNorm)
                                drawLine(
                                    color = thresholdColor.copy(alpha = 0.85f),
                                    start = Offset(0f, thrY),
                                    end = Offset(w, thrY),
                                    strokeWidth = 2.5f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                )

                                if (history.size >= 2) {
                                    val count = history.size
                                    val stepX = w / (count - 1).coerceAtLeast(1)
                                    val linePath = Path()
                                    val fillPath = Path()
                                    var lastX = 0f
                                    var lastY = h

                                    history.forEachIndexed { idx, pt ->
                                        val x = idx * stepX
                                        val norm = (pt.magnitude / historyMaxMag).coerceIn(0f, 1f)
                                        val y = h * (1f - norm)
                                        if (idx == 0) {
                                            linePath.moveTo(x, y)
                                            fillPath.moveTo(x, h)
                                            fillPath.lineTo(x, y)
                                        } else {
                                            linePath.lineTo(x, y)
                                            fillPath.lineTo(x, y)
                                        }
                                        lastX = x
                                        lastY = y
                                    }
                                    fillPath.lineTo(lastX, h)
                                    fillPath.close()

                                    val strokeColor = if (isAboveThreshold) thresholdColor else accentColor
                                    drawPath(
                                        path = fillPath,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(strokeColor.copy(alpha = 0.28f), strokeColor.copy(alpha = 0.02f)),
                                            startY = 0f,
                                            endY = h
                                        )
                                    )
                                    drawPath(
                                        path = linePath,
                                        color = strokeColor,
                                        style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                    drawCircle(
                                        color = strokeColor.copy(alpha = 0.25f),
                                        radius = 10f,
                                        center = Offset(lastX, lastY)
                                    )
                                    drawCircle(
                                        color = strokeColor,
                                        radius = 5f,
                                        center = Offset(lastX, lastY)
                                    )
                                }
                            } else if (history.size >= 2) {
                                drawAxisSeries(history, { it.x }, historyMaxAxis, xColor, w, h)
                                drawAxisSeries(history, { it.y }, historyMaxAxis, yColor, w, h)
                                drawAxisSeries(history, { it.z }, historyMaxAxis, zColor, w, h)
                            }
                        }

                        if (!showThreeAxis) {
                            val thrText = "≥ ${String.format(Locale.US, magFormat, thresholdValue)} $magnitudeUnit"
                            Text(
                                text = thrText,
                                style = MaterialTheme.typography.labelSmall,
                                color = thresholdColor,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .background(
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .background(
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LegendDot("X", xColor)
                                LegendDot("Y", yColor)
                                LegendDot("Z", zColor)
                            }
                        }

                        if (history.size < 2) {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Sensors,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = emptyHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }

            // Fixed-height 3-column digital readout cells (tabular monospace, zero width jitter)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AxisValueCell("X", xValue, axisUnit, available, xColor, Modifier.weight(1f))
                AxisValueCell("Y", yValue, axisUnit, available, yColor, Modifier.weight(1f))
                AxisValueCell("Z", zValue, axisUnit, available, zColor, Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun GpsSpeedSparkline(
    samples: List<Pair<Long, Float>>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                drawLine(gridColor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1.2f, pathEffect = dash)
                drawLine(gridColor, Offset(0f, h), Offset(w, h), strokeWidth = 1.2f)

                if (samples.size >= 2) {
                    val maxSpeed = max(samples.maxOf { it.second } * 1.15f, 30f)
                    val stepX = w / (samples.size - 1).coerceAtLeast(1)
                    val linePath = Path()
                    val fillPath = Path()
                    var lastX = 0f
                    var lastY = h
                    samples.forEachIndexed { idx, (_, speed) ->
                        val x = idx * stepX
                        val norm = (speed / maxSpeed).coerceIn(0f, 1f)
                        val y = h * (1f - norm)
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                        lastX = x
                        lastY = y
                    }
                    fillPath.lineTo(lastX, h)
                    fillPath.close()
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.25f), accentColor.copy(alpha = 0.02f)),
                            startY = 0f,
                            endY = h
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = accentColor,
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawCircle(color = accentColor, radius = 4.5f, center = Offset(lastX, lastY))
                }
            }

            if (samples.size < 2) {
                Text(
                    text = "Waiting for GPS speed stream",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAxisSeries(
    history: List<SensorGraphPoint>,
    selector: (SensorGraphPoint) -> Float,
    maxAbs: Float,
    color: Color,
    width: Float,
    height: Float
) {
    val midY = height / 2f
    val stepX = width / (history.size - 1).coerceAtLeast(1)
    val path = Path()
    var lastX = 0f
    var lastY = midY
    history.forEachIndexed { idx, pt ->
        val x = idx * stepX
        val norm = (selector(pt) / maxAbs).coerceIn(-1f, 1f)
        val y = midY - norm * (midY * 0.92f)
        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        lastX = x
        lastY = y
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawCircle(color = color, radius = 4f, center = Offset(lastX, lastY))
}

@Composable
private fun GraphModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(50),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(role = Role.RadioButton, onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun AxisValueCell(
    axis: String,
    value: Float,
    unit: String,
    available: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.height(56.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = "$axis ($unit)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Text(
                text = if (available) String.format(Locale.US, "%+.2f", value) else "N/A",
                style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                color = if (available) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AxisLabel(text: String) {
    Text(
        text = text,
        style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        maxLines = 1
    )
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun steppedCeiling(needed: Float, base: Float): Float {
    val ratio = (needed / base).coerceAtLeast(1f)
    return when {
        ratio <= 1f -> base
        ratio <= 1.5f -> base * 1.5f
        ratio <= 2f -> base * 2f
        ratio <= 3f -> base * 3f
        else -> kotlin.math.ceil(needed / base) * base
    }
}
