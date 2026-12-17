package com.example.network

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import com.example.data.model.DownloadResult
import com.example.data.model.NewsCastFailureReason
import com.example.data.model.NewsSession
import com.example.data.model.ParsedBulletin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

class AudioDownloadManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private const val MIN_VALID_AUDIO_BYTES = 10_240L
    }

    fun getAppAudioDirectory(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val dir = File(base, "NewsCast")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getExistingSessionFile(session: NewsSession): File? {
        val file = File(getAppAudioDirectory(), session.targetFileName)
        return if (file.exists() && file.length() >= MIN_VALID_AUDIO_BYTES) file else null
    }

    fun deleteSessionAudioFile(session: NewsSession): Boolean {
        val file = File(getAppAudioDirectory(), session.targetFileName)
        return if (file.exists()) file.delete() else false
    }

    fun deleteAudioFileByPath(path: String): Boolean {
        val file = File(path)
        return if (file.exists()) file.delete() else false
    }

    suspend fun downloadAndVerifyBulletin(
        bulletin: ParsedBulletin,
        targetSession: NewsSession,
        autoCleanupPrevious: Boolean,
        customStorageTreeUri: String?
    ): DownloadResult = withContext(Dispatchers.IO) {
        val audioDir = getAppAudioDirectory()
        val tempFile = File(audioDir, ".tmp_${targetSession.targetFileName}")
        val targetFile = File(audioDir, targetSession.targetFileName)

        if (tempFile.exists()) {
            tempFile.delete()
        }

        val request = Request.Builder()
            .url(bulletin.audioUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .build()

        var expectedBytes = -1L
        var actualBytes = 0L

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw NewsCastNetworkException(
                        NewsCastFailureReason.DOWNLOAD_FAILED,
                        "Audio server returned HTTP ${response.code}"
                    )
                }

                val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                if (contentType.contains("text/html")) {
                    throw NewsCastNetworkException(
                        NewsCastFailureReason.INCOMPLETE_AUDIO,
                        "Server returned an HTML error page instead of an audio stream."
                    )
                }

                val body = response.body ?: throw NewsCastNetworkException(
                    NewsCastFailureReason.DOWNLOAD_FAILED,
                    "Empty response body when downloading audio."
                )

                expectedBytes = body.contentLength()
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            actualBytes += read
                        }
                        output.flush()
                    }
                }
            }
        } catch (e: NewsCastNetworkException) {
            tempFile.delete()
            throw e
        } catch (e: IOException) {
            tempFile.delete()
            throw NewsCastNetworkException(
                NewsCastFailureReason.DOWNLOAD_FAILED,
                "Audio download interrupted: ${e.message ?: "Network error"}",
                e
            )
        }

        if (expectedBytes > 0 && actualBytes < expectedBytes) {
            tempFile.delete()
            throw NewsCastNetworkException(
                NewsCastFailureReason.INCOMPLETE_AUDIO,
                "Incomplete download ($actualBytes of $expectedBytes bytes received)."
            )
        }

        if (actualBytes < MIN_VALID_AUDIO_BYTES) {
            tempFile.delete()
            throw NewsCastNetworkException(
                NewsCastFailureReason.INCOMPLETE_AUDIO,
                "Downloaded audio file is too small ($actualBytes bytes) to be a valid news bulletin."
            )
        }

        val durationMs = validateAudioPlayability(tempFile)
        if (durationMs < 0L) {
            tempFile.delete()
            throw NewsCastNetworkException(
                NewsCastFailureReason.INCOMPLETE_AUDIO,
                "Downloaded file failed audio header and playability validation."
            )
        }

        // Only delete the previous valid bulletin AFTER the new file has been verified!
        if (autoCleanupPrevious && targetFile.exists()) {
            targetFile.delete()
        } else if (targetFile.exists()) {
            // Keep backup if cleanup disabled
            val backupName = "${targetSession.targetFileName.removeSuffix(".mp3")}_${System.currentTimeMillis()}.mp3"
            targetFile.renameTo(File(audioDir, backupName))
        }

        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }

        val copiedUri = if (!customStorageTreeUri.isNullOrBlank()) {
            copyToCustomSafFolder(targetFile, targetSession.targetFileName, customStorageTreeUri)
        } else {
            null
        }

        DownloadResult(
            filePath = targetFile.absolutePath,
            fileName = targetSession.targetFileName,
            fileSizeBytes = targetFile.length(),
            durationMs = durationMs,
            bulletin = bulletin,
            customFolderCopiedUri = copiedUri
        )
    }

    internal fun validateAudioPlayability(file: File): Long {
        if (!file.exists() || file.length() < MIN_VALID_AUDIO_BYTES) return -1L

        val headerValid = hasValidAudioSignature(file)
        val retrieverDuration = extractDurationWithRetriever(file)

        return when {
            retrieverDuration != null && retrieverDuration > 1000L -> retrieverDuration
            headerValid && retrieverDuration == null -> 0L // Valid audio header when MediaMetadataRetriever unavailable (e.g. JVM)
            else -> -1L
        }
    }

    private fun hasValidAudioSignature(file: File): Boolean {
        return runCatching {
            FileInputStream(file).use { fis ->
                val header = ByteArray(16)
                val read = fis.read(header)
                if (read < 4) return false

                // ID3v2 tag ("ID3")
                if (header[0] == 0x49.toByte() && header[1] == 0x44.toByte() && header[2] == 0x33.toByte()) {
                    return true
                }
                // MPEG Audio Frame Sync (0xFF followed by 0xE0..0xFF)
                val b0 = header[0].toInt() and 0xFF
                val b1 = header[1].toInt() and 0xFF
                if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
                    return true
                }
                // RIFF/WAV ("RIFF") or Ogg ("OggS") or MP4/M4A ("ftyp" at offset 4)
                val ascii = String(header, 0, read, Charsets.US_ASCII)
                ascii.startsWith("RIFF") || ascii.startsWith("OggS") || ascii.contains("ftyp")
            }
        }.getOrDefault(false)
    }

    private fun extractDurationWithRetriever(file: File): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val duration = durationStr?.toLongOrNull()
            if (hasAudio == null && duration == null) {
                null
            } else if (duration != null && duration > 0L) {
                duration
            } else {
                -1L
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun copyToCustomSafFolder(
        sourceFile: File,
        targetName: String,
        treeUriString: String
    ): String? {
        return runCatching {
            val treeUri = Uri.parse(treeUriString)
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val docUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                "audio/mpeg",
                targetName
            ) ?: return null
            context.contentResolver.openOutputStream(docUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            docUri.toString()
        }.getOrNull()
    }
}
