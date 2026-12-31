package app.k9mail.html.cleaner

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import org.junit.Test

class TrackerRemoverTest {
    private val testSubject = HtmlProcessor(
        customClasses = emptySet(),
        htmlHeadProvider = object : HtmlHeadProvider {
            override val headHtml = ""
        },
    )

    @Test
    fun `invisible remote image should be removed and counted`() {
        val result = testSubject.processForDisplay(
            """
            <p>Text</p>
            <img src="https://a.example/1.gif" width="1" height="1">
            <img src="http://a.example/2.gif" style="WIDTH: 0px; height:1px !important">
            """.trimIndent(),
        )

        assertThat(result).doesNotContain("a.example")
        assertThat(result).contains("Text")
        assertThat(BlockedTrackers.count(result)).isEqualTo(2)
    }

    @Test
    fun `image of known tracking service should be removed`() {
        val result = testSubject.processForDisplay("""<img src="https://x.us1.list-manage.com/track/open.php?u=1">""")

        assertThat(BlockedTrackers.count(result)).isEqualTo(1)
        assertThat(result).doesNotContain("list-manage")
    }

    @Test
    fun `visible, thin, and embedded images should be kept`() {
        val html = """
            <img src="https://a.example/photo.jpg">
            <img src="https://a.example/photo.jpg" width="100%" height="1">
            <img src="https://a.example/line.gif" width="600" height="1">
            <img src="cid:pixel" width="1" height="1">
        """.trimIndent()

        val result = testSubject.processForDisplay(html)

        assertThat(BlockedTrackers.count(result)).isEqualTo(0)
        assertThat("<img".toRegex().findAll(result).count()).isEqualTo(4)
    }

    @Test
    fun `message should not be able to fake the number`() {
        val result = testSubject.processForDisplay(
            """<html><head><meta name="blocked-trackers" content="99"></head><body>a</body></html>""",
        )

        assertThat(BlockedTrackers.count(result)).isEqualTo(0)
    }
}
