package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.domain.model.ResponseStatus
import com.example.domain.model.SyncStatus
import com.example.ui.components.IncidentLifecycleTimeline
import com.example.ui.components.PortalResponseBadge
import com.example.ui.components.SeverityBadge
import com.example.ui.components.SyncStatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.LocalScreenStrings
import com.example.ui.theme.TelemetryTextStyle
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IncidentDetailScreen(
    incident: IncidentEntity?,
    onBack: () -> Unit,
    onDeleteIncident: (String) -> Unit = {},
    onRetrySync: (String) -> Unit = {},
    onRefreshStatus: (String, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val s = LocalScreenStrings.current
    val appStrings = LocalAppStrings.current
    var showJsonDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(incident?.incidentId, incident?.syncStatus) {
        val current = incident ?: return@LaunchedEffect
        if (current.syncStatus != SyncStatus.SYNCED_BACKEND_ACK.name) return@LaunchedEffect
        while (true) {
            onRefreshStatus(current.incidentId, true)
            delay(10_000L)
        }
    }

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
                            text = incident?.incidentId ?: s.incidentDetailTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    if (incident != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { showDeleteDialog = true },
                                modifier = Modifier.testTag("delete_incident_detail_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete incident",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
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
            }

            if (incident == null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = s.incidentNotFound,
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
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SeverityBadge(incident.estimatedSeverity)
                                SyncStatusBadge(incident.syncStatus)
                                PortalResponseBadge(
                                    syncStatusName = incident.syncStatus,
                                    responseStatusName = incident.responseStatus,
                                    confirmationStatusName = incident.confirmationStatus
                                )
                            }
                            DetailRow(s.detectedAt, formatTimestamp(incident.detectedAtMs))
                            DetailRow(s.source, sourceLabel)
                            DetailRow(s.occupantConfirmation, confirmLabel)
                            DetailRow(s.hazardInfo, incident.hazardInfo)
                            if (incident.userNotes.isNotBlank()) {
                                DetailRow(s.notes, incident.userNotes)
                            }
                            Text(
                                text = incident.severityRationale,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (incident.syncStatus == SyncStatus.LOCAL_ONLY_PENDING_SYNC.name) {
                                OutlinedButton(
                                    onClick = { onRetrySync(incident.incidentId) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("retry_sync_incident_button")
                                ) {
                                    Icon(Icons.Outlined.CloudUpload, contentDescription = null)
                                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                                    Text("Sync to Portal")
                                }
                            } else if (incident.syncStatus == SyncStatus.SYNCED_BACKEND_ACK.name) {
                                OutlinedButton(
                                    onClick = { onRefreshStatus(incident.incidentId, false) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("refresh_portal_status_button")
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                                    Text("Refresh Status from Portal")
                                }
                            }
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
                                text = s.emergencyStatusTitle,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = s.emergencyStatusSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IncidentLifecycleTimeline(
                                detectedAtMs = incident.detectedAtMs,
                                queuedAtMs = incident.queuedAtMs,
                                confirmationStatusName = incident.confirmationStatus,
                                syncStatusName = incident.syncStatus,
                                responseStatusName = incident.responseStatus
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
                            Text(text = s.evidenceTitle, style = MaterialTheme.typography.titleMedium)
                            DetailRow(s.triggeredConditions, incident.triggeredConditionsSummary)
                            DetailRow(s.sensors, incident.sensorSummary)
                            DetailRow("GPS", incident.locationSummary)
                            DetailRow(s.vehicle, incident.vehicleSummary)
                            DetailRow(s.emergencyContact, incident.emergencyContactSummary)
                            DetailRow(s.deviceConnectivity, incident.deviceConnectivitySummary)
                            OutlinedButton(
                                onClick = { showJsonDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("view_raw_json_button")
                            ) {
                                Icon(Icons.Outlined.Code, contentDescription = null)
                                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                                Text(s.viewJsonPacket)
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
            title = { Text("JSON") },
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
                    Text(s.close)
                }
            }
        )
    }

    if (showDeleteDialog && incident != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Incident?") },
            text = { Text("Remove ${incident.incidentId} from local history? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteIncident(incident.incidentId)
                        onBack()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("confirm_delete_detail_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(appStrings.cancel)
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
