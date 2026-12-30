package app.k9mail.autodiscovery.autoconfig

import app.k9mail.autodiscovery.api.AutoDiscovery
import app.k9mail.autodiscovery.api.AutoDiscoveryResult
import app.k9mail.autodiscovery.api.AutoDiscoveryRunnable
import app.k9mail.autodiscovery.api.ConnectionSecurity
import java.io.IOException
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.mail.EmailAddress
import net.thunderbird.core.common.mail.toDomain
import net.thunderbird.core.common.net.Domain
import net.thunderbird.core.common.net.Hostname
import net.thunderbird.core.common.net.toHostname
import net.thunderbird.core.common.net.toPort
import okhttp3.OkHttpClient
import org.minidns.dnsname.InvalidDnsNameException

private const val TAG = "CommonHostnameDiscovery"

/**
 * Finds mail servers by trying the host names and ports that are commonly used, e.g. `imap.domain.example`.
 *
 * This is meant for domains that don't publish any configuration, and should be used with the lowest priority.
 */
class CommonHostnameDiscovery internal constructor(
    private val mxResolver: SuspendableMxResolver,
    private val mailServerFinder: MailServerFinder,
    private val logger: Logger,
) : AutoDiscovery {

    override fun initDiscovery(email: EmailAddress): List<AutoDiscoveryRunnable> {
        return listOf(AutoDiscoveryRunnable { discover(email) })
    }

    private suspend fun discover(email: EmailAddress): AutoDiscoveryResult {
        val domain = email.domain.toDomain()
        val mxHost = getMxHost(domain)

        return mailServerFinder.find(
            email = email,
            incoming = createCandidates(MailProtocol.Imap, listOf("imap", "mail"), domain, mxHost),
            outgoing = createCandidates(MailProtocol.Smtp, listOf("smtp", "mail"), domain, mxHost),
            source = "common-hostnames:${domain.value}",
        )
    }

    private fun createCandidates(
        protocol: MailProtocol,
        prefixes: List<String>,
        domain: Domain,
        mxHost: Host?,
    ): List<MailServerCandidate> {
        val hosts = buildList {
            prefixes.mapTo(this) { prefix -> Host("$prefix.${domain.value}".toHostname(), isTrusted = true) }
            mxHost?.let { add(it) }
            add(Host(domain.value.toHostname(), isTrusted = true))
        }.distinctBy { it.hostname.value.lowercase() }

        return PORTS.getValue(protocol).flatMap { (port, connectionSecurity) ->
            hosts.map { host ->
                MailServerCandidate(protocol, host.hostname, port.toPort(), connectionSecurity, host.isTrusted)
            }
        }
    }

    // Small mail servers often use the same host for receiving mail from other servers and for mail clients.
    private suspend fun getMxHost(domain: Domain): Host? {
        return try {
            val result = mxResolver.lookup(domain)
            result.mxNames.firstOrNull()?.let { mxName ->
                val hostname = mxName.value.toHostname()
                Host(hostname, isTrusted = result.isTrusted || hostname.isPartOf(domain))
            }
        } catch (e: IOException) {
            logger.debug(tag = TAG, throwable = e) { "Failed to get MX record for domain: ${domain.value}" }
            null
        } catch (e: InvalidDnsNameException) {
            logger.debug(tag = TAG, throwable = e) { "Invalid DNS name for domain: ${domain.value}" }
            null
        }
    }

    private data class Host(val hostname: Hostname, val isTrusted: Boolean)

    @Suppress("MagicNumber")
    private companion object {
        val PORTS = mapOf(
            MailProtocol.Imap to listOf(993 to ConnectionSecurity.TLS, 143 to ConnectionSecurity.StartTLS),
            MailProtocol.Smtp to listOf(465 to ConnectionSecurity.TLS, 587 to ConnectionSecurity.StartTLS),
        )
    }
}

fun createCommonHostnameDiscovery(okHttpClient: OkHttpClient, logger: Logger): CommonHostnameDiscovery {
    return CommonHostnameDiscovery(
        mxResolver = SuspendableMxResolver(MiniDnsMxResolver()),
        mailServerFinder = createMailServerFinder(okHttpClient, logger),
        logger = logger,
    )
}
