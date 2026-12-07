package com.noor.app.watchinstall.adb

import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.net.ssl.SSLSocket

/** One adb message: a 24-byte header (little-endian) and its data (protocol.txt in adb's sources). */
class AdbMessage(val command: Int, val arg0: Int, val arg1: Int, val data: ByteArray = ByteArray(0)) {
    fun toBytes(): ByteArray = ByteBuffer.allocate(HEADER + data.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        putInt(command); putInt(arg0); putInt(arg1); putInt(data.size); putInt(checksum(data)); putInt(command.inv())
        put(data)
    }.array()

    override fun toString() = "${name(command)}($arg0, $arg1, ${data.size} bytes)"

    companion object {
        const val HEADER = 24
        const val CNXN = 0x4e584e43
        const val AUTH = 0x48545541
        const val OPEN = 0x4e45504f
        const val OKAY = 0x59414b4f
        const val CLSE = 0x45534c43
        const val WRTE = 0x45545257
        const val STLS = 0x534c5453

        /** 0x01000001: the data's checksum need not be checked (adb since Android 9); 0x01000000 before. */
        const val VERSION = 0x01000001
        const val STLS_VERSION = 0x01000000
        const val AUTH_TOKEN = 1
        const val AUTH_SIGNATURE = 2
        const val AUTH_RSAPUBLICKEY = 3

        /** adb's "checksum": the sum of the data's bytes (still sent, for older devices). */
        fun checksum(data: ByteArray): Int { var s = 0; for (b in data) s += b.toInt() and 0xff; return s }

        fun name(c: Int) = when (c) { CNXN -> "CNXN"; AUTH -> "AUTH"; OPEN -> "OPEN"; OKAY -> "OKAY"; CLSE -> "CLSE"; WRTE -> "WRTE"; STLS -> "STLS"; else -> "0x%08x".format(c) }

        /** Reads one message; refuses a header whose magic is not the command's complement, or data larger than [max]. */
        fun read(inp: DataInputStream, max: Int = 1 shl 20): AdbMessage {
            val h = ByteArray(HEADER); inp.readFully(h)
            val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
            val command = b.int; val arg0 = b.int; val arg1 = b.int; val length = b.int; val check = b.int; val magic = b.int
            if (magic != command.inv()) throw IOException("bad adb header (${name(command)}, magic 0x%08x)".format(magic))
            if (length < 0 || length > max) throw IOException("adb message of $length bytes")
            val data = ByteArray(length); inp.readFully(data)
            return AdbMessage(command, arg0, arg1, data)
        }
    }
}

/**
 * (0.35) A connection to adb on the watch over Wi-Fi, after pairing ([AdbPairing]): CNXN, then (Wireless debugging) STLS
 * and TLS 1.3 with the phone's key as the client certificate (adb on the watch lets in only keys it has paired with),
 * then the watch's CNXN. Then a stream to `cmd package install`, which is fed the APK and answers "Success" or why not.
 *
 * Shaped after Shizuku's AdbClient.kt (Apache License 2.0, © RikkaW and RikkaApps) and adb's protocol.txt (Apache
 * License 2.0, © The Android Open Source Project). One stream at a time, each WRTE waiting for the watch's OKAY (no
 * "delayed_ack" is offered).
 */
class AdbConnection private constructor(private val socket: Socket) : Closeable {
    private var inp = DataInputStream(socket.getInputStream().buffered())
    private var out: OutputStream = socket.getOutputStream()
    private var tls: SSLSocket? = null
    /** The largest data the watch takes in one message (its CNXN's arg1). */
    var maxData = 4096; private set
    /** The watch's banner ("device::ro.product.name=…;features=…"). */
    var banner = ""; private set
    private var nextLocalId = 1

    private fun send(m: AdbMessage) { out.write(m.toBytes()); out.flush() }
    private fun read(): AdbMessage = AdbMessage.read(inp)

    private fun handshake(key: AdbKey, host: String, port: Int, tlsContext: javax.net.ssl.SSLContext) {
        send(AdbMessage(AdbMessage.CNXN, AdbMessage.VERSION, MAX_DATA, BANNER.toByteArray()))
        var m = read()
        if (m.command == AdbMessage.STLS) {
            send(AdbMessage(AdbMessage.STLS, AdbMessage.STLS_VERSION, 0))
            val ssl = tlsContext.socketFactory.createSocket(socket, host, port, true) as SSLSocket
            ssl.enabledProtocols = arrayOf("TLSv1.3")
            ssl.startHandshake()
            tls = ssl
            inp = DataInputStream(ssl.inputStream.buffered())
            out = ssl.outputStream
            m = read()
        } else if (m.command == AdbMessage.AUTH && m.arg0 == AdbMessage.AUTH_TOKEN) {
            // adb's older mode (adb tcpip): sign its token; if it does not know the key, offer it (the watch then asks).
            send(AdbMessage(AdbMessage.AUTH, AdbMessage.AUTH_SIGNATURE, 0, key.signToken(m.data)))
            m = read()
            if (m.command == AdbMessage.AUTH) {
                send(AdbMessage(AdbMessage.AUTH, AdbMessage.AUTH_RSAPUBLICKEY, 0, key.adbPublicKey()))
                m = read()
            }
        }
        if (m.command != AdbMessage.CNXN) throw IOException("the watch answered ${AdbMessage.name(m.command)}, not CNXN")
        maxData = m.arg1.coerceIn(4096, MAX_DATA)
        banner = String(m.data).trimEnd('\u0000')
    }

    /**
     * Installs the APK of [size] bytes from [apk] (`cmd package install -S`). [progress] gets the bytes sent so far.
     * Returns the package manager's answer ("Success", or "Failure [INSTALL_FAILED_…: …]").
     */
    fun install(apk: InputStream, size: Long, progress: (Long) -> Unit = {}): String {
        val local = nextLocalId++
        send(AdbMessage(AdbMessage.OPEN, local, 0, "exec:cmd package install -r -S $size\u0000".toByteArray()))
        var m = read()
        if (m.command == AdbMessage.CLSE) throw IOException("the watch refused to open the installer")
        if (m.command != AdbMessage.OKAY) throw IOException("the watch answered ${AdbMessage.name(m.command)} to OPEN")
        val remote = m.arg0
        val answer = StringBuilder()
        val buf = ByteArray(maxData)
        var sent = 0L
        while (sent < size) {
            val n = apk.read(buf, 0, minOf(buf.size.toLong(), size - sent).toInt())
            if (n < 0) throw IOException("the APK ended after $sent of $size bytes")
            send(AdbMessage(AdbMessage.WRTE, local, remote, buf.copyOf(n)))
            sent += n
            progress(sent)
            // Wait for this write's OKAY (anything the installer says meanwhile is kept and acknowledged).
            while (true) {
                m = read()
                when (m.command) {
                    AdbMessage.OKAY -> break
                    AdbMessage.WRTE -> { answer.append(String(m.data)); send(AdbMessage(AdbMessage.OKAY, local, remote)) }
                    AdbMessage.CLSE -> return answer.toString().trim().ifEmpty { "Failure [the watch closed the installer after $sent bytes]" }
                    else -> throw IOException("unexpected ${AdbMessage.name(m.command)} while sending")
                }
            }
        }
        // Then its answer, until it closes the stream.
        while (true) {
            m = read()
            when (m.command) {
                AdbMessage.WRTE -> { answer.append(String(m.data)); send(AdbMessage(AdbMessage.OKAY, local, remote)) }
                AdbMessage.CLSE -> { runCatching { send(AdbMessage(AdbMessage.CLSE, local, remote)) }; break }
                AdbMessage.OKAY -> {}
                else -> throw IOException("unexpected ${AdbMessage.name(m.command)} after sending")
            }
        }
        return answer.toString().trim()
    }

    /** Runs [command] on the watch (`exec:`, as `adb exec-out`) and returns what it printed. */
    fun exec(command: String): String {
        val local = nextLocalId++
        send(AdbMessage(AdbMessage.OPEN, local, 0, "exec:$command\u0000".toByteArray()))
        var m = read()
        if (m.command != AdbMessage.OKAY) throw IOException("the watch answered ${AdbMessage.name(m.command)} to OPEN")
        val remote = m.arg0
        val out = StringBuilder()
        while (true) {
            m = read()
            when (m.command) {
                AdbMessage.WRTE -> { out.append(String(m.data)); send(AdbMessage(AdbMessage.OKAY, local, remote)) }
                AdbMessage.CLSE -> { runCatching { send(AdbMessage(AdbMessage.CLSE, local, remote)) }; break }
                AdbMessage.OKAY -> {}
                else -> throw IOException("unexpected ${AdbMessage.name(m.command)} from $command")
            }
        }
        return out.toString().trim()
    }

    override fun close() {
        runCatching { tls?.close() }
        runCatching { socket.close() }
    }

    companion object {
        /** What the phone asks for in one message, and offers to take. */
        const val MAX_DATA = 256 * 1024
        /** The phone as adb's host; it offers no features (no shell protocol, no delayed acknowledgements). */
        const val BANNER = "host::\u0000"

        fun connect(host: String, port: Int, key: AdbKey, timeoutMs: Int = 20_000, tlsContext: javax.net.ssl.SSLContext = key.sslContext()): AdbConnection {
            val s = Socket().apply { soTimeout = 300_000; tcpNoDelay = true; connect(InetSocketAddress(host, port), timeoutMs) }
            val c = AdbConnection(s)
            try { c.handshake(key, host, port, tlsContext) } catch (e: Exception) { c.close(); throw e }
            return c
        }

        /** Whether the package manager's answer means the APK was installed. */
        fun succeeded(answer: String): Boolean = answer.lineSequence().any { it.trim() == "Success" }
    }
}
