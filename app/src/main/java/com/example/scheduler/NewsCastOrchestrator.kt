package com.example.scheduler

import com.example.data.local.ActivityLogEntity
import com.example.data.local.WhatsAppDestinationEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.MissedSessionBehavior
import com.example.data.model.NewsCastFailureReason
import com.example.data.model.NewsSession
import com.example.data.model.TestStepProgress
import com.example.data.repository.NewsCastRepository
import com.example.network.AudioDownloadManager
import com.example.network.ConnectivityChecker
import com.example.network.NewsBulletinParser
import com.example.network.NewsCastNetworkException
import com.example.notifications.NotificationHelper
import com.example.whatsapp.ActiveShareStep
import com.example.whatsapp.WhatsAppShareManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TestMode {
    DOWNLOAD_ONLY,
    COMPLETE_WORKFLOW
}

class NewsCastOrchestrator(
    private val repository: NewsCastRepository,
    private val connectivityChecker: ConnectivityChecker,
    private val bulletinParser: NewsBulletinParser,
    private val downloadManager: AudioDownloadManager,
    private val whatsAppShareManager: WhatsAppShareManager,
    private val notificationHelper: NotificationHelper,
    private val scheduleManager: ScheduleManager
) {
    private val _testProgress = MutableStateFlow<TestStepProgress?>(null)
    val testProgress: StateFlow<TestStepProgress?> = _testProgress.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun clearTestProgress() {
        _testProgress.value = null
    }

    suspend fun runScheduledSession(
        session: NewsSession,
        scheduledEpochMillis: Long,
        attempt: Int
    ) {
        val settings = repository.getSettings()
        val sessionWithDests = repository.getSessionWithDestinations(session)
        val schedule = sessionWithDests.schedule

        if (!settings.automationEnabled || !schedule.enabled) return

        val now = System.currentTimeMillis()
        val deadlineMillis = scheduledEpochMillis + settings.retryWindowMinutes * 60_000L
        if (now > deadlineMillis) {
            repository.insertActivityLog(
                ActivityLogEntity(
                    session = session,
                    downloadStatus = "Skipped (Validity Window Expired)",
                    textMessageStatus = "Not Sent",
                    audioSharingStatus = "Not Sent",
                    overallStatus = ActivityStatus.SKIPPED_NO_INTERNET,
                    errorReason = NewsCastFailureReason.NO_INTERNET,
                    errorDetails = "Session validity window (${settings.retryWindowMinutes} min) expired. Outdated bulletin will not be downloaded."
                )
            )
            return
        }

        // 1. Check internet before starting
        if (!connectivityChecker.isInternetAvailable()) {
            val retried = if (settings.missedSessionBehavior == MissedSessionBehavior.SKIP_AFTER_WINDOW) {
                scheduleManager.scheduleShortWindowRetry(
                    session = session,
                    scheduledEpochMillis = scheduledEpochMillis,
                    nextAttempt = attempt + 1,
                    maxAttempts = settings.maxRetryAttempts,
                    retryWindowMinutes = settings.retryWindowMinutes
                )
            } else {
                false
            }
            val msg = if (retried) {
                "No internet at scheduled time. Retry scheduled within ${settings.retryWindowMinutes} min window."
            } else {
                "No internet connection. Scheduled ${session.displayName} bulletin skipped."
            }
            repository.insertActivityLog(
                ActivityLogEntity(
                    session = session,
                    downloadStatus = "Skipped",
                    textMessageStatus = "Not Sent",
                    audioSharingStatus = "Not Sent",
                    overallStatus = ActivityStatus.SKIPPED_NO_INTERNET,
                    errorReason = NewsCastFailureReason.NO_INTERNET,
                    errorDetails = msg
                )
            )
            repository.updateExecutionSummary(
                session = session,
                status = ActivityStatus.SKIPPED_NO_INTERNET,
                timeMillis = now,
                errorDetails = msg
            )
            notificationHelper.notifyTaskSkipped(session, msg, settings.notificationsEnabled)
            return
        }

        // 2. Inspect website & detect latest bulletin
        notificationHelper.notifyDownloadStarted(session, settings.notificationsEnabled)
        val bulletin = try {
            bulletinParser.fetchAndFindLatestBulletin(
                targetSession = session,
                allowSessionFallback = false
            )
        } catch (e: NewsCastNetworkException) {
            val retried = if (settings.missedSessionBehavior == MissedSessionBehavior.SKIP_AFTER_WINDOW) {
                scheduleManager.scheduleShortWindowRetry(
                    session = session,
                    scheduledEpochMillis = scheduledEpochMillis,
                    nextAttempt = attempt + 1,
                    maxAttempts = settings.maxRetryAttempts,
                    retryWindowMinutes = settings.retryWindowMinutes
                )
            } else {
                false
            }
            val detail = (e.message ?: e.reason.userMessage) + if (retried) " (Short retry queued)" else ""
            recordFailure(
                session = session,
                reason = e.reason,
                details = detail,
                notificationsEnabled = settings.notificationsEnabled
            )
            return
        }

        // 3. Duplicate prevention check before downloading
        val existingFile = downloadManager.getExistingSessionFile(session)
        val alreadyDownloaded = repository.isBulletinAlreadyDownloaded(session, bulletin.bulletinId) &&
            existingFile != null

        if (settings.downloadOnlyLatest && alreadyDownloaded) {
            val pendingDests = filterUnsharedDestinations(session, bulletin.bulletinId, sessionWithDests.destinations)
            if (pendingDests.isEmpty() || !settings.autoShareGlobalEnabled || !schedule.autoShareEnabled) {
                val dupMsg = "Bulletin '${bulletin.title}' was already processed for ${session.displayName}."
                repository.insertActivityLog(
                    ActivityLogEntity(
                        session = session,
                        bulletinId = bulletin.bulletinId,
                        bulletinTitle = bulletin.title,
                        publicationDate = bulletin.publicationDate,
                        audioUrl = bulletin.audioUrl,
                        fileName = existingFile?.name,
                        filePath = existingFile?.absolutePath,
                        fileSizeBytes = existingFile?.length(),
                        downloadStatus = "Already Downloaded",
                        destinationSummary = sessionWithDests.destinations.joinToString { it.displayName }.ifBlank { "None" },
                        textMessageStatus = "Duplicate Prevented",
                        audioSharingStatus = "Duplicate Prevented",
                        overallStatus = ActivityStatus.DUPLICATE_PREVENTED,
                        errorDetails = dupMsg
                    )
                )
                repository.updateExecutionSummary(
                    session = session,
                    status = ActivityStatus.DUPLICATE_PREVENTED,
                    timeMillis = System.currentTimeMillis(),
                    bulletinTitle = bulletin.title,
                    bulletinDate = bulletin.publicationDate,
                    bulletinId = bulletin.bulletinId,
                    errorDetails = dupMsg
                )
                return
            }
        }

        // 4. Download and validate audio
        val downloadResult = try {
            if (alreadyDownloaded && existingFile != null) {
                com.example.data.model.DownloadResult(
                    filePath = existingFile.absolutePath,
                    fileName = existingFile.name,
                    fileSizeBytes = existingFile.length(),
                    durationMs = 0L,
                    bulletin = bulletin
                )
            } else {
                downloadManager.downloadAndVerifyBulletin(
                    bulletin = bulletin,
                    targetSession = session,
                    autoCleanupPrevious = settings.autoCleanupPreviousFiles,
                    customStorageTreeUri = settings.customStorageTreeUri
                ).also {
                    repository.recordDownload(
                        session = session,
                        bulletinId = bulletin.bulletinId,
                        audioUrl = bulletin.audioUrl,
                        filePath = it.filePath
                    )
                    notificationHelper.notifyDownloadCompleted(
                        session = session,
                        fileName = it.fileName,
                        fileSizeBytes = it.fileSizeBytes,
                        enabled = settings.notificationsEnabled
                    )
                }
            }
        } catch (e: NewsCastNetworkException) {
            recordFailure(
                session = session,
                reason = e.reason,
                details = e.message ?: e.reason.userMessage,
                bulletinTitle = bulletin.title,
                audioUrl = bulletin.audioUrl,
                notificationsEnabled = settings.notificationsEnabled
            )
            return
        }

        // 5. Handle automatic sharing
        val shouldShare = settings.autoShareGlobalEnabled && schedule.autoShareEnabled
        if (!shouldShare || sessionWithDests.destinations.isEmpty()) {
            val note = if (!shouldShare) {
                "Auto-sharing disabled; audio saved locally."
            } else {
                "No WhatsApp destination selected for ${session.displayName}."
            }
            repository.insertActivityLog(
                ActivityLogEntity(
                    session = session,
                    bulletinId = bulletin.bulletinId,
                    bulletinTitle = bulletin.title,
                    publicationDate = bulletin.publicationDate,
                    audioUrl = bulletin.audioUrl,
                    fileName = downloadResult.fileName,
                    filePath = downloadResult.filePath,
                    fileSizeBytes = downloadResult.fileSizeBytes,
                    downloadStatus = "Verified (${downloadResult.fileSizeBytes / 1024} KB)",
                    destinationSummary = "None",
                    textMessageStatus = "Not Sent",
                    audioSharingStatus = note,
                    overallStatus = ActivityStatus.DOWNLOADED
                )
            )
            repository.updateExecutionSummary(
                session = session,
                status = ActivityStatus.DOWNLOADED,
                timeMillis = System.currentTimeMillis(),
                bulletinTitle = bulletin.title,
                bulletinDate = bulletin.publicationDate,
                bulletinId = bulletin.bulletinId,
                filePath = downloadResult.filePath,
                fileSizeBytes = downloadResult.fileSizeBytes,
                errorDetails = null
            )
            return
        }

        if (whatsAppShareManager.getPreferredWhatsAppPackage() == null) {
            recordFailure(
                session = session,
                reason = NewsCastFailureReason.WHATSAPP_UNAVAILABLE,
                details = "WhatsApp is not installed on this device.",
                bulletinTitle = bulletin.title,
                audioUrl = bulletin.audioUrl,
                fileName = downloadResult.fileName,
                filePath = downloadResult.filePath,
                fileSizeBytes = downloadResult.fileSizeBytes,
                notificationsEnabled = settings.notificationsEnabled
            )
            return
        }

        val destinationsToShare = filterUnsharedDestinations(
            session = session,
            bulletinId = bulletin.bulletinId,
            destinations = sessionWithDests.destinations
        )
        if (destinationsToShare.isEmpty()) {
            repository.insertActivityLog(
                ActivityLogEntity(
                    session = session,
                    bulletinId = bulletin.bulletinId,
                    bulletinTitle = bulletin.title,
                    publicationDate = bulletin.publicationDate,
                    audioUrl = bulletin.audioUrl,
                    fileName = downloadResult.fileName,
                    filePath = downloadResult.filePath,
                    fileSizeBytes = downloadResult.fileSizeBytes,
                    downloadStatus = "Verified",
                    destinationSummary = sessionWithDests.destinations.joinToString { it.displayName },
                    textMessageStatus = "Duplicate Prevented",
                    audioSharingStatus = "Already shared to all selected destinations",
                    overallStatus = ActivityStatus.DUPLICATE_PREVENTED
                )
            )
            return
        }

        prepareShareAndNotify(
            session = session,
            bulletinId = bulletin.bulletinId,
            bulletinTitle = bulletin.title,
            publicationDate = bulletin.publicationDate,
            audioUrl = bulletin.audioUrl,
            fileName = downloadResult.fileName,
            filePath = downloadResult.filePath,
            fileSizeBytes = downloadResult.fileSizeBytes,
            messageText = schedule.customMessage,
            destinations = destinationsToShare,
            isTestRun = false,
            launchImmediately = false,
            notificationsEnabled = settings.notificationsEnabled,
            useAccessibilityAutoSend = settings.accessibilityAutoSendConsent
        )
    }

    suspend fun runManualDownload(session: NewsSession): Result<String> {
        if (_isBusy.value) return Result.failure(IllegalStateException("Another operation is in progress."))
        _isBusy.value = true
        return try {
            val settings = repository.getSettings()
            if (!connectivityChecker.isInternetAvailable()) {
                repository.insertActivityLog(
                    ActivityLogEntity(
                        session = session,
                        downloadStatus = "Skipped",
                        textMessageStatus = "Not Sent",
                        audioSharingStatus = "Not Sent",
                        overallStatus = ActivityStatus.SKIPPED_NO_INTERNET,
                        errorReason = NewsCastFailureReason.NO_INTERNET,
                        errorDetails = "No internet connection available for manual download."
                    )
                )
                return Result.failure(
                    NewsCastNetworkException(NewsCastFailureReason.NO_INTERNET, "No internet connection.")
                )
            }

            notificationHelper.notifyDownloadStarted(session, settings.notificationsEnabled)
            val bulletin = bulletinParser.fetchAndFindLatestBulletin(
                targetSession = session,
                allowSessionFallback = true
            )
            val result = downloadManager.downloadAndVerifyBulletin(
                bulletin = bulletin,
                targetSession = session,
                autoCleanupPrevious = settings.autoCleanupPreviousFiles,
                customStorageTreeUri = settings.customStorageTreeUri
            )
            repository.recordDownload(session, bulletin.bulletinId, bulletin.audioUrl, result.filePath)
            repository.insertActivityLog(
                ActivityLogEntity(
                    session = session,
                    bulletinId = bulletin.bulletinId,
                    bulletinTitle = bulletin.title,
                    publicationDate = bulletin.publicationDate,
                    audioUrl = bulletin.audioUrl,
                    fileName = result.fileName,
                    filePath = result.filePath,
                    fileSizeBytes = result.fileSizeBytes,
                    downloadStatus = "Verified (${result.fileSizeBytes / 1024} KB)",
                    destinationSummary = "Not shared yet",
                    textMessageStatus = "Pending",
                    audioSharingStatus = "Ready to share",
                    overallStatus = ActivityStatus.DOWNLOADED
                )
            )
            repository.updateExecutionSummary(
                session = session,
                status = ActivityStatus.DOWNLOADED,
                timeMillis = System.currentTimeMillis(),
                bulletinTitle = bulletin.title,
                bulletinDate = bulletin.publicationDate,
                bulletinId = bulletin.bulletinId,
                filePath = result.filePath,
                fileSizeBytes = result.fileSizeBytes,
                errorDetails = null
            )
            notificationHelper.notifyDownloadCompleted(
                session = session,
                fileName = result.fileName,
                fileSizeBytes = result.fileSizeBytes,
                enabled = settings.notificationsEnabled
            )
            Result.success("Downloaded ${result.fileName} (${result.fileSizeBytes / 1024} KB)")
        } catch (e: NewsCastNetworkException) {
            recordFailure(
                session = session,
                reason = e.reason,
                details = e.message ?: e.reason.userMessage,
                notificationsEnabled = repository.getSettings().notificationsEnabled
            )
            Result.failure(e)
        } finally {
            _isBusy.value = false
        }
    }

    suspend fun runManualShare(
        session: NewsSession,
        overrideFilePath: String? = null,
        overrideDestination: WhatsAppDestinationEntity? = null
    ): Result<String> {
        val settings = repository.getSettings()
        if (whatsAppShareManager.getPreferredWhatsAppPackage() == null) {
            return Result.failure(
                NewsCastNetworkException(
                    NewsCastFailureReason.WHATSAPP_UNAVAILABLE,
                    "WhatsApp is not installed on this device."
                )
            )
        }

        val sessionWithDests = repository.getSessionWithDestinations(session)
        val schedule = sessionWithDests.schedule
        val filePath = overrideFilePath
            ?: schedule.lastFilePath
            ?: downloadManager.getExistingSessionFile(session)?.absolutePath

        if (filePath.isNullOrBlank()) {
            return Result.failure(
                NewsCastNetworkException(
                    NewsCastFailureReason.LATEST_AUDIO_NOT_FOUND,
                    "No downloaded audio file found for ${session.displayName}. Tap Download Now first."
                )
            )
        }

        val destinations = when {
            overrideDestination != null -> listOf(overrideDestination)
            sessionWithDests.destinations.isNotEmpty() -> sessionWithDests.destinations
            else -> emptyList()
        }

        val destSummary = destinations.joinToString { it.displayName }.ifBlank { "WhatsApp Picker" }

        prepareShareAndNotify(
            session = session,
            bulletinId = schedule.lastBulletinId,
            bulletinTitle = schedule.lastBulletinTitle ?: "${session.displayName} Malayalam Bulletin",
            publicationDate = schedule.lastBulletinDate,
            audioUrl = null,
            fileName = filePath.substringAfterLast('/'),
            filePath = filePath,
            fileSizeBytes = java.io.File(filePath).length(),
            messageText = schedule.customMessage,
            destinations = destinations,
            isTestRun = false,
            launchImmediately = true,
            notificationsEnabled = settings.notificationsEnabled,
            useAccessibilityAutoSend = settings.accessibilityAutoSendConsent
        )

        return Result.success("WhatsApp opened for $destSummary. Confirm after sending both text and MP3.")
    }

    suspend fun runTestWorkflow(
        session: NewsSession,
        mode: TestMode,
        testDestination: WhatsAppDestinationEntity?
    ) {
        if (_isBusy.value) return
        _isBusy.value = true
        val settings = repository.getSettings()
        val sessionWithDests = repository.getSessionWithDestinations(session)
        val schedule = sessionWithDests.schedule

        try {
            // Step 1: Internet check
            _testProgress.value = TestStepProgress(
                stepIndex = 1,
                currentTitle = "Checking Internet Connectivity",
                detail = "Verifying active validated network connection..."
            )
            if (!connectivityChecker.isInternetAvailable()) {
                failTest(1, NewsCastFailureReason.NO_INTERNET, "No internet connection detected.")
                return
            }

            // Step 2: Website access
            _testProgress.value = TestStepProgress(
                stepIndex = 2,
                currentTitle = "Inspecting Akashvani NewsOnAIR",
                detail = "Connecting to ${NewsBulletinParser.SOURCE_URL}..."
            )

            // Step 3 & 4: Identify latest bulletin
            val bulletin = try {
                bulletinParser.fetchAndFindLatestBulletin(
                    targetSession = session,
                    allowSessionFallback = true
                )
            } catch (e: NewsCastNetworkException) {
                failTest(3, e.reason, e.message ?: e.reason.userMessage)
                return
            }

            _testProgress.value = TestStepProgress(
                stepIndex = 4,
                currentTitle = "Detected Latest Bulletin",
                detail = "${bulletin.title}\nDate: ${bulletin.publicationDate} • Session: ${bulletin.session.displayName}",
                detectedBulletin = bulletin
            )

            // Step 5 & 6: Download & validate
            _testProgress.value = TestStepProgress(
                stepIndex = 5,
                currentTitle = "Downloading & Validating Audio",
                detail = "Downloading ${bulletin.audioUrl}...",
                detectedBulletin = bulletin
            )

            val downloadResult = try {
                downloadManager.downloadAndVerifyBulletin(
                    bulletin = bulletin,
                    targetSession = session,
                    autoCleanupPrevious = settings.autoCleanupPreviousFiles,
                    customStorageTreeUri = settings.customStorageTreeUri
                )
            } catch (e: NewsCastNetworkException) {
                failTest(6, e.reason, e.message ?: e.reason.userMessage, bulletin)
                return
            }

            _testProgress.value = TestStepProgress(
                stepIndex = 7,
                currentTitle = "Audio Verified & Saved",
                detail = "${downloadResult.fileName} (${downloadResult.fileSizeBytes / 1024} KB) validated playable.",
                detectedBulletin = bulletin,
                downloadedFileName = downloadResult.fileName,
                downloadedFileSizeBytes = downloadResult.fileSizeBytes
            )

            // Step 8: Prepare Malayalam greeting
            val greeting = schedule.customMessage
            _testProgress.value = TestStepProgress(
                stepIndex = 8,
                currentTitle = "Malayalam Greeting Prepared",
                detail = "Greeting formatted with emojis and WhatsApp bold markers.",
                detectedBulletin = bulletin,
                downloadedFileName = downloadResult.fileName,
                downloadedFileSizeBytes = downloadResult.fileSizeBytes,
                preparedMessage = greeting
            )

            if (mode == TestMode.DOWNLOAD_ONLY) {
                repository.insertActivityLog(
                    ActivityLogEntity(
                        session = session,
                        isTestRun = true,
                        bulletinId = bulletin.bulletinId,
                        bulletinTitle = bulletin.title,
                        publicationDate = bulletin.publicationDate,
                        audioUrl = bulletin.audioUrl,
                        fileName = downloadResult.fileName,
                        filePath = downloadResult.filePath,
                        fileSizeBytes = downloadResult.fileSizeBytes,
                        downloadStatus = "Verified (${downloadResult.fileSizeBytes / 1024} KB)",
                        destinationSummary = "Test Download Only",
                        textMessageStatus = "Not Sent (Download Test)",
                        audioSharingStatus = "Not Sent (Download Test)",
                        overallStatus = ActivityStatus.DOWNLOADED
                    )
                )
                _testProgress.value = TestStepProgress(
                    stepIndex = 9,
                    currentTitle = "Test Download Passed",
                    detail = "Website parsed, audio downloaded & verified. Nothing sent to WhatsApp.",
                    isRunning = false,
                    isSuccess = true,
                    detectedBulletin = bulletin,
                    downloadedFileName = downloadResult.fileName,
                    downloadedFileSizeBytes = downloadResult.fileSizeBytes,
                    preparedMessage = greeting,
                    shareOutcomeNote = "Download-only test complete. File ready: ${downloadResult.fileName}."
                )
                return
            }

            // Step 9: Complete Workflow -> WhatsApp Check & Share
            if (whatsAppShareManager.getPreferredWhatsAppPackage() == null) {
                failTest(
                    9,
                    NewsCastFailureReason.WHATSAPP_UNAVAILABLE,
                    "WhatsApp is not installed on this device.",
                    bulletin
                )
                return
            }

            val targetDestinations = when {
                testDestination != null -> listOf(testDestination)
                sessionWithDests.destinations.isNotEmpty() -> sessionWithDests.destinations
                else -> emptyList()
            }

            val logId = prepareShareAndNotify(
                session = session,
                bulletinId = bulletin.bulletinId,
                bulletinTitle = bulletin.title,
                publicationDate = bulletin.publicationDate,
                audioUrl = bulletin.audioUrl,
                fileName = downloadResult.fileName,
                filePath = downloadResult.filePath,
                fileSizeBytes = downloadResult.fileSizeBytes,
                messageText = greeting,
                destinations = targetDestinations,
                isTestRun = true,
                launchImmediately = true,
                notificationsEnabled = settings.notificationsEnabled,
                useAccessibilityAutoSend = settings.accessibilityAutoSendConsent
            )

            val autoSendPossible = settings.accessibilityAutoSendConsent &&
                whatsAppShareManager.isAccessibilityAutoSendEnabled()
            val outcomeNote = if (autoSendPossible) {
                "WhatsApp opened with Accessibility helper armed (Log #$logId). Confirm if message sent."
            } else {
                "WhatsApp opened for Step 1 (Malayalam greeting). User interaction is required to tap Send in WhatsApp, then send MP3 (Step 2) and confirm."
            }

            _testProgress.value = TestStepProgress(
                stepIndex = 9,
                currentTitle = "Waiting for WhatsApp Confirmation",
                detail = outcomeNote,
                isRunning = false,
                isSuccess = true,
                detectedBulletin = bulletin,
                downloadedFileName = downloadResult.fileName,
                downloadedFileSizeBytes = downloadResult.fileSizeBytes,
                preparedMessage = greeting,
                shareOutcomeNote = outcomeNote
            )
        } finally {
            _isBusy.value = false
        }
    }

    private suspend fun prepareShareAndNotify(
        session: NewsSession,
        bulletinId: String?,
        bulletinTitle: String,
        publicationDate: String?,
        audioUrl: String?,
        fileName: String,
        filePath: String,
        fileSizeBytes: Long,
        messageText: String,
        destinations: List<WhatsAppDestinationEntity>,
        isTestRun: Boolean,
        launchImmediately: Boolean,
        notificationsEnabled: Boolean,
        useAccessibilityAutoSend: Boolean
    ): Long {
        val destSummary = destinations.joinToString { it.displayName }.ifBlank { "WhatsApp Picker" }

        val logId = repository.insertActivityLog(
            ActivityLogEntity(
                session = session,
                isTestRun = isTestRun,
                bulletinId = bulletinId,
                bulletinTitle = bulletinTitle,
                publicationDate = publicationDate,
                audioUrl = audioUrl,
                fileName = fileName,
                filePath = filePath,
                fileSizeBytes = fileSizeBytes,
                downloadStatus = "Verified (${fileSizeBytes / 1024} KB)",
                destinationSummary = destSummary,
                textMessageStatus = "Dispatched to WhatsApp (Awaiting user send)",
                audioSharingStatus = "Ready to attach MP3",
                overallStatus = ActivityStatus.WAITING_WHATSAPP_CONFIRMATION
            )
        )

        repository.updateExecutionSummary(
            session = session,
            status = ActivityStatus.WAITING_WHATSAPP_CONFIRMATION,
            timeMillis = System.currentTimeMillis(),
            bulletinTitle = bulletinTitle,
            bulletinDate = publicationDate,
            bulletinId = bulletinId,
            filePath = filePath,
            fileSizeBytes = fileSizeBytes,
            errorDetails = null
        )

        whatsAppShareManager.setActiveShareSession(
            ActiveShareStep(
                logId = logId,
                session = session,
                bulletinId = bulletinId,
                messageText = messageText,
                audioFilePath = filePath,
                destinations = destinations
            )
        )

        notificationHelper.notifySharingInitiated(session, destSummary, notificationsEnabled)
        notificationHelper.notifyWhatsAppInteractionRequired(
            logId = logId,
            session = session,
            destinationSummary = destSummary,
            enabled = notificationsEnabled
        )

        if (launchImmediately) {
            val firstDest = destinations.firstOrNull()
            val textIntent = whatsAppShareManager.buildTextShareIntent(
                destination = firstDest,
                message = messageText,
                useAccessibilityAutoSend = useAccessibilityAutoSend
            )
            whatsAppShareManager.launchIntentSafely(textIntent)
        }

        return logId
    }

    private suspend fun filterUnsharedDestinations(
        session: NewsSession,
        bulletinId: String,
        destinations: List<WhatsAppDestinationEntity>
    ): List<WhatsAppDestinationEntity> {
        return destinations.filter { dest ->
            !repository.isBulletinAlreadyShared(session, bulletinId, dest.id)
        }
    }

    private suspend fun recordFailure(
        session: NewsSession,
        reason: NewsCastFailureReason,
        details: String,
        bulletinTitle: String? = null,
        audioUrl: String? = null,
        fileName: String? = null,
        filePath: String? = null,
        fileSizeBytes: Long? = null,
        notificationsEnabled: Boolean
    ) {
        repository.insertActivityLog(
            ActivityLogEntity(
                session = session,
                bulletinTitle = bulletinTitle,
                audioUrl = audioUrl,
                fileName = fileName,
                filePath = filePath,
                fileSizeBytes = fileSizeBytes,
                downloadStatus = if (filePath != null) "Verified" else "Failed",
                textMessageStatus = "Not Sent",
                audioSharingStatus = "Not Sent",
                overallStatus = ActivityStatus.FAILED,
                errorReason = reason,
                errorDetails = details
            )
        )
        repository.updateExecutionSummary(
            session = session,
            status = ActivityStatus.FAILED,
            timeMillis = System.currentTimeMillis(),
            bulletinTitle = bulletinTitle,
            filePath = filePath,
            fileSizeBytes = fileSizeBytes,
            errorDetails = "${reason.userMessage}: $details"
        )
        notificationHelper.notifyDownloadFailed(
            session = session,
            reason = "${reason.userMessage}: $details",
            enabled = notificationsEnabled
        )
    }

    private fun failTest(
        stepIndex: Int,
        reason: NewsCastFailureReason,
        detail: String,
        bulletin: com.example.data.model.ParsedBulletin? = null
    ) {
        _testProgress.value = TestStepProgress(
            stepIndex = stepIndex,
            currentTitle = reason.userMessage,
            detail = detail,
            isRunning = false,
            isSuccess = false,
            failureReason = reason,
            detectedBulletin = bulletin
        )
    }
}
