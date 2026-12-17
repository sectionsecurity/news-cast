package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.ActivityLogEntity
import com.example.data.local.AppSettingsEntity
import com.example.data.local.BulletinDispatchRecordEntity
import com.example.data.local.NewsCastDatabase
import com.example.data.local.SessionDestinationCrossRef
import com.example.data.local.SessionScheduleEntity
import com.example.data.local.SessionWithDestinations
import com.example.data.local.WhatsAppDestinationEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.NewsSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class NewsCastRepository(private val db: NewsCastDatabase) {
    private val scheduleDao = db.scheduleDao()
    private val destinationDao = db.destinationDao()
    private val settingsDao = db.settingsDao()
    private val activityLogDao = db.activityLogDao()
    private val dispatchRecordDao = db.dispatchRecordDao()

    val sessionsWithDestinations: Flow<List<SessionWithDestinations>> =
        scheduleDao.observeSessionsWithDestinations().map { list ->
            list.sortedBy { it.schedule.session.ordinal }
        }

    val allDestinations: Flow<List<WhatsAppDestinationEntity>> = destinationDao.observeAll()

    val settings: Flow<AppSettingsEntity> =
        settingsDao.observeSettings().map { it ?: AppSettingsEntity() }

    val activityLogs: Flow<List<ActivityLogEntity>> = activityLogDao.observeAll()

    val latestPendingConfirmation: Flow<ActivityLogEntity?> =
        activityLogDao.observeLatestPendingConfirmation()

    suspend fun ensureDefaultsInitialized() {
        db.withTransaction {
            settingsDao.insertIfMissing(AppSettingsEntity())
            NewsSession.entries.forEach { session ->
                scheduleDao.insertIfMissing(
                    SessionScheduleEntity(
                        session = session,
                        hour = session.defaultHour,
                        minute = session.defaultMinute,
                        enabled = true,
                        autoShareEnabled = true,
                        customMessage = session.defaultMessage
                    )
                )
            }
        }
    }

    suspend fun getSettings(): AppSettingsEntity {
        ensureDefaultsInitialized()
        return settingsDao.getSettingsOnce() ?: AppSettingsEntity()
    }

    suspend fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity) {
        val current = getSettings()
        settingsDao.upsert(transform(current))
    }

    suspend fun getSessionsWithDestinations(): List<SessionWithDestinations> {
        ensureDefaultsInitialized()
        return scheduleDao.getSessionsWithDestinationsOnce()
            .sortedBy { it.schedule.session.ordinal }
    }

    suspend fun getSessionWithDestinations(session: NewsSession): SessionWithDestinations {
        ensureDefaultsInitialized()
        return scheduleDao.getSessionWithDestinations(session)
            ?: SessionWithDestinations(
                schedule = SessionScheduleEntity(
                    session = session,
                    hour = session.defaultHour,
                    minute = session.defaultMinute
                ),
                destinations = emptyList()
            )
    }

    suspend fun updateScheduleTime(session: NewsSession, hour: Int, minute: Int) {
        val current = scheduleDao.getSchedule(session) ?: return
        scheduleDao.updateSchedule(current.copy(hour = hour, minute = minute))
    }

    suspend fun setSessionEnabled(session: NewsSession, enabled: Boolean) {
        val current = scheduleDao.getSchedule(session) ?: return
        scheduleDao.updateSchedule(current.copy(enabled = enabled))
    }

    suspend fun setSessionAutoShare(session: NewsSession, enabled: Boolean) {
        val current = scheduleDao.getSchedule(session) ?: return
        scheduleDao.updateSchedule(current.copy(autoShareEnabled = enabled))
    }

    suspend fun updateSessionMessage(session: NewsSession, message: String) {
        val current = scheduleDao.getSchedule(session) ?: return
        scheduleDao.updateSchedule(current.copy(customMessage = message))
    }

    suspend fun restoreDefaultMessages() {
        db.withTransaction {
            NewsSession.entries.forEach { session ->
                val current = scheduleDao.getSchedule(session)
                if (current != null) {
                    scheduleDao.updateSchedule(current.copy(customMessage = session.defaultMessage))
                }
            }
        }
    }

    suspend fun updateExecutionSummary(
        session: NewsSession,
        status: ActivityStatus,
        timeMillis: Long,
        bulletinTitle: String? = null,
        bulletinDate: String? = null,
        bulletinId: String? = null,
        filePath: String? = null,
        fileSizeBytes: Long? = null,
        errorDetails: String? = null
    ) {
        scheduleDao.updateExecutionSummary(
            session = session,
            status = status,
            timeMillis = timeMillis,
            bulletinTitle = bulletinTitle,
            bulletinDate = bulletinDate,
            bulletinId = bulletinId,
            filePath = filePath,
            fileSizeBytes = fileSizeBytes,
            errorDetails = errorDetails
        )
    }

    suspend fun addDestination(destination: WhatsAppDestinationEntity): Long {
        return destinationDao.insert(destination)
    }

    suspend fun deleteDestination(destination: WhatsAppDestinationEntity) {
        destinationDao.delete(destination)
    }

    suspend fun getAllDestinationsOnce(): List<WhatsAppDestinationEntity> =
        destinationDao.getAllOnce()

    suspend fun getDestinationById(id: Long): WhatsAppDestinationEntity? =
        destinationDao.getById(id)

    suspend fun setDestinationAssigned(
        session: NewsSession,
        destinationId: Long,
        assigned: Boolean
    ) {
        if (assigned) {
            scheduleDao.addSessionDestination(SessionDestinationCrossRef(session, destinationId))
        } else {
            scheduleDao.removeSessionDestination(SessionDestinationCrossRef(session, destinationId))
        }
    }

    suspend fun insertActivityLog(log: ActivityLogEntity): Long = activityLogDao.insert(log)

    suspend fun updateActivityLog(log: ActivityLogEntity) = activityLogDao.update(log)

    suspend fun getActivityLogById(id: Long): ActivityLogEntity? = activityLogDao.getById(id)

    suspend fun deleteActivityLog(id: Long) = activityLogDao.deleteById(id)

    suspend fun clearActivityHistory() = activityLogDao.clearAll()

    suspend fun isBulletinAlreadyDownloaded(session: NewsSession, bulletinId: String): Boolean {
        return dispatchRecordDao.isBulletinDownloaded(session, bulletinId)
    }

    suspend fun isBulletinAlreadyShared(
        session: NewsSession,
        bulletinId: String,
        destinationId: Long
    ): Boolean {
        return dispatchRecordDao.isBulletinSharedToDestination(session, bulletinId, destinationId)
    }

    suspend fun recordDownload(
        session: NewsSession,
        bulletinId: String,
        audioUrl: String,
        filePath: String
    ) {
        val key = "$session|$bulletinId|-1"
        dispatchRecordDao.upsert(
            BulletinDispatchRecordEntity(
                uniqueKey = key,
                session = session,
                bulletinId = bulletinId,
                destinationId = -1L,
                audioUrl = audioUrl,
                filePath = filePath,
                downloadedAtMillis = System.currentTimeMillis(),
                confirmedCompleted = false
            )
        )
    }

    suspend fun recordShareAttempt(
        session: NewsSession,
        bulletinId: String,
        destinationId: Long,
        audioUrl: String,
        filePath: String?,
        confirmedCompleted: Boolean
    ) {
        val key = "$session|$bulletinId|$destinationId"
        dispatchRecordDao.upsert(
            BulletinDispatchRecordEntity(
                uniqueKey = key,
                session = session,
                bulletinId = bulletinId,
                destinationId = destinationId,
                audioUrl = audioUrl,
                filePath = filePath,
                downloadedAtMillis = System.currentTimeMillis(),
                sharedAtMillis = if (confirmedCompleted) System.currentTimeMillis() else null,
                confirmedCompleted = confirmedCompleted
            )
        )
    }

    suspend fun confirmLogAndDispatchesCompleted(logId: Long) {
        db.withTransaction {
            val log = activityLogDao.getById(logId) ?: return@withTransaction
            activityLogDao.update(
                log.copy(
                    overallStatus = ActivityStatus.COMPLETED,
                    textMessageStatus = "Sent (Confirmed)",
                    audioSharingStatus = "Sent (Confirmed)"
                )
            )
            scheduleDao.updateExecutionSummary(
                session = log.session,
                status = ActivityStatus.COMPLETED,
                timeMillis = System.currentTimeMillis(),
                bulletinTitle = log.bulletinTitle,
                bulletinDate = log.publicationDate,
                bulletinId = log.bulletinId,
                filePath = log.filePath,
                fileSizeBytes = log.fileSizeBytes,
                errorDetails = null
            )
            val bulletinId = log.bulletinId
            if (!bulletinId.isNullOrBlank()) {
                val destinations = getSessionWithDestinations(log.session).destinations
                destinations.forEach { dest ->
                    recordShareAttempt(
                        session = log.session,
                        bulletinId = bulletinId,
                        destinationId = dest.id,
                        audioUrl = log.audioUrl.orEmpty(),
                        filePath = log.filePath,
                        confirmedCompleted = true
                    )
                }
            }
        }
    }
}
