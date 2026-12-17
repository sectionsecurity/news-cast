package com.example.data.local

import androidx.room.TypeConverter
import com.example.data.model.ActivityStatus
import com.example.data.model.DestinationType
import com.example.data.model.MissedSessionBehavior
import com.example.data.model.NewsCastFailureReason
import com.example.data.model.NewsSession

class Converters {
    @TypeConverter
    fun fromNewsSession(value: NewsSession): String = value.name

    @TypeConverter
    fun toNewsSession(value: String): NewsSession = NewsSession.valueOf(value)

    @TypeConverter
    fun fromActivityStatus(value: ActivityStatus): String = value.name

    @TypeConverter
    fun toActivityStatus(value: String): ActivityStatus = ActivityStatus.valueOf(value)

    @TypeConverter
    fun fromFailureReason(value: NewsCastFailureReason?): String? = value?.name

    @TypeConverter
    fun toFailureReason(value: String?): NewsCastFailureReason? =
        value?.let { NewsCastFailureReason.valueOf(it) }

    @TypeConverter
    fun fromDestinationType(value: DestinationType): String = value.name

    @TypeConverter
    fun toDestinationType(value: String): DestinationType = DestinationType.valueOf(value)

    @TypeConverter
    fun fromMissedBehavior(value: MissedSessionBehavior): String = value.name

    @TypeConverter
    fun toMissedBehavior(value: String): MissedSessionBehavior =
        MissedSessionBehavior.valueOf(value)
}
