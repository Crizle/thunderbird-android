package net.thunderbird.library.mail.safety

import java.net.IDN
import java.util.Locale
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val PUNYCODE_PREFIX = "xn--"

/** Letters of other scripts that are drawn like a Latin letter in common fonts. */
private const val LATIN_LOOK_ALIKES = "асԁеһіјӏорԛѕԝхуүνοаαικρυ"

internal object DomainNames {
    private val ipv4Regex = """\d{1,3}(\.\d{1,3}){3}""".toRegex()

    fun parseHost(host: String): HttpUrl? = "https://${host.trimEnd('.')}/".toHttpUrlOrNull()

    /**
     * The part of a host name that somebody had to register, e.g. `example.co.uk` for `mail.example.co.uk`.
     */
    fun registrableDomain(url: HttpUrl): String {
        // Reading the list of public suffixes can fail. Comparing complete host names is the stricter fallback.
        return runCatching { url.topPrivateDomain() }.getOrNull() ?: url.host
    }

    fun registrableDomain(host: String): String? = parseHost(host)?.let(::registrableDomain)

    fun isIpAddress(host: String): Boolean = ':' in host || ipv4Regex.matches(host)

    fun toReadableHost(host: String): String {
        return if (PUNYCODE_PREFIX in host.lowercase(Locale.ROOT)) {
            // Java only knows the letters of an old Unicode version, and leaves names with newer ones encoded otherwise
            runCatching { IDN.toUnicode(host, IDN.ALLOW_UNASSIGNED) }.getOrDefault(host)
        } else {
            host
        }
    }

    /**
     * Detects host names that are made to look like another one by using letters of a different alphabet.
     *
     * Names that are written completely in one alphabet are fine, unless every letter has a Latin twin.
     */
    fun isDeceptiveHost(host: String): Boolean {
        return toReadableHost(host).lowercase(Locale.ROOT).split('.').any(::isDeceptiveLabel)
    }

    private fun isDeceptiveLabel(label: String): Boolean {
        val letters = label.filter { it.isLetter() }
        val foreignLetters = letters.filterNot { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
        if (foreignLetters.isEmpty()) return false

        val mixesLatinWithLookAlikes = foreignLetters.length < letters.length &&
            foreignLetters.any { it in LATIN_LOOK_ALIKES }

        return mixesLatinWithLookAlikes || foreignLetters.all { it in LATIN_LOOK_ALIKES }
    }
}
