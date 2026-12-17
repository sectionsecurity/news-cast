package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettingsEntity
import com.example.data.local.SessionWithDestinations
import com.example.data.local.WhatsAppDestinationEntity
import com.example.data.model.DestinationType
import com.example.data.model.MissedSessionBehavior
import com.example.data.model.NewsSession
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.NavyBackground
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceVariant
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.viewmodel.NewsCastUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: NewsCastUiState,
    onSetAutomationEnabled: (Boolean) -> Unit,
    onSetSessionEnabled: (NewsSession, Boolean) -> Unit,
    onSetSessionAutoShare: (NewsSession, Boolean) -> Unit,
    onUpdateSessionTime: (NewsSession, Int, Int) -> Unit,
    onAddDestination: (String, DestinationType, String?, String?, String) -> Unit,
    onDeleteDestination: (WhatsAppDestinationEntity) -> Unit,
    onTestDestination: (WhatsAppDestinationEntity) -> Unit,
    onToggleSessionDestination: (NewsSession, Long, Boolean) -> Unit,
    onPickContact: () -> Unit,
    onUpdateSessionMessage: (NewsSession, String) -> Unit,
    onRestoreDefaultMessages: () -> Unit,
    onUpdateSettings: ((AppSettingsEntity) -> AppSettingsEntity) -> Unit,
    onSetMissedBehavior: (MissedSessionBehavior) -> Unit,
    onPickCustomStorageFolder: () -> Unit,
    onResetStorageToAppDefault: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    prefillContactName: String,
    prefillContactPhone: String,
    onClearPrefillContact: () -> Unit,
    modifier: Modifier = Modifier
) {
    var timePickerTarget by remember { mutableStateOf<SessionWithDestinations?>(null) }
    var destPickerSession by remember { mutableStateOf<NewsSession?>(null) }
    var showAddDestination by remember { mutableStateOf(false) }
    var showAccessibilityConsent by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NavyBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    "Settings & Configuration",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            // 1. Schedule Settings
            item {
                SettingsSectionCard(title = "Schedule Settings", icon = Icons.Default.Alarm) {
                    uiState.sessions.forEach { item ->
                        val s = item.schedule
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(s.session.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Target file: ${s.session.targetFileName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { timePickerTarget = item },
                                        modifier = Modifier.testTag("settings_time_${s.session.name.lowercase()}")
                                    ) {
                                        Text(formatTime12h(s.hour, s.minute))
                                    }
                                    Switch(
                                        checked = s.enabled,
                                        onCheckedChange = { onSetSessionEnabled(s.session, it) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Auto-share ${s.session.displayName} bulletin",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Switch(
                                    checked = s.autoShareEnabled,
                                    onCheckedChange = { onSetSessionAutoShare(s.session, it) }
                                )
                            }
                            if (s.session != NewsSession.EVENING) {
                                HorizontalDivider(color = NavyOutline)
                            }
                        }
                    }
                }
            }

            // 2. WhatsApp Settings
            item {
                SettingsSectionCard(title = "WhatsApp Settings", icon = Icons.Default.Send) {
                    // Installed & Accessibility Status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusChip(
                            label = if (uiState.whatsAppInstalled) "WhatsApp Installed" else "WhatsApp Missing",
                            ok = uiState.whatsAppInstalled,
                            modifier = Modifier.weight(1f)
                        )
                        StatusChip(
                            label = if (uiState.whatsAppBusinessInstalled) "WA Business Ready" else "WA Business N/A",
                            ok = uiState.whatsAppBusinessInstalled,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        "Session Destination Assignments",
                        style = MaterialTheme.typography.titleSmall,
                        color = SkyCyan
                    )
                    uiState.sessions.forEach { item ->
                        val names = item.destinations.joinToString { it.displayName }.ifBlank { "None selected" }
                        Surface(
                            onClick = { destPickerSession = item.schedule.session },
                            color = NavySurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, NavyOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.schedule.session.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        names,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text("Select", color = BroadcastBlueBright, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    HorizontalDivider(color = NavyOutline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Saved Groups & Contacts", style = MaterialTheme.typography.titleSmall)
                        Button(
                            onClick = { showAddDestination = true },
                            modifier = Modifier.testTag("add_destination_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }

                    if (uiState.destinations.isEmpty()) {
                        Text(
                            "No destinations added yet. Add a WhatsApp group or individual contact.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        uiState.destinations.forEach { dest ->
                            Surface(
                                color = NavySurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, NavyOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (dest.type == DestinationType.GROUP) Icons.Default.Group else Icons.Default.Person,
                                        contentDescription = null,
                                        tint = SkyCyan
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dest.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            buildString {
                                                append(dest.type.label)
                                                if (!dest.phoneNumber.isNullOrBlank()) append(" • ${dest.phoneNumber}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { onTestDestination(dest) }) {
                                        Text("Test")
                                    }
                                    IconButton(onClick = { onDeleteDestination(dest) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete ${dest.displayName}",
                                            tint = StatusError
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = NavyOutline)

                    // Optional Accessibility Auto-Send
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Optional Accessibility Send Helper", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (uiState.accessibilityServiceEnabled) {
                                    "Enabled in Android Settings. Armed only for 30s when News Cast initiates sharing."
                                } else {
                                    "Disabled (Default). WhatsApp opens for manual Send tap & confirmation."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.settings.accessibilityAutoSendConsent && uiState.accessibilityServiceEnabled,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    showAccessibilityConsent = true
                                } else {
                                    onUpdateSettings { it.copy(accessibilityAutoSendConsent = false) }
                                }
                            }
                        )
                    }
                }
            }

            // 3. Message Settings
            item {
                SettingsSectionCard(title = "Message Settings (Malayalam)", icon = Icons.Default.Message) {
                    Text(
                        "Preserve emojis and *asterisks* for WhatsApp bold formatting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    uiState.sessions.forEach { item ->
                        val session = item.schedule.session
                        var draft by remember(item.schedule.customMessage) {
                            mutableStateOf(item.schedule.customMessage)
                        }
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            label = { Text("${session.displayName} Message") },
                            minLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("message_editor_${session.name.lowercase()}")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = { onUpdateSessionMessage(session, draft) },
                                enabled = draft != item.schedule.customMessage
                            ) {
                                Text("Save ${session.displayName} Message")
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onRestoreDefaultMessages,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_default_messages_button")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Restore Default Messages")
                    }
                }
            }

            // 4. Download Settings
            item {
                SettingsSectionCard(title = "Download Settings", icon = Icons.Default.FolderOpen) {
                    Text(
                        "Audio Storage Location",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        if (uiState.settings.customStorageTreeUri != null) {
                            "Primary: App-specific storage\nMirror Copy (SAF): ${uiState.settings.customStorageTreeUri}"
                        } else {
                            "App-specific storage (No storage permissions required):\n${uiState.appAudioFolderPath}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onPickCustomStorageFolder, modifier = Modifier.weight(1f)) {
                            Text("Choose Folder")
                        }
                        if (uiState.settings.customStorageTreeUri != null) {
                            TextButton(onClick = onResetStorageToAppDefault) {
                                Text("Reset Default")
                            }
                        }
                    }

                    HorizontalDivider(color = NavyOutline)

                    SettingsToggleRow(
                        title = "Automatic cleanup of previous files",
                        subtitle = "Deletes prior MP3 only after the new download passes validation.",
                        checked = uiState.settings.autoCleanupPreviousFiles,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoCleanupPreviousFiles = v) } }
                    )

                    SettingsToggleRow(
                        title = "Download only the latest bulletin",
                        subtitle = "Prevents duplicate downloads of the same bulletin identifier.",
                        checked = uiState.settings.downloadOnlyLatest,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(downloadOnlyLatest = v) } }
                    )

                    Text(
                        "Short Retry Window: ${uiState.settings.retryWindowMinutes} minutes",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = uiState.settings.retryWindowMinutes.toFloat(),
                        onValueChange = { value ->
                            val rounded = (value / 5f).roundToInt() * 5
                            onUpdateSettings { it.copy(retryWindowMinutes = rounded.coerceIn(5, 45)) }
                        },
                        valueRange = 5f..45f,
                        steps = 7
                    )

                    Text(
                        "Maximum Retry Attempts: ${uiState.settings.maxRetryAttempts}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 4, 5).forEach { count ->
                            FilterChip(
                                selected = uiState.settings.maxRetryAttempts == count,
                                onClick = { onUpdateSettings { it.copy(maxRetryAttempts = count) } },
                                label = { Text("$count") }
                            )
                        }
                    }
                }
            }

            // 5. Automation & Permissions Settings
            item {
                SettingsSectionCard(title = "Automation & Permissions", icon = Icons.Default.Security) {
                    SettingsToggleRow(
                        title = "Complete Daily Automation",
                        subtitle = "Master switch for all scheduled morning, noon, and evening alarms.",
                        checked = uiState.settings.automationEnabled,
                        onCheckedChange = onSetAutomationEnabled,
                        tag = "master_automation_switch"
                    )
                    SettingsToggleRow(
                        title = "Automatic Sharing",
                        subtitle = "Trigger WhatsApp sharing automatically after verified download.",
                        checked = uiState.settings.autoShareGlobalEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoShareGlobalEnabled = v) } }
                    )
                    SettingsToggleRow(
                        title = "Notifications",
                        subtitle = "Show download, sharing, error, and confirmation alerts.",
                        checked = uiState.settings.notificationsEnabled,
                        onCheckedChange = { v ->
                            if (v) onRequestNotificationPermission()
                            onUpdateSettings { it.copy(notificationsEnabled = v) }
                        }
                    )
                    SettingsToggleRow(
                        title = "Manual confirmation before sharing",
                        subtitle = "Download automatically, then wait for user confirmation before opening WhatsApp.",
                        checked = uiState.settings.manualConfirmBeforeShare,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(manualConfirmBeforeShare = v) } }
                    )

                    HorizontalDivider(color = NavyOutline)

                    Text("Missed-Session Behaviour", style = MaterialTheme.typography.titleSmall)
                    MissedSessionBehavior.entries.forEach { behavior ->
                        val selected = uiState.settings.missedSessionBehavior == behavior
                        Surface(
                            onClick = { onSetMissedBehavior(behavior) },
                            color = if (selected) BroadcastBlue.copy(alpha = 0.16f) else NavySurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (selected) BroadcastBlue else NavyOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(behavior.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    behavior.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = NavyOutline)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenExactAlarmSettings,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (uiState.canScheduleExactAlarms) "Exact Alarms OK" else "Allow Exact Alarms")
                        }
                        OutlinedButton(
                            onClick = onOpenBatteryOptimizationSettings,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.BatteryAlert, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Battery Settings")
                        }
                    }

                    Text(
                        "Android & Manufacturer Notice: Alarms survive screen-off, reboot, and app updates. However, if you Force Stop News Cast in System Settings or disable battery/alarm permissions on Xiaomi/OnePlus/Samsung devices, scheduled runs cannot fire until reopened.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    timePickerTarget?.let { item ->
        NativeTimePickerDialog(
            title = "${item.schedule.session.displayName} Time",
            initialHour = item.schedule.hour,
            initialMinute = item.schedule.minute,
            onDismiss = { timePickerTarget = null },
            onConfirm = { h, m ->
                onUpdateSessionTime(item.schedule.session, h, m)
                timePickerTarget = null
            }
        )
    }

    destPickerSession?.let { session ->
        val matching = uiState.sessions.firstOrNull { it.schedule.session == session }
        val selectedIds = matching?.destinations?.map { it.id }?.toSet().orEmpty()
        SessionDestinationPickerDialog(
            session = session,
            allDestinations = uiState.destinations,
            selectedIds = selectedIds,
            onToggle = { id, checked -> onToggleSessionDestination(session, id, checked) },
            onAddNew = {
                destPickerSession = null
                showAddDestination = true
            },
            onDismiss = { destPickerSession = null }
        )
    }

    if (showAddDestination || prefillContactPhone.isNotBlank()) {
        AddDestinationDialog(
            prefillName = prefillContactName,
            prefillPhone = prefillContactPhone,
            onDismiss = {
                showAddDestination = false
                onClearPrefillContact()
            },
            onPickFromContacts = onPickContact,
            onSave = { name, type, phone, link, pkg ->
                onAddDestination(name, type, phone, link, pkg)
                showAddDestination = false
                onClearPrefillContact()
            }
        )
    }

    if (showAccessibilityConsent) {
        AccessibilityConsentDialog(
            onAcceptAndOpenSettings = {
                showAccessibilityConsent = false
                onUpdateSettings { it.copy(accessibilityAutoSendConsent = true) }
                onOpenAccessibilitySettings()
            },
            onDismiss = { showAccessibilityConsent = false }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = NavySurfaceVariant),
        border = BorderStroke(1.dp, NavyOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = BroadcastBlueBright)
                Text(title, style = MaterialTheme.typography.titleLarge)
            }
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (tag != null) Modifier.testTag(tag) else Modifier
        )
    }
}

@Composable
private fun StatusChip(
    label: String,
    ok: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = NavySurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, (if (ok) StatusSuccess else StatusWarning).copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (ok) StatusSuccess else StatusWarning,
                modifier = Modifier.size(16.dp)
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (ok) StatusSuccess else StatusWarning
            )
        }
    }
}
