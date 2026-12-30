package app.k9mail.autodiscovery.autoconfig

import app.k9mail.autodiscovery.api.AuthenticationType
import app.k9mail.autodiscovery.api.AutoDiscoveryResult
import app.k9mail.autodiscovery.api.AutoDiscoveryResult.NoUsableSettingsFound
import app.k9mail.autodiscovery.api.ImapServerSettings
import app.k9mail.autodiscovery.api.SmtpServerSettings
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import net.thunderbird.core.common.mail.EmailAddress
import net.thunderbird.core.common.net.Domain
import net.thunderbird.core.common.net.Hostname

/**
 * Checks a list of candidates and creates server settings from the first ones that are available.
 */
internal class MailServerFinder(private val probe: MailServerProbe) {

    /**
     * @param incoming IMAP servers to check, most preferred first.
     * @param outgoing SMTP servers to check, most preferred first.
     */
    suspend fun find(
        email: EmailAddress,
        incoming: List<MailServerCandidate>,
        outgoing: List<MailServerCandidate>,
        source: String,
    ): AutoDiscoveryResult = coroutineScope {
        val incomingServer = async { findFirstAvailable(incoming) }
        val outgoingServer = async { findFirstAvailable(outgoing) }

        val imap = incomingServer.await()
        val smtp = imap?.let { outgoingServer.await() }
        coroutineContext.cancelChildren()

        if (imap == null || smtp == null) {
            NoUsableSettingsFound
        } else {
            AutoDiscoveryResult.Settings(
                incomingServerSettings = ImapServerSettings(
                    hostname = imap.hostname,
                    port = imap.port,
                    connectionSecurity = imap.connectionSecurity,
                    authenticationTypes = listOf(AuthenticationType.PasswordCleartext),
                    username = email.address,
                ),
                outgoingServerSettings = SmtpServerSettings(
                    hostname = smtp.hostname,
                    port = smtp.port,
                    connectionSecurity = smtp.connectionSecurity,
                    authenticationTypes = listOf(AuthenticationType.PasswordCleartext),
                    username = email.address,
                ),
                isTrusted = imap.isTrusted && smtp.isTrusted,
                source = source,
            )
        }
    }

    private suspend fun findFirstAvailable(candidates: List<MailServerCandidate>): MailServerCandidate? {
        return coroutineScope {
            val checks = candidates.map { candidate -> candidate to async { probe.isAvailable(candidate) } }
            val available = checks.firstOrNull { (_, isAvailable) -> isAvailable.await() }?.first
            coroutineContext.cancelChildren()

            available
        }
    }
}

internal fun Hostname.isPartOf(domain: Domain): Boolean {
    val hostname = value.trimEnd('.')
    val domainName = domain.value.trimEnd('.')
    return hostname.equals(domainName, ignoreCase = true) || hostname.endsWith(".$domainName", ignoreCase = true)
}
