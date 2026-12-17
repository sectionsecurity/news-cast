package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.NewsCastDatabase
import com.example.data.local.WhatsAppDestinationEntity
import com.example.data.model.ActivityStatus
import com.example.data.model.DestinationType
import com.example.data.model.NewsCastFailureReason
import com.example.data.model.NewsSession
import com.example.data.model.ParsedBulletin
import com.example.data.repository.NewsCastRepository
import com.example.network.AudioDownloadManager
import com.example.network.ConnectivityChecker
import com.example.network.NewsBulletinParser
import com.example.network.NewsCastNetworkException
import com.example.notifications.NotificationHelper
import com.example.scheduler.BootCompletedReceiver
import com.example.scheduler.NewsCastOrchestrator
import com.example.scheduler.ScheduleManager
import com.example.scheduler.TestMode
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.NewsCastTheme
import com.example.ui.viewmodel.NewsCastUiState
import com.example.whatsapp.WhatsAppShareManager
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewsCastRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: NewsCastDatabase
    private lateinit var repository: NewsCastRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NewsCastDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NewsCastRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `default Malayalam messages and session filenames match specification exactly`() {
        assertEquals("NEWS_MORNING.mp3", NewsSession.MORNING.targetFileName)
        assertEquals("NEWS_NOON.mp3", NewsSession.NOON.targetFileName)
        assertEquals("NEWS_EVENING.mp3", NewsSession.EVENING.targetFileName)

        assertTrue(NewsSession.MORNING.defaultMessage.contains("*നമസ്കാരം*"))
        assertTrue(NewsSession.MORNING.defaultMessage.contains("പ്രഭാത വാർത്തകളിലേക്ക് സ്വാഗതം 🌹"))
        assertTrue(NewsSession.NOON.defaultMessage.contains("ഉച്ച വാർത്തകളിലേക്ക് സ്വാഗതം 🌹"))
        assertTrue(NewsSession.EVENING.defaultMessage.contains("സായാഹ്ന വാർത്തകളിലേക്ക് സ്വാഗതം 🌹"))
    }

    @Test
    fun `repository initializes defaults and prevents duplicate downloads and shares`() {
        runBlocking {
        repository.ensureDefaultsInitialized()
        val sessions = repository.getSessionsWithDestinations()
        assertEquals(3, sessions.size)
        assertEquals(7, sessions[0].schedule.hour)
        assertEquals(30, sessions[0].schedule.minute)
        assertEquals(12, sessions[1].schedule.hour)
        assertEquals(50, sessions[1].schedule.minute)
        assertEquals(18, sessions[2].schedule.hour)
        assertEquals(30, sessions[2].schedule.minute)

        val destId = repository.addDestination(
            WhatsAppDestinationEntity(
                displayName = "Malayalam News Group",
                type = DestinationType.GROUP
            )
        )
        repository.setDestinationAssigned(NewsSession.MORNING, destId, true)

        assertFalse(repository.isBulletinAlreadyDownloaded(NewsSession.MORNING, "bid_001"))
        repository.recordDownload(NewsSession.MORNING, "bid_001", "https://newsonair.gov.in/test.mp3", "/tmp/NEWS_MORNING.mp3")
        assertTrue(repository.isBulletinAlreadyDownloaded(NewsSession.MORNING, "bid_001"))

        assertFalse(repository.isBulletinAlreadyShared(NewsSession.MORNING, "bid_001", destId))
        repository.recordShareAttempt(NewsSession.MORNING, "bid_001", destId, "https://newsonair.gov.in/test.mp3", "/tmp/NEWS_MORNING.mp3", true)
        assertTrue(repository.isBulletinAlreadyShared(NewsSession.MORNING, "bid_001", destId))
        }
    }

    @Test
    fun `corrupt audio download fails validation without deleting existing valid MP3`() {
        runBlocking {
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("not-an-mp3".toResponseBody("text/html".toMediaType()))
                    .build()
            })
            .build()

        val manager = AudioDownloadManager(context, fakeClient)
        val dir = manager.getAppAudioDirectory()
        val existing = File(dir, NewsSession.MORNING.targetFileName)
        // Create valid-sized dummy ID3 file representing prior good download
        val validBytes = ByteArray(16_000)
        validBytes[0] = 'I'.code.toByte()
        validBytes[1] = 'D'.code.toByte()
        validBytes[2] = '3'.code.toByte()
        existing.writeBytes(validBytes)

        val bulletin = ParsedBulletin(
            bulletinId = "b_corrupt",
            title = "Corrupt test",
            audioUrl = "https://newsonair.gov.in/wp-content/uploads/2026/12/bad.mp3",
            session = NewsSession.MORNING,
            publicationDate = "2026-12-17",
            publicationTime = "07:30",
            rawContext = ""
        )

        var error: NewsCastNetworkException? = null
        try {
            manager.downloadAndVerifyBulletin(
                bulletin = bulletin,
                targetSession = NewsSession.MORNING,
                autoCleanupPrevious = true,
                customStorageTreeUri = null
            )
        } catch (e: NewsCastNetworkException) {
            error = e
        }

        assertEquals(NewsCastFailureReason.INCOMPLETE_AUDIO, error?.reason)
        assertTrue("Existing valid MP3 must remain intact", existing.exists())
        assertEquals(16_000L, existing.length())
        existing.delete()
        }
    }

    @Test
    fun `valid MP3 download saves exact filename and completes test download workflow`() {
        runBlocking {
        val mp3Bytes = ByteArray(20_480).apply {
            this[0] = 'I'.code.toByte()
            this[1] = 'D'.code.toByte()
            this[2] = '3'.code.toByte()
            this[3] = 0x03
            this[10] = 0xFF.toByte()
            this[11] = 0xFB.toByte()
        }

        val htmlPage = """
            <html><body>
              <div class="bulletin">
                <span>Malayalam Morning 0730 hrs • 17 Dec 2026</span>
                <audio controls><source src="https://newsonair.gov.in/wp-content/uploads/2026/12/Malayalam-0730.mp3" type="audio/mpeg"/></audio>
              </div>
            </body></html>
        """.trimIndent()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                if (url.endsWith(".mp3")) {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(mp3Bytes.toResponseBody("audio/mpeg".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(htmlPage.toResponseBody("text/html".toMediaType()))
                        .build()
                }
            }
            .build()

        val downloadManager = AudioDownloadManager(context, client)
        val parser = NewsBulletinParser(client)
        val bulletin = parser.fetchAndFindLatestBulletin(NewsSession.MORNING, allowSessionFallback = false)
        val result = downloadManager.downloadAndVerifyBulletin(
            bulletin = bulletin,
            targetSession = NewsSession.MORNING,
            autoCleanupPrevious = true,
            customStorageTreeUri = null
        )

        assertEquals("NEWS_MORNING.mp3", result.fileName)
        assertEquals(20_480L, result.fileSizeBytes)
        assertTrue(File(result.filePath).exists())
        File(result.filePath).delete()
        }
    }

    @Test
    fun `scheduled session outside validity window skips outdated bulletin`() {
        runBlocking {
        repository.ensureDefaultsInitialized()
        val client = OkHttpClient()
        val orchestrator = NewsCastOrchestrator(
            repository = repository,
            connectivityChecker = ConnectivityChecker(context),
            bulletinParser = NewsBulletinParser(client),
            downloadManager = AudioDownloadManager(context, client),
            whatsAppShareManager = WhatsAppShareManager(context),
            notificationHelper = NotificationHelper(context),
            scheduleManager = ScheduleManager(context)
        )

        val twoHoursAgo = System.currentTimeMillis() - 2 * 60 * 60_000L
        orchestrator.runScheduledSession(NewsSession.MORNING, twoHoursAgo, attempt = 0)

        val logs = db.activityLogDao().getById(1L)
        assertNotNull(logs)
        assertEquals(ActivityStatus.SKIPPED_NO_INTERNET, logs?.overallStatus)
        assertTrue(logs?.errorDetails?.contains("expired") == true)
        }
    }

    @Test
    fun `boot receiver and schedule manager compute next trigger cleanly`() {
        val scheduleManager = ScheduleManager(context)
        val now = ZonedDateTime.now().withHour(10).withMinute(0).withSecond(0).withNano(0)
        val morningTrigger = scheduleManager.computeNextTrigger(7, 30, now)
        assertEquals(now.plusDays(1).dayOfMonth, morningTrigger.dayOfMonth)

        val noonTrigger = scheduleManager.computeNextTrigger(12, 50, now)
        assertEquals(now.dayOfMonth, noonTrigger.dayOfMonth)

        val receiver = BootCompletedReceiver()
        receiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        receiver.onReceive(context, Intent(Intent.ACTION_TIMEZONE_CHANGED))
        receiver.onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
    }

    @Test
    fun `dashboard screen displays News Cast controls and three session cards`() {
        val sessions = runBlocking {
            repository.ensureDefaultsInitialized()
            repository.getSessionsWithDestinations()
        }

        composeRule.setContent {
            NewsCastTheme {
                DashboardScreen(
                    uiState = NewsCastUiState(sessions = sessions, isOnline = true),
                    onOpenSettings = {},
                    onOpenHistory = {},
                    onToggleSessionEnabled = { _, _ -> },
                    onUpdateSessionTime = { _, _, _ -> },
                    onToggleSessionDestination = { _, _, _ -> },
                    onAddDestination = { _, _, _, _, _, _ -> },
                    onPickContact = {},
                    onDownloadNow = {},
                    onShareNow = {},
                    onRunTest = { _, _, _ -> },
                    onClearTestProgress = {},
                    onDispatchTextStep = {},
                    onDispatchAudioStep = {},
                    onConfirmShareSent = {},
                    onDismissShareBanner = {},
                    onTogglePlayAudio = { _, _ -> },
                    prefillContactName = "",
                    prefillContactPhone = "",
                    onClearPrefillContact = {}
                )
            }
        }
        composeRule.waitForIdle()

        val list = composeRule.onNodeWithTag("dashboard_lazy_column")
        list.performScrollToNode(hasTestTag("test_now_button"))
        composeRule.onNodeWithTag("test_now_button").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("download_now_button"))
        composeRule.onNodeWithTag("download_now_button").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("share_now_button"))
        composeRule.onNodeWithTag("share_now_button").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("session_card_morning"))
        composeRule.onNodeWithTag("session_card_morning").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("session_card_noon"))
        composeRule.onNodeWithTag("session_card_noon").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("session_card_evening"))
        composeRule.onNodeWithTag("session_card_evening").assertIsDisplayed()
    }
}
