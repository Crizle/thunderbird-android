package app.k9mail.autodiscovery.autoconfig

import app.k9mail.autodiscovery.api.AuthenticationType.PasswordCleartext
import app.k9mail.autodiscovery.api.AutoDiscoveryResult
import app.k9mail.autodiscovery.api.AutoDiscoveryResult.NoUsableSettingsFound
import app.k9mail.autodiscovery.api.ConnectionSecurity.StartTLS
import app.k9mail.autodiscovery.api.ConnectionSecurity.TLS
import app.k9mail.autodiscovery.api.ImapServerSettings
import app.k9mail.autodiscovery.api.SmtpServerSettings
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import java.io.IOException
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.mail.toUserEmailAddress
import net.thunderbird.core.common.net.toHostname
import net.thunderbird.core.common.net.toPort
import org.minidns.record.SRV

class SrvDiscoveryTest {
    private val email = "user@company.example".toUserEmailAddress()
    private val records = mutableMapOf<String, SrvLookupResult>()
    private val unavailableHosts = mutableSetOf<String>()

    private val discovery = SrvDiscovery(
        srvResolver = { service, domain ->
            records["$service.${domain.value}"] ?: throw IOException("lookup failed")
        },
        mailServerFinder = MailServerFinder { it.hostname.value !in unavailableHosts },
        logger = TestLogger(),
    )

    @Test
    fun `servers from SRV records should be used`() = runTest {
        addRecord("_imaps._tcp", "mx.company.example", 993)
        addRecord("_submission._tcp", "mx.company.example", 587)

        assertThat(discover()).isEqualTo(
            AutoDiscoveryResult.Settings(
                incomingServerSettings = ImapServerSettings(
                    "mx.company.example".toHostname(),
                    993.toPort(),
                    TLS,
                    listOf(PasswordCleartext),
                    "user@company.example",
                ),
                outgoingServerSettings = SmtpServerSettings(
                    "mx.company.example".toHostname(),
                    587.toPort(),
                    StartTLS,
                    listOf(PasswordCleartext),
                    "user@company.example",
                ),
                isTrusted = true,
                source = "srv:company.example",
            ),
        )
    }

    @Test
    fun `server outside of the email domain should not be trusted without DNSSEC`() = runTest {
        addRecord("_imaps._tcp", "imap.hoster.example", 993)
        addRecord("_submissions._tcp", "smtp.hoster.example", 465)

        assertThat((discover() as AutoDiscoveryResult.Settings).isTrusted).isEqualTo(false)
    }

    @Test
    fun `server outside of the email domain should be trusted with DNSSEC`() = runTest {
        addRecord("_imaps._tcp", "imap.hoster.example", 993, isTrusted = true)
        addRecord("_submissions._tcp", "smtp.hoster.example", 465, isTrusted = true)

        assertThat((discover() as AutoDiscoveryResult.Settings).isTrusted).isEqualTo(true)
    }

    @Test
    fun `no settings should be found if the advertised server is unavailable`() = runTest {
        addRecord("_imaps._tcp", "imap.company.example", 993)
        addRecord("_submissions._tcp", "smtp.company.example", 465)
        unavailableHosts += "smtp.company.example"

        assertThat(discover()).isEqualTo(NoUsableSettingsFound)
    }

    @Test
    fun `no settings should be found without SRV records`() = runTest {
        assertThat(discover()).isEqualTo(NoUsableSettingsFound)
    }

    @Test
    fun `SRV records should be sorted and unavailable services dropped`() {
        val records = listOf(
            SRV(20, 0, 993, "backup.company.example"),
            SRV(10, 1, 993, "light.company.example"),
            SRV(10, 5, 993, "heavy.company.example"),
            SRV(0, 0, 0, "."),
        )

        assertThat(records.toSrvTargets().map { it.hostname.value }).containsExactly(
            "heavy.company.example",
            "light.company.example",
            "backup.company.example",
        )
    }

    private suspend fun discover() = discovery.initDiscovery(email).single().run()

    private fun addRecord(service: String, host: String, port: Int, isTrusted: Boolean = false) {
        records["$service.company.example"] = SrvLookupResult(
            targets = listOf(SrvTarget(host.toHostname(), port.toPort())),
            isTrusted = isTrusted,
        )
    }
}
