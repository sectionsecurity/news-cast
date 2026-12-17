package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.data.model.ActivityStatus
import com.example.data.model.DestinationType
import com.example.data.model.MissedSessionBehavior
import com.example.data.model.NewsCastFailureReason
import com.example.data.model.NewsSession

@Entity(tableName = "session_schedules")
data class SessionScheduleEntity(
    @PrimaryKey val session: NewsSession,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val autoShareEnabled: Boolean = true,
    val customMessage: String = session.defaultMessage,
    val lastExecutionStatus: ActivityStatus? = null,
    val lastExecutionTimeMillis: Long? = null,
    val lastBulletinTitle: String? = null,
    val lastBulletinDate: String? = null,
    val lastBulletinId: String? = null,
    val lastFilePath: String? = null,
    val lastFileSizeBytes: Long? = null,
    val lastErrorDetails: String? = null
)

@Entity(tableName = "whatsapp_destinations")
data class WhatsAppDestinationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val type: DestinationType,
    val phoneNumber: String? = null,
    val groupInviteLink: String? = null,
    val whatsAppPackage: String = "com.whatsapp",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "session_destination_cross_ref",
    primaryKeys = ["session", "destinationId"],
    foreignKeys = [
        ForeignKey(
            entity = SessionScheduleEntity::class,
            parentColumns = ["session"],
            childColumns = ["session"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WhatsAppDestinationEntity::class,
            parentColumns = ["id"],
            childColumns = ["destinationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("destinationId")]
)
data class SessionDestinationCrossRef(
    val session: NewsSession,
    val destinationId: Long
)

data class SessionWithDestinations(
    @Embedded val schedule: SessionScheduleEntity,
    @Relation(
        parentColumn = "session",
        entityColumn = "id",
        associateBy = Junction(
            value = SessionDestinationCrossRef::class,
            parentColumn = "session",
            entityColumn = "destinationId"
        )
    )
    val destinations: List<WhatsAppDestinationEntity>
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val automationEnabled: Boolean = true,
    val autoShareGlobalEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val manualConfirmBeforeShare: Boolean = false,
    val autoCleanupPreviousFiles: Boolean = true,
    val downloadOnlyLatest: Boolean = true,
    val retryWindowMinutes: Int = 20,
    val maxRetryAttempts: Int = 3,
    val missedSessionBehavior: MissedSessionBehavior = MissedSessionBehavior.SKIP_AFTER_WINDOW,
    val customStorageTreeUri: String? = null,
    val accessibilityAutoSendConsent: Boolean = false
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long = System.currentTimeMillis(),
    val session: NewsSession,
    val isTestRun: Boolean = false,
    val bulletinId: String? = null,
    val bulletinTitle: String? = null,
    val publicationDate: String? = null,
    val audioUrl: String? = null,
    val fileName: String? = null,
    val filePath: String? = null,
    val fileSizeBytes: Long? = null,
    val downloadStatus: String,
    val destinationSummary: String? = null,
    val textMessageStatus: String,
    val audioSharingStatus: String,
    val overallStatus: ActivityStatus,
    val errorReason: NewsCastFailureReason? = null,
    val errorDetails: String? = null
)

@Entity(
    tableName = "bulletin_dispatch_records",
    indices = [Index("bulletinId"), Index("session")]
)
data class BulletinDispatchRecordEntity(
    @PrimaryKey val uniqueKey: String, // "$session|$bulletinId|$destinationId" (destinationId = -1 for download)
    val session: NewsSession,
    val bulletinId: String,
    val destinationId: Long,
    val audioUrl: String,
    val filePath: String? = null,
    val downloadedAtMillis: Long? = null,
    val sharedAtMillis: Long? = null,
    val confirmedCompleted: Boolean = false
)
