package com.example.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.SessionScheduleEntity
import com.example.data.model.NewsSession
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

data class NextScheduledInfo(
    val session: NewsSession,
    val triggerTime: ZonedDateTime
)

class ScheduleManager(private val context: Context) {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun rescheduleAll(schedules: List<SessionScheduleEntity>, automationEnabled: Boolean) {
        NewsSession.entries.forEach { cancelSessionAlarm(it) }
        if (!automationEnabled) return

        schedules.filter { it.enabled }.forEach { schedule ->
            scheduleDailyAlarm(schedule)
        }
    }

    fun scheduleDailyAlarm(schedule: SessionScheduleEntity) {
        val nextTrigger = computeNextTrigger(schedule.hour, schedule.minute)
        val triggerMillis = nextTrigger.toInstant().toEpochMilli()

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_SCHEDULED_NEWS
            putExtra(AlarmReceiver.EXTRA_SESSION, schedule.session.name)
            putExtra(AlarmReceiver.EXTRA_SCHEDULED_MILLIS, triggerMillis)
            putExtra(AlarmReceiver.EXTRA_ATTEMPT, 0)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(schedule.session),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                pendingIntent
            )
        }
    }

    fun cancelSessionAlarm(session: NewsSession) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_SCHEDULED_NEWS
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(session),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun scheduleShortWindowRetry(
        session: NewsSession,
        scheduledEpochMillis: Long,
        nextAttempt: Int,
        maxAttempts: Int,
        retryWindowMinutes: Int
    ): Boolean {
        if (nextAttempt >= maxAttempts) return false

        val deadlineMillis = scheduledEpochMillis + retryWindowMinutes * 60_000L
        val delayMinutes = (nextAttempt * 4L).coerceIn(2L, 8L)
        val targetMillis = System.currentTimeMillis() + delayMinutes * 60_000L
        if (targetMillis > deadlineMillis) return false

        val inputData = Data.Builder()
            .putString(NewsCastWorker.KEY_SESSION, session.name)
            .putLong(NewsCastWorker.KEY_SCHEDULED_MILLIS, scheduledEpochMillis)
            .putInt(NewsCastWorker.KEY_ATTEMPT, nextAttempt)
            .build()

        val request = OneTimeWorkRequestBuilder<NewsCastWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setInputData(inputData)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 2, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "newscast_retry_${session.name}",
            ExistingWorkPolicy.REPLACE,
            request
        )
        return true
    }

    fun enqueueImmediateScheduledWork(
        session: NewsSession,
        scheduledEpochMillis: Long,
        attempt: Int
    ) {
        val inputData = Data.Builder()
            .putString(NewsCastWorker.KEY_SESSION, session.name)
            .putLong(NewsCastWorker.KEY_SCHEDULED_MILLIS, scheduledEpochMillis)
            .putInt(NewsCastWorker.KEY_ATTEMPT, attempt)
            .build()

        val request = OneTimeWorkRequestBuilder<NewsCastWorker>()
            .setInputData(inputData)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "newscast_run_${session.name}",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun computeNextTrigger(hour: Int, minute: Int, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
        var candidate = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!candidate.isAfter(now)) {
            candidate = candidate.plusDays(1)
        }
        return candidate
    }

    fun getNextScheduledBulletin(
        schedules: List<SessionScheduleEntity>,
        automationEnabled: Boolean,
        now: ZonedDateTime = ZonedDateTime.now()
    ): NextScheduledInfo? {
        if (!automationEnabled) return null
        return schedules
            .filter { it.enabled }
            .map { schedule ->
                NextScheduledInfo(
                    session = schedule.session,
                    triggerTime = computeNextTrigger(schedule.hour, schedule.minute, now)
                )
            }
            .minByOrNull { Duration.between(now, it.triggerTime).toMillis() }
    }

    private fun requestCodeFor(session: NewsSession): Int = 1001 + session.ordinal
}
