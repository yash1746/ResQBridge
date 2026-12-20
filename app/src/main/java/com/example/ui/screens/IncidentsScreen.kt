package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.IncidentEntity
import com.example.domain.model.ConfirmationStatus
import com.example.domain.model.DetectionSource
import com.example.domain.model.SyncStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SeverityBadge
import com.example.ui.components.SyncStatusBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.i18n.LocalScreenStrings

private enum class IncidentFilter(val label: String) {
    ALL("All"),
    PENDING_SYNC("Pending Sync"),
    MANUAL_SOS("Manual SOS"),
    SAFE_DISMISSED("Safe / Dismissed")
}

@Composable
fun IncidentsScreen(
    incidents: List<IncidentEntity>,
    onOpenIncident: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(IncidentFilter.ALL) }
    val s = LocalScreenStrings.current

    val filtered = remember(incidents, selectedFilter) {
        when (selectedFilter) {
            IncidentFilter.ALL -> incidents
            IncidentFilter.PENDING_SYNC -> incidents.filter { it.syncStatus == SyncStatus.LOCAL_ONLY_PENDING_SYNC.name }
            IncidentFilter.MANUAL_SOS -> incidents.filter { it.source == DetectionSource.MANUAL_SOS.name }
            IncidentFilter.SAFE_DISMISSED -> incidents.filter { it.confirmationStatus == ConfirmationStatus.SAFE.name }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = s.incidentsTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = s.incidentsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }


            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(IncidentFilter.entries) { filter ->
                        val chipLabel = when (filter) {
                            IncidentFilter.ALL -> s.filterAll
                            IncidentFilter.PENDING_SYNC -> s.filterPendingSync
                            IncidentFilter.MANUAL_SOS -> s.filterManualSos
                            IncidentFilter.SAFE_DISMISSED -> s.filterSafe
                        }
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(chipLabel) },
                            modifier = Modifier.testTag("incident_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.History,
                        title = s.noMatchingIncidents,
                        message = s.noMatchingIncidentsDesc
                    )
                }
            } else {
                items(filtered, key = { it.incidentId }) { incident ->
                    val sourceLabel = runCatching { DetectionSource.valueOf(incident.source).label }
                        .getOrDefault(incident.source)
                    val confirmLabel = runCatching { ConfirmationStatus.valueOf(incident.confirmationStatus).label }
                        .getOrDefault(incident.confirmationStatus)

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenIncident(incident.incidentId) }
                            .testTag("incident_card_${incident.incidentId}")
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
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = incident.incidentId,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = formatTimestamp(incident.detectedAtMs),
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

                            Text(
                                text = "$sourceLabel • $confirmLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SeverityBadge(incident.estimatedSeverity)
                                SyncStatusBadge(incident.syncStatus)
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
