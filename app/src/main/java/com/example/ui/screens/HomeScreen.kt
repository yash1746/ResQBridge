package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.EmergencyContactEntity
import com.example.data.local.IncidentEntity
import com.example.data.local.UserEntity
import com.example.service.MonitoringState
import com.example.ui.components.BrandHeaderRow
import com.example.ui.components.ClassificationBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ManualSosDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.SensorAvailabilityChip
import com.example.ui.components.SeverityBadge
import com.example.ui.components.SyncStatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.i18n.LocalScreenStrings
import com.example.ui.theme.ResQTheme

@Composable
fun HomeScreen(
    user: UserEntity?,
    primaryContact: EmergencyContactEntity?,
    monitoringState: MonitoringState,
    latestIncident: IncidentEntity?,
    pendingSyncCount: Int,
    onToggleMonitoring: (Boolean) -> Unit,
    onOpenDetection: () -> Unit,
    onOpenIncident: (String) -> Unit,
    onManualSos: (notes: String, hazard: String) -> Unit
) {
    val context = LocalContext.current
    val safety = ResQTheme.safetyColors
    val s = LocalScreenStrings.current
    var showSosDialog by remember { mutableStateOf(false) }

    val heroTint by animateColorAsState(
        targetValue = if (monitoringState.isMonitoringActive) safety.safe else MaterialTheme.colorScheme.outline,
        label = "hero_status_tint"
    )

    val pulseTransition = rememberInfiniteTransition(label = "monitoring_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (monitoringState.isMonitoringActive) 1.35f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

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
                    BrandHeaderRow(
                        subtitle = user?.fullName?.takeIf { it.isNotBlank() }?.let { "${s.welcomePrefix}, $it" } ?: s.safetyDashboard
                    )
                    if (pendingSyncCount > 0) {
                        Surface(
                            color = safety.warningContainer,
                            contentColor = safety.onWarningContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "$pendingSyncCount ${s.queuedWord}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }

            // Monitoring Hero Card
            item {
                val gradientColors = if (monitoringState.isMonitoringActive) {
                    listOf(
                        safety.safeContainer.copy(alpha = 0.85f),
                        MaterialTheme.colorScheme.surface
                    )
                } else {
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                        MaterialTheme.colorScheme.surface
                    )
                }
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(gradientColors))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(20.dp)) {
                                    if (monitoringState.isMonitoringActive) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .scale(pulseScale)
                                                .clip(CircleShape)
                                                .background(heroTint.copy(alpha = 0.3f))
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(heroTint)
                                    )
                                }
                                Text(
                                    text = if (monitoringState.isMonitoringActive) s.monitoringActive else s.monitoringInactive,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            ClassificationBadge(monitoringState.latestEvaluation.classification)
                        }

                        Text(
                            text = monitoringState.statusMessage
                                ?: if (monitoringState.isMonitoringActive) {
                                    s.monitoringActiveDesc
                                } else {
                                    s.monitoringInactiveDesc
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onToggleMonitoring(!monitoringState.isMonitoringActive) },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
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
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("toggle_monitoring_button")
                            ) {
                                Icon(
                                    imageVector = if (monitoringState.isMonitoringActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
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

                            Button(
                                onClick = onOpenDetection,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(52.dp)
                                    .testTag("open_detection_console_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Sensors,
                                    contentDescription = "Open Detection Console",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Manual SOS Card (Independent of Automatic Monitoring)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = safety.criticalContainer),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = s.manualSos,
                                style = MaterialTheme.typography.titleMedium,
                                color = safety.onCriticalContainer
                            )
                            Text(
                                text = s.manualSosDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = safety.onCriticalContainer.copy(alpha = 0.85f)
                            )
                        }
                        Button(
                            onClick = { showSosDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = safety.critical,
                                contentColor = Color.White
                            ),
                            shape = CircleShape,
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("manual_sos_button"),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Rounded.Emergency,
                                    contentDescription = "Trigger Manual SOS",
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "SOS",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            // Sensor Readiness Strip
            item {
                SectionHeader(
                    title = s.sensorAvailability,
                    subtitle = s.sensorAvailabilitySub
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SensorAvailabilityChip(
                        label = s.accelLabel,
                        availability = monitoringState.hardwareStatus.accelerometer,
                        modifier = Modifier.weight(1f)
                    )
                    SensorAvailabilityChip(
                        label = s.gyroLabel,
                        availability = monitoringState.hardwareStatus.gyroscope,
                        modifier = Modifier.weight(1f)
                    )
                    SensorAvailabilityChip(
                        label = s.gpsLabel,
                        availability = monitoringState.hardwareStatus.gps,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Detection System Status
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = s.ruleEngineTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = monitoringState.latestEvaluation.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            minLines = 2,
                            maxLines = 2
                        )
                    }
                }
            }

            // Emergency Contact Card
            item {
                SectionHeader(title = s.primaryContactTitle)
                Spacer(modifier = Modifier.height(8.dp))
                if (primaryContact != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = primaryContact.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${primaryContact.relationship} • ${primaryContact.phone}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${primaryContact.phone}"))
                                    runCatching { context.startActivity(dial) }
                                },
                                modifier = Modifier.testTag("call_primary_contact_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Call,
                                    contentDescription = "Call emergency contact"
                                )
                            }
                        }
                    }
                } else {
                    EmptyStateCard(
                        icon = Icons.Outlined.Call,
                        title = s.noContactTitle,
                        message = s.noContactDesc
                    )
                }
            }

            // Latest Incident Summary
            item {
                SectionHeader(title = s.latestIncidentTitle)
                Spacer(modifier = Modifier.height(8.dp))
                if (latestIncident != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenIncident(latestIncident.incidentId) }
                            .testTag("latest_incident_card")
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
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = latestIncident.incidentId,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = formatTimestamp(latestIncident.detectedAtMs),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = "Open incident details",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SeverityBadge(latestIncident.estimatedSeverity)
                                SyncStatusBadge(latestIncident.syncStatus)
                            }
                        }
                    }
                } else {
                    EmptyStateCard(
                        icon = Icons.Outlined.History,
                        title = s.noIncidentsTitle,
                        message = s.noIncidentsDesc
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showSosDialog) {
        ManualSosDialog(
            onDismiss = { showSosDialog = false },
            onConfirm = { notes, hazard ->
                showSosDialog = false
                onManualSos(notes, hazard)
            }
        )
    }
}
