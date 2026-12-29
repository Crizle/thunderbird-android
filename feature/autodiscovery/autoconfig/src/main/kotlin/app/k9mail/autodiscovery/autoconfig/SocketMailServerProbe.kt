package app.k9mail.autodiscovery.autoconfig

import app.k9mail.autodiscovery.api.ConnectionSecurity
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger

private const val TAG = "SocketMailServerProbe"
private const val TIMEOUT_MS = 5_000
private const val MAX_LINE_LENGTH = 2_000
private const val MAX_LINES = 50
private const val IMAP_TAG = "A1"

/**
 * Connects to a mail server and reads its greeting using a TLS connection.
 */
internal class SocketMailServerProbe(
    private val sslSocketFactory: SSLSocketFactory,
    private val hostnameVerifier: HostnameVerifier,
    private val logger: Logger,
    private val timeoutMs: Int = TIMEOUT_MS,
) : MailServerProbe {

    override suspend fun isAvailable(candidate: MailServerCandidate): Boolean = withContext(Dispatchers.IO) {
        Socket().use { socket ->
            // Blocking socket operations ignore coroutine cancellation. Closing the socket makes them fail right away.
            val closeOnCancellation = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    socket.close()
                }
            }

            try {
                probe(socket, candidate)
            } catch (e: IOException) {
                ensureActive()
                logger.debug(tag = TAG, throwable = e) { "No usable server at ${candidate.hostname.value}" }
                false
            } finally {
                closeOnCancellation.cancel()
            }
        }
    }

    private fun probe(socket: Socket, candidate: MailServerCandidate): Boolean {
        socket.soTimeout = timeoutMs
        socket.connect(InetSocketAddress(candidate.hostname.value, candidate.port.value), timeoutMs)

        return when (candidate.connectionSecurity) {
            ConnectionSecurity.TLS -> {
                val tlsSocket = startTls(socket, candidate)
                tlsSocket != null && readGreeting(tlsSocket, candidate.protocol)
            }

            ConnectionSecurity.StartTLS -> {
                readGreeting(socket, candidate.protocol) &&
                    requestStartTls(socket, candidate.protocol) &&
                    startTls(socket, candidate) != null
            }
        }
    }

    private fun startTls(socket: Socket, candidate: MailServerCandidate): SSLSocket? {
        val hostname = candidate.hostname.value
        val tlsSocket = sslSocketFactory.createSocket(socket, hostname, candidate.port.value, true) as SSLSocket
        tlsSocket.startHandshake()

        return tlsSocket.takeIf { hostnameVerifier.verify(hostname, it.session) }
    }

    private fun readGreeting(socket: Socket, protocol: MailProtocol): Boolean {
        return when (protocol) {
            MailProtocol.Imap -> socket.readLine().startsWith("* OK", ignoreCase = true)
            MailProtocol.Smtp -> socket.readSmtpReplyCode() == "220"
        }
    }

    private fun requestStartTls(socket: Socket, protocol: MailProtocol): Boolean {
        return when (protocol) {
            MailProtocol.Imap -> {
                socket.writeLine("$IMAP_TAG STARTTLS")
                socket.readImapTaggedResponse().startsWith("$IMAP_TAG OK", ignoreCase = true)
            }

            MailProtocol.Smtp -> {
                // Use an address literal that doesn't reveal anything about this device.
                socket.writeLine("EHLO [127.0.0.1]")
                if (socket.readSmtpReplyCode() != "250") return false

                socket.writeLine("STARTTLS")
                socket.readSmtpReplyCode() == "220"
            }
        }
    }

    private fun Socket.readImapTaggedResponse(): String {
        repeat(MAX_LINES) {
            val line = readLine()
            if (!line.startsWith("*")) return line
        }
        throw IOException("Too many response lines")
    }

    private fun Socket.readSmtpReplyCode(): String {
        repeat(MAX_LINES) {
            val line = readLine()
            // All lines but the last one of a multiline reply have a "-" after the reply code.
            if (line.getOrNull(SMTP_REPLY_CODE_LENGTH) != '-') return line.take(SMTP_REPLY_CODE_LENGTH)
        }
        throw IOException("Too many reply lines")
    }

    // Reads without buffering, so that nothing belonging to a following TLS handshake is consumed.
    private fun Socket.readLine(): String {
        val inputStream = getInputStream()
        val line = StringBuilder()
        while (line.length < MAX_LINE_LENGTH) {
            when (val byte = inputStream.read()) {
                -1 -> throw IOException("Connection closed by server")
                '\n'.code -> return line.toString().trimEnd('\r')
                else -> line.append(byte.toChar())
            }
        }
        throw IOException("Line too long")
    }

    private fun Socket.writeLine(line: String) {
        getOutputStream().apply {
            write("$line\r\n".toByteArray(Charsets.US_ASCII))
            flush()
        }
    }

    private companion object {
        const val SMTP_REPLY_CODE_LENGTH = 3
    }
}
