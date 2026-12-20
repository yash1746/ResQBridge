package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.ActivityClassification
import com.example.domain.model.ConfirmationStatus
import com.example.domain.model.ResponseStatus
import com.example.domain.model.SensorAvailability
import com.example.domain.model.SeverityLevel
import com.example.domain.model.SyncStatus
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.LocalScreenStrings
import com.example.ui.theme.ResQTheme
import com.example.ui.theme.TelemetryTextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatTimestamp(ms: Long): String {
    if (ms <= 0L) return "Unknown"
    val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault())
    return fmt.format(Date(ms))
}

fun formatShortTime(ms: Long): String {
    if (ms <= 0L) return "--:--:--"
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return fmt.format(Date(ms))
}

@Composable
fun StatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SeverityBadge(severityName: String, modifier: Modifier = Modifier) {
    val safety = ResQTheme.safetyColors
    val level = runCatching { SeverityLevel.valueOf(severityName) }.getOrDefault(SeverityLevel.UNKNOWN)
    val (bg, fg, icon) = when (level) {
        SeverityLevel.LOW -> Triple(safety.safeContainer, safety.onSafeContainer, Icons.Outlined.CheckCircle)
        SeverityLevel.MODERATE -> Triple(safety.warningContainer, safety.onWarningContainer, Icons.Outlined.Warning)
        SeverityLevel.HIGH -> Triple(safety.criticalContainer, safety.onCriticalContainer, Icons.Rounded.ErrorOutline)
        SeverityLevel.CRITICAL -> Triple(safety.critical, MaterialTheme.colorScheme.onError, Icons.Rounded.Emergency)
        SeverityLevel.UNKNOWN -> Triple(safety.unknownContainer, safety.onUnknownContainer, Icons.Outlined.Info)
    }
    StatusBadge(
        text = "Severity: ${level.label}",
        containerColor = bg,
        contentColor = fg,
        icon = icon,
        modifier = modifier
    )
}

@Composable
fun SyncStatusBadge(syncStatusName: String, modifier: Modifier = Modifier) {
    val safety = ResQTheme.safetyColors
    val status = runCatching { SyncStatus.valueOf(syncStatusName) }
        .getOrDefault(SyncStatus.LOCAL_ONLY_PENDING_SYNC)
    val (bg, fg, icon, text) = when (status) {
        SyncStatus.LOCAL_ONLY_PENDING_SYNC -> Quadruple(
            safety.warningContainer,
            safety.onWarningContainer,
            Icons.Outlined.CloudOff,
            "Pending Backend Sync"
        )
        SyncStatus.SAFE_LOCAL_RECORD -> Quadruple(
            safety.safeContainer,
            safety.onSafeContainer,
            Icons.Outlined.CheckCircle,
            "Saved Locally (Safe)"
        )
        SyncStatus.SYNCED_BACKEND_ACK -> Quadruple(
            safety.safeContainer,
            safety.onSafeContainer,
            Icons.Outlined.CheckCircle,
            "Synced to Supabase"
        )
    }
    StatusBadge(text = text, containerColor = bg, contentColor = fg, icon = icon, modifier = modifier)
}

@Composable
fun PortalResponseBadge(
    syncStatusName: String,
    responseStatusName: String,
    confirmationStatusName: String,
    modifier: Modifier = Modifier
) {
    if (syncStatusName != SyncStatus.SYNCED_BACKEND_ACK.name) return
    val safety = ResQTheme.safetyColors
    val isSafeDismissed = confirmationStatusName == ConfirmationStatus.SAFE.name
    val (bg, fg, icon, text) = when {
        responseStatusName == ResponseStatus.RESOLVED.name -> Quadruple(
            safety.safeContainer,
            safety.onSafeContainer,
            Icons.Outlined.CheckCircle,
            "Portal: Resolved"
        )
        responseStatusName == ResponseStatus.DISMISSED_SAFE.name && !isSafeDismissed -> Quadruple(
            safety.unknownContainer,
            safety.onUnknownContainer,
            Icons.Outlined.Info,
            "Portal: Cancelled"
        )
        else -> Quadruple(
            safety.warningContainer,
            safety.onWarningContainer,
            Icons.Outlined.HourglassTop,
            "Portal: Active"
        )
    }
    StatusBadge(text = text, containerColor = bg, contentColor = fg, icon = icon, modifier = modifier)
}

@Composable
fun ClassificationBadge(classification: ActivityClassification, modifier: Modifier = Modifier) {
    val safety = ResQTheme.safetyColors
    val (bg, fg) = when (classification) {
        ActivityClassification.INACTIVE -> safety.unknownContainer to safety.onUnknownContainer
        ActivityClassification.NORMAL -> safety.safeContainer to safety.onSafeContainer
        ActivityClassification.SUSPICIOUS -> safety.warningContainer to safety.onWarningContainer
        ActivityClassification.POSSIBLE_ACCIDENT -> safety.criticalContainer to safety.onCriticalContainer
    }
    StatusBadge(
        text = classification.label,
        containerColor = bg,
        contentColor = fg,
        modifier = modifier
    )
}

@Composable
fun SensorAvailabilityChip(
    label: String,
    availability: SensorAvailability,
    modifier: Modifier = Modifier
) {
    val safety = ResQTheme.safetyColors
    val dotColor = when (availability) {
        SensorAvailability.AVAILABLE -> safety.safe
        SensorAvailability.WAITING_FIX -> safety.warning
        SensorAvailability.PERMISSION_DENIED -> safety.critical
        SensorAvailability.UNAVAILABLE -> safety.unknown
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = availability.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/**
 * Centered linear analog bar for signed sensor axis values (X / Y / Z).
 * Animates smoothly via spring() without jittering numeric tabular labels.
 */
@Composable
fun CenteredAnalogAxisBar(
    axisLabel: String,
    value: Float,
    unit: String,
    maxAbsValue: Float,
    available: Boolean,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val normalized = if (available && maxAbsValue > 0f) {
        (value / maxAbsValue).coerceIn(-1f, 1f)
    } else {
        0f
    }
    val animatedNorm by animateFloatAsState(
        targetValue = normalized,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 400f),
        label = "axis_bar_$axisLabel"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val centerLineColor = MaterialTheme.colorScheme.outline

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = axisLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(18.dp)
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(12.dp)
        ) {
            val h = size.height
            val w = size.width
            val midX = w / 2f
            drawRoundRect(
                color = trackColor,
                topLeft = Offset.Zero,
                size = Size(w, h),
                cornerRadius = CornerRadius(h / 2f, h / 2f)
            )
            if (available) {
                val barW = kotlin.math.abs(animatedNorm) * (w / 2f)
                val startX = if (animatedNorm >= 0f) midX else midX - barW
                if (barW > 1f) {
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(startX, 1f),
                        size = Size(barW, h - 2f),
                        cornerRadius = CornerRadius(h / 2f, h / 2f)
                    )
                }
            }
            drawLine(
                color = centerLineColor,
                start = Offset(midX, 0f),
                end = Offset(midX, h),
                strokeWidth = 2f
            )
        }
        Text(
            text = if (available) String.format(Locale.US, "%+.2f %s", value, unit) else "N/A",
            style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            color = if (available) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp)
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

data class TimelineStep(
    val title: String,
    val detail: String,
    val state: TimelineStepState
)

enum class TimelineStepState {
    COMPLETED,
    PENDING_LOCAL,
    UNKNOWN_REMOTE
}

@Composable
fun IncidentLifecycleTimeline(
    detectedAtMs: Long,
    queuedAtMs: Long?,
    confirmationStatusName: String,
    syncStatusName: String = "",
    responseStatusName: String = "",
    modifier: Modifier = Modifier
) {
    val safety = ResQTheme.safetyColors
    val isSafeDismissed = confirmationStatusName == ConfirmationStatus.SAFE.name
    val isSyncedToSupabase = syncStatusName == SyncStatus.SYNCED_BACKEND_ACK.name
    val isPortalResolved = isSyncedToSupabase && responseStatusName == ResponseStatus.RESOLVED.name
    val isPortalCancelled = isSyncedToSupabase && !isSafeDismissed && responseStatusName == ResponseStatus.DISMISSED_SAFE.name
    val steps = when {
        isSafeDismissed -> listOf(
            TimelineStep("1. Accident detected", formatTimestamp(detectedAtMs), TimelineStepState.COMPLETED),
            TimelineStep("2. Occupant confirmed safe", "Event recorded locally; no emergency alert queued.", TimelineStepState.COMPLETED)
        )
        isPortalCancelled -> listOf(
            TimelineStep("1. Accident detected", formatTimestamp(detectedAtMs), TimelineStepState.COMPLETED),
            TimelineStep("2. Incident queued locally", queuedAtMs?.let { formatTimestamp(it) } ?: "Queued on device", TimelineStepState.COMPLETED),
            TimelineStep("3. Received by backend", "Synced to Supabase responder database", TimelineStepState.COMPLETED),
            TimelineStep("4. Incident cancelled", "Cancelled on responder web portal", TimelineStepState.COMPLETED)
        )
        else -> listOf(
            TimelineStep("1. Accident detected", formatTimestamp(detectedAtMs), TimelineStepState.COMPLETED),
            TimelineStep("2. Incident queued locally", queuedAtMs?.let { formatTimestamp(it) } ?: "Queued on device", TimelineStepState.COMPLETED),
            TimelineStep(
                "3. Received by backend",
                if (isSyncedToSupabase) "Synced to Supabase responder database" else "Pending upload to Supabase",
                if (isSyncedToSupabase) TimelineStepState.COMPLETED else TimelineStepState.PENDING_LOCAL
            ),
            TimelineStep(
                "4. Emergency resources being assessed",
                when {
                    isPortalResolved -> "Completed on responder web portal"
                    isSyncedToSupabase -> "Active on responder web portal"
                    else -> "Not Available (pending sync)"
                },
                if (isPortalResolved) TimelineStepState.COMPLETED else TimelineStepState.UNKNOWN_REMOTE
            ),
            TimelineStep("5. Responder assigned", "Unknown / Not Available", TimelineStepState.UNKNOWN_REMOTE),
            TimelineStep("6. Emergency response dispatched", "Not Available", TimelineStepState.UNKNOWN_REMOTE),
            TimelineStep("7. Hospital coordination", "Not Available", TimelineStepState.UNKNOWN_REMOTE),
            TimelineStep(
                "8. Incident resolved",
                if (isPortalResolved) "Resolved on responder web portal" else "Open (active on portal)",
                if (isPortalResolved) TimelineStepState.COMPLETED else TimelineStepState.UNKNOWN_REMOTE
            )
        )
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        steps.forEachIndexed { idx, step ->
            val (color, icon) = when (step.state) {
                TimelineStepState.COMPLETED -> safety.safe to Icons.Outlined.CheckCircle
                TimelineStepState.PENDING_LOCAL -> safety.warning to Icons.Outlined.HourglassTop
                TimelineStepState.UNKNOWN_REMOTE -> safety.unknown to Icons.Outlined.Info
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(20.dp)
                    )
                    if (idx < steps.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(24.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (step.state == TimelineStepState.COMPLETED) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (step.state == TimelineStepState.UNKNOWN_REMOTE) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = step.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun ManualSosDialog(
    onDismiss: () -> Unit,
    onConfirm: (notes: String, hazard: String) -> Unit
) {
    var notes by remember { mutableStateOf("") }
    var hazard by remember { mutableStateOf("") }
    val safety = ResQTheme.safetyColors
    val s = LocalScreenStrings.current
    val strings = LocalAppStrings.current

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Emergency,
                contentDescription = null,
                tint = safety.critical,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(text = s.manualSos)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = s.manualSosDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = hazard,
                    onValueChange = { hazard = it },
                    label = { Text(s.hazardOptional) },
                    placeholder = { Text("e.g. Collision, smoke, blocked lane") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(s.notesOptional) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(notes, hazard) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = safety.critical,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("confirm_manual_sos_button")
            ) {
                Text(s.createSosPacket)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun BrandHeaderRow(subtitle: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "ResQBridge",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Column {
            Text(
                text = "ResQBridge",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
