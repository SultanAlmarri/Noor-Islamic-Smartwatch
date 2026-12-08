package com.noor.app.watchinstall.adb

import org.conscrypt.Conscrypt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.InetAddress
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/**
 * (0.35) Minhad's pairing against the real thing: the SDK's adb program (BoringSSL's SPAKE2, adb's own TLS and
 * packets) pairs, with `adb pair`, with Minhad's code playing the watch's side. Both sides of an exchange run the same
 * code (only the roles differ: Alice and Bob, M and N), so a pairing that completes here checks the points, the
 * password, the key derivation, the cipher and the packets. On the JVM, TLS's keying material comes from Conscrypt (as
 * it does on Android, where the phone asks for it through android.net.ssl.SSLSockets).
 *
 * Skipped where there is no Android SDK. A JVM test, not a device test: the watch's adb is the same program as the
 * SDK's, but this does not show that a Galaxy Watch lets the phone pair or install.
 */
class AdbPairingInteropTest {
    private val conscrypt = Conscrypt.newProvider()
    private val keying = KeyingMaterial { s, label, n -> Conscrypt.exportKeyingMaterial(s, label, null, n) }

    private fun server(key: AdbKey): SSLServerSocket =
        (key.sslContext(conscrypt).serverSocketFactory.createServerSocket(0, 1, InetAddress.getLoopbackAddress()) as SSLServerSocket)
            .apply { enabledProtocols = arrayOf("TLSv1.3"); needClientAuth = true }

    /** Minhad's side of the pairing as the watch: one connection, its result. */
    private fun serveOnce(srv: SSLServerSocket, key: AdbKey, code: String): CompletableFuture<Result<AdbPairing.PeerInfo>> {
        val result = CompletableFuture<Result<AdbPairing.PeerInfo>>()
        thread(isDaemon = true) {
            result.complete(runCatching {
                srv.accept().use { s -> (s as SSLSocket).startHandshake(); AdbPairing(key, keying).exchange(s, code.toByteArray(), client = false) }
            })
        }
        return result
    }

    @Test fun theRealAdbPairsWithMinhad() {
        assumeTrue("no Android SDK here", AdbTool.binary != null)
        val home = Files.createTempDirectory("adbpair").toFile()
        val port = AdbTool.freePort()
        val srv = server(AdbKey.generate())
        try {
            val result = serveOnce(srv, AdbKey.generate(), "482915")
            val (_, out) = AdbTool.run(home, port, "pair", "127.0.0.1:${srv.localPort}", "482915")
            val peer = result.get(90, TimeUnit.SECONDS).getOrThrow()
            assertTrue("adb said: $out", out.contains("Successfully paired"))
            assertTrue("adb said: $out", out.contains("minhad-test-device"))
            // What adb sent is its public key, in its own form, as its adbkey.pub has it.
            assertEquals(AdbPairing.TYPE_RSA_PUB_KEY, peer.type)
            val sent = peer.text.substringBefore(' ')
            assertEquals(AdbTool.androidDir(home).resolve("adbkey.pub").readText().trim().substringBefore(' '), sent)
            assertTrue(AdbKey.parseAndroidPubkey(Base64.getDecoder().decode(sent)) != null)
        } finally {
            AdbTool.run(home, port, "kill-server", timeoutS = 20)
            srv.close(); home.deleteRecursively()
        }
    }

    @Test fun aWrongCodeFailsOnBothSides() {
        assumeTrue("no Android SDK here", AdbTool.binary != null)
        val home = Files.createTempDirectory("adbpair").toFile()
        val port = AdbTool.freePort()
        val srv = server(AdbKey.generate())
        try {
            val result = serveOnce(srv, AdbKey.generate(), "482915")
            val (_, out) = AdbTool.run(home, port, "pair", "127.0.0.1:${srv.localPort}", "482916")
            val r = result.get(90, TimeUnit.SECONDS)
            assertFalse("adb said: $out", out.contains("Successfully paired"))
            assertTrue("Minhad's side: $r", r.exceptionOrNull() is AdbPairing.WrongCode)
        } finally {
            AdbTool.run(home, port, "kill-server", timeoutS = 20)
            srv.close(); home.deleteRecursively()
        }
    }

    /** The phone's side (the client, Alice) against the watch's (as above), both Minhad's: right code, then wrong. */
    @Test fun minhadsClientPairs() {
        val phone = AdbKey.generate()
        for ((code, typed) in listOf("103957" to "103957", "103957" to "103958")) {
            val srv = server(AdbKey.generate())
            try {
                val watch = serveOnce(srv, AdbKey.generate(), code)
                val mine = runCatching { AdbPairing(phone, keying) { phone.sslContext(conscrypt) }.pair("127.0.0.1", srv.localPort, typed) }
                val theirs = watch.get(60, TimeUnit.SECONDS)
                if (code == typed) {
                    assertEquals(AdbPairing.TYPE_DEVICE_GUID, mine.getOrThrow().type)
                    assertEquals("minhad-test-device", mine.getOrThrow().text)
                    assertEquals(String(phone.adbPublicKey()).trimEnd('\u0000'), theirs.getOrThrow().text)
                } else {
                    assertTrue("phone: $mine", mine.exceptionOrNull() is AdbPairing.WrongCode)
                    assertTrue("watch: $theirs", theirs.exceptionOrNull() is AdbPairing.WrongCode)
                }
            } finally { srv.close() }
        }
    }
}
