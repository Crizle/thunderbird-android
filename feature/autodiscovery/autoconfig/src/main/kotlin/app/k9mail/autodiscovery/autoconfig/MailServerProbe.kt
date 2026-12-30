package app.k9mail.autodiscovery.autoconfig

import app.k9mail.autodiscovery.api.ConnectionSecurity
import net.thunderbird.core.common.net.Hostname
import net.thunderbird.core.common.net.Port

internal enum class MailProtocol {
    Imap,
    Smtp,
}

internal data class MailServerCandidate(
    val protocol: MailProtocol,
    val hostname: Hostname,
    val port: Port,
    val connectionSecurity: ConnectionSecurity,

    /**
     * `true` if [hostname] was derived from the email address or from another trusted source.
     */
    val isTrusted: Boolean,
)

/**
 * Checks whether a mail server is available.
 */
internal fun interface MailServerProbe {
    /**
     * Returns `true` if the server speaks the expected protocol and has a certificate that is valid for its hostname.
     *
     * Implementations must never send the email address or any credentials.
     */
    suspend fun isAvailable(candidate: MailServerCandidate): Boolean
}
