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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.AudioPlaybackState
import com.example.data.local.ActivityLogEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.NewsSession
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.NavyBackground
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceHigh
import com.example.ui.theme.NavySurfaceVariant
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HistoryScreen(
    logs: List<ActivityLogEntity>,
    playbackState: AudioPlaybackState,
    onTogglePlay: (String, String) -> Unit,
    onStopAudio: () -> Unit,
    onShareManually: (NewsSession, String) -> Unit,
    onConfirmSent: (Long) -> Unit,
    onDeleteAudioFile: (String) -> Unit,
    onDeleteLog: (Long) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf<ActivityStatus?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filteredLogs = remember(logs, selectedFilter) {
        if (selectedFilter == null) logs else logs.filter { it.overallStatus == selectedFilter }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NavyBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "Activity History",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${logs.size} recorded operations",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (logs.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.testTag("clear_history_button")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear")
                    }
                }
            }

            // Status filter chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text("All") }
                    )
                }
                items(ActivityStatus.entries) { status ->
                    FilterChip(
                        selected = selectedFilter == status,
                        onClick = { selectedFilter = if (selectedFilter == status) null else status },
                        label = { Text(status.label) }
                    )
                }
            }

            // Mini Audio Player
            if (playbackState.activeFilePath != null) {
                MiniAudioPlayerBar(
                    state = playbackState,
                    onTogglePlay = {
                        onTogglePlay(
                            playbackState.activeFilePath,
                            playbackState.activeTitle ?: "Bulletin Audio"
                        )
                    },
                    onStop = onStopAudio,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            if (filteredLogs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = BroadcastBlueBright,
                            modifier = Modifier.size(48.dp)
                        )
                        Text("No activity logs yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Run TEST NOW or wait for a scheduled bulletin to inspect logs, play MP3s, and verify sharing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredLogs, key = { it.id }) { log ->
                        val fileExists = !log.filePath.isNullOrBlank() && File(log.filePath).exists()
                        val isPlayingThis = playbackState.activeFilePath == log.filePath && playbackState.isPlaying
                        ActivityLogCard(
                            log = log,
                            fileExists = fileExists,
                            isPlayingThis = isPlayingThis,
                            onPlay = {
                                if (!log.filePath.isNullOrBlank()) {
                                    onTogglePlay(
                                        log.filePath,
                                        log.bulletinTitle ?: "${log.session.displayName} News"
                                    )
                                }
                            },
                            onShare = {
                                if (!log.filePath.isNullOrBlank()) {
                                    onShareManually(log.session, log.filePath)
                                }
                            },
                            onConfirm = { onConfirmSent(log.id) },
                            onDeleteFile = {
                                if (!log.filePath.isNullOrBlank()) {
                                    onDeleteAudioFile(log.filePath)
                                }
                            },
                            onDeleteLog = { onDeleteLog(log.id) }
                        )
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = NavySurfaceVariant,
            title = { Text("Clear Activity History?") },
            text = { Text("This removes all activity log entries from the database. Downloaded MP3 files are kept unless deleted separately.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearHistory()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MiniAudioPlayerBar(
    state: AudioPlaybackState,
    onTogglePlay: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = NavySurfaceHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SkyCyan.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AudioFile, contentDescription = null, tint = SkyCyan)
                Spacer(Modifier.width(8.dp))
                Text(
                    state.activeTitle ?: "Playing Bulletin",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = SkyCyan
                    )
                }
                IconButton(onClick = onStop) {
                    Icon(Icons.Default.Close, contentDescription = "Stop playback")
                }
            }
            if (state.durationMs > 0) {
                LinearProgressIndicator(
                    progress = { (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = SkyCyan
                )
            }
        }
    }
}

@Composable
private fun ActivityLogCard(
    log: ActivityLogEntity,
    fileExists: Boolean,
    isPlayingThis: Boolean,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onConfirm: () -> Unit,
    onDeleteFile: () -> Unit,
    onDeleteLog: () -> Unit
) {
    val dateTimeStr = remember(log.timestampMillis) {
        Instant.ofEpochMilli(log.timestampMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy • hh:mm:ss a", Locale.US))
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = NavySurfaceVariant),
        border = BorderStroke(1.dp, NavyOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("activity_log_card_${log.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        buildString {
                            append(log.session.displayName)
                            if (log.isTestRun) append(" (Test)")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        dateTimeStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(status = log.overallStatus)
            }

            if (!log.bulletinTitle.isNullOrBlank()) {
                Text(log.bulletinTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }

            Surface(
                color = NavySurface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DetailLine("Published Date", log.publicationDate ?: "—")
                    DetailLine("Audio File", "${log.fileName ?: "—"} (${formatFileSize(log.fileSizeBytes)})")
                    DetailLine("Download Status", log.downloadStatus)
                    DetailLine("Destination", log.destinationSummary ?: "—")
                    DetailLine("Text Status", log.textMessageStatus)
                    DetailLine("Audio Share", log.audioSharingStatus)
                    if (!log.audioUrl.isNullOrBlank()) {
                        DetailLine("Source URL", log.audioUrl)
                    }
                }
            }

            if (!log.errorDetails.isNullOrBlank()) {
                Text(
                    buildString {
                        if (log.errorReason != null) append("${log.errorReason.userMessage}: ")
                        append(log.errorDetails)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (log.overallStatus == ActivityStatus.FAILED) StatusError else StatusWarning
                )
            }

            HorizontalDivider(color = NavyOutline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (fileExists) {
                    OutlinedButton(onClick = onPlay) {
                        Icon(
                            if (isPlayingThis) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isPlayingThis) "Pause" else "Play")
                    }
                    OutlinedButton(onClick = onShare) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }

                if (log.overallStatus == ActivityStatus.WAITING_WHATSAPP_CONFIRMATION) {
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = NavyBackground, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Confirm", color = NavyBackground)
                    }
                }

                Spacer(Modifier.weight(1f))

                if (fileExists) {
                    IconButton(onClick = onDeleteFile) {
                        Icon(
                            Icons.Default.AudioFile,
                            contentDescription = "Delete downloaded audio file",
                            tint = StatusWarning
                        )
                    }
                }

                IconButton(onClick = onDeleteLog) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete log entry",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(108.dp)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
