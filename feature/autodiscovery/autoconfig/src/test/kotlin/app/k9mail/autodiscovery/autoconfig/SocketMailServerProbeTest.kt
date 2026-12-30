package app.k9mail.autodiscovery.autoconfig

import app.k9mail.autodiscovery.api.ConnectionSecurity
import app.k9mail.autodiscovery.api.ConnectionSecurity.StartTLS
import app.k9mail.autodiscovery.api.ConnectionSecurity.TLS
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isFalse
import assertk.assertions.isLessThan
import assertk.assertions.isTrue
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.measureTime
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.net.toHostname
import net.thunderbird.core.common.net.toPort
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

class SocketMailServerProbeTest {
    private val serverSocket = ServerSocket(0, 1, InetAddress.getByName("localhost"))
    private val receivedLines = CopyOnWriteArrayList<String>()

    @AfterTest
    fun tearDown() {
        serverSocket.close()
    }

    @Test
    fun `IMAP server using TLS`() {
        startServer { it.startTls().send("* OK ready") }

        assertThat(isAvailable(MailProtocol.Imap, TLS)).isTrue()
    }

    @Test
    fun `IMAP server using STARTTLS`() {
        startServer {
            it.send("* OK ready")
            it.receive()
            it.send("* CAPABILITY IMAP4rev1")
            it.send("A1 OK begin TLS")
            it.startTls()
        }

        assertThat(isAvailable(MailProtocol.Imap, StartTLS)).isTrue()
        assertThat(receivedLines).containsExactly("A1 STARTTLS")
    }

    @Test
    fun `SMTP server using TLS and a multiline greeting`() {
        startServer { it.startTls().send("220-hello\r\n220 ready") }

        assertThat(isAvailable(MailProtocol.Smtp, TLS)).isTrue()
    }

    @Test
    fun `SMTP server using STARTTLS`() {
        startServer {
            it.send("220 ready")
            it.receive()
            it.send("250-localhost\r\n250 STARTTLS")
            it.receive()
            it.send("220 go ahead")
            it.startTls()
        }

        assertThat(isAvailable(MailProtocol.Smtp, StartTLS)).isTrue()
        assertThat(receivedLines).containsExactly("EHLO [127.0.0.1]", "STARTTLS")
    }

    @Test
    fun `server without STARTTLS support should be rejected`() {
        startServer {
            it.send("* OK ready")
            it.receive()
            it.send("A1 BAD unknown command")
        }

        assertThat(isAvailable(MailProtocol.Imap, StartTLS)).isFalse()
    }

    @Test
    fun `server using another protocol should be rejected`() {
        startServer { it.startTls().send("HTTP/1.1 400 Bad Request") }

        assertThat(isAvailable(MailProtocol.Imap, TLS)).isFalse()
    }

    @Test
    fun `certificate for another host name should be rejected`() {
        startServer(certificateHost = "other.example") { it.startTls().send("* OK ready") }

        assertThat(isAvailable(MailProtocol.Imap, TLS)).isFalse()
    }

    @Test
    fun `untrusted certificate should be rejected`() {
        startServer { it.startTls().send("* OK ready") }

        assertThat(isAvailable(MailProtocol.Imap, TLS, client = OkHttpClient())).isFalse()
    }

    @Test
    fun `cancellation should not wait for the server`() {
        startServer { Thread.sleep(SILENT_SERVER_MS) }

        val duration = measureTime {
            runBlocking {
                withTimeoutOrNull(100) { createProbe(client).isAvailable(createCandidate(MailProtocol.Imap, TLS)) }
            }
        }

        assertThat(duration.inWholeMilliseconds).isLessThan(SILENT_SERVER_MS / 2)
    }

    private lateinit var serverCertificates: HandshakeCertificates
    private lateinit var client: OkHttpClient

    private fun startServer(certificateHost: String = "localhost", handler: (Socket) -> Unit) {
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName(certificateHost).build()
        serverCertificates = HandshakeCertificates.Builder().heldCertificate(certificate).build()
        val clientCertificates = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
        client = OkHttpClient.Builder()
            .sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager)
            .build()

        thread(isDaemon = true) {
            try {
                serverSocket.accept().use(handler)
            } catch (_: IOException) {
                // The client is expected to close the connection in some of the tests.
            }
        }
    }

    private fun isAvailable(
        protocol: MailProtocol,
        connectionSecurity: ConnectionSecurity,
        client: OkHttpClient = this.client,
    ): Boolean = runBlocking {
        createProbe(client).isAvailable(createCandidate(protocol, connectionSecurity))
    }

    private fun createProbe(client: OkHttpClient) = SocketMailServerProbe(
        sslSocketFactory = client.sslSocketFactory,
        hostnameVerifier = client.hostnameVerifier,
        logger = TestLogger(),
    )

    private fun createCandidate(protocol: MailProtocol, connectionSecurity: ConnectionSecurity) = MailServerCandidate(
        protocol = protocol,
        hostname = "localhost".toHostname(),
        port = serverSocket.localPort.toPort(),
        connectionSecurity = connectionSecurity,
        isTrusted = true,
    )

    private fun Socket.startTls(): SSLSocket {
        val socket = serverCertificates.sslSocketFactory().createSocket(this, null, port, true) as SSLSocket
        socket.useClientMode = false
        socket.startHandshake()
        return socket
    }

    private fun Socket.send(line: String) {
        getOutputStream().apply {
            write("$line\r\n".toByteArray())
            flush()
        }
    }

    private fun Socket.receive() {
        val line = generateSequence { getInputStream().read().takeIf { it != -1 }?.toChar() }
            .takeWhile { it != '\n' }
            .joinToString("")
        receivedLines += line.trimEnd('\r')
    }

    private companion object {
        const val SILENT_SERVER_MS = 4_000L
    }
}
