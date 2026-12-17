package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.WhatsAppDestinationEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.DestinationType
import com.example.data.model.NewsSession
import com.example.data.model.TestStepProgress
import com.example.scheduler.TestMode
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceHigh
import com.example.ui.theme.NavySurfaceVariant
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusInfoContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import com.example.whatsapp.WhatsAppShareManager
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatTime12h(hour: Int, minute: Int): String =
    LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern("hh:mm a", Locale.US))

fun formatFileSize(bytes: Long?): String {
    if (bytes == null || bytes <= 0L) return "—"
    return if (bytes >= 1024 * 1024) {
        String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    } else {
        String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    }
}

@Composable
fun StatusBadge(status: ActivityStatus?, modifier: Modifier = Modifier) {
    val (bg, fg, label) = when (status) {
        ActivityStatus.COMPLETED -> Triple(StatusSuccessContainer, StatusSuccess, status.label)
        ActivityStatus.DOWNLOADED -> Triple(StatusInfoContainer, StatusInfo, status.label)
        ActivityStatus.WAITING_WHATSAPP_CONFIRMATION -> Triple(StatusWarningContainer, StatusWarning, status.label)
        ActivityStatus.SKIPPED_NO_INTERNET -> Triple(StatusWarningContainer, StatusWarning, status.label)
        ActivityStatus.FAILED -> Triple(StatusErrorContainer, StatusError, status.label)
        ActivityStatus.DUPLICATE_PREVENTED -> Triple(NavySurfaceHigh, BroadcastBlueBright, status.label)
        null -> Triple(NavySurfaceHigh, MaterialTheme.colorScheme.onSurfaceVariant, "Ready")
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavySurfaceVariant,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(state.hour, state.minute) },
                modifier = Modifier.testTag("confirm_time_picker_button")
            ) {
                Text("Save Time")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun TestWorkflowDialog(
    sessions: List<NewsSession>,
    destinations: List<WhatsAppDestinationEntity>,
    progress: TestStepProgress?,
    isBusy: Boolean,
    onStartTest: (NewsSession, TestMode, WhatsAppDestinationEntity?) -> Unit,
    onClose: () -> Unit
) {
    var selectedSession by remember { mutableStateOf(NewsSession.MORNING) }
    var selectedMode by remember { mutableStateOf(TestMode.DOWNLOAD_ONLY) }
    var selectedTestDest by remember { mutableStateOf<WhatsAppDestinationEntity?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onClose() },
        containerColor = NavySurfaceVariant,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Test Workflow", style = MaterialTheme.typography.titleLarge)
                IconButton(
                    onClick = onClose,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("close_test_dialog_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close test dialog")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Verify website parsing, MP3 download & validation, Malayalam greeting, and WhatsApp dispatch without changing your saved schedules.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text("Session to Test", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sessions.forEach { session ->
                        FilterChip(
                            selected = selectedSession == session,
                            onClick = { selectedSession = session },
                            enabled = !isBusy,
                            label = { Text(session.displayName) },
                            modifier = Modifier.testTag("test_session_chip_${session.name.lowercase()}")
                        )
                    }
                }

                Text("Test Mode", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestModeCard(
                        title = "Test Download",
                        subtitle = "Checks internet, parses website, downloads & validates audio. Does not open WhatsApp.",
                        selected = selectedMode == TestMode.DOWNLOAD_ONLY,
                        enabled = !isBusy,
                        onClick = { selectedMode = TestMode.DOWNLOAD_ONLY },
                        tag = "test_mode_download_only"
                    )
                    TestModeCard(
                        title = "Test Complete Workflow",
                        subtitle = "Downloads audio, prepares Malayalam greeting, and dispatches to WhatsApp.",
                        selected = selectedMode == TestMode.COMPLETE_WORKFLOW,
                        enabled = !isBusy,
                        onClick = { selectedMode = TestMode.COMPLETE_WORKFLOW },
                        tag = "test_mode_complete_workflow"
                    )
                }

                if (selectedMode == TestMode.COMPLETE_WORKFLOW) {
                    Text(
                        "Test Destination (does not alter scheduled destinations)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (destinations.isEmpty()) {
                        Text(
                            "No saved destinations yet. WhatsApp's chat picker will open during test.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = selectedTestDest == null,
                                onClick = { selectedTestDest = null },
                                enabled = !isBusy,
                                label = { Text("Use session default / WhatsApp picker") }
                            )
                            destinations.forEach { dest ->
                                FilterChip(
                                    selected = selectedTestDest?.id == dest.id,
                                    onClick = { selectedTestDest = dest },
                                    enabled = !isBusy,
                                    label = { Text("${dest.displayName} (${dest.type.label})") },
                                    leadingIcon = {
                                        Icon(
                                            if (dest.type == DestinationType.GROUP) Icons.Default.Group else Icons.Default.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                if (progress != null) {
                    HorizontalDivider(color = NavyOutline)
                    TestProgressCard(progress)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onStartTest(selectedSession, selectedMode, selectedTestDest) },
                enabled = !isBusy,
                modifier = Modifier.testTag("start_test_run_button")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isBusy) "Running..." else "Run Test")
            }
        },
        dismissButton = {
            TextButton(onClick = onClose, enabled = !isBusy) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun TestModeCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = if (selected) BroadcastBlue.copy(alpha = 0.16f) else NavySurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (selected) BroadcastBlue else NavyOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TestProgressCard(progress: TestStepProgress) {
    val accent = when {
        progress.isRunning -> BroadcastBlueBright
        progress.isSuccess -> StatusSuccess
        else -> StatusError
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = when {
                        progress.isRunning -> Icons.Default.AudioFile
                        progress.isSuccess -> Icons.Default.CheckCircle
                        else -> Icons.Default.ErrorOutline
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    "Step ${progress.stepIndex}/${progress.totalSteps}: ${progress.currentTitle}",
                    style = MaterialTheme.typography.titleSmall,
                    color = accent
                )
            }

            if (progress.isRunning) {
                LinearProgressIndicator(
                    progress = { progress.stepIndex.toFloat() / progress.totalSteps.toFloat() },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(progress.detail, style = MaterialTheme.typography.bodySmall)

            progress.detectedBulletin?.let { b ->
                Text(
                    "Detected: ${b.title} (${b.publicationDate}, ${b.session.displayName})",
                    style = MaterialTheme.typography.bodySmall,
                    color = SkyCyan
                )
            }
            if (progress.downloadedFileName != null) {
                Text(
                    "File: ${progress.downloadedFileName} • ${formatFileSize(progress.downloadedFileSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusSuccess
                )
            }
            progress.shareOutcomeNote?.let { note ->
                Text(note, style = MaterialTheme.typography.bodySmall, color = StatusWarning)
            }
        }
    }
}

@Composable
fun AddDestinationDialog(
    onDismiss: () -> Unit,
    onPickFromContacts: () -> Unit,
    prefillName: String = "",
    prefillPhone: String = "",
    onSave: (String, DestinationType, String?, String?, String) -> Unit
) {
    var name by remember(prefillName) { mutableStateOf(prefillName) }
    var type by remember(prefillPhone) {
        mutableStateOf(if (prefillPhone.isNotBlank()) DestinationType.CONTACT else DestinationType.GROUP)
    }
    var phone by remember(prefillPhone) { mutableStateOf(prefillPhone) }
    var inviteLink by remember { mutableStateOf("") }
    var useBusiness by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavySurfaceVariant,
        title = { Text("Add WhatsApp Destination") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == DestinationType.GROUP,
                        onClick = { type = DestinationType.GROUP },
                        label = { Text("WhatsApp Group") },
                        modifier = Modifier.testTag("dest_type_group")
                    )
                    FilterChip(
                        selected = type == DestinationType.CONTACT,
                        onClick = { type = DestinationType.CONTACT },
                        label = { Text("Contact") },
                        modifier = Modifier.testTag("dest_type_contact")
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (type == DestinationType.GROUP) "Group Name (e.g. Akashvani News)" else "Contact Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("destination_name_input")
                )

                if (type == DestinationType.CONTACT) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone with Country Code (e.g. +919876543210)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("destination_phone_input")
                    )
                    OutlinedButton(
                        onClick = onPickFromContacts,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import from Phone Contacts")
                    }
                } else {
                    OutlinedTextField(
                        value = inviteLink,
                        onValueChange = { inviteLink = it },
                        label = { Text("Group Invite Link (Optional)") },
                        placeholder = { Text("https://chat.whatsapp.com/...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Android & WhatsApp do not expose a private group list API. Save your group name here; during sharing WhatsApp opens so you can select this group.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = useBusiness, onCheckedChange = { useBusiness = it })
                    Text("Use WhatsApp Business (com.whatsapp.w4b)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            name,
                            type,
                            phone.takeIf { type == DestinationType.CONTACT },
                            inviteLink.takeIf { type == DestinationType.GROUP },
                            if (useBusiness) WhatsAppShareManager.WHATSAPP_BUSINESS_PACKAGE else WhatsAppShareManager.WHATSAPP_PACKAGE
                        )
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_destination_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SessionDestinationPickerDialog(
    session: NewsSession,
    allDestinations: List<WhatsAppDestinationEntity>,
    selectedIds: Set<Long>,
    onToggle: (Long, Boolean) -> Unit,
    onAddNew: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavySurfaceVariant,
        title = { Text("${session.displayName} Destinations") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (allDestinations.isEmpty()) {
                    Text(
                        "No WhatsApp groups or contacts saved yet. Add one below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    allDestinations.forEach { dest ->
                        val checked = dest.id in selectedIds
                        Surface(
                            onClick = { onToggle(dest.id, !checked) },
                            color = if (checked) BroadcastBlue.copy(alpha = 0.16f) else NavySurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (checked) BroadcastBlue else NavyOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { onToggle(dest.id, it) })
                                Spacer(Modifier.width(8.dp))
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
                            }
                        }
                    }
                }
                OutlinedButton(onClick = onAddNew, modifier = Modifier.fillMaxWidth()) {
                    Text("Add New Group or Contact")
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun AccessibilityConsentDialog(
    onAcceptAndOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavySurfaceVariant,
        icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = StatusWarning) },
        title = { Text("Optional Accessibility Send Helper") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "WhatsApp does not provide a public API for ordinary accounts to send messages silently to groups.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "If you explicitly enable this optional Accessibility Service:",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    "• It ONLY activates for 30 seconds immediately after News Cast opens WhatsApp.\n" +
                        "• It only looks for WhatsApp's Send button to assist tapping Send.\n" +
                        "• It never reads private chats, never stores personal data, and can be turned off anytime.\n" +
                        "• If disabled, News Cast uses notification-guided manual sharing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAcceptAndOpenSettings,
                colors = ButtonDefaults.buttonColors(containerColor = BroadcastBlue)
            ) {
                Text("I Understand, Open Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Keep Disabled") }
        }
    )
}
