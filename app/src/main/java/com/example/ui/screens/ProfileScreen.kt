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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.EmergencyContactEntity
import com.example.data.local.UserEntity
import com.example.data.local.VehicleEntity
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ResQTheme

@Composable
fun ProfileScreen(
    user: UserEntity?,
    contacts: List<EmergencyContactEntity>,
    vehicle: VehicleEntity?,
    futureFastApiUrl: String,
    notificationsEnabled: Boolean,
    onUpdateProfile: (fullName: String, ageText: String, phone: String) -> Unit,
    onSaveContact: (existingId: String?, name: String, relationship: String, phone: String, isPrimary: Boolean) -> Unit,
    onDeleteContact: (EmergencyContactEntity) -> Unit,
    onSaveVehicle: (makeModel: String, plate: String, color: String, type: String) -> Unit,
    onSaveFutureApiUrl: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onLogout: () -> Unit
) {
    val safety = ResQTheme.safetyColors

    var fullName by remember(user) { mutableStateOf(user?.fullName.orEmpty()) }
    var ageText by remember(user) { mutableStateOf(user?.age?.takeIf { it > 0 }?.toString().orEmpty()) }
    var phone by remember(user) { mutableStateOf(user?.phone.orEmpty()) }

    var makeModel by remember(vehicle) { mutableStateOf(vehicle?.makeModel.orEmpty()) }
    var plate by remember(vehicle) { mutableStateOf(vehicle?.plateNumber.orEmpty()) }
    var color by remember(vehicle) { mutableStateOf(vehicle?.color.orEmpty()) }
    var type by remember(vehicle) { mutableStateOf(vehicle?.vehicleType.orEmpty().ifBlank { "Car" }) }

    var apiUrl by remember(futureFastApiUrl) { mutableStateOf(futureFastApiUrl) }
    var showAddContactDialog by remember { mutableStateOf(false) }

    LaunchedEffect(user) {
        fullName = user?.fullName.orEmpty()
        ageText = user?.age?.takeIf { it > 0 }?.toString().orEmpty()
        phone = user?.phone.orEmpty()
    }
    LaunchedEffect(vehicle) {
        makeModel = vehicle?.makeModel.orEmpty()
        plate = vehicle?.plateNumber.orEmpty()
        color = vehicle?.color.orEmpty()
        type = vehicle?.vehicleType.orEmpty().ifBlank { "Car" }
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
                Text(
                    text = "Profile & Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Personal Profile Card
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Personal Information", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = user?.email.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Full Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = ageText,
                                onValueChange = { ageText = it.filter(Char::isDigit).take(3) },
                                label = { Text("Age") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.32f)
                            )
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text("Phone Number") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.weight(0.68f)
                            )
                        }
                        Button(
                            onClick = { onUpdateProfile(fullName, ageText, phone) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_profile_button")
                        ) {
                            Text("Save Profile")
                        }
                    }
                }
            }

            // Emergency Contacts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(
                        title = "Emergency Contacts",
                        subtitle = "Included in generated incident packets"
                    )
                    OutlinedButton(
                        onClick = { showAddContactDialog = true },
                        modifier = Modifier.testTag("add_contact_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Add")
                    }
                }
            }

            if (contacts.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No emergency contacts saved yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(contacts, key = { it.contactId }) { contact ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (contact.isPrimary) "${contact.name} (Primary)" else contact.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${contact.relationship} • ${contact.phone}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDeleteContact(contact) },
                                modifier = Modifier.testTag("delete_contact_${contact.contactId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete contact",
                                    tint = safety.critical
                                )
                            }
                        }
                    }
                }
            }

            // Vehicle Info Card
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Vehicle Information", style = MaterialTheme.typography.titleSmall)
                        }
                        OutlinedTextField(
                            value = makeModel,
                            onValueChange = { makeModel = it },
                            label = { Text("Make & Model") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = plate,
                                onValueChange = { plate = it },
                                label = { Text("Plate") },
                                singleLine = true,
                                modifier = Modifier.weight(0.42f)
                            )
                            OutlinedTextField(
                                value = color,
                                onValueChange = { color = it },
                                label = { Text("Color") },
                                singleLine = true,
                                modifier = Modifier.weight(0.32f)
                            )
                            OutlinedTextField(
                                value = type,
                                onValueChange = { type = it },
                                label = { Text("Type") },
                                singleLine = true,
                                modifier = Modifier.weight(0.26f)
                            )
                        }
                        Button(
                            onClick = { onSaveVehicle(makeModel, plate, color, type) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_vehicle_button")
                        ) {
                            Text("Save Vehicle")
                        }
                    }
                }
            }

            // Notification Permission Status
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = if (notificationsEnabled) safety.safe else safety.warning
                            )
                            Column {
                                Text("Emergency Notifications", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (notificationsEnabled) "Enabled" else "Permission required for alert banners",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!notificationsEnabled) {
                            TextButton(onClick = onRequestNotificationPermission) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }

            // Future FastAPI Backend Configuration (Local-Only Notice)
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = safety.warning)
                            Text("Backend Sync (Local-Only Mode)", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "No cloud backend is active in this build. You can store a future FastAPI base URL here; remote transmission remains disabled until an API adapter is connected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = apiUrl,
                            onValueChange = { apiUrl = it },
                            label = { Text("Future FastAPI Base URL") },
                            placeholder = { Text("https://api.example.org/") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { onSaveFutureApiUrl(apiUrl) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Future Endpoint")
                        }
                    }
                }
            }

            // Logout
            item {
                OutlinedButton(
                    onClick = onLogout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("logout_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = safety.critical)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Log Out", color = safety.critical)
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showAddContactDialog) {
        var name by remember { mutableStateOf("") }
        var relation by remember { mutableStateOf("") }
        var cPhone by remember { mutableStateOf("") }
        var primary by remember { mutableStateOf(contacts.isEmpty()) }

        AlertDialog(
            onDismissRequest = { showAddContactDialog = false },
            title = { Text("Add Emergency Contact") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = relation,
                        onValueChange = { relation = it },
                        label = { Text("Relationship") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cPhone,
                        onValueChange = { cPhone = it },
                        label = { Text("Phone Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = primary, onCheckedChange = { primary = it })
                        Text("Set as primary contact", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveContact(null, name, relation, cPhone, primary)
                        showAddContactDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddContactDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
