package app.k9mail.autodiscovery.autoconfig

import app.k9mail.autodiscovery.api.AutoDiscovery
import app.k9mail.autodiscovery.api.AutoDiscoveryResult
import app.k9mail.autodiscovery.api.AutoDiscoveryResult.NoUsableSettingsFound
import app.k9mail.autodiscovery.api.AutoDiscoveryRunnable
import app.k9mail.autodiscovery.api.ConnectionSecurity
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.mail.EmailAddress
import net.thunderbird.core.common.mail.toDomain
import net.thunderbird.core.common.net.Domain
import okhttp3.OkHttpClient
import org.minidns.dnsname.InvalidDnsNameException

private const val TAG = "SrvDiscovery"

/**
 * Finds mail servers using the DNS SRV records specified in RFC 6186 and RFC 8314.
 */
class SrvDiscovery internal constructor(
    private val srvResolver: SrvResolver,
    private val mailServerFinder: MailServerFinder,
    private val logger: Logger,
) : AutoDiscovery {

    override fun initDiscovery(email: EmailAddress): List<AutoDiscoveryRunnable> {
        return listOf(AutoDiscoveryRunnable { discover(email) })
    }

    private suspend fun discover(email: EmailAddress): AutoDiscoveryResult = coroutineScope {
        val domain = email.domain.toDomain()
        val (incoming, outgoing) = listOf(INCOMING_SERVICES, OUTGOING_SERVICES).map { services ->
            async { services.map { service -> async { getCandidates(service, domain) } }.awaitAll().flatten() }
        }.awaitAll()

        if (incoming.isEmpty() || outgoing.isEmpty()) {
            NoUsableSettingsFound
        } else {
            mailServerFinder.find(email, incoming, outgoing, source = "srv:${domain.value}")
        }
    }

    @Suppress("ReturnCount")
    private suspend fun getCandidates(service: Service, domain: Domain): List<MailServerCandidate> {
        val result = try {
            srvResolver.lookup(service.name, domain)
        } catch (e: IOException) {
            logger.debug(tag = TAG, throwable = e) { "Failed to get SRV record ${service.name} for ${domain.value}" }
            return emptyList()
        } catch (e: InvalidDnsNameException) {
            logger.debug(tag = TAG, throwable = e) { "Invalid DNS name for domain: ${domain.value}" }
            return emptyList()
        }

        return result.targets.map { target ->
            MailServerCandidate(
                protocol = service.protocol,
                hostname = target.hostname,
                port = target.port,
                connectionSecurity = service.connectionSecurity,
                // Without DNSSEC, only a server inside the user's own domain can be verified by its certificate.
                isTrusted = result.isTrusted || target.hostname.isPartOf(domain),
            )
        }
    }

    private data class Service(
        val name: String,
        val protocol: MailProtocol,
        val connectionSecurity: ConnectionSecurity,
    )

    private companion object {
        val INCOMING_SERVICES = listOf(
            Service("_imaps._tcp", MailProtocol.Imap, ConnectionSecurity.TLS),
            Service("_imap._tcp", MailProtocol.Imap, ConnectionSecurity.StartTLS),
        )
        val OUTGOING_SERVICES = listOf(
            Service("_submissions._tcp", MailProtocol.Smtp, ConnectionSecurity.TLS),
            Service("_submission._tcp", MailProtocol.Smtp, ConnectionSecurity.StartTLS),
        )
    }
}

fun createSrvDiscovery(okHttpClient: OkHttpClient, logger: Logger): SrvDiscovery {
    return SrvDiscovery(
        srvResolver = MiniDnsSrvResolver(),
        mailServerFinder = createMailServerFinder(okHttpClient, logger),
        logger = logger,
    )
}

internal fun createMailServerFinder(okHttpClient: OkHttpClient, logger: Logger): MailServerFinder {
    return MailServerFinder(
        probe = SocketMailServerProbe(
            sslSocketFactory = okHttpClient.sslSocketFactory,
            hostnameVerifier = okHttpClient.hostnameVerifier,
            logger = logger,
        ),
    )
}
