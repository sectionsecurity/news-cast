package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.NewsSession
import com.example.whatsapp.ShareActionReceiver

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_DOWNLOADS = "newscast_downloads"
        const val CHANNEL_SHARING = "newscast_sharing"
        const val CHANNEL_WORKER = "newscast_worker"

        const val FOREGROUND_NOTIFICATION_ID = 4001
        private const val BASE_SESSION_NOTIF_ID = 4100
    }

    fun ensureChannelsCreated() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val downloads = NotificationChannel(
            CHANNEL_DOWNLOADS,
            "Bulletin Downloads",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Status updates for Akashvani Malayalam news downloads"
        }

        val sharing = NotificationChannel(
            CHANNEL_SHARING,
            "WhatsApp Sharing Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when WhatsApp interaction or confirmation is needed"
        }

        val worker = NotificationChannel(
            CHANNEL_WORKER,
            "Background Sync Service",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent indicator while downloading scheduled news bulletins"
        }

        manager.createNotificationChannels(listOf(downloads, sharing, worker))
    }

    fun buildWorkerForegroundNotification(session: NewsSession): Notification {
        ensureChannelsCreated()
        return NotificationCompat.Builder(context, CHANNEL_WORKER)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("News Cast • ${session.displayName} Bulletin")
            .setContentText("Checking Akashvani Thiruvananthapuram audio bulletin...")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun notifyDownloadStarted(session: NewsSession, enabled: Boolean) {
        if (!enabled) return
        postNotification(
            id = BASE_SESSION_NOTIF_ID + session.ordinal,
            channel = CHANNEL_DOWNLOADS,
            title = "${session.displayName} Download Started",
            text = "Inspecting Akashvani Malayalam bulletin feed...",
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifyDownloadCompleted(
        session: NewsSession,
        fileName: String,
        fileSizeBytes: Long,
        enabled: Boolean
    ) {
        if (!enabled) return
        val kb = (fileSizeBytes / 1024L).coerceAtLeast(1L)
        postNotification(
            id = BASE_SESSION_NOTIF_ID + session.ordinal,
            channel = CHANNEL_DOWNLOADS,
            title = "${session.displayName} Bulletin Ready",
            text = "Downloaded $fileName ($kb KB) and verified playability.",
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifySharingInitiated(
        session: NewsSession,
        destinationSummary: String,
        enabled: Boolean
    ) {
        if (!enabled) return
        postNotification(
            id = BASE_SESSION_NOTIF_ID + 10 + session.ordinal,
            channel = CHANNEL_SHARING,
            title = "Sharing ${session.displayName} News",
            text = "Preparing Malayalam greeting & MP3 for $destinationSummary",
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifySharingCompletedConfirmed(
        session: NewsSession,
        destinationSummary: String,
        enabled: Boolean
    ) {
        if (!enabled) return
        postNotification(
            id = BASE_SESSION_NOTIF_ID + 10 + session.ordinal,
            channel = CHANNEL_SHARING,
            title = "${session.displayName} News Shared",
            text = "Confirmed sent to $destinationSummary",
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifyTaskSkipped(session: NewsSession, reason: String, enabled: Boolean) {
        if (!enabled) return
        postNotification(
            id = BASE_SESSION_NOTIF_ID + 20 + session.ordinal,
            channel = CHANNEL_DOWNLOADS,
            title = "${session.displayName} Bulletin Skipped",
            text = reason,
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifyDownloadFailed(session: NewsSession, reason: String, enabled: Boolean) {
        if (!enabled) return
        postNotification(
            id = BASE_SESSION_NOTIF_ID + 20 + session.ordinal,
            channel = CHANNEL_DOWNLOADS,
            title = "${session.displayName} Bulletin Failed",
            text = reason,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyWhatsAppInteractionRequired(
        logId: Long,
        session: NewsSession,
        destinationSummary: String,
        enabled: Boolean
    ) {
        if (!enabled || !canPostNotifications()) return
        ensureChannelsCreated()

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SHARE_LOG_ID, logId)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            (5000 + logId).toInt(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sendTextIntent = Intent(context, ShareActionReceiver::class.java).apply {
            action = ShareActionReceiver.ACTION_SEND_TEXT
            putExtra(ShareActionReceiver.EXTRA_LOG_ID, logId)
        }
        val sendTextPendingIntent = PendingIntent.getBroadcast(
            context,
            (6000 + logId).toInt(),
            sendTextIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sendAudioIntent = Intent(context, ShareActionReceiver::class.java).apply {
            action = ShareActionReceiver.ACTION_SEND_AUDIO
            putExtra(ShareActionReceiver.EXTRA_LOG_ID, logId)
        }
        val sendAudioPendingIntent = PendingIntent.getBroadcast(
            context,
            (7000 + logId).toInt(),
            sendAudioIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val confirmIntent = Intent(context, ShareActionReceiver::class.java).apply {
            action = ShareActionReceiver.ACTION_CONFIRM_SENT
            putExtra(ShareActionReceiver.EXTRA_LOG_ID, logId)
        }
        val confirmPendingIntent = PendingIntent.getBroadcast(
            context,
            (8000 + logId).toInt(),
            confirmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SHARING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${session.displayName} News Ready for WhatsApp")
            .setContentText("Tap to send Malayalam greeting & MP3 to $destinationSummary")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "WhatsApp interaction is required to complete sharing ${session.displayName} news to $destinationSummary. Send greeting text first, then attach MP3, then tap Confirm Sent."
                )
            )
            .setContentIntent(openPendingIntent)
            .addAction(0, "1. Text", sendTextPendingIntent)
            .addAction(0, "2. Audio", sendAudioPendingIntent)
            .addAction(0, "Confirm Sent", confirmPendingIntent)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(BASE_SESSION_NOTIF_ID + 30 + session.ordinal, notification)
        }
    }

    fun cancelShareNotification(session: NewsSession) {
        runCatching {
            NotificationManagerCompat.from(context)
                .cancel(BASE_SESSION_NOTIF_ID + 30 + session.ordinal)
        }
    }

    fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun postNotification(
        id: Int,
        channel: String,
        title: String,
        text: String,
        priority: Int
    ) {
        if (!canPostNotifications()) return
        ensureChannelsCreated()

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(priority)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
