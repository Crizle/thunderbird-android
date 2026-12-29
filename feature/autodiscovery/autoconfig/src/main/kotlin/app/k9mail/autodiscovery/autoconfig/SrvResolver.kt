package app.k9mail.autodiscovery.autoconfig

import net.thunderbird.core.common.net.Domain
import net.thunderbird.core.common.net.Hostname
import net.thunderbird.core.common.net.Port

/**
 * Look up SRV records.
 */
internal fun interface SrvResolver {
    /**
     * @param service Service and protocol labels, e.g. `_imaps._tcp`.
     */
    suspend fun lookup(service: String, domain: Domain): SrvLookupResult
}

/**
 * Result for [SrvResolver].
 *
 * @param targets The advertised servers, most preferred first. Empty if the service is not offered.
 * @param isTrusted `true` iff the results were properly signed (DNSSEC).
 */
internal data class SrvLookupResult(
    val targets: List<SrvTarget>,
    val isTrusted: Boolean,
)

internal data class SrvTarget(
    val hostname: Hostname,
    val port: Port,
)
