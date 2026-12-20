package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.IncidentEntity
import com.example.domain.model.ConfirmationStatus
import com.example.domain.model.DetectionSource
import com.example.ui.components.IncidentLifecycleTimeline
import com.example.ui.components.SeverityBadge
import com.example.ui.components.SyncStatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.TelemetryTextStyle

@Composable
fun IncidentDetailScreen(
    incident: IncidentEntity?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showJsonDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("incident_detail_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                        Text(
                            text = incident?.incidentId ?: "Incident Detail",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    if (incident != null) {
                        IconButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_SUBJECT, "ResQBridge Incident ${incident.incidentId}")
                                    putExtra(Intent.EXTRA_TEXT, incident.fullPacketJson)
                                }
                                runCatching { context.startActivity(Intent.createChooser(sendIntent, "Export Incident JSON")) }
                            },
                            modifier = Modifier.testTag("share_incident_json_button")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = "Export JSON packet")
                        }
                    }
                }
            }

            if (incident == null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Incident record not found.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                val sourceLabel = runCatching { DetectionSource.valueOf(incident.source).label }
                    .getOrDefault(incident.source)
                val confirmLabel = runCatching { ConfirmationStatus.valueOf(incident.confirmationStatus).label }
                    .getOrDefault(incident.confirmationStatus)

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
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SeverityBadge(incident.estimatedSeverity)
                                SyncStatusBadge(incident.syncStatus)
                            }
                            DetailRow("Detected At", formatTimestamp(incident.detectedAtMs))
                            DetailRow("Source", sourceLabel)
                            DetailRow("Occupant Confirmation", confirmLabel)
                            DetailRow("Hazard Info", incident.hazardInfo)
                            if (incident.userNotes.isNotBlank()) {
                                DetailRow("Notes", incident.userNotes)
                            }
                            Text(
                                text = incident.severityRationale,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 8-Step Emergency Response Status Timeline
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Emergency Response Status",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Responder details, hospital assignments, and arrival times are shown only when supplied by an actual backend.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IncidentLifecycleTimeline(
                                detectedAtMs = incident.detectedAtMs,
                                queuedAtMs = incident.queuedAtMs,
                                confirmationStatusName = incident.confirmationStatus
                            )
                        }
                    }
                }

                // Evidence Snapshot Card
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
                            Text(text = "Incident Packet Evidence", style = MaterialTheme.typography.titleMedium)
                            DetailRow("Triggered Conditions", incident.triggeredConditionsSummary)
                            DetailRow("Sensors", incident.sensorSummary)
                            DetailRow("GPS Location", incident.locationSummary)
                            DetailRow("Vehicle", incident.vehicleSummary)
                            DetailRow("Emergency Contact", incident.emergencyContactSummary)
                            DetailRow("Device & Connectivity", incident.deviceConnectivitySummary)
                            OutlinedButton(
                                onClick = { showJsonDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("view_raw_json_button")
                            ) {
                                Icon(Icons.Outlined.Code, contentDescription = null)
                                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                                Text("View FastAPI-Ready JSON Packet")
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showJsonDialog && incident != null) {
        AlertDialog(
            onDismissRequest = { showJsonDialog = false },
            title = { Text("Structured Incident Packet (JSON)") },
            text = {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = incident.fullPacketJson,
                        style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showJsonDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
