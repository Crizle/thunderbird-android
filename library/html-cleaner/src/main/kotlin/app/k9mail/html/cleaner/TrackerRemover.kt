package app.k9mail.html.cleaner

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

private const val MARKER_NAME = "blocked-trackers"
private const val MAX_TRACKER_SIZE = 2.0

/**
 * Removes images whose only purpose is to report that a message was opened.
 *
 * The number of removed images is stored in the document, see [BlockedTrackers].
 */
internal class TrackerRemover {
    private val sizeRegex = """^\s*(\d+(?:\.\d+)?)\s*(?:px)?\s*$""".toRegex(RegexOption.IGNORE_CASE)

    fun removeTrackers(document: Document) {
        // The message must not be able to set the number itself
        document.select("meta[name=$MARKER_NAME]").remove()

        val trackers = document.select("img[src]").filter(::isTracker)
        trackers.forEach { it.remove() }

        if (trackers.isNotEmpty()) {
            document.head().prependElement("meta")
                .attr("name", MARKER_NAME)
                .attr("content", trackers.size.toString())
        }
    }

    private fun isTracker(image: Element): Boolean {
        val source = image.attr("src").trim()
        val isRemote = source.startsWith("http://", ignoreCase = true) ||
            source.startsWith("https://", ignoreCase = true)

        return isRemote && (isInvisible(image) || KNOWN_TRACKERS.any { it.containsMatchIn(source) })
    }

    private fun isInvisible(image: Element): Boolean {
        val width = image.size("width")
        val height = image.size("height")
        return width != null && height != null && width <= MAX_TRACKER_SIZE && height <= MAX_TRACKER_SIZE
    }

    private fun Element.size(property: String): Double? {
        val styleValue = attr("style").split(';')
            .map { it.split(':', limit = 2) }
            .lastOrNull { it.size == 2 && it[0].trim().equals(property, ignoreCase = true) }
            ?.get(1)
            ?.replace("!important", "", ignoreCase = true)

        return sizeRegex.find(styleValue ?: attr(property))?.groupValues?.get(1)?.toDoubleOrNull()
    }

    private companion object {
        /** Addresses that well-known mailing services use to record that a message was opened. */
        val KNOWN_TRACKERS = listOf(
            """list-manage\.com/track/open""",
            """mandrillapp\.com/track/open""",
            """/wf/open\?""",
            """awstrack\.me/I0/""",
            """mailtrack\.io/trace/""",
            """google-analytics\.com/(?:g/)?collect""",
            """customer\.io/e/o/""",
            """customeriomail\.com/e/o/""",
            """mailgun\.(?:org|net)/o/""",
            """hubspotemail\.net/.*/o/""",
            """sidekickopen\d*\.com/""",
            """mixmax\.com/api/track/""",
            """t\.yesware\.com/t/""",
            """mailfoogae\.appspot\.com/""",
            """exct\.net/open\.aspx""",
            """klclick\d*\.com/open/""",
            """convertkit-mail\d*\.com/open""",
        ).map { it.toRegex(RegexOption.IGNORE_CASE) }
    }
}

/**
 * Provides the number of tracking images that [HtmlProcessor] removed from a message.
 */
object BlockedTrackers {
    private val markerRegex = """<meta name="$MARKER_NAME" content="(\d{1,6})"""".toRegex()

    fun count(html: String): Int = markerRegex.find(html)?.groupValues?.get(1)?.toInt() ?: 0
}
