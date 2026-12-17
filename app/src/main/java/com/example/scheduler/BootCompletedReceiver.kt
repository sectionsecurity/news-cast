package com.example.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.NewsCastApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val supportedActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )
        if (action !in supportedActions) return

        val app = context.applicationContext as? NewsCastApplication ?: return
        val container = app.container
        val pendingResult: PendingResult? = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = container.repository.getSettings()
                val schedules = container.repository.getSessionsWithDestinations().map { it.schedule }
                container.scheduleManager.rescheduleAll(
                    schedules = schedules,
                    automationEnabled = settings.automationEnabled
                )
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
