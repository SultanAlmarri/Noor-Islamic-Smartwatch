package com.noor.app.watchinstall.adb

import org.conscrypt.Conscrypt
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/**
 * (26 December 2026) The connection to the watch lost while pairing, after the first messages: "your watch did not answer",
 * and not "the code did not match", which sent people to type a right code again. A code is wrong when what the watch sent
 * cannot be opened with it (the watch sends it before it looks at ours); and a watch that closes the exchange itself has
 * left "Pair new device", whose next code is another one.
 */
class PairingLostTest {
    private val conscrypt = Conscrypt.newProvider()
    private val keying = KeyingMaterial { s, label, n -> Conscrypt.exportKeyingMaterial(s, label, null, n) }

    /** Pairs with a watch that takes part until each side has sent its first message; [then] is what becomes of it. */
    private fun pairWithAWatchThat(then: (plain: Socket, tls: SSLSocket, inp: DataInputStream) -> Unit): Throwable {
        val phone = AdbKey.generate(); val watch = AdbKey.generate()
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { srv ->
            val t = thread(isDaemon = true) {
                val plain = srv.accept()
                val tls = watch.sslContext(conscrypt).socketFactory.createSocket(plain, "127.0.0.1", plain.port, true) as SSLSocket
                tls.useClientMode = false; tls.needClientAuth = true; tls.enabledProtocols = arrayOf("TLSv1.3")
                tls.startHandshake()
                val exported = keying.export(tls, AdbPairing.EXPORT_LABEL, AdbPairing.EXPORT_SIZE)
                val spake = Spake2(alice = false, myName = AdbPairing.SERVER_NAME, theirName = AdbPairing.CLIENT_NAME, password = "482915".toByteArray() + exported)
                val inp = DataInputStream(tls.inputStream); val out = DataOutputStream(tls.outputStream)
                AdbPairing.writePacket(out, AdbPairing.SPAKE2_MSG, spake.message)
                AdbPairing.readPacket(inp, AdbPairing.SPAKE2_MSG)
                then(plain, tls, inp)
            }
            val e = runCatching { AdbPairing(phone, keying) { phone.sslContext(conscrypt) }.pair("127.0.0.1", srv.localPort, "482915", timeoutMs = 5_000) }.exceptionOrNull()
            t.join(10_000)
            return e ?: AssertionError("paired")
        }
    }

    private fun assertLost(e: Throwable) {
        assertTrue("$e", e is IOException)
        assertFalse("told as a wrong code: $e", e is AdbPairing.WrongCode || e is SSLException)
    }

    @Test fun aWatchThatFallsSilent() {
        val over = CountDownLatch(1)
        try { assertLost(pairWithAWatchThat { _, _, _ -> over.await(8, TimeUnit.SECONDS) }) } finally { over.countDown() }
    }

    @Test fun aConnectionTornDown() = assertLost(pairWithAWatchThat { plain, _, inp ->
        AdbPairing.readPacket(inp, AdbPairing.PEER_INFO)
        plain.setSoLinger(true, 0); plain.close()
    })

    @Test fun aWatchThatLeavesPairNewDevice() {
        val e = pairWithAWatchThat { _, tls, inp -> AdbPairing.readPacket(inp, AdbPairing.PEER_INFO); tls.close() }
        assertTrue("$e", e is AdbPairing.WrongCode)
    }
}
