package com.example.scheduler

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.NewsCastApplication
import com.example.data.model.NewsSession
import com.example.notifications.NotificationHelper

class NewsCastWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_SESSION = "key_session"
        const val KEY_SCHEDULED_MILLIS = "key_scheduled_millis"
        const val KEY_ATTEMPT = "key_attempt"
    }

    override suspend fun doWork(): Result {
        val sessionName = inputData.getString(KEY_SESSION) ?: return Result.failure()
        val session = runCatching { NewsSession.valueOf(sessionName) }.getOrNull()
            ?: return Result.failure()
        val scheduledMillis = inputData.getLong(KEY_SCHEDULED_MILLIS, System.currentTimeMillis())
        val attempt = inputData.getInt(KEY_ATTEMPT, 0)

        val app = applicationContext as? NewsCastApplication ?: return Result.failure()
        val container = app.container

        runCatching {
            setForeground(createForegroundInfo(container.notificationHelper, session))
        }

        container.orchestrator.runScheduledSession(
            session = session,
            scheduledEpochMillis = scheduledMillis,
            attempt = attempt
        )
        return Result.success()
    }

    private fun createForegroundInfo(
        notificationHelper: NotificationHelper,
        session: NewsSession
    ): ForegroundInfo {
        val notification = notificationHelper.buildWorkerForegroundNotification(session)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NotificationHelper.FOREGROUND_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(
                NotificationHelper.FOREGROUND_NOTIFICATION_ID,
                notification
            )
        }
    }
}
