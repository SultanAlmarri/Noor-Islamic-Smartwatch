package com.noor.app.watchinstall.adb

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import kotlin.random.Random

/**
 * (0.35) adb's messages, and the phone's side of a connection and an install against a stand-in for the watch's adb,
 * written here from adb's protocol.txt (CNXN, STLS and TLS 1.3 with the paired key, OPEN, WRTE/OKAY, CLSE). The stand-in
 * is the test's own reading of the protocol: only a real watch (or an emulator: tools/devicetest/watch_wifi_install.sh)
 * shows that the watch's adb answers the same way.
 */
class AdbConnectionTest {
    @Test fun messageLayout() {
        val m = AdbMessage(AdbMessage.CNXN, AdbMessage.VERSION, 4096, "host::\u0000".toByteArray())
        val b = m.toBytes()
        assertEquals(24 + 7, b.size)
        // The command reads as its name in ASCII; the magic is its complement; the checksum is the bytes' sum.
        assertEquals("CNXN", String(b, 0, 4))
        val h = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(AdbMessage.CNXN, h.int); assertEquals(0x01000001, h.int); assertEquals(4096, h.int); assertEquals(7, h.int)
        assertEquals("host::".sumOf { it.code }, h.int)
        assertEquals(AdbMessage.CNXN xor -1, h.int)
        assertEquals("OKAY", String(AdbMessage(AdbMessage.OKAY, 1, 2).toBytes(), 0, 4))
        assertEquals("WRTE", String(AdbMessage(AdbMessage.WRTE, 1, 2).toBytes(), 0, 4))
        assertEquals("STLS", String(AdbMessage(AdbMessage.STLS, 1, 2).toBytes(), 0, 4))
        // Read back; a broken magic is refused.
        val back = AdbMessage.read(DataInputStream(b.inputStream()))
        assertEquals(AdbMessage.CNXN, back.command); assertArrayEquals("host::\u0000".toByteArray(), back.data)
        val broken = b.copyOf().also { it[20] = 0 }
        assertTrue(runCatching { AdbMessage.read(DataInputStream(broken.inputStream())) }.isFailure)
        assertTrue(AdbConnection.succeeded("Success\n")); assertFalse(AdbConnection.succeeded("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: …]"))
    }

    @Test fun installsOverTls() {
        val phone = AdbKey.generate()
        val watch = AdbKey.generate()
        val apk = Random(7).nextBytes(700_000)
        val srv = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val got = CompletableFuture<Pair<String, ByteArray>>()
        thread(isDaemon = true) {
            got.complete(runCatching { srv.accept().use { s -> fakeAdbd(s, watch, phone) } }.getOrElse { "error: $it" to ByteArray(0) })
        }
        val sent = mutableListOf<Long>()
        val answer = AdbConnection.connect("127.0.0.1", srv.localPort, phone).use { c ->
            assertTrue(c.banner.startsWith("device::"))
            c.install(apk.inputStream(), apk.size.toLong()) { sent += it }
        }
        val (service, received) = got.get(30, TimeUnit.SECONDS)
        assertEquals("exec:cmd package install -r -S ${apk.size}", service)
        assertArrayEquals(apk, received)
        assertEquals("Success", answer)
        assertEquals(apk.size.toLong(), sent.last())
        assertTrue("sent in pieces no larger than the watch takes", sent.zipWithNext { a, b -> b - a }.all { it <= 65536 })
        srv.close()
    }

    /** The watch's adb as protocol.txt describes it, for Wireless debugging: TLS, and only the paired key let in. */
    private fun fakeAdbd(s: Socket, own: AdbKey, paired: AdbKey): Pair<String, ByteArray> {
        val plainIn = DataInputStream(s.getInputStream())
        val cnxn = AdbMessage.read(plainIn)
        check(cnxn.command == AdbMessage.CNXN)
        s.getOutputStream().write(AdbMessage(AdbMessage.STLS, AdbMessage.STLS_VERSION, 0).toBytes())
        check(AdbMessage.read(plainIn).command == AdbMessage.STLS)
        val ssl = own.sslContext().socketFactory.createSocket(s, "localhost", s.port, true) as SSLSocket
        ssl.useClientMode = false; ssl.needClientAuth = true; ssl.enabledProtocols = arrayOf("TLSv1.3")
        ssl.startHandshake()
        check(ssl.session.peerCertificates[0].publicKey == paired.publicKey) { "not the paired key" }
        val inp = DataInputStream(ssl.inputStream); val out = ssl.outputStream
        out.write(AdbMessage(AdbMessage.CNXN, AdbMessage.VERSION, 65536, "device::ro.product.name=test;features=cmd\u0000".toByteArray()).toBytes())
        val open = AdbMessage.read(inp)
        check(open.command == AdbMessage.OPEN)
        val service = String(open.data).trimEnd('\u0000')
        val size = service.substringAfterLast(' ').toInt()
        val local = 77
        out.write(AdbMessage(AdbMessage.OKAY, local, open.arg0).toBytes())
        val data = ByteArrayOutputStream()
        while (data.size() < size) {
            val m = AdbMessage.read(inp)
            check(m.command == AdbMessage.WRTE && m.arg0 == open.arg0 && m.arg1 == local)
            check(m.data.size <= 65536)
            data.write(m.data)
            out.write(AdbMessage(AdbMessage.OKAY, local, open.arg0).toBytes())
        }
        out.write(AdbMessage(AdbMessage.WRTE, local, open.arg0, "Success\n".toByteArray()).toBytes())
        check(AdbMessage.read(inp).command == AdbMessage.OKAY)
        out.write(AdbMessage(AdbMessage.CLSE, local, open.arg0).toBytes())
        runCatching { AdbMessage.read(inp) }
        return service to data.toByteArray()
    }
}
