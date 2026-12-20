package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.DetectionThresholds
import com.example.domain.model.SpeedUnit
import com.example.service.MonitoringState
import com.example.ui.components.CenteredAnalogAxisBar
import com.example.ui.components.ClassificationBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SeverityBadge
import com.example.ui.components.formatShortTime
import com.example.ui.theme.ResQTheme
import com.example.ui.theme.TelemetryTextStyle
import java.util.Locale

@Composable
fun DetectionScreen(
    monitoringState: MonitoringState,
    speedUnit: SpeedUnit = SpeedUnit.KMH,
    onToggleMonitoring: (Boolean) -> Unit,
    onSaveThresholds: (DetectionThresholds) -> Unit,
    onResetThresholds: () -> Unit
) {
    val reading = monitoringState.latestReading
    val eval = monitoringState.latestEvaluation
    val thresholds = monitoringState.thresholds
    val safety = ResQTheme.safetyColors

    var showThresholdEditor by remember { mutableStateOf(false) }

    var draftAccel by remember(thresholds) { mutableDoubleStateOf(thresholds.accelThresholdG) }
    var draftGyro by remember(thresholds) { mutableDoubleStateOf(thresholds.gyroThresholdDegPerSec) }
    var draftSpeedDrop by remember(thresholds) { mutableDoubleStateOf(thresholds.speedDropKmh) }
    var draftSpeedWin by remember(thresholds) { mutableIntStateOf(thresholds.speedWindowSeconds) }
    var draftConfirmSec by remember(thresholds) { mutableIntStateOf(thresholds.confirmationTimeoutSeconds) }
    var draftCooldownSec by remember(thresholds) { mutableIntStateOf(thresholds.cooldownSeconds) }

    LaunchedEffect(thresholds) {
        draftAccel = thresholds.accelThresholdG
        draftGyro = thresholds.gyroThresholdDegPerSec
        draftSpeedDrop = thresholds.speedDropKmh
        draftSpeedWin = thresholds.speedWindowSeconds
        draftConfirmSec = thresholds.confirmationTimeoutSeconds
        draftCooldownSec = thresholds.cooldownSeconds
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Detection Console",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Rule-based thresholds • Zero ML models",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { onToggleMonitoring(!monitoringState.isMonitoringActive) },
                        colors = if (monitoringState.isMonitoringActive) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        },
                        modifier = Modifier.testTag("detection_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (monitoringState.isMonitoringActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(if (monitoringState.isMonitoringActive) "Stop" else "Start")
                    }
                }
            }

            // Current Rule Evaluation Status
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ClassificationBadge(eval.classification)
                            SeverityBadge(monitoringState.latestSeverity.level.name)
                        }
                        Text(
                            text = eval.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (eval.triggeredConditions.isNotEmpty()) {
                            HorizontalDivider()
                            eval.triggeredConditions.forEach { cond ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = cond.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = safety.warning
                                    )
                                    Text(
                                        text = "${cond.observedValue} (${cond.thresholdValue})",
                                        style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Reliable streams: ${reading.reliableStreamCount}/3 • Cooldown: ${if (eval.inCooldown) "${eval.cooldownRemainingSeconds}s" else "Ready"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Accelerometer Card (Digital + Analog Centered Linear Bars)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Sensors,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Accelerometer (Smoothed)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Text(
                                text = if (reading.accelAvailable) {
                                    String.format(Locale.US, "%.2f g", reading.accelMagnitudeG)
                                } else {
                                    "N/A"
                                },
                                style = TelemetryTextStyle,
                                color = if (reading.accelAvailable && reading.accelMagnitudeG >= thresholds.accelThresholdG) {
                                    safety.critical
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }

                        CenteredAnalogAxisBar(
                            axisLabel = "X",
                            value = reading.accelXMs2,
                            unit = "m/s²",
                            maxAbsValue = 30f,
                            available = reading.accelAvailable,
                            barColor = MaterialTheme.colorScheme.primary
                        )
                        CenteredAnalogAxisBar(
                            axisLabel = "Y",
                            value = reading.accelYMs2,
                            unit = "m/s²",
                            maxAbsValue = 30f,
                            available = reading.accelAvailable,
                            barColor = MaterialTheme.colorScheme.tertiary
                        )
                        CenteredAnalogAxisBar(
                            axisLabel = "Z",
                            value = reading.accelZMs2,
                            unit = "m/s²",
                            maxAbsValue = 30f,
                            available = reading.accelAvailable,
                            barColor = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = if (reading.accelAvailable) {
                                String.format(
                                    Locale.US,
                                    "Magnitude: %.2f m/s² • Threshold: ≥ %.2f g",
                                    reading.accelMagnitudeMs2,
                                    thresholds.accelThresholdG
                                )
                            } else {
                                "Accelerometer unavailable or monitoring paused."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Gyroscope Card (Digital + Analog Centered Linear Bars)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Speed,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Gyroscope (Smoothed)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Text(
                                text = if (reading.gyroAvailable) {
                                    String.format(Locale.US, "%.1f °/s", reading.gyroMagnitudeDegSec)
                                } else {
                                    "N/A"
                                },
                                style = TelemetryTextStyle,
                                color = if (reading.gyroAvailable && reading.gyroMagnitudeDegSec >= thresholds.gyroThresholdDegPerSec) {
                                    safety.critical
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                }
                            )
                        }

                        CenteredAnalogAxisBar(
                            axisLabel = "X",
                            value = reading.gyroXRadSec,
                            unit = "rad/s",
                            maxAbsValue = 10f,
                            available = reading.gyroAvailable,
                            barColor = MaterialTheme.colorScheme.primary
                        )
                        CenteredAnalogAxisBar(
                            axisLabel = "Y",
                            value = reading.gyroYRadSec,
                            unit = "rad/s",
                            maxAbsValue = 10f,
                            available = reading.gyroAvailable,
                            barColor = MaterialTheme.colorScheme.tertiary
                        )
                        CenteredAnalogAxisBar(
                            axisLabel = "Z",
                            value = reading.gyroZRadSec,
                            unit = "rad/s",
                            maxAbsValue = 10f,
                            available = reading.gyroAvailable,
                            barColor = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "Threshold: ≥ ${String.format(Locale.US, "%.0f", thresholds.gyroThresholdDegPerSec)} °/s angular velocity",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // GPS Telemetry Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.GpsFixed,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text("GPS Telemetry", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = reading.gps.availability.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Coordinates", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (reading.gps.latitude != null && reading.gps.longitude != null) {
                                    String.format(Locale.US, "%.5f, %.5f", reading.gps.latitude, reading.gps.longitude)
                                } else {
                                    "Not Available"
                                },
                                style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Speed / Drop (${thresholds.speedWindowSeconds}s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${reading.gps.speedKmh?.let { speedUnit.formatSpeed(it, 1) } ?: "Unknown"} / ${reading.speedDropKmhInWindow?.let { speedUnit.formatSpeed(it, 1) } ?: "Unknown"}",
                                style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Accuracy", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = reading.gps.accuracyMeters?.let { String.format(Locale.US, "±%.0f m", it) } ?: "Unknown",
                                style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize)
                            )
                        }
                    }
                }
            }

            // Configurable Experimental Thresholds
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("Experimental Thresholds", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Initial test values, not universally validated",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(
                                onClick = { showThresholdEditor = !showThresholdEditor },
                                modifier = Modifier.testTag("toggle_threshold_editor_button")
                            ) {
                                Text(if (showThresholdEditor) "Hide" else "Edit")
                            }
                        }

                        if (!showThresholdEditor) {
                            Text(
                                text = "Accel: ${String.format(Locale.US, "%.1f", thresholds.accelThresholdG)} g • Gyro: ${String.format(Locale.US, "%.0f", thresholds.gyroThresholdDegPerSec)} °/s • Speed Drop: ${speedUnit.formatSpeed(thresholds.speedDropKmh, 0)} / ${thresholds.speedWindowSeconds}s • Timeout: ${thresholds.confirmationTimeoutSeconds}s • Cooldown: ${thresholds.cooldownSeconds}s",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            ThresholdSlider(
                                label = "Acceleration Magnitude",
                                valueLabel = String.format(Locale.US, "%.1f g", draftAccel),
                                value = draftAccel.toFloat(),
                                range = 1.5f..8.0f,
                                onValueChange = { draftAccel = it.toDouble() }
                            )
                            ThresholdSlider(
                                label = "Angular Velocity",
                                valueLabel = String.format(Locale.US, "%.0f °/s", draftGyro),
                                value = draftGyro.toFloat(),
                                range = 80f..450f,
                                onValueChange = { draftGyro = it.toDouble() }
                            )
                            ThresholdSlider(
                                label = "Sudden Speed Reduction",
                                valueLabel = speedUnit.formatSpeed(draftSpeedDrop, 0),
                                value = draftSpeedDrop.toFloat(),
                                range = 10f..80f,
                                onValueChange = { draftSpeedDrop = it.toDouble() }
                            )
                            ThresholdSlider(
                                label = "Speed Window",
                                valueLabel = "${draftSpeedWin}s",
                                value = draftSpeedWin.toFloat(),
                                range = 1f..6f,
                                onValueChange = { draftSpeedWin = it.toInt() }
                            )
                            ThresholdSlider(
                                label = "Confirmation Timeout",
                                valueLabel = "${draftConfirmSec}s",
                                value = draftConfirmSec.toFloat(),
                                range = 10f..90f,
                                onValueChange = { draftConfirmSec = it.toInt() }
                            )
                            ThresholdSlider(
                                label = "Alert Cooldown",
                                valueLabel = "${draftCooldownSec}s",
                                value = draftCooldownSec.toFloat(),
                                range = 5f..60f,
                                onValueChange = { draftCooldownSec = it.toInt() }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onResetThresholds,
                                    modifier = Modifier.testTag("reset_thresholds_button")
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Reset defaults")
                                }
                                Button(
                                    onClick = {
                                        onSaveThresholds(
                                            thresholds.copy(
                                                accelThresholdG = draftAccel,
                                                gyroThresholdDegPerSec = draftGyro,
                                                speedDropKmh = draftSpeedDrop,
                                                speedWindowSeconds = draftSpeedWin,
                                                confirmationTimeoutSeconds = draftConfirmSec,
                                                cooldownSeconds = draftCooldownSec
                                            )
                                        )
                                        showThresholdEditor = false
                                    },
                                    modifier = Modifier.testTag("save_thresholds_button")
                                ) {
                                    Text("Save Thresholds")
                                }
                            }
                        }
                    }
                }
            }

            // Recent Debug Sensor History
            item {
                SectionHeader(
                    title = "Recent Sensor Log (Debug Buffer)",
                    subtitle = "Latest ${monitoringState.debugHistory.size} preprocessed samples"
                )
            }

            if (monitoringState.debugHistory.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Sensors,
                        title = "No samples captured yet",
                        message = "Start monitoring to stream and inspect filtered accelerometer, gyroscope, and rule events."
                    )
                }
            } else {
                items(monitoringState.debugHistory.take(15)) { entry ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${formatShortTime(entry.timestampMs)} • ${entry.note}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "A: ${entry.accelG?.let { String.format(Locale.US, "%.2fg", it) } ?: "N/A"}  G: ${entry.gyroDegSec?.let { String.format(Locale.US, "%.0f°/s", it) } ?: "N/A"}  V: ${entry.speedKmh?.let { speedUnit.formatSpeed(it, 1) } ?: "N/A"}",
                                    style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ClassificationBadge(entry.classification)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ThresholdSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(valueLabel, style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize), color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
