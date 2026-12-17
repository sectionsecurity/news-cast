package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.NewsCastApplication
import com.example.audio.AudioPlaybackState
import com.example.data.local.ActivityLogEntity
import com.example.data.local.AppSettingsEntity
import com.example.data.local.SessionWithDestinations
import com.example.data.local.WhatsAppDestinationEntity
import com.example.data.model.DestinationType
import com.example.data.model.MissedSessionBehavior
import com.example.data.model.NewsSession
import com.example.data.model.TestStepProgress
import com.example.scheduler.NextScheduledInfo
import com.example.scheduler.TestMode
import com.example.whatsapp.ActiveShareStep
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

data class NewsCastUiState(
    val now: ZonedDateTime = ZonedDateTime.now(),
    val isOnline: Boolean = false,
    val settings: AppSettingsEntity = AppSettingsEntity(),
    val sessions: List<SessionWithDestinations> = emptyList(),
    val destinations: List<WhatsAppDestinationEntity> = emptyList(),
    val logs: List<ActivityLogEntity> = emptyList(),
    val nextScheduled: NextScheduledInfo? = null,
    val activeShareStep: ActiveShareStep? = null,
    val latestPendingLog: ActivityLogEntity? = null,
    val testProgress: TestStepProgress? = null,
    val isBusy: Boolean = false,
    val playbackState: AudioPlaybackState = AudioPlaybackState(),
    val whatsAppInstalled: Boolean = false,
    val whatsAppBusinessInstalled: Boolean = false,
    val canScheduleExactAlarms: Boolean = true,
    val accessibilityServiceEnabled: Boolean = false,
    val appAudioFolderPath: String = ""
)

class NewsCastViewModel(application: Application) : AndroidViewModel(application) {

    private val container: AppContainer =
        (application as NewsCastApplication).container

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages = _snackbarMessages.asSharedFlow()

    private val _refreshTick = MutableStateFlow(0)

    private val clockFlow = flow {
        while (true) {
            emit(ZonedDateTime.now())
            delay(1_000L)
        }
    }

    private val coreDataFlow = combine(
        clockFlow,
        container.connectivityChecker.observeConnectivity(),
        container.repository.settings,
        container.repository.sessionsWithDestinations,
        container.repository.allDestinations
    ) { now, online, settings, sessions, destinations ->
        CoreSnapshot(now, online, settings, sessions, destinations)
    }

    private val runtimeDataFlow = combine(
        container.repository.activityLogs,
        container.repository.latestPendingConfirmation,
        container.whatsAppShareManager.activeShareStep,
        container.orchestrator.testProgress,
        container.orchestrator.isBusy
    ) { logs, pendingLog, activeShare, testProg, busy ->
        RuntimeSnapshot(logs, pendingLog, activeShare, testProg, busy)
    }

    val uiState: StateFlow<NewsCastUiState> = combine(
        coreDataFlow,
        runtimeDataFlow,
        container.audioPlaybackManager.state,
        _refreshTick
    ) { core, runtime, playback, _ ->
        val next = container.scheduleManager.getNextScheduledBulletin(
            schedules = core.sessions.map { it.schedule },
            automationEnabled = core.settings.automationEnabled,
            now = core.now
        )
        NewsCastUiState(
            now = core.now,
            isOnline = core.online,
            settings = core.settings,
            sessions = core.sessions,
            destinations = core.destinations,
            logs = runtime.logs,
            nextScheduled = next,
            activeShareStep = runtime.activeShare,
            latestPendingLog = runtime.pendingLog,
            testProgress = runtime.testProg,
            isBusy = runtime.busy,
            playbackState = playback,
            whatsAppInstalled = container.whatsAppShareManager.isWhatsAppInstalled("com.whatsapp"),
            whatsAppBusinessInstalled = container.whatsAppShareManager.isWhatsAppInstalled("com.whatsapp.w4b"),
            canScheduleExactAlarms = container.scheduleManager.canScheduleExactAlarms(),
            accessibilityServiceEnabled = container.whatsAppShareManager.isAccessibilityAutoSendEnabled(),
            appAudioFolderPath = container.downloadManager.getAppAudioDirectory().absolutePath
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = NewsCastUiState(
            appAudioFolderPath = container.downloadManager.getAppAudioDirectory().absolutePath
        )
    )

    init {
        viewModelScope.launch {
            container.repository.ensureDefaultsInitialized()
        }
    }

    fun refreshSystemCapabilities() {
        _refreshTick.value += 1
    }

    // --- Schedules & Automation ---

    fun setAutomationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.repository.updateSettings { it.copy(automationEnabled = enabled) }
            rescheduleAlarms()
            _snackbarMessages.tryEmit(if (enabled) "Daily automation enabled" else "Daily automation paused")
        }
    }

    fun setSessionEnabled(session: NewsSession, enabled: Boolean) {
        viewModelScope.launch {
            container.repository.setSessionEnabled(session, enabled)
            rescheduleAlarms()
        }
    }

    fun setSessionAutoShare(session: NewsSession, enabled: Boolean) {
        viewModelScope.launch {
            container.repository.setSessionAutoShare(session, enabled)
        }
    }

    fun updateSessionTime(session: NewsSession, hour: Int, minute: Int) {
        viewModelScope.launch {
            container.repository.updateScheduleTime(session, hour, minute)
            rescheduleAlarms()
            _snackbarMessages.tryEmit("${session.displayName} schedule updated")
        }
    }

    private suspend fun rescheduleAlarms() {
        val settings = container.repository.getSettings()
        val schedules = container.repository.getSessionsWithDestinations().map { it.schedule }
        container.scheduleManager.rescheduleAll(schedules, settings.automationEnabled)
    }

    // --- Messages ---

    fun updateSessionMessage(session: NewsSession, message: String) {
        viewModelScope.launch {
            container.repository.updateSessionMessage(session, message)
            _snackbarMessages.tryEmit("${session.displayName} greeting saved")
        }
    }

    fun restoreDefaultMessages() {
        viewModelScope.launch {
            container.repository.restoreDefaultMessages()
            _snackbarMessages.tryEmit("Default Malayalam greetings restored")
        }
    }

    // --- Destinations ---

    fun addDestination(
        displayName: String,
        type: DestinationType,
        phoneNumber: String?,
        groupInviteLink: String?,
        whatsAppPackage: String,
        assignToSession: NewsSession? = null
    ) {
        viewModelScope.launch {
            val id = container.repository.addDestination(
                WhatsAppDestinationEntity(
                    displayName = displayName.trim(),
                    type = type,
                    phoneNumber = phoneNumber?.trim()?.takeIf { it.isNotBlank() },
                    groupInviteLink = groupInviteLink?.trim()?.takeIf { it.isNotBlank() },
                    whatsAppPackage = whatsAppPackage
                )
            )
            if (assignToSession != null) {
                container.repository.setDestinationAssigned(assignToSession, id, true)
            }
            _snackbarMessages.tryEmit("Added destination: $displayName")
        }
    }

    fun deleteDestination(destination: WhatsAppDestinationEntity) {
        viewModelScope.launch {
            container.repository.deleteDestination(destination)
            _snackbarMessages.tryEmit("Removed ${destination.displayName}")
        }
    }

    fun toggleSessionDestination(session: NewsSession, destinationId: Long, assigned: Boolean) {
        viewModelScope.launch {
            container.repository.setDestinationAssigned(session, destinationId, assigned)
        }
    }

    fun testDestination(destination: WhatsAppDestinationEntity) {
        val intent = if (destination.type == DestinationType.GROUP && !destination.groupInviteLink.isNullOrBlank()) {
            container.whatsAppShareManager.buildOpenGroupInviteIntent(destination)
        } else {
            container.whatsAppShareManager.buildTextShareIntent(
                destination = destination,
                message = "News Cast destination test • Akashvani Malayalam",
                useAccessibilityAutoSend = false
            )
        }
        val launched = container.whatsAppShareManager.launchIntentSafely(intent)
        if (!launched) {
            _snackbarMessages.tryEmit("WhatsApp is not installed or destination could not be opened.")
        }
    }

    // --- Settings ---

    fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity) {
        viewModelScope.launch {
            container.repository.updateSettings(transform)
            rescheduleAlarms()
        }
    }

    fun setMissedSessionBehavior(behavior: MissedSessionBehavior) {
        updateSettings { it.copy(missedSessionBehavior = behavior) }
    }

    // --- Manual & Test Actions ---

    fun downloadNow(session: NewsSession) {
        viewModelScope.launch {
            val result = container.orchestrator.runManualDownload(session)
            result.onSuccess { _snackbarMessages.tryEmit(it) }
                .onFailure { _snackbarMessages.tryEmit(it.message ?: "Download failed") }
        }
    }

    fun shareNow(session: NewsSession, filePath: String? = null, destination: WhatsAppDestinationEntity? = null) {
        viewModelScope.launch {
            val result = container.orchestrator.runManualShare(
                session = session,
                overrideFilePath = filePath,
                overrideDestination = destination
            )
            result.onSuccess { _snackbarMessages.tryEmit(it) }
                .onFailure { _snackbarMessages.tryEmit(it.message ?: "Sharing failed") }
        }
    }

    fun runTestWorkflow(
        session: NewsSession,
        mode: TestMode,
        testDestination: WhatsAppDestinationEntity?
    ) {
        viewModelScope.launch {
            container.orchestrator.runTestWorkflow(session, mode, testDestination)
        }
    }

    fun clearTestProgress() {
        container.orchestrator.clearTestProgress()
    }

    // --- Active WhatsApp Share Stepper & Confirmations ---

    fun dispatchShareTextStep() {
        val active = container.whatsAppShareManager.activeShareStep.value
        val pending = uiState.value.latestPendingLog
        viewModelScope.launch {
            val useAuto = uiState.value.settings.accessibilityAutoSendConsent
            if (active != null) {
                val intent = container.whatsAppShareManager.buildTextShareIntent(
                    destination = active.currentDestination,
                    message = active.messageText,
                    useAccessibilityAutoSend = useAuto
                )
                if (!container.whatsAppShareManager.launchIntentSafely(intent)) {
                    _snackbarMessages.tryEmit("Unable to open WhatsApp for text greeting.")
                }
            } else if (pending != null) {
                val sess = container.repository.getSessionWithDestinations(pending.session)
                val intent = container.whatsAppShareManager.buildTextShareIntent(
                    destination = sess.destinations.firstOrNull(),
                    message = sess.schedule.customMessage,
                    useAccessibilityAutoSend = useAuto
                )
                if (!container.whatsAppShareManager.launchIntentSafely(intent)) {
                    _snackbarMessages.tryEmit("Unable to open WhatsApp for text greeting.")
                }
            }
        }
    }

    fun dispatchShareAudioStep() {
        val active = container.whatsAppShareManager.activeShareStep.value
        val pending = uiState.value.latestPendingLog
        viewModelScope.launch {
            val useAuto = uiState.value.settings.accessibilityAutoSendConsent
            if (active != null) {
                val intent = container.whatsAppShareManager.buildAudioShareIntent(
                    destination = active.currentDestination,
                    audioFilePath = active.audioFilePath,
                    captionText = active.messageText,
                    useAccessibilityAutoSend = useAuto
                )
                if (!container.whatsAppShareManager.launchIntentSafely(intent)) {
                    _snackbarMessages.tryEmit("Unable to attach MP3 audio in WhatsApp.")
                }
            } else if (pending != null && !pending.filePath.isNullOrBlank()) {
                val sess = container.repository.getSessionWithDestinations(pending.session)
                val intent = container.whatsAppShareManager.buildAudioShareIntent(
                    destination = sess.destinations.firstOrNull(),
                    audioFilePath = pending.filePath,
                    captionText = sess.schedule.customMessage,
                    useAccessibilityAutoSend = useAuto
                )
                if (!container.whatsAppShareManager.launchIntentSafely(intent)) {
                    _snackbarMessages.tryEmit("Unable to attach MP3 audio in WhatsApp.")
                }
            }
        }
    }

    fun confirmShareSent(logId: Long) {
        viewModelScope.launch {
            val active = container.whatsAppShareManager.activeShareStep.value
            val currentDest = active?.currentDestination
            if (active != null && currentDest != null && active.bulletinId != null) {
                container.repository.recordShareAttempt(
                    session = active.session,
                    bulletinId = active.bulletinId,
                    destinationId = currentDest.id,
                    audioUrl = "",
                    filePath = active.audioFilePath,
                    confirmedCompleted = true
                )
            }

            if (active != null && active.currentDestinationIndex + 1 < active.destinations.size) {
                container.whatsAppShareManager.advanceToNextDestinationOrClear()
                _snackbarMessages.tryEmit("Confirmed! Ready for next WhatsApp destination.")
            } else {
                container.repository.confirmLogAndDispatchesCompleted(logId)
                val log = container.repository.getActivityLogById(logId)
                if (log != null) {
                    container.notificationHelper.cancelShareNotification(log.session)
                    container.notificationHelper.notifySharingCompletedConfirmed(
                        session = log.session,
                        destinationSummary = log.destinationSummary ?: "Selected destination",
                        enabled = uiState.value.settings.notificationsEnabled
                    )
                }
                container.whatsAppShareManager.clearActiveShareSession()
                _snackbarMessages.tryEmit("Sharing marked as Completed")
            }
        }
    }

    fun dismissShareConfirmation() {
        container.whatsAppShareManager.clearActiveShareSession()
    }

    // --- Audio Player & File Management ---

    fun togglePlayAudio(filePath: String, title: String) {
        container.audioPlaybackManager.togglePlay(filePath, title)
    }

    fun stopAudio() {
        container.audioPlaybackManager.stop()
    }

    fun seekAudio(positionMs: Int) {
        container.audioPlaybackManager.seekTo(positionMs)
    }

    fun deleteAudioFile(path: String) {
        viewModelScope.launch {
            if (uiState.value.playbackState.activeFilePath == path) {
                container.audioPlaybackManager.stop()
            }
            val deleted = container.downloadManager.deleteAudioFileByPath(path)
            _snackbarMessages.tryEmit(if (deleted) "Deleted audio file" else "File already removed")
        }
    }

    fun deleteLog(logId: Long) {
        viewModelScope.launch {
            container.repository.deleteActivityLog(logId)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.repository.clearActivityHistory()
            _snackbarMessages.tryEmit("Activity history cleared")
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        val logId = intent?.getLongExtra("extra_open_share_log_id", -1L) ?: -1L
        if (logId > 0L) {
            viewModelScope.launch {
                val log = container.repository.getActivityLogById(logId) ?: return@launch
                val sess = container.repository.getSessionWithDestinations(log.session)
                if (!log.filePath.isNullOrBlank()) {
                    container.whatsAppShareManager.setActiveShareSession(
                        ActiveShareStep(
                            logId = log.id,
                            session = log.session,
                            bulletinId = log.bulletinId,
                            messageText = sess.schedule.customMessage,
                            audioFilePath = log.filePath,
                            destinations = sess.destinations
                        )
                    )
                }
            }
        }
    }

    private data class CoreSnapshot(
        val now: ZonedDateTime,
        val online: Boolean,
        val settings: AppSettingsEntity,
        val sessions: List<SessionWithDestinations>,
        val destinations: List<WhatsAppDestinationEntity>
    )

    private data class RuntimeSnapshot(
        val logs: List<ActivityLogEntity>,
        val pendingLog: ActivityLogEntity?,
        val activeShare: ActiveShareStep?,
        val testProg: TestStepProgress?,
        val busy: Boolean
    )
}
