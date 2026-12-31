package net.thunderbird.library.mail.safety

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup

/**
 * Checks where a link in a message really goes before it is opened.
 */
class LinkChecker {

    /**
     * @param url The address the link opens.
     * @param messageHtml The message that contains the link. It is used to look up the text of the link.
     */
    fun check(url: String, messageHtml: String?): LinkCheckResult {
        val target = url.toHttpUrlOrNull() ?: return LinkCheckResult(url = url, warning = null)

        return LinkCheckResult(
            url = removeTrackingParameters(url),
            warning = checkAddress(target) ?: checkLinkText(target, messageHtml),
        )
    }

    private fun checkAddress(target: HttpUrl): LinkWarning? {
        val host = DomainNames.toReadableHost(target.host)
        return when {
            target.username.isNotEmpty() -> LinkWarning.HiddenHost(host)
            DomainNames.isIpAddress(target.host) -> LinkWarning.IpAddress(host)
            DomainNames.isDeceptiveHost(target.host) -> LinkWarning.LookAlikeHost(host)
            else -> null
        }
    }

    private fun checkLinkText(target: HttpUrl, messageHtml: String?): LinkWarning? {
        if (messageHtml.isNullOrEmpty()) return null

        val targetDomain = DomainNames.registrableDomain(target)

        return Jsoup.parse(messageHtml).select("a[href]")
            .asSequence()
            .filter { it.attr("href").trim().toHttpUrlOrNull() == target }
            .mapNotNull { findHost(it.text()) }
            .firstOrNull { DomainNames.registrableDomain(it) != targetDomain }
            ?.let { shownHost ->
                LinkWarning.DifferentHost(
                    shownHost = shownHost,
                    actualHost = DomainNames.toReadableHost(target.host),
                )
            }
    }

    private fun findHost(text: String): String? {
        val match = urlRegex.find(text) ?: bareHostRegex.matchEntire(text.trim())
        return match?.groupValues?.get(1)?.lowercase()
    }

    private fun removeTrackingParameters(url: String): String {
        val beforeFragment = url.substringBefore('#')
        val fragment = url.substring(beforeFragment.length)
        if ('?' !in beforeFragment) return url

        val base = beforeFragment.substringBefore('?')
        val parameters = beforeFragment.substringAfter('?').split('&')
        val remainingParameters = parameters.filterNot { isTrackingParameter(it.substringBefore('=')) }

        return when {
            remainingParameters.size == parameters.size -> url
            remainingParameters.isEmpty() -> base + fragment
            else -> remainingParameters.joinToString(separator = "&", prefix = "$base?") + fragment
        }
    }

    private fun isTrackingParameter(name: String): Boolean {
        val lowerCaseName = name.lowercase()
        return lowerCaseName.startsWith("utm_") || lowerCaseName in TRACKING_PARAMETERS
    }

    private companion object {
        private const val HOST_PATTERN = """((?:[\p{L}\p{N}](?:[\p{L}\p{N}-]*[\p{L}\p{N}])?\.)+\p{L}{2,})"""
        private const val COMMON_TOP_LEVEL_DOMAINS =
            "com|net|org|gov|edu|info|uk|eu|de|fr|es|it|nl|pl|ua|ie|io|co|us|ca|au"

        val urlRegex = """(?:https?://|(?=www\.))$HOST_PATTERN""".toRegex(RegexOption.IGNORE_CASE)

        // Without a scheme it's only treated as host name if it can't be mistaken for a file name
        val bareHostRegex = """(?=[^/\s]*\.(?:$COMMON_TOP_LEVEL_DOMAINS)(?:/|$))$HOST_PATTERN(?:/\S*)?"""
            .toRegex(RegexOption.IGNORE_CASE)

        val TRACKING_PARAMETERS = setOf(
            "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "twclid", "yclid", "igshid",
            "mc_eid", "mc_cid", "mkt_tok", "_hsenc", "_hsmi", "vero_id", "vero_conv", "oly_enc_id", "oly_anon_id",
        )
    }
}

/**
 * @property url The address to open, without parameters that only serve to track the reader.
 * @property warning The reason to ask the user before opening the link, or `null` if nothing looks suspicious.
 */
data class LinkCheckResult(
    val url: String,
    val warning: LinkWarning?,
)

sealed interface LinkWarning {
    val actualHost: String

    /** The text of the link names a different site than the one it opens. */
    data class DifferentHost(val shownHost: String, override val actualHost: String) : LinkWarning

    /** The address starts with something that looks like a host name, but is a user name. */
    data class HiddenHost(override val actualHost: String) : LinkWarning

    /** The address uses letters that look like others. */
    data class LookAlikeHost(override val actualHost: String) : LinkWarning

    /** The address consists of numbers instead of a name. */
    data class IpAddress(override val actualHost: String) : LinkWarning
}
