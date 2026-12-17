package com.example.network

import com.example.data.model.NewsCastFailureReason
import com.example.data.model.NewsSession
import com.example.data.model.ParsedBulletin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class NewsCastNetworkException(
    val reason: NewsCastFailureReason,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

class NewsBulletinParser(
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val SOURCE_URL = "https://newsonair.gov.in/bulletins-city/malayalam/"
        private val AUDIO_EXT_REGEX = Regex("""https?://[^\s"'<>]+?\.(mp3|m4a|aac|wav)(\?[^\s"'<>]*)?""", RegexOption.IGNORE_CASE)
        private val RELATIVE_AUDIO_REGEX = Regex("""["']([^"']+?\.(mp3|m4a|aac|wav)(?:\?[^"']*)?)["']""", RegexOption.IGNORE_CASE)
        private val DATE_PATTERNS = listOf(
            Regex("""\b(\d{1,2}\s+[A-Za-z]{3,9}\s+20\d{2})\b"""),
            Regex("""\b([A-Za-z]{3,9}\s+\d{1,2},\s*20\d{2})\b"""),
            Regex("""\b(20\d{2}[-/]\d{2}[-/]\d{2})\b"""),
            Regex("""\b(\d{2}[-/]\d{2}[-/]20\d{2})\b""")
        )
        private val TIME_PATTERN = Regex("""\b([01]?\d|2[0-3])[:.]?([0-5]\d)\s*(hrs|hours|am|pm)?\b""", RegexOption.IGNORE_CASE)
        private val COMPACT_TIME_IN_URL = Regex("""(?:^|[-_])(0[4-9]\d{2}|1\d{3}|2[0-3]\d{2})(?:[-_.]|$)""")
    }

    suspend fun fetchAndFindLatestBulletin(
        targetSession: NewsSession,
        allowSessionFallback: Boolean = false
    ): ParsedBulletin = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(SOURCE_URL)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .build()

        val html = try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw NewsCastNetworkException(
                        NewsCastFailureReason.WEBSITE_UNAVAILABLE,
                        "Website returned HTTP ${response.code} (${response.message})"
                    )
                }
                response.body?.string().orEmpty()
            }
        } catch (e: NewsCastNetworkException) {
            throw e
        } catch (e: IOException) {
            throw NewsCastNetworkException(
                NewsCastFailureReason.WEBSITE_UNAVAILABLE,
                "Unable to reach Akashvani NewsOnAIR: ${e.message ?: "Connection failed"}",
                e
            )
        }

        if (html.isBlank()) {
            throw NewsCastNetworkException(
                NewsCastFailureReason.WEBSITE_UNAVAILABLE,
                "Website returned an empty page."
            )
        }

        val bulletins = parseHtml(html, SOURCE_URL)
        if (bulletins.isEmpty()) {
            throw NewsCastNetworkException(
                NewsCastFailureReason.LATEST_AUDIO_NOT_FOUND,
                "No Malayalam audio bulletins were detected on the source page. The website layout may have changed."
            )
        }

        selectBestBulletin(
            candidates = bulletins,
            targetSession = targetSession,
            allowSessionFallback = allowSessionFallback
        )
    }

    fun parseHtml(html: String, baseUrl: String = SOURCE_URL): List<ParsedBulletin> {
        val doc = Jsoup.parse(html, baseUrl)
        val candidates = LinkedHashMap<String, ParsedBulletin>()

        // Strategy 1: Structured audio/source tags
        doc.select("audio, source[src]").forEach { element ->
            val rawUrl = element.absUrl("src").ifBlank {
                element.attr("src").ifBlank { element.attr("data-src") }
            }
            val resolved = resolveUrl(baseUrl, rawUrl)
            if (isSupportedAudioUrl(resolved)) {
                val contextElement = findContextContainer(element)
                val bulletin = buildBulletin(
                    audioUrl = resolved,
                    contextElement = contextElement,
                    anchorText = element.attr("title").ifBlank { element.text() }
                )
                candidates.putIfAbsent(bulletin.audioUrl, bulletin)
            }
        }

        // Strategy 2: Anchor links pointing to audio files or download buttons
        doc.select("a[href], a[data-src], a[data-audio]").forEach { anchor ->
            val raw = listOf(
                anchor.absUrl("href"),
                anchor.attr("href"),
                anchor.attr("data-src"),
                anchor.attr("data-audio")
            ).firstOrNull { it.isNotBlank() && isSupportedAudioUrl(resolveUrl(baseUrl, it)) }

            if (raw != null) {
                val resolved = resolveUrl(baseUrl, raw)
                val contextElement = findContextContainer(anchor)
                val bulletin = buildBulletin(
                    audioUrl = resolved,
                    contextElement = contextElement,
                    anchorText = anchor.text().ifBlank { anchor.attr("title") }
                )
                candidates.putIfAbsent(bulletin.audioUrl, bulletin)
            }
        }

        // Strategy 3: Embedded URLs in scripts, attributes, or raw HTML
        AUDIO_EXT_REGEX.findAll(html).forEach { match ->
            val url = match.value
            if (isSupportedAudioUrl(url) && !candidates.containsKey(url)) {
                val bulletin = buildBulletinFromRawUrl(url, doc.title())
                candidates.putIfAbsent(url, bulletin)
            }
        }

        RELATIVE_AUDIO_REGEX.findAll(html).forEach { match ->
            val rawPath = match.groupValues[1]
            val resolved = resolveUrl(baseUrl, rawPath)
            if (isSupportedAudioUrl(resolved) && !candidates.containsKey(resolved)) {
                val bulletin = buildBulletinFromRawUrl(resolved, doc.title())
                candidates.putIfAbsent(resolved, bulletin)
            }
        }

        return candidates.values.toList()
    }

    fun selectBestBulletin(
        candidates: List<ParsedBulletin>,
        targetSession: NewsSession,
        allowSessionFallback: Boolean
    ): ParsedBulletin {
        if (candidates.isEmpty()) {
            throw NewsCastNetworkException(
                NewsCastFailureReason.LATEST_AUDIO_NOT_FOUND,
                "No Malayalam audio bulletins found."
            )
        }

        val matchingSession = candidates.filter { it.session == targetSession }
        val pool = when {
            matchingSession.isNotEmpty() -> matchingSession
            allowSessionFallback -> candidates
            else -> throw NewsCastNetworkException(
                NewsCastFailureReason.LATEST_AUDIO_NOT_FOUND,
                "Latest ${targetSession.displayName} Malayalam bulletin not found on website yet."
            )
        }

        // Sort by parsed date descending while preserving original page order (top-most is newest on NewsOnAIR)
        return pool.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<ParsedBulletin>> { parseSortableDate(it.value.publicationDate) }
                    .thenBy { it.index }
            )
            .first()
            .value
    }

    private fun buildBulletin(
        audioUrl: String,
        contextElement: Element?,
        anchorText: String
    ): ParsedBulletin {
        val contextText = contextElement?.text()?.trim().orEmpty()
        val combinedText = "$anchorText $contextText $audioUrl"

        val pubDate = extractDate(combinedText) ?: extractDateFromUrl(audioUrl)
            ?: LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pubTime = extractTime(combinedText) ?: extractTimeFromUrl(audioUrl)
        val session = inferSession(combinedText, audioUrl, pubTime)
        val title = buildTitle(contextText, anchorText, session, audioUrl)
        val bulletinId = sha256("${audioUrl.substringBefore('?')}|$pubDate|${session.name}")

        return ParsedBulletin(
            bulletinId = bulletinId,
            title = title,
            audioUrl = audioUrl,
            session = session,
            publicationDate = pubDate,
            publicationTime = pubTime,
            rawContext = contextText.take(240)
        )
    }

    private fun buildBulletinFromRawUrl(audioUrl: String, pageTitle: String): ParsedBulletin {
        val pubDate = extractDateFromUrl(audioUrl)
            ?: LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pubTime = extractTimeFromUrl(audioUrl)
        val session = inferSession("$pageTitle $audioUrl", audioUrl, pubTime)
        val filename = audioUrl.substringAfterLast('/').substringBefore('?')
        val title = "Akashvani Thiruvananthapuram • ${session.displayName} ($filename)"
        val bulletinId = sha256("${audioUrl.substringBefore('?')}|$pubDate|${session.name}")

        return ParsedBulletin(
            bulletinId = bulletinId,
            title = title,
            audioUrl = audioUrl,
            session = session,
            publicationDate = pubDate,
            publicationTime = pubTime,
            rawContext = pageTitle.take(200)
        )
    }

    private fun findContextContainer(element: Element): Element {
        var current: Element? = element
        repeat(4) {
            val parent = current?.parent() ?: return current ?: element
            val tag = parent.tagName().lowercase(Locale.US)
            if (tag in setOf("tr", "article", "li", "section") ||
                parent.classNames().any {
                    it.contains("bulletin", true) ||
                        it.contains("audio", true) ||
                        it.contains("card", true) ||
                        it.contains("news", true) ||
                        it.contains("item", true)
                }
            ) {
                return parent
            }
            current = parent
        }
        return current ?: element
    }

    private fun inferSession(
        text: String,
        url: String,
        extractedTime: String?
    ): NewsSession {
        val lower = "$text $url".lowercase(Locale.US)
        when {
            lower.contains("morning") || lower.contains("പ്രഭാത") ||
                lower.contains("0730") || lower.contains("07:30") || lower.contains("07.30") ||
                lower.contains("7:30 am") -> return NewsSession.MORNING
            lower.contains("noon") || lower.contains("afternoon") || lower.contains("ഉച്ച") ||
                lower.contains("1250") || lower.contains("12:50") || lower.contains("1230") ||
                lower.contains("12:30") -> return NewsSession.NOON
            lower.contains("evening") || lower.contains("സായാഹ്ന") ||
                lower.contains("1830") || lower.contains("18:30") || lower.contains("18.30") ||
                lower.contains("6:30 pm") -> return NewsSession.EVENING
        }

        val hour = extractedTime?.substringBefore(':')?.toIntOrNull()
        if (hour != null) {
            return when (hour) {
                in 4..10 -> NewsSession.MORNING
                in 11..15 -> NewsSession.NOON
                else -> NewsSession.EVENING
            }
        }

        return NewsSession.MORNING
    }

    private fun extractDate(text: String): String? {
        for (regex in DATE_PATTERNS) {
            val match = regex.find(text)
            if (match != null) {
                val raw = match.groupValues[1].trim()
                val normalized = normalizeDate(raw)
                if (normalized != null) return normalized
            }
        }
        return null
    }

    private fun extractDateFromUrl(url: String): String? {
        val fullDate = Regex("""(20\d{2})(\d{2})(\d{2})""").find(url)
        if (fullDate != null) {
            val (y, m, d) = fullDate.destructured
            if (m.toIntOrNull() in 1..12 && d.toIntOrNull() in 1..31) {
                return "$y-$m-$d"
            }
        }
        val wpUpload = Regex("""/uploads/(20\d{2})/(\d{2})/""").find(url)
        if (wpUpload != null) {
            val (y, m) = wpUpload.destructured
            val today = LocalDate.now()
            if (today.year.toString() == y && String.format(Locale.US, "%02d", today.monthValue) == m) {
                return today.format(DateTimeFormatter.ISO_LOCAL_DATE)
            }
            return "$y-$m-01"
        }
        return null
    }

    private fun normalizeDate(raw: String): String? {
        val formatters = listOf(
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH)
        )
        for (fmt in formatters) {
            runCatching { return LocalDate.parse(raw.replace(Regex("\\s+"), " "), fmt).toString() }
        }
        return null
    }

    private fun parseSortableDate(dateStr: String): Long {
        return runCatching { LocalDate.parse(dateStr).toEpochDay() }.getOrDefault(0L)
    }

    private fun extractTime(text: String): String? {
        val match = TIME_PATTERN.find(text) ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        val suffix = match.groupValues[3].lowercase(Locale.US)
        if (suffix == "pm" && hour < 12) hour += 12
        if (suffix == "am" && hour == 12) hour = 0
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    private fun extractTimeFromUrl(url: String): String? {
        val match = COMPACT_TIME_IN_URL.find(url) ?: return null
        val hhmm = match.groupValues[1]
        if (hhmm.length != 4) return null
        val hh = hhmm.substring(0, 2).toIntOrNull() ?: return null
        val mm = hhmm.substring(2, 4).toIntOrNull() ?: return null
        if (hh !in 0..23 || mm !in 0..59) return null
        return String.format(Locale.US, "%02d:%02d", hh, mm)
    }

    private fun buildTitle(
        contextText: String,
        anchorText: String,
        session: NewsSession,
        audioUrl: String
    ): String {
        val cleaned = contextText
            .replace(Regex("Download\\s*\\([^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return when {
            cleaned.length in 6..110 -> cleaned
            anchorText.isNotBlank() && !anchorText.equals("Download", true) -> anchorText.trim()
            else -> "Akashvani Thiruvananthapuram • ${session.displayName} (${audioUrl.substringAfterLast('/').substringBefore('?')})"
        }
    }

    private fun isSupportedAudioUrl(url: String): Boolean {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return false
        val path = url.substringBefore('?').lowercase(Locale.US)
        return path.endsWith(".mp3") || path.endsWith(".m4a") || path.endsWith(".aac") || path.endsWith(".wav")
    }

    private fun resolveUrl(baseUrl: String, raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) return trimmed
        return runCatching { URI(baseUrl).resolve(trimmed).toString() }.getOrDefault(trimmed)
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }
}
