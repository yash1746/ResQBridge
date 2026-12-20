package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.ConfirmationStatus
import com.example.domain.model.PendingAccidentAlert
import com.example.ui.components.SeverityBadge
import com.example.ui.i18n.LocalScreenStrings
import com.example.ui.theme.ResQTheme
import com.example.ui.theme.TelemetryTextStyle
import kotlinx.coroutines.delay

@Composable
fun AccidentConfirmationScreen(
    alert: PendingAccidentAlert,
    onRespond: (status: ConfirmationStatus, notes: String, hazard: String) -> Unit
) {
    // Prevent silently dismissing an emergency confirmation prompt with Back key
    BackHandler(enabled = true) { /* Requires explicit I'm Safe or Help response */ }

    val safety = ResQTheme.safetyColors
    val s = LocalScreenStrings.current
    var remainingSeconds by remember(alert.eventId) { mutableIntStateOf(alert.timeoutSeconds.coerceAtLeast(10)) }
    var notes by remember(alert.eventId) { mutableStateOf("") }
    var hazard by remember(alert.eventId) { mutableStateOf("") }
    var resolved by remember(alert.eventId) { mutableStateOf(false) }

    LaunchedEffect(alert.eventId) {
        while (remainingSeconds > 0 && !resolved) {
            delay(1000L)
            remainingSeconds -= 1
        }
        if (!resolved) {
            resolved = true
            onRespond(ConfirmationStatus.TIMEOUT_NO_RESPONSE, notes, hazard)
        }
    }

    val progress = (remainingSeconds.toFloat() / alert.timeoutSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val trackColor = safety.criticalContainer
    val arcColor = safety.critical

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(136.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 14f, cap = StrokeCap.Round)
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke
                        )
                        drawArc(
                            color = arcColor,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = stroke
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${remainingSeconds}s",
                            style = TelemetryTextStyle.copy(fontSize = MaterialTheme.typography.headlineMedium.fontSize),
                            color = safety.critical
                        )
                        Text(
                            text = "auto-submit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "A possible accident has been detected. Are you safe?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Event ${alert.eventId} • If you do not respond before the timer ends, the incident packet will be queued locally without waiting indefinitely.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                SeverityBadge(alert.severity.level.name)

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Triggered Conditions",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        alert.evaluation.triggeredConditions.forEach { cond ->
                            Text(
                                text = "• ${cond.label}: ${cond.observedValue} (${cond.thresholdValue})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Estimates potential crash severity from sensor rules only. Does not determine actual occupant medical injuries.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = hazard,
                    onValueChange = { hazard = it },
                    label = { Text(s.hazardOptional) },
                    placeholder = { Text("e.g. Fuel leak, traffic hazard") },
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

                Button(
                    onClick = {
                        if (!resolved) {
                            resolved = true
                            onRespond(ConfirmationStatus.NEEDS_HELP, notes, hazard)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = safety.critical,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("confirm_need_help_button")
                ) {
                    Icon(Icons.Rounded.Emergency, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(s.needEmergencyAssistance)
                }

                OutlinedButton(
                    onClick = {
                        if (!resolved) {
                            resolved = true
                            onRespond(ConfirmationStatus.SAFE, notes, hazard)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_im_safe_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = safety.safe, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(s.imSafe)
                }
            }
        }
    }
}
