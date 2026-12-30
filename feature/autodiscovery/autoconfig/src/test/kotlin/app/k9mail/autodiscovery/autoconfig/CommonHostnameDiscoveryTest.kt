package app.k9mail.autodiscovery.autoconfig

import app.k9mail.autodiscovery.api.AutoDiscoveryResult
import app.k9mail.autodiscovery.api.AutoDiscoveryResult.NoUsableSettingsFound
import app.k9mail.autodiscovery.api.ImapServerSettings
import app.k9mail.autodiscovery.api.SmtpServerSettings
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.mail.toUserEmailAddress
import net.thunderbird.core.common.net.toDomain
import net.thunderbird.core.common.net.toHostname

class CommonHostnameDiscoveryTest {
    private val mxResolver = MockMxResolver()
    private val availableServers = mutableSetOf<String>()

    private val discovery = CommonHostnameDiscovery(
        mxResolver = SuspendableMxResolver(mxResolver),
        mailServerFinder = MailServerFinder { "${it.hostname.value}:${it.port.value}" in availableServers },
        logger = TestLogger(),
    )

    @Test
    fun `dedicated host names with TLS should be preferred`() = runTest {
        mxResolver.addResult("mx.company.example".toDomain())
        availableServers += listOf(
            "imap.company.example:143",
            "imap.company.example:993",
            "mail.company.example:993",
            "mail.company.example:465",
            "smtp.company.example:587",
        )

        val result = discover() as AutoDiscoveryResult.Settings

        assertThat(result.servers()).isEqualTo("imap.company.example:993" to "mail.company.example:465")
        assertThat(result.isTrusted).isTrue()
    }

    @Test
    fun `MX host at another domain should be used but not trusted`() = runTest {
        mxResolver.addResult("server1.hoster.example".toDomain(), isTrusted = false)
        availableServers += listOf("server1.hoster.example:993", "server1.hoster.example:587")

        val result = discover() as AutoDiscoveryResult.Settings

        assertThat(result.servers()).isEqualTo("server1.hoster.example:993" to "server1.hoster.example:587")
        assertThat(result.isTrusted).isFalse()
    }

    @Test
    fun `missing MX record should not prevent checking other host names`() = runTest {
        mxResolver.addResult(emptyList())
        availableServers += listOf("company.example:993", "company.example:465")

        val result = discover() as AutoDiscoveryResult.Settings

        assertThat(result.servers()).isEqualTo("company.example:993" to "company.example:465")
    }

    @Test
    fun `no settings should be found if only the incoming server is available`() = runTest {
        mxResolver.addResult(emptyList())
        availableServers += "imap.company.example:993"

        assertThat(discover()).isEqualTo(NoUsableSettingsFound)
    }

    @Test
    fun `isPartOf should only match whole labels`() {
        val domain = "company.example".toDomain()

        assertThat("Mail.Company.example".toHostname().isPartOf(domain)).isTrue()
        assertThat("company.example".toHostname().isPartOf(domain)).isTrue()
        assertThat("evilcompany.example".toHostname().isPartOf(domain)).isFalse()
    }

    private suspend fun discover() =
        discovery.initDiscovery("user@company.example".toUserEmailAddress()).single().run()

    private fun AutoDiscoveryResult.Settings.servers(): Pair<String, String> {
        val incoming = incomingServerSettings as ImapServerSettings
        val outgoing = outgoingServerSettings as SmtpServerSettings
        return "${incoming.hostname.value}:${incoming.port.value}" to
            "${outgoing.hostname.value}:${outgoing.port.value}"
    }
}
