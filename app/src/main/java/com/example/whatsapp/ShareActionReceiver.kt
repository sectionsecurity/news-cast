package com.example.whatsapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.NewsCastApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ShareActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SEND_TEXT = "com.example.action.SEND_WHATSAPP_TEXT"
        const val ACTION_SEND_AUDIO = "com.example.action.SEND_WHATSAPP_AUDIO"
        const val ACTION_CONFIRM_SENT = "com.example.action.CONFIRM_WHATSAPP_SENT"
        const val EXTRA_LOG_ID = "extra_log_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val logId = intent.getLongExtra(EXTRA_LOG_ID, -1L)
        if (logId <= 0L) return

        val app = context.applicationContext as? NewsCastApplication ?: return
        val container = app.container
        val pendingResult: PendingResult? = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val log = container.repository.getActivityLogById(logId) ?: return@launch
                val sessionWithDests = container.repository.getSessionWithDestinations(log.session)
                val dest = sessionWithDests.destinations.firstOrNull()
                val settings = container.repository.getSettings()
                val message = sessionWithDests.schedule.customMessage

                when (intent.action) {
                    ACTION_SEND_TEXT -> {
                        val sendIntent = container.whatsAppShareManager.buildTextShareIntent(
                            destination = dest,
                            message = message,
                            useAccessibilityAutoSend = settings.accessibilityAutoSendConsent
                        )
                        container.whatsAppShareManager.launchIntentSafely(sendIntent)
                    }
                    ACTION_SEND_AUDIO -> {
                        val path = log.filePath ?: return@launch
                        val audioIntent = container.whatsAppShareManager.buildAudioShareIntent(
                            destination = dest,
                            audioFilePath = path,
                            captionText = message,
                            useAccessibilityAutoSend = settings.accessibilityAutoSendConsent
                        )
                        container.whatsAppShareManager.launchIntentSafely(audioIntent)
                    }
                    ACTION_CONFIRM_SENT -> {
                        container.repository.confirmLogAndDispatchesCompleted(logId)
                        container.whatsAppShareManager.clearActiveShareSession()
                        container.notificationHelper.cancelShareNotification(log.session)
                        container.notificationHelper.notifySharingCompletedConfirmed(
                            session = log.session,
                            destinationSummary = log.destinationSummary ?: "Selected destination",
                            enabled = settings.notificationsEnabled
                        )
                    }
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
