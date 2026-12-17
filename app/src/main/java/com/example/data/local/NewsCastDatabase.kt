package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        SessionScheduleEntity::class,
        WhatsAppDestinationEntity::class,
        SessionDestinationCrossRef::class,
        AppSettingsEntity::class,
        ActivityLogEntity::class,
        BulletinDispatchRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class NewsCastDatabase : RoomDatabase() {
    abstract fun scheduleDao(): ScheduleDao
    abstract fun destinationDao(): DestinationDao
    abstract fun settingsDao(): SettingsDao
    abstract fun activityLogDao(): ActivityLogDao
    abstract fun dispatchRecordDao(): DispatchRecordDao

    companion object {
        @Volatile
        private var INSTANCE: NewsCastDatabase? = null

        fun getInstance(context: Context): NewsCastDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NewsCastDatabase::class.java,
                    "newscast.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
