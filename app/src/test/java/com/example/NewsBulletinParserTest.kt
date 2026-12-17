package com.example

import com.example.data.model.NewsCastFailureReason
import com.example.data.model.NewsSession
import com.example.network.NewsBulletinParser
import com.example.network.NewsCastNetworkException
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsBulletinParserTest {

    private val parser = NewsBulletinParser(OkHttpClient())

    @Test
    fun `parses structured Akashvani HTML for morning noon and evening bulletins`() {
        val html = """
            <html>
              <body>
                <table>
                  <tr class="bulletine-row">
                    <td>Thiruvananthapuram Malayalam Evening 1830 hrs</td>
                    <td><a href="https://newsonair.gov.in/wp-content/uploads/2026/12/Malayalam-1830.mp3">Download (940 KB)</a></td>
                    <td>17 Dec 2026</td>
                  </tr>
                  <tr class="bulletine-row">
                    <td>Thiruvananthapuram Malayalam Noon 1250 hrs</td>
                    <td>
                      <audio controls>
                        <source src="https://newsonair.gov.in/wp-content/uploads/2026/12/Malayalam-1250.mp3" type="audio/mpeg" />
                      </audio>
                    </td>
                    <td>17 Dec 2026</td>
                  </tr>
                  <tr class="bulletine-row">
                    <td>Thiruvananthapuram Malayalam Morning 0730 hrs</td>
                    <td><a href="/wp-content/uploads/2026/12/Malayalam-0730.mp3">Download (880 KB)</a></td>
                    <td>17 Dec 2026</td>
                  </tr>
                </table>
              </body>
            </html>
        """.trimIndent()

        val parsed = parser.parseHtml(html)
        assertEquals(3, parsed.size)

        val morning = parser.selectBestBulletin(parsed, NewsSession.MORNING, allowSessionFallback = false)
        assertEquals(NewsSession.MORNING, morning.session)
        assertEquals("https://newsonair.gov.in/wp-content/uploads/2026/12/Malayalam-0730.mp3", morning.audioUrl)
        assertEquals("2026-12-17", morning.publicationDate)

        val noon = parser.selectBestBulletin(parsed, NewsSession.NOON, allowSessionFallback = false)
        assertEquals(NewsSession.NOON, noon.session)
        assertEquals("https://newsonair.gov.in/wp-content/uploads/2026/12/Malayalam-1250.mp3", noon.audioUrl)

        val evening = parser.selectBestBulletin(parsed, NewsSession.EVENING, allowSessionFallback = false)
        assertEquals(NewsSession.EVENING, evening.session)
        assertEquals("https://newsonair.gov.in/wp-content/uploads/2026/12/Malayalam-1830.mp3", evening.audioUrl)
    }

    @Test
    fun `throws LATEST_AUDIO_NOT_FOUND when website has no audio links`() {
        val emptyHtml = "<html><body><h1>Maintenance</h1><p>No bulletins listed.</p></body></html>"
        val parsed = parser.parseHtml(emptyHtml)
        assertTrue(parsed.isEmpty())

        var caught: NewsCastNetworkException? = null
        try {
            parser.selectBestBulletin(parsed, NewsSession.MORNING, allowSessionFallback = true)
        } catch (e: NewsCastNetworkException) {
            caught = e
        }
        assertEquals(NewsCastFailureReason.LATEST_AUDIO_NOT_FOUND, caught?.reason)
    }
}
