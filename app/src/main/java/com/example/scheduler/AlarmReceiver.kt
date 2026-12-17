package com.example.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.NewsCastApplication
import com.example.data.model.NewsSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SCHEDULED_NEWS = "com.example.action.SCHEDULED_NEWS"
        const val EXTRA_SESSION = "extra_session"
        const val EXTRA_SCHEDULED_MILLIS = "extra_scheduled_millis"
        const val EXTRA_ATTEMPT = "extra_attempt"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SCHEDULED_NEWS) return
        val sessionName = intent.getStringExtra(EXTRA_SESSION) ?: return
        val session = runCatching { NewsSession.valueOf(sessionName) }.getOrNull() ?: return
        val scheduledMillis = intent.getLongExtra(EXTRA_SCHEDULED_MILLIS, System.currentTimeMillis())
        val attempt = intent.getIntExtra(EXTRA_ATTEMPT, 0)

        val app = context.applicationContext as? NewsCastApplication ?: return
        val container = app.container
        val pendingResult: PendingResult? = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Immediately schedule tomorrow's occurrence so daily cycle never breaks
                val settings = container.repository.getSettings()
                val schedule = container.repository.getSessionWithDestinations(session).schedule
                if (settings.automationEnabled && schedule.enabled) {
                    container.scheduleManager.scheduleDailyAlarm(schedule)
                }

                // Run actual download & sharing in foreground-backed WorkManager
                container.scheduleManager.enqueueImmediateScheduledWork(
                    session = session,
                    scheduledEpochMillis = scheduledMillis,
                    attempt = attempt
                )
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
