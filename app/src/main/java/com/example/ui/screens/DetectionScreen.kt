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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DetectionThresholds
import com.example.domain.model.SpeedUnit
import com.example.service.MonitoringState
import com.example.ui.components.ClassificationBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GpsSpeedSparkline
import com.example.ui.components.LiveSensorGraphCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SeverityBadge
import com.example.ui.components.SimulatorWsCard
import com.example.ui.components.formatShortTime
import com.example.ui.i18n.LocalScreenStrings
import com.example.ui.theme.ResQTheme
import com.example.ui.theme.TelemetryTextStyle
import java.util.Locale

@Composable
fun DetectionScreen(
    monitoringState: MonitoringState,
    speedUnit: SpeedUnit = SpeedUnit.KMH,
    onToggleMonitoring: (Boolean) -> Unit,
    onSaveThresholds: (DetectionThresholds) -> Unit,
    onResetThresholds: () -> Unit,
    onResetPeaks: () -> Unit = {},
    onToggleSimulatorMode: (Boolean) -> Unit = {},
    onFeedback: (String) -> Unit = {}
) {
    val reading = monitoringState.latestReading
    val eval = monitoringState.latestEvaluation
    val thresholds = monitoringState.thresholds
    val safety = ResQTheme.safetyColors
    val s = LocalScreenStrings.current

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
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = s.detectionTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = s.detectionSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = { onToggleMonitoring(!monitoringState.isMonitoringActive) },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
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
                        modifier = Modifier
                            .width(164.dp)
                            .height(48.dp)
                            .testTag("detection_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (monitoringState.isMonitoringActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (monitoringState.isMonitoringActive) s.stop else s.startMonitoring,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            minLines = 2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        HorizontalDivider()
                        // Reserve fixed slot for triggered condition summary so cards below never jump vertically.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            val topTrigger = eval.triggeredConditions.firstOrNull()
                            if (topTrigger != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (eval.triggeredConditions.size > 1) {
                                            "${topTrigger.label} (+${eval.triggeredConditions.size - 1})"
                                        } else {
                                            topTrigger.label
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = safety.warning,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Text(
                                        text = "${topTrigger.observedValue} (${topTrigger.thresholdValue})",
                                        style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            } else {
                                Text(
                                    text = "${reading.reliableStreamCount}/3 • ${if (eval.inCooldown) "${eval.cooldownRemainingSeconds}s" else s.ready}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Simulator WebSocket Endpoint Mode Toggle
            item(key = "simulator_ws_card") {
                SimulatorWsCard(
                    enabled = monitoringState.simulatorModeEnabled,
                    wsState = monitoringState.wsServerState,
                    onToggle = onToggleSimulatorMode,
                    onCopyFeedback = onFeedback
                )
            }

            // Accelerometer Live Graph Card (Total g vs Threshold + 3-Axis waveform)
            item(key = "accel_graph_card") {
                LiveSensorGraphCard(
                    title = s.accelSmoothed,
                    icon = Icons.Outlined.Sensors,
                    accentColor = MaterialTheme.colorScheme.primary,
                    available = reading.accelAvailable,
                    history = monitoringState.accelHistory,
                    liveMagnitude = maxOf(reading.accelMagnitudeG, reading.peakAccelG),
                    magnitudeUnit = "g",
                    magnitudeDecimals = 2,
                    thresholdValue = thresholds.accelThresholdG,
                    baseMaxMagnitude = 5f,
                    baseAxisRange = 20f,
                    axisUnit = "m/s²",
                    xValue = reading.accelXMs2,
                    yValue = reading.accelYMs2,
                    zValue = reading.accelZMs2,
                    sessionPeak = monitoringState.sessionPeakAccelG,
                    emptyHint = if (monitoringState.isMonitoringActive) s.ready else s.noSamplesTitle,
                    testTagPrefix = "accel_graph",
                    onResetPeak = onResetPeaks
                )
            }

            // Gyroscope Live Graph Card (Total °/s vs Threshold + 3-Axis waveform)
            item(key = "gyro_graph_card") {
                LiveSensorGraphCard(
                    title = s.gyroSmoothed,
                    icon = Icons.Outlined.Speed,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    available = reading.gyroAvailable,
                    history = monitoringState.gyroHistory,
                    liveMagnitude = maxOf(reading.gyroMagnitudeDegSec, reading.peakGyroDegSec),
                    magnitudeUnit = "°/s",
                    magnitudeDecimals = 0,
                    thresholdValue = thresholds.gyroThresholdDegPerSec,
                    baseMaxMagnitude = 300f,
                    baseAxisRange = 6f,
                    axisUnit = "rad/s",
                    xValue = reading.gyroXRadSec,
                    yValue = reading.gyroYRadSec,
                    zValue = reading.gyroZRadSec,
                    sessionPeak = monitoringState.sessionPeakGyroDegSec,
                    emptyHint = if (monitoringState.isMonitoringActive) s.ready else s.noSamplesTitle,
                    testTagPrefix = "gyro_graph",
                    onResetPeak = onResetPeaks
                )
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
                                Text(s.gpsTelemetry, style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = reading.gps.availability.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        GpsSpeedSparkline(
                            samples = monitoringState.speedHistory,
                            accentColor = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(s.coordinates, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (reading.gps.latitude != null && reading.gps.longitude != null) {
                                    String.format(Locale.US, "%.5f, %.5f", reading.gps.latitude, reading.gps.longitude)
                                } else {
                                    s.unknown
                                },
                                style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${s.speedDrop} (${thresholds.speedWindowSeconds}s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${reading.gps.speedKmh?.let { speedUnit.formatSpeed(it, 1) } ?: s.unknown} / ${reading.speedDropKmhInWindow?.let { speedUnit.formatSpeed(it, 1) } ?: s.unknown}",
                                style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(s.accuracy, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = reading.gps.accuracyMeters?.let { String.format(Locale.US, "±%.0f m", it) } ?: s.unknown,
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
                                    Text(s.experimentalThresholds, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        s.experimentalThresholdsSub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(
                                onClick = { showThresholdEditor = !showThresholdEditor },
                                modifier = Modifier.testTag("toggle_threshold_editor_button")
                            ) {
                                Text(if (showThresholdEditor) s.hide else s.edit)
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
                                    Text(s.saveThresholds)
                                }
                            }
                        }
                    }
                }
            }

            // Recent Debug Sensor History
            item {
                SectionHeader(
                    title = s.sensorLogTitle,
                    subtitle = "${monitoringState.debugHistory.size}"
                )
            }

            if (monitoringState.debugHistory.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Sensors,
                        title = s.noSamplesTitle,
                        message = s.noSamplesDesc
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
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${formatShortTime(entry.timestampMs)} • ${entry.note}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "A: ${entry.accelG?.let { String.format(Locale.US, "%.2fg", it) } ?: "N/A"}  G: ${entry.gyroDegSec?.let { String.format(Locale.US, "%.0f°/s", it) } ?: "N/A"}  V: ${entry.speedKmh?.let { speedUnit.formatSpeed(it, 1) } ?: "N/A"}",
                                    style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
