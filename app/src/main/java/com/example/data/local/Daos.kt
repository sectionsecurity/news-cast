package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.ActivityStatus
import com.example.data.model.NewsSession
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {
    @Transaction
    @Query("SELECT * FROM session_schedules")
    fun observeSessionsWithDestinations(): Flow<List<SessionWithDestinations>>

    @Transaction
    @Query("SELECT * FROM session_schedules")
    suspend fun getSessionsWithDestinationsOnce(): List<SessionWithDestinations>

    @Transaction
    @Query("SELECT * FROM session_schedules WHERE session = :session")
    suspend fun getSessionWithDestinations(session: NewsSession): SessionWithDestinations?

    @Query("SELECT * FROM session_schedules WHERE session = :session")
    suspend fun getSchedule(session: NewsSession): SessionScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(schedule: SessionScheduleEntity)

    @Update
    suspend fun updateSchedule(schedule: SessionScheduleEntity)

    @Query(
        """
        UPDATE session_schedules 
        SET lastExecutionStatus = :status,
            lastExecutionTimeMillis = :timeMillis,
            lastBulletinTitle = COALESCE(:bulletinTitle, lastBulletinTitle),
            lastBulletinDate = COALESCE(:bulletinDate, lastBulletinDate),
            lastBulletinId = COALESCE(:bulletinId, lastBulletinId),
            lastFilePath = COALESCE(:filePath, lastFilePath),
            lastFileSizeBytes = COALESCE(:fileSizeBytes, lastFileSizeBytes),
            lastErrorDetails = :errorDetails
        WHERE session = :session
        """
    )
    suspend fun updateExecutionSummary(
        session: NewsSession,
        status: ActivityStatus,
        timeMillis: Long,
        bulletinTitle: String?,
        bulletinDate: String?,
        bulletinId: String?,
        filePath: String?,
        fileSizeBytes: Long?,
        errorDetails: String?
    )

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addSessionDestination(crossRef: SessionDestinationCrossRef)

    @Delete
    suspend fun removeSessionDestination(crossRef: SessionDestinationCrossRef)

    @Query("DELETE FROM session_destination_cross_ref WHERE session = :session")
    suspend fun clearDestinationsForSession(session: NewsSession)
}

@Dao
interface DestinationDao {
    @Query("SELECT * FROM whatsapp_destinations ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<WhatsAppDestinationEntity>>

    @Query("SELECT * FROM whatsapp_destinations ORDER BY createdAtMillis DESC")
    suspend fun getAllOnce(): List<WhatsAppDestinationEntity>

    @Query("SELECT * FROM whatsapp_destinations WHERE id = :id")
    suspend fun getById(id: Long): WhatsAppDestinationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(destination: WhatsAppDestinationEntity): Long

    @Update
    suspend fun update(destination: WhatsAppDestinationEntity)

    @Delete
    suspend fun delete(destination: WhatsAppDestinationEntity)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun getSettingsOnce(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(settings: AppSettingsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettingsEntity)
}

@Dao
interface ActivityLogDao {
    @Query("SELECT * FROM activity_logs ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_logs WHERE overallStatus = :status ORDER BY timestampMillis DESC")
    fun observeByStatus(status: ActivityStatus): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_logs WHERE overallStatus = 'WAITING_WHATSAPP_CONFIRMATION' ORDER BY timestampMillis DESC LIMIT 1")
    fun observeLatestPendingConfirmation(): Flow<ActivityLogEntity?>

    @Query("SELECT * FROM activity_logs WHERE id = :id")
    suspend fun getById(id: Long): ActivityLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ActivityLogEntity): Long

    @Update
    suspend fun update(log: ActivityLogEntity)

    @Query("DELETE FROM activity_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM activity_logs")
    suspend fun clearAll()
}

@Dao
interface DispatchRecordDao {
    @Query("SELECT * FROM bulletin_dispatch_records WHERE uniqueKey = :uniqueKey")
    suspend fun getRecord(uniqueKey: String): BulletinDispatchRecordEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM bulletin_dispatch_records WHERE session = :session AND bulletinId = :bulletinId AND downloadedAtMillis IS NOT NULL)")
    suspend fun isBulletinDownloaded(session: NewsSession, bulletinId: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM bulletin_dispatch_records WHERE session = :session AND bulletinId = :bulletinId AND destinationId = :destinationId AND confirmedCompleted = 1)")
    suspend fun isBulletinSharedToDestination(
        session: NewsSession,
        bulletinId: String,
        destinationId: Long
    ): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: BulletinDispatchRecordEntity)

    @Query("DELETE FROM bulletin_dispatch_records WHERE bulletinId = :bulletinId")
    suspend fun deleteByBulletinId(bulletinId: String)

    @Query("DELETE FROM bulletin_dispatch_records")
    suspend fun clearAll()
}
