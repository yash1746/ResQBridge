package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContactPhone
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.EmergencyContactEntity
import com.example.data.local.UserEntity
import com.example.data.local.VehicleEntity
import com.example.data.repository.AuthRepository
import com.example.domain.model.AppPreferencesState
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ResQTheme

private enum class ProfileDropdownSection {
    PERSONAL,
    CONTACTS,
    VEHICLE
}

@Composable
fun ProfileScreen(
    user: UserEntity?,
    contacts: List<EmergencyContactEntity>,
    vehicle: VehicleEntity?,
    appPreferences: AppPreferencesState,
    onUpdateProfile: (fullName: String, ageText: String, phone: String) -> Unit,
    onSaveContact: (existingId: String?, name: String, relationship: String, phone: String, isPrimary: Boolean) -> Unit,
    onDeleteContact: (EmergencyContactEntity) -> Unit,
    onSaveVehicle: (makeModel: String, plate: String, color: String, type: String) -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val safety = ResQTheme.safetyColors
    val strings = LocalAppStrings.current

    var expandedSection by remember { mutableStateOf<ProfileDropdownSection?>(null) }

    var fullName by remember(user) { mutableStateOf(user?.fullName.orEmpty()) }
    var ageText by remember(user) { mutableStateOf(user?.age?.takeIf { it > 0 }?.toString().orEmpty()) }
    var phone by remember(user) { mutableStateOf(user?.phone.orEmpty()) }

    var makeModel by remember(vehicle) { mutableStateOf(vehicle?.makeModel.orEmpty()) }
    var plate by remember(vehicle) { mutableStateOf(vehicle?.plateNumber.orEmpty()) }
    var color by remember(vehicle) { mutableStateOf(vehicle?.color.orEmpty()) }
    var type by remember(vehicle) { mutableStateOf(vehicle?.vehicleType.orEmpty().ifBlank { "Car" }) }

    var showAddContactDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }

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

    val isGoogleAccount = user?.passwordHash == AuthRepository.GOOGLE_AUTH_NO_PASSWORD
    val authTag = if (isGoogleAccount) strings.googleAccount else strings.localAccount

    val personalSummary = remember(user, strings) {
        val parts = buildList {
            user?.age?.takeIf { it > 0 }?.let { add("${strings.ageLabel} $it") }
            user?.phone?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        if (parts.isEmpty()) strings.notAddedYet else parts.joinToString(" • ")
    }

    val contactsSummary = remember(contacts, strings) {
        val primary = contacts.firstOrNull { it.isPrimary } ?: contacts.firstOrNull()
        if (contacts.isEmpty()) {
            strings.notAddedYet
        } else {
            val base = strings.contactsCountFormat(contacts.size)
            if (primary != null) "$base • ${primary.name}" else base
        }
    }

    val vehicleSummary = remember(vehicle, strings) {
        val parts = buildList {
            vehicle?.makeModel?.takeIf { it.isNotBlank() }?.let { add(it) }
            vehicle?.plateNumber?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        if (parts.isEmpty()) strings.notAddedYet else parts.joinToString(" • ")
    }

    val initials = remember(user) {
        val source = user?.fullName?.trim().takeIf { !it.isNullOrBlank() } ?: user?.email.orEmpty()
        source.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "U" }
    }

    val settingsSummary = remember(appPreferences, strings) {
        "${strings.themeLabel(appPreferences.themeMode)} • ${appPreferences.language.nativeLabel} • ${appPreferences.speedUnit.unitLabel}"
    }

    val toggleSection: (ProfileDropdownSection) -> Unit = { section ->
        expandedSection = if (expandedSection == section) null else section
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
                Text(
                    text = strings.profileTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Compact Account Header Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = user?.fullName?.takeIf { it.isNotBlank() } ?: strings.profileTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = user?.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.extraSmall
                            ) {
                                Text(
                                    text = authTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Compressed Accordion Dropdown Group for All User Info
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Personal Information Dropdown
                        ExpandableProfileRow(
                            icon = Icons.Outlined.Person,
                            title = strings.personalInfoTitle,
                            summary = personalSummary,
                            expanded = expandedSection == ProfileDropdownSection.PERSONAL,
                            onToggle = { toggleSection(ProfileDropdownSection.PERSONAL) },
                            testTag = "dropdown_personal_info"
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = fullName,
                                    onValueChange = { fullName = it },
                                    label = { Text(strings.fullNameLabel) },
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
                                        label = { Text(strings.ageLabel) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.32f)
                                    )
                                    OutlinedTextField(
                                        value = phone,
                                        onValueChange = { phone = it },
                                        label = { Text(strings.phoneLabel) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.68f)
                                    )
                                }
                                Button(
                                    onClick = {
                                        onUpdateProfile(fullName, ageText, phone)
                                        expandedSection = null
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("save_profile_button")
                                ) {
                                    Text(strings.saveProfile)
                                }
                            }
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        // Emergency Contacts Dropdown
                        ExpandableProfileRow(
                            icon = Icons.Outlined.ContactPhone,
                            title = strings.emergencyContactsTitle,
                            summary = contactsSummary,
                            expanded = expandedSection == ProfileDropdownSection.CONTACTS,
                            onToggle = { toggleSection(ProfileDropdownSection.CONTACTS) },
                            testTag = "dropdown_emergency_contacts"
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = strings.emergencyContactsSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (contacts.isEmpty()) {
                                    Text(
                                        text = strings.noContactsYet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                } else {
                                    contacts.forEach { contact ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                            shape = MaterialTheme.shapes.medium,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = if (contact.isPrimary) {
                                                            "${contact.name} (${strings.primaryPrefix})"
                                                        } else {
                                                            contact.name
                                                        },
                                                        style = MaterialTheme.typography.titleSmall
                                                    )
                                                    Text(
                                                        text = listOf(contact.relationship, contact.phone)
                                                            .filter { it.isNotBlank() }
                                                            .joinToString(" • "),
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
                                OutlinedButton(
                                    onClick = { showAddContactDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("add_contact_button")
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(strings.addContact)
                                }
                            }
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        // Vehicle Information Dropdown
                        ExpandableProfileRow(
                            icon = Icons.Outlined.DirectionsCar,
                            title = strings.vehicleInfoTitle,
                            summary = vehicleSummary,
                            expanded = expandedSection == ProfileDropdownSection.VEHICLE,
                            onToggle = { toggleSection(ProfileDropdownSection.VEHICLE) },
                            testTag = "dropdown_vehicle_info"
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = makeModel,
                                    onValueChange = { makeModel = it },
                                    label = { Text(strings.makeModelLabel) },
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
                                        label = { Text(strings.plateLabel) },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.42f)
                                    )
                                    OutlinedTextField(
                                        value = color,
                                        onValueChange = { color = it },
                                        label = { Text(strings.colorLabel) },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.32f)
                                    )
                                    OutlinedTextField(
                                        value = type,
                                        onValueChange = { type = it },
                                        label = { Text(strings.typeLabel) },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.26f)
                                    )
                                }
                                Button(
                                    onClick = {
                                        onSaveVehicle(makeModel, plate, color, type)
                                        expandedSection = null
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("save_vehicle_button")
                                ) {
                                    Text(strings.saveVehicle)
                                }
                            }
                        }
                    }
                }
            }

            // Dedicated Settings Entry Row
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSettings)
                        .testTag("open_settings_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = strings.settingsTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = settingsSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = strings.settingsTitle,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Logout
            item {
                OutlinedButton(
                    onClick = { showLogoutDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("logout_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = safety.critical)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(strings.logOut, color = safety.critical)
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
            title = { Text(strings.addContact) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(strings.fullNameLabel) },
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
                        label = { Text(strings.phoneLabel) },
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
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddContactDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(strings.logoutConfirmTitle) },
            text = { Text(strings.logoutConfirmMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    },
                    modifier = Modifier.testTag("confirm_logout_button")
                ) {
                    Text(strings.logOut)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun ExpandableProfileRow(
    icon: ImageVector,
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "chevron_rotation"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(rotation)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
        ) {
            content()
        }
    }
}
