# News Cast – Automated Malayalam Radio News Sharing App

**News Cast** is a native Android application (Kotlin, Jetpack Compose, Material 3, Room, WorkManager, AlarmManager, OkHttp, Jsoup) that automatically downloads the latest Malayalam audio news bulletin from All India Radio (**Akashvani Thiruvananthapuram**) and prepares/shares the custom Malayalam greeting and MP3 audio with your selected WhatsApp groups or individual contacts three times daily.

## Source & Schedule Defaults

- **News Source:** `https://newsonair.gov.in/bulletins-city/malayalam/`
- **Default Sessions (Device Local Time Zone):**
  - **Morning:** `07:30 AM` → `NEWS_MORNING.mp3`
  - **Noon:** `12:50 PM` → `NEWS_NOON.mp3`
  - **Evening:** `06:30 PM` → `NEWS_EVENING.mp3`

## Key Features

- **Dynamic Website Parser (`NewsBulletinParser`):** Inspects Akashvani NewsOnAIR HTML (`<audio>`, `<source>`, `<a>`, and embedded URLs) without hardcoding temporary URLs. Distinguishes network offline, website unavailable, and missing audio structure changes.
- **Validated Audio Downloads (`AudioDownloadManager`):** Streams to a temporary file, verifies `Content-Type`, `Content-Length`, minimum size, MP3/audio header signatures, and `MediaMetadataRetriever` playability before replacing the prior `NEWS_*.mp3` file. Saves to app-specific storage by default (zero storage permissions required), with optional SAF folder mirroring.
- **Reliable Background Scheduling (`ScheduleManager`, `AlarmReceiver`, `NewsCastWorker`, `BootCompletedReceiver`):** Uses `AlarmManager` (`setExactAndAllowWhileIdle` when permitted) + `WorkManager` with `dataSync` foreground service type so downloads run reliably with the screen off or after process termination, and restores all schedules after reboot, app updates, or time/time-zone changes.
- **Connectivity & Validity Window Enforcement:** Checks validated internet before each run. Offline sessions are logged as `Skipped – No Internet` and only retried within the configured short retry window—never downloading or sharing outdated bulletins hours later.
- **WhatsApp Integration & Honest Status Tracking:** Supports multiple WhatsApp Groups and Individual Contacts per session (plus WhatsApp Business). Uses official Android sharing intents (`FileProvider` + `ACTION_SEND` / `api.whatsapp.com/send`), records `Waiting for WhatsApp confirmation` until sent, and includes an optional, explicitly user-consented Accessibility Send Helper.
- **Duplicate Prevention & Full Activity History:** Tracks deterministic bulletin IDs per session and destination in Room (`BulletinDispatchRecordEntity`), provides a built-in MP3 player, manual re-share, file deletion, and 9-step **TEST NOW** workflow (`Test Download` and `Test Complete Workflow`).

## Platform & WhatsApp Limitations

1. **WhatsApp Consumer Accounts:** WhatsApp does not offer a public API for ordinary consumer accounts to silently post messages into groups in the background. News Cast sends via official Android intents with notification/in-app confirmation and an optional opt-in Accessibility helper.
2. **Exact Alarms & OEM Battery Savers:** On Android 12+, grant *Alarms & reminders* in **Settings → Automation & Permissions** for exact-minute triggers, and disable aggressive OEM battery restrictions if needed. Force-stopping the app in Android System Settings halts alarms until the app is opened again.

## Build & Run Instructions

1. Open the project in **Android Studio** (Ladybug or newer, JDK 17+, Android SDK 36).
2. Sync Gradle and run on a device or emulator running **Android 8.0 (API 26)** or higher:
   ```bash
   ./gradlew :app:assembleDebug
   ```
3. Run the unit and Robolectric test suite:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
