package app.k9mail.autodiscovery.autoconfig

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import net.thunderbird.core.common.net.Domain
import net.thunderbird.core.common.net.toDomainOrNull
import net.thunderbird.core.common.net.toHostname
import net.thunderbird.core.common.net.toPort
import org.minidns.hla.DnssecResolverApi
import org.minidns.record.SRV

internal class MiniDnsSrvResolver : SrvResolver {
    override suspend fun lookup(service: String, domain: Domain): SrvLookupResult = runInterruptible(Dispatchers.IO) {
        val result = DnssecResolverApi.INSTANCE.resolve("$service.${domain.value}", SRV::class.java)

        SrvLookupResult(
            targets = result.answersOrEmptySet.toSrvTargets(),
            isTrusted = result.wasSuccessful() && result.isAuthenticData,
        )
    }
}

internal fun Collection<SRV>.toSrvTargets(): List<SrvTarget> {
    return sortedWith(compareBy<SRV> { it.priority }.thenByDescending { it.weight })
        .mapNotNull { record ->
            // A target of "." means that the service is not available. It has no valid host name, so it's dropped here.
            val hostname = record.target.toString().toDomainOrNull()?.value?.toHostname()
            if (hostname == null || record.port == 0) null else SrvTarget(hostname, record.port.toPort())
        }
}
