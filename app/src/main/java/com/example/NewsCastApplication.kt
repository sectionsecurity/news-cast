package com.example

import android.app.Application
import android.content.Context
import com.example.audio.AudioPlaybackManager
import com.example.data.local.NewsCastDatabase
import com.example.data.repository.NewsCastRepository
import com.example.network.AudioDownloadManager
import com.example.network.ConnectivityChecker
import com.example.network.NewsBulletinParser
import com.example.notifications.NotificationHelper
import com.example.scheduler.NewsCastOrchestrator
import com.example.scheduler.ScheduleManager
import com.example.whatsapp.WhatsAppShareManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val database: NewsCastDatabase by lazy {
        NewsCastDatabase.getInstance(appContext)
    }

    val repository: NewsCastRepository by lazy {
        NewsCastRepository(database)
    }

    val connectivityChecker: ConnectivityChecker by lazy {
        ConnectivityChecker(appContext)
    }

    val bulletinParser: NewsBulletinParser by lazy {
        NewsBulletinParser(okHttpClient)
    }

    val downloadManager: AudioDownloadManager by lazy {
        AudioDownloadManager(appContext, okHttpClient)
    }

    val whatsAppShareManager: WhatsAppShareManager by lazy {
        WhatsAppShareManager(appContext)
    }

    val notificationHelper: NotificationHelper by lazy {
        NotificationHelper(appContext)
    }

    val scheduleManager: ScheduleManager by lazy {
        ScheduleManager(appContext)
    }

    val audioPlaybackManager: AudioPlaybackManager by lazy {
        AudioPlaybackManager()
    }

    val orchestrator: NewsCastOrchestrator by lazy {
        NewsCastOrchestrator(
            repository = repository,
            connectivityChecker = connectivityChecker,
            bulletinParser = bulletinParser,
            downloadManager = downloadManager,
            whatsAppShareManager = whatsAppShareManager,
            notificationHelper = notificationHelper,
            scheduleManager = scheduleManager
        )
    }
}

class NewsCastApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.ensureChannelsCreated()

        appScope.launch {
            container.repository.ensureDefaultsInitialized()
            val settings = container.repository.getSettings()
            val schedules = container.repository.getSessionsWithDestinations().map { it.schedule }
            container.scheduleManager.rescheduleAll(
                schedules = schedules,
                automationEnabled = settings.automationEnabled
            )
        }
    }
}
