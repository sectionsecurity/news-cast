package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SessionWithDestinations
import com.example.data.local.WhatsAppDestinationEntity
import com.example.data.model.DestinationType
import com.example.data.model.NewsSession
import com.example.scheduler.TestMode
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.BroadcastBlueContainer
import com.example.ui.theme.NavyBackground
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceHigh
import com.example.ui.theme.NavySurfaceVariant
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import com.example.ui.viewmodel.NewsCastUiState
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: NewsCastUiState,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onToggleSessionEnabled: (NewsSession, Boolean) -> Unit,
    onUpdateSessionTime: (NewsSession, Int, Int) -> Unit,
    onToggleSessionDestination: (NewsSession, Long, Boolean) -> Unit,
    onAddDestination: (String, DestinationType, String?, String?, String, NewsSession?) -> Unit,
    onPickContact: () -> Unit,
    onDownloadNow: (NewsSession) -> Unit,
    onShareNow: (NewsSession) -> Unit,
    onRunTest: (NewsSession, TestMode, WhatsAppDestinationEntity?) -> Unit,
    onClearTestProgress: () -> Unit,
    onDispatchTextStep: () -> Unit,
    onDispatchAudioStep: () -> Unit,
    onConfirmShareSent: (Long) -> Unit,
    onDismissShareBanner: () -> Unit,
    onTogglePlayAudio: (String, String) -> Unit,
    prefillContactName: String,
    prefillContactPhone: String,
    onClearPrefillContact: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showTestDialog by remember { mutableStateOf(false) }
    var timePickerSession by remember { mutableStateOf<SessionWithDestinations?>(null) }
    var destPickerSession by remember { mutableStateOf<NewsSession?>(null) }
    var showAddDestForSession by remember { mutableStateOf<NewsSession?>(null) }
    var sessionChooserAction by remember { mutableStateOf<String?>(null) } // "DOWNLOAD" or "SHARE"

    val dateFormatted = remember(uiState.now.toLocalDate()) {
        uiState.now.format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.US))
    }
    val timeFormatted = remember(uiState.now.hour, uiState.now.minute, uiState.now.second) {
        uiState.now.format(DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.US))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NavyBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("dashboard_lazy_column"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hero Header Card
            item {
                HeroStatusCard(
                    dateFormatted = dateFormatted,
                    timeFormatted = timeFormatted,
                    uiState = uiState,
                    onOpenSettings = onOpenSettings,
                    onOpenHistory = onOpenHistory
                )
            }

            // 2. Pending WhatsApp Confirmation / 2-Step Share Card
            val activeShare = uiState.activeShareStep
            val pendingLog = uiState.latestPendingLog
            if (activeShare != null || pendingLog != null) {
                item {
                    PendingWhatsAppShareCard(
                        destinationLabel = activeShare?.currentDestination?.displayName
                            ?: pendingLog?.destinationSummary
                            ?: "Selected WhatsApp Chat",
                        stepProgressLabel = if (activeShare != null && activeShare.destinations.size > 1) {
                            "Destination ${activeShare.currentDestinationIndex + 1} of ${activeShare.destinations.size}"
                        } else {
                            "WhatsApp interaction required"
                        },
                        sessionName = (activeShare?.session ?: pendingLog!!.session).displayName,
                        logId = activeShare?.logId ?: pendingLog!!.id,
                        onSendText = onDispatchTextStep,
                        onSendAudio = onDispatchAudioStep,
                        onConfirmSent = onConfirmShareSent,
                        onDismiss = onDismissShareBanner
                    )
                }
            }

            // 3. Prominent TEST NOW & Quick Action Controls
            item {
                QuickActionsSection(
                    isBusy = uiState.isBusy,
                    onTestNow = { showTestDialog = true },
                    onDownloadNow = { sessionChooserAction = "DOWNLOAD" },
                    onShareNow = { sessionChooserAction = "SHARE" }
                )
            }

            // 4. Busy indicator
            item {
                AnimatedVisibility(visible = uiState.isBusy) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp)),
                        color = SkyCyan,
                        trackColor = NavySurfaceHigh
                    )
                }
            }

            // 5. Section Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Daily Bulletins",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        "Akashvani Thiruvananthapuram",
                        style = MaterialTheme.typography.bodySmall,
                        color = SkyCyan
                    )
                }
            }

            // 6. Three Session Cards
            items(uiState.sessions, key = { it.schedule.session.name }) { sessionWithDests ->
                SessionDashboardCard(
                    item = sessionWithDests,
                    isPlayingThis = uiState.playbackState.activeFilePath != null &&
                        uiState.playbackState.activeFilePath == sessionWithDests.schedule.lastFilePath &&
                        uiState.playbackState.isPlaying,
                    onToggleEnabled = { enabled ->
                        onToggleSessionEnabled(sessionWithDests.schedule.session, enabled)
                    },
                    onEditTime = { timePickerSession = sessionWithDests },
                    onEditDestinations = { destPickerSession = sessionWithDests.schedule.session },
                    onPlayLastAudio = { path, title -> onTogglePlayAudio(path, title) }
                )
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    // Dialogs
    if (showTestDialog) {
        TestWorkflowDialog(
            sessions = NewsSession.entries,
            destinations = uiState.destinations,
            progress = uiState.testProgress,
            isBusy = uiState.isBusy,
            onStartTest = onRunTest,
            onClose = {
                showTestDialog = false
                onClearTestProgress()
            }
        )
    }

    timePickerSession?.let { item ->
        NativeTimePickerDialog(
            title = "${item.schedule.session.displayName} Schedule Time",
            initialHour = item.schedule.hour,
            initialMinute = item.schedule.minute,
            onDismiss = { timePickerSession = null },
            onConfirm = { h, m ->
                onUpdateSessionTime(item.schedule.session, h, m)
                timePickerSession = null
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
                showAddDestForSession = session
            },
            onDismiss = { destPickerSession = null }
        )
    }

    if (showAddDestForSession != null || prefillContactPhone.isNotBlank()) {
        val targetSession = showAddDestForSession
        AddDestinationDialog(
            prefillName = prefillContactName,
            prefillPhone = prefillContactPhone,
            onDismiss = {
                showAddDestForSession = null
                onClearPrefillContact()
            },
            onPickFromContacts = onPickContact,
            onSave = { name, type, phone, link, pkg ->
                onAddDestination(name, type, phone, link, pkg, targetSession)
                showAddDestForSession = null
                onClearPrefillContact()
            }
        )
    }

    sessionChooserAction?.let { actionType ->
        AlertDialog(
            onDismissRequest = { sessionChooserAction = null },
            containerColor = NavySurfaceVariant,
            title = {
                Text(
                    if (actionType == "DOWNLOAD") "Download Latest Bulletin" else "Share Bulletin to WhatsApp"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (actionType == "DOWNLOAD") {
                            "Choose which session slot to download and verify now:"
                        } else {
                            "Choose which downloaded session bulletin to send via WhatsApp:"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NewsSession.entries.forEach { s ->
                        FilledTonalButton(
                            onClick = {
                                sessionChooserAction = null
                                if (actionType == "DOWNLOAD") onDownloadNow(s) else onShareNow(s)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chooser_${actionType.lowercase()}_${s.name.lowercase()}")
                        ) {
                            Text("${s.displayName} (${s.targetFileName})")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { sessionChooserAction = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HeroStatusCard(
    dateFormatted: String,
    timeFormatted: String,
    uiState: NewsCastUiState,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = NavySurfaceVariant),
        border = BorderStroke(1.dp, NavyOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_broadcast_banner),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.28f,
                modifier = Modifier
                    .matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                NavySurface.copy(alpha = 0.55f),
                                NavySurfaceVariant.copy(alpha = 0.92f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(SkyCyan, BroadcastBlueBright)
                                    )
                                )
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_newscast_fg),
                                contentDescription = "News Cast Logo",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column {
                            Text(
                                "News Cast",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Malayalam AIR Automation",
                                style = MaterialTheme.typography.bodySmall,
                                color = SkyCyan
                            )
                        }
                    }

                    Row {
                        IconButton(
                            onClick = onOpenHistory,
                            modifier = Modifier.testTag("dashboard_history_button")
                        ) {
                            Icon(Icons.Default.History, contentDescription = "Activity History")
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("dashboard_settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    }
                }

                // Live Date & Time + Connectivity Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            timeFormatted,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            dateFormatted,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        color = if (uiState.isOnline) StatusSuccessContainer else StatusWarningContainer,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.isOnline) StatusSuccess.copy(alpha = 0.45f) else StatusWarning.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.testTag("connectivity_status_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (uiState.isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = if (uiState.isOnline) StatusSuccess else StatusWarning,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (uiState.isOnline) "Online" else "No Internet",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.isOnline) StatusSuccess else StatusWarning
                            )
                        }
                    }
                }

                // Next Scheduled & Automation Status Row
                Surface(
                    color = NavySurface.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, NavyOutline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.Schedule,
                                contentDescription = null,
                                tint = BroadcastBlueBright,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                val next = uiState.nextScheduled
                                if (next != null) {
                                    val dur = Duration.between(uiState.now, next.triggerTime).coerceAtLeast(Duration.ZERO)
                                    val hrs = dur.toHours()
                                    val mins = dur.toMinutes() % 60
                                    val triggerStr = next.triggerTime.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.US))
                                    Text(
                                        "Next: ${next.session.displayName} at $triggerStr",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        "Starts in ${hrs}h ${mins}m",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SkyCyan
                                    )
                                } else {
                                    Text(
                                        if (uiState.settings.automationEnabled) "No enabled sessions" else "Automation Paused",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        "Enable a schedule in cards below or Settings",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Surface(
                            color = if (uiState.settings.automationEnabled) BroadcastBlueContainer else NavySurfaceHigh,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (uiState.settings.automationEnabled) "AUTO ON" else "PAUSED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.settings.automationEnabled) BroadcastBlueBright else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                if (!uiState.canScheduleExactAlarms && uiState.settings.automationEnabled) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = StatusWarning,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "Exact alarm permission not granted; Android may delay schedules slightly. Grant in Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusWarning
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingWhatsAppShareCard(
    destinationLabel: String,
    stepProgressLabel: String,
    sessionName: String,
    logId: Long,
    onSendText: () -> Unit,
    onSendAudio: () -> Unit,
    onConfirmSent: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StatusWarningContainer.copy(alpha = 0.7f)),
        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pending_whatsapp_share_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = StatusWarning)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "$sessionName Bulletin Ready • $stepProgressLabel",
                        style = MaterialTheme.typography.titleSmall,
                        color = StatusWarning
                    )
                    Text(
                        "Target: $destinationLabel",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Text(
                "Step 1 sends the Malayalam greeting. Step 2 attaches the MP3. Tap Confirm after sending in WhatsApp.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSendText,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_step_text_button")
                ) {
                    Text("1. Text")
                }
                OutlinedButton(
                    onClick = onSendAudio,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_step_audio_button")
                ) {
                    Text("2. MP3")
                }
                Button(
                    onClick = { onConfirmSent(logId) },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("share_step_confirm_button")
                ) {
                    Text("Confirm Sent", color = NavyBackground, fontWeight = FontWeight.Bold)
                }
            }

            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Hide card (stays in History)")
            }
        }
    }
}

@Composable
private fun QuickActionsSection(
    isBusy: Boolean,
    onTestNow: () -> Unit,
    onDownloadNow: () -> Unit,
    onShareNow: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onTestNow,
            enabled = !isBusy,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = BroadcastBlue,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("test_now_button")
        ) {
            Icon(Icons.Default.Science, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text(
                "TEST NOW",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onDownloadNow,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("download_now_button")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("DOWNLOAD NOW", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            FilledTonalButton(
                onClick = onShareNow,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("share_now_button")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("SHARE NOW", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SessionDashboardCard(
    item: SessionWithDestinations,
    isPlayingThis: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onEditTime: () -> Unit,
    onEditDestinations: () -> Unit,
    onPlayLastAudio: (String, String) -> Unit
) {
    val s = item.schedule
    val icon: ImageVector = when (s.session) {
        NewsSession.MORNING -> Icons.Default.WbSunny
        NewsSession.NOON -> Icons.Default.WbTwilight
        NewsSession.EVENING -> Icons.Default.NightsStay
    }
    val destText = if (item.destinations.isEmpty()) {
        "Tap to select WhatsApp destination"
    } else {
        item.destinations.joinToString(", ") { it.displayName }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = NavySurfaceVariant),
        border = BorderStroke(
            1.dp,
            if (s.enabled) BroadcastBlue.copy(alpha = 0.4f) else NavyOutline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("session_card_${s.session.name.lowercase()}")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(BroadcastBlueContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = BroadcastBlueBright)
                    }
                    Column {
                        Text(
                            s.session.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            onClick = onEditTime,
                            color = NavySurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("edit_time_${s.session.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.AccessTime,
                                    contentDescription = "Edit scheduled time",
                                    tint = SkyCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    formatTime12h(s.hour, s.minute),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SkyCyan
                                )
                            }
                        }
                    }
                }

                Switch(
                    checked = s.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = BroadcastBlue
                    ),
                    modifier = Modifier.testTag("toggle_session_${s.session.name.lowercase()}")
                )
            }

            // WhatsApp destination row
            Surface(
                onClick = onEditDestinations,
                color = NavySurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, NavyOutline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("session_dest_button_${s.session.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.Send,
                        contentDescription = null,
                        tint = BroadcastBlueBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = destText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (item.destinations.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Last Execution Status + Last Bulletin
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(status = s.lastExecutionStatus)
                s.lastExecutionTimeMillis?.let { ts ->
                    val timeStr = Instant.ofEpochMilli(ts)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("dd MMM, hh:mm a", Locale.US))
                    Text(
                        timeStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!s.lastBulletinTitle.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            s.lastBulletinTitle,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${s.session.targetFileName} • ${formatFileSize(s.lastFileSizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!s.lastFilePath.isNullOrBlank()) {
                        IconButton(
                            onClick = { onPlayLastAudio(s.lastFilePath, s.lastBulletinTitle) }
                        ) {
                            Icon(
                                imageVector = if (isPlayingThis) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlayingThis) "Pause bulletin audio" else "Play bulletin audio",
                                tint = SkyCyan
                            )
                        }
                    }
                }
            }

            if (!s.lastErrorDetails.isNullOrBlank()) {
                Text(
                    s.lastErrorDetails,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusWarning,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
