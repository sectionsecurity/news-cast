package com.example.data.model

enum class ActivityStatus(val label: String) {
    COMPLETED("Completed"),
    DOWNLOADED("Downloaded"),
    WAITING_WHATSAPP_CONFIRMATION("Waiting for WhatsApp confirmation"),
    SKIPPED_NO_INTERNET("Skipped – No Internet"),
    FAILED("Failed"),
    DUPLICATE_PREVENTED("Duplicate prevented")
}

enum class NewsCastFailureReason(val userMessage: String) {
    NO_INTERNET("No internet connection"),
    WEBSITE_UNAVAILABLE("Website unavailable"),
    LATEST_AUDIO_NOT_FOUND("Latest audio not found"),
    DOWNLOAD_FAILED("Audio download failure"),
    INCOMPLETE_AUDIO("Incomplete audio download"),
    WHATSAPP_UNAVAILABLE("WhatsApp unavailable"),
    SHARING_FAILED("Sharing failure")
}

enum class DestinationType(val label: String) {
    GROUP("WhatsApp Group"),
    CONTACT("Individual Contact")
}

enum class MissedSessionBehavior(val label: String, val description: String) {
    SKIP_AFTER_WINDOW(
        label = "Skip after validity window",
        description = "Only retry within the configured short window; never send an outdated bulletin later."
    ),
    STRICT_ON_TIME_ONLY(
        label = "Strict scheduled time only",
        description = "Skip immediately if offline or unavailable at the scheduled minute."
    )
}

data class ParsedBulletin(
    val bulletinId: String,
    val title: String,
    val audioUrl: String,
    val session: NewsSession,
    val publicationDate: String,
    val publicationTime: String?,
    val rawContext: String
)

data class DownloadResult(
    val filePath: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val bulletin: ParsedBulletin,
    val customFolderCopiedUri: String? = null
)

data class TestStepProgress(
    val stepIndex: Int,
    val totalSteps: Int = 9,
    val currentTitle: String,
    val detail: String,
    val isRunning: Boolean = true,
    val isSuccess: Boolean = false,
    val failureReason: NewsCastFailureReason? = null,
    val detectedBulletin: ParsedBulletin? = null,
    val downloadedFileName: String? = null,
    val downloadedFileSizeBytes: Long? = null,
    val preparedMessage: String? = null,
    val shareOutcomeNote: String? = null
)
