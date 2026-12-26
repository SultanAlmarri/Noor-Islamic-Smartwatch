package com.noor.app.watchinstall.adb

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLSocket

/**
 * (0.35) Android's Wireless debugging pairing, as adb does it (packages/modules/adb/pairing_connection and
 * pairing_auth, Apache License 2.0, © The Android Open Source Project; the client's shape after Shizuku's
 * AdbPairingClient.kt, Apache License 2.0, © RikkaW and RikkaApps):
 *
 * 1. TLS 1.3 to the pairing port the watch shows under "Pair new device" (any certificate on either side);
 * 2. the password is the six-digit code followed by 64 bytes exported from that TLS session (label "adb-label\0"),
 *    so the exchange is bound to this very connection;
 * 3. each side sends its SPAKE2 message ([Spake2], client = Alice) in a packet: version 1, type 0, length (big-endian);
 * 4. from the shared key, HKDF-SHA256 ("adb pairing_auth aes-128-gcm key") gives an AES-128-GCM key, and each side sends
 *    its PeerInfo (8192 bytes: a type and the data; ours is the phone's adb public key) sealed with it, type 1. A wrong
 *    code gives each side a different key, and the other's PeerInfo cannot be opened.
 *
 * After this the watch knows the phone's key, and lets it connect ([AdbConnection]).
 */
class AdbPairing(private val key: AdbKey, private val keying: KeyingMaterial, private val tls: () -> javax.net.ssl.SSLContext = { key.sslContext() }) {

    /** The code did not match: the other side's PeerInfo could not be opened, or it closed the connection. */
    class WrongCode(message: String) : IOException(message)

    /** What the other side sent: [type] 0 an adb public key (from a computer or phone), 1 a device's GUID (from a watch). */
    class PeerInfo(val type: Int, val data: ByteArray) {
        /** The data up to its first NUL, as text. */
        val text: String get() = String(data, 0, data.indexOf(0.toByte()).let { if (it < 0) data.size else it })
        fun bytes(): ByteArray = ByteArray(PEER_INFO_SIZE).also { it[0] = type.toByte(); data.copyInto(it, 1, 0, minOf(data.size, PEER_INFO_SIZE - 1)) }
    }

    /** Pairs with the watch's pairing service at [host]:[port] with the code the watch shows. Returns what the watch sent. */
    fun pair(host: String, port: Int, code: String, timeoutMs: Int = 20_000): PeerInfo {
        val plain = Socket().apply { soTimeout = timeoutMs; tcpNoDelay = true; connect(InetSocketAddress(host, port), timeoutMs) }
        try {
            val ssl = tls().socketFactory.createSocket(plain, host, port, true) as SSLSocket
            ssl.use {
                it.enabledProtocols = arrayOf("TLSv1.3")
                it.startHandshake()
                return exchange(it, code.trim().toByteArray(), client = true)
            }
        } finally {
            runCatching { plain.close() }
        }
    }

    /**
     * The exchange over a TLS socket whose handshake is done, as the client ([client], what the phone is) or as the
     * server (what the watch is: used by the tests, to pair the real adb program with this code).
     */
    fun exchange(ssl: SSLSocket, code: ByteArray, client: Boolean): PeerInfo {
        val exported = keying.export(ssl, EXPORT_LABEL, EXPORT_SIZE)
        require(exported.size == EXPORT_SIZE) { "TLS gave ${exported.size} bytes of keying material" }
        val spake = Spake2(alice = client, myName = if (client) CLIENT_NAME else SERVER_NAME, theirName = if (client) SERVER_NAME else CLIENT_NAME,
            password = code + exported)
        val out = DataOutputStream(ssl.outputStream.buffered())
        val inp = DataInputStream(ssl.inputStream.buffered())
        writePacket(out, SPAKE2_MSG, spake.message)
        val theirs = try { readPacket(inp, SPAKE2_MSG) } catch (e: java.io.EOFException) { throw WrongCode("closed before its message") }
        val shared = spake.finish(theirs) ?: throw IOException("the other side's message is not a point")
        val cipher = PairingCipher(shared)
        val mine = PeerInfo(if (client) TYPE_RSA_PUB_KEY else TYPE_DEVICE_GUID, if (client) key.adbPublicKey() else "minhad-test-device\u0000".toByteArray())
        writePacket(out, PEER_INFO, cipher.encrypt(mine.bytes()))
        // (26 December 2026) The other side sends its PeerInfo before it reads ours, so with a wrong code it comes, and
        // cannot be opened (below). One that never comes says nothing of the code: the watch closed "Pair new device", whose
        // next code is another one, or the connection was lost, which was told as a wrong code too until 0.37.
        val sealed = try { readPacket(inp, PEER_INFO) } catch (e: java.io.EOFException) { throw WrongCode("closed before its PeerInfo") }
        catch (e: IOException) { throw IOException("lost before its PeerInfo: ${e.message}", e) }
        val opened = cipher.decrypt(sealed) ?: throw WrongCode("its PeerInfo could not be opened")
        if (opened.size != PEER_INFO_SIZE) throw IOException("PeerInfo of ${opened.size} bytes")
        return PeerInfo(opened[0].toInt() and 0xff, opened.copyOfRange(1, PEER_INFO_SIZE))
    }

    companion object {
        const val EXPORT_LABEL = "adb-label\u0000"
        const val EXPORT_SIZE = 64
        const val PEER_INFO_SIZE = 8192
        const val TYPE_RSA_PUB_KEY = 0
        const val TYPE_DEVICE_GUID = 1
        internal const val SPAKE2_MSG = 0
        internal const val PEER_INFO = 1
        private const val VERSION = 1
        private const val MAX_PAYLOAD = PEER_INFO_SIZE * 2
        /** adb's names for the two sides, with the C string's NUL. */
        internal val CLIENT_NAME = "adb pair client\u0000".toByteArray()
        internal val SERVER_NAME = "adb pair server\u0000".toByteArray()

        internal fun writePacket(out: DataOutputStream, type: Int, payload: ByteArray) {
            out.writeByte(VERSION); out.writeByte(type); out.writeInt(payload.size); out.write(payload); out.flush()
        }

        internal fun readPacket(inp: DataInputStream, type: Int): ByteArray {
            val version = inp.readUnsignedByte()
            val t = inp.readUnsignedByte()
            val size = inp.readInt()
            if (version != VERSION) throw IOException("pairing packet version $version")
            if (t != type) throw IOException("pairing packet of type $t, not $type")
            if (size <= 0 || size > MAX_PAYLOAD) throw IOException("pairing packet of $size bytes")
            return ByteArray(size).also { inp.readFully(it) }
        }
    }
}

/** RFC 5705 keying material from a TLS socket: Android's SSLSockets on a phone (Android 12+), Conscrypt in the tests. */
fun interface KeyingMaterial {
    fun export(socket: SSLSocket, label: String, length: Int): ByteArray
}

/**
 * adb's Aes128Gcm (pairing_auth/aes_128_gcm.cpp): the key from HKDF-SHA256 of the SPAKE2 key (no salt), and a 12-byte
 * nonce that starts with the count of messages sealed (or opened) so far, little-endian.
 */
internal class PairingCipher(keyMaterial: ByteArray) {
    private val key = SecretKeySpec(hkdfSha256(keyMaterial, "adb pairing_auth aes-128-gcm key".toByteArray(), 16), "AES")
    private var sealed = 0L
    private var opened = 0L

    fun encrypt(data: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce(sealed++)))
        doFinal(data)
    }

    fun decrypt(data: ByteArray): ByteArray? = runCatching {
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce(opened)))
            doFinal(data)
        }.also { opened++ }
    }.getOrNull()

    private fun nonce(n: Long) = ByteArray(12).also { for (i in 0 until 8) it[i] = (n ushr (8 * i)).toByte() }

    companion object {
        /** HKDF (RFC 5869) with SHA-256 and no salt (a salt of zeros, as HMAC pads an empty key). */
        fun hkdfSha256(ikm: ByteArray, info: ByteArray, length: Int): ByteArray {
            val prk = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(ByteArray(32), "HmacSHA256")); doFinal(ikm) }
            val out = java.io.ByteArrayOutputStream()
            var t = ByteArray(0); var i = 1
            while (out.size() < length) {
                t = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(prk, "HmacSHA256")); update(t); update(info); update(i.toByte()); doFinal() }
                out.write(t); i++
            }
            return out.toByteArray().copyOf(length)
        }
    }
}
