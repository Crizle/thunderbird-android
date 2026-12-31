package net.thunderbird.library.mail.safety

/**
 * Looks for signs that a message pretends to come from somebody else.
 */
class SenderChecker {

    /**
     * @param authenticationResults Values of the `Authentication-Results` headers, topmost header first. Only the first
     *   one is used, because it was added last, usually by the user's own mail server.
     */
    fun check(
        fromName: String?,
        fromAddress: String,
        replyToAddresses: List<String>,
        authenticationResults: List<String>,
    ): SenderWarning? {
        val fromHost = fromAddress.host() ?: return null
        val fromDomain = DomainNames.registrableDomain(fromHost) ?: fromHost

        return checkDisplayName(fromName, fromAddress, fromDomain)
            ?: SenderWarning.LookAlikeAddress(DomainNames.toReadableHost(fromHost))
                .takeIf { DomainNames.isDeceptiveHost(fromHost) }
            ?: SenderWarning.FailedVerification(fromDomain)
                .takeIf { hasFailedVerification(authenticationResults.firstOrNull()) }
            ?: checkReplyTo(replyToAddresses, fromDomain)
    }

    private fun checkDisplayName(fromName: String?, fromAddress: String, fromDomain: String): SenderWarning? {
        val addressInName = fromName?.let { emailAddressRegex.find(it) }?.value ?: return null
        val domainInName = addressInName.host()?.let(DomainNames::registrableDomain)

        return SenderWarning.DifferentAddress(shownAddress = addressInName, actualAddress = fromAddress)
            .takeIf { domainInName != null && domainInName != fromDomain }
    }

    private fun checkReplyTo(replyToAddresses: List<String>, fromDomain: String): SenderWarning? {
        if (fromDomain in FREE_MAIL_DOMAINS) return null

        return replyToAddresses
            .firstOrNull { address -> address.host() in FREE_MAIL_DOMAINS }
            ?.let { SenderWarning.PrivateReplyAddress(it) }
    }

    private fun hasFailedVerification(authenticationResults: String?): Boolean {
        if (authenticationResults == null) return false

        val results = commentRegex.replace(authenticationResults, " ")
        val dmarc = results.resultsFor("dmarc")

        return when {
            dmarc.isNotEmpty() -> dmarc.all { it == "fail" }

            else -> {
                val dkim = results.resultsFor("dkim")
                val spf = results.resultsFor("spf")
                dkim.isNotEmpty() && spf.isNotEmpty() && (dkim + spf).all { it == "fail" }
            }
        }
    }

    private fun String.resultsFor(method: String): List<String> {
        return """(?:^|[;\s])$method\s*=\s*(\w+)""".toRegex(RegexOption.IGNORE_CASE)
            .findAll(this)
            .map { it.groupValues[1].lowercase() }
            .toList()
    }

    private fun String.host(): String? = substringAfterLast('@', "").trim().lowercase().ifEmpty { null }

    private companion object {
        val emailAddressRegex = """[\p{L}\p{N}._%+-]+@[\p{L}\p{N}-]+(?:\.[\p{L}\p{N}-]+)*\.\p{L}{2,}""".toRegex()
        val commentRegex = """\([^()]*\)""".toRegex()

        val FREE_MAIL_DOMAINS = setOf(
            "gmail.com", "googlemail.com", "outlook.com", "hotmail.com", "hotmail.co.uk", "live.com", "live.co.uk",
            "msn.com", "yahoo.com", "yahoo.co.uk", "ymail.com", "aol.com", "icloud.com", "me.com", "gmx.com", "gmx.net",
            "gmx.de", "web.de", "mail.com", "mail.ru", "yandex.ru", "yandex.com", "ukr.net", "proton.me",
            "protonmail.com", "tutanota.com", "zoho.com",
        )
    }
}

sealed interface SenderWarning {
    /** The name of the sender contains an email address of a different domain. */
    data class DifferentAddress(val shownAddress: String, val actualAddress: String) : SenderWarning

    /** The domain of the sender uses letters that look like others. */
    data class LookAlikeAddress(val domain: String) : SenderWarning

    /** The mail server found out that the message wasn't sent by the domain it claims to come from. */
    data class FailedVerification(val domain: String) : SenderWarning

    /** The message claims to come from an organisation, but replies go to a free mailbox. */
    data class PrivateReplyAddress(val replyAddress: String) : SenderWarning
}
