package com.noor.app.watchinstall.adb

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAKeyGenParameterSpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509ExtendedTrustManager

/**
 * (0.35) The phone's key for adb on the watch: an RSA key of 2048 bits, as adb's own. The watch learns its public half
 * when the user pairs (Wireless debugging → Pair new device), and from then on lets the phone in with it, for as long as
 * the pairing lasts. Its certificate (self-signed: adb looks at the key only) is made here, without a library.
 *
 * Adapted from Shizuku's AdbKey.kt (Apache License 2.0, © RikkaW and RikkaApps) and adb's crypto/rsa_2048_key.cpp
 * (Apache License 2.0, © The Android Open Source Project).
 */
class AdbKey(val privateKey: RSAPrivateCrtKey) {
    val publicKey: RSAPublicKey = KeyFactory.getInstance("RSA")
        .generatePublic(RSAPublicKeySpec(privateKey.modulus, privateKey.publicExponent)) as RSAPublicKey

    val certificate: X509Certificate by lazy { selfSigned(privateKey, publicKey) }

    /** The key as the watch keeps it: adb's binary form in base64, a space, a name (here "minhad@phone"), and a NUL. */
    fun adbPublicKey(name: String = NAME): ByteArray = (Base64.getEncoder().encodeToString(androidPubkey(publicKey)) + " " + name + "\u0000").toByteArray()

    /** For adb's TLS (pairing and connection): this key and certificate; any certificate from the watch is accepted. */
    fun sslContext(provider: java.security.Provider? = null): SSLContext =
        (if (provider == null) SSLContext.getInstance("TLSv1.3") else SSLContext.getInstance("TLSv1.3", provider))
            .apply { init(arrayOf(keyManager()), arrayOf(TrustAll), SecureRandom()) }

    /**
     * For a watch in adb's older mode (adb tcpip, no pairing): the token it sends, signed as adb signs it (the token taken
     * as a SHA-1 digest, PKCS#1 v1.5).
     */
    fun signToken(token: ByteArray): ByteArray = Signature.getInstance("NONEwithRSA").run {
        initSign(privateKey); update(SHA1_DIGEST_INFO); update(token); sign()
    }

    private fun keyManager() = object : X509ExtendedKeyManager() {
        override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = ALIAS
        override fun chooseEngineClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, engine: SSLEngine?) = ALIAS
        override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?) = ALIAS
        override fun chooseEngineServerAlias(keyType: String?, issuers: Array<out Principal>?, engine: SSLEngine?) = ALIAS
        override fun getCertificateChain(alias: String?): Array<X509Certificate>? = if (alias == ALIAS) arrayOf(certificate) else null
        override fun getPrivateKey(alias: String?): PrivateKey? = if (alias == ALIAS) privateKey else null
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) = arrayOf(ALIAS)
        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?) = arrayOf(ALIAS)
    }

    /** adb checks the watch's certificate by nothing but the pairing itself (the code): so does Minhad. */
    @android.annotation.SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private object TrustAll : X509ExtendedTrustManager() {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) {}
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) {}
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    companion object {
        const val NAME = "minhad@phone"
        private const val ALIAS = "adbkey"
        private val SHA1_DIGEST_INFO = byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14)

        fun generate(): AdbKey = KeyPairGenerator.getInstance("RSA").run {
            initialize(RSAKeyGenParameterSpec(2048, RSAKeyGenParameterSpec.F4), SecureRandom())
            AdbKey(generateKeyPair().private as RSAPrivateCrtKey)
        }

        fun fromPkcs8(der: ByteArray): AdbKey = AdbKey(KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(der)) as RSAPrivateCrtKey)

        /**
         * adb's binary form of an RSA public key (system/core/libcrypto_utils/android_pubkey.cpp): the size in 32-bit
         * words, n0inv = −1/n mod 2³², the modulus and R² mod n (R = 2²⁰⁴⁸) little-endian, and the exponent.
         */
        fun androidPubkey(key: RSAPublicKey): ByteArray {
            val n = key.modulus
            require(n.bitLength() <= 2048) { "adb keys are 2048 bits" }
            val r32 = BigInteger.ONE.shiftLeft(32)
            val n0inv = r32.subtract(n.mod(r32).modInverse(r32)).mod(r32)
            val rr = BigInteger.ONE.shiftLeft(2048).modPow(BigInteger.valueOf(2), n)
            return ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(64); putInt(n0inv.toInt())
                put(littleEndian(n, 256)); put(littleEndian(rr, 256))
                putInt(key.publicExponent.toInt())
            }.array()
        }

        /** The modulus and exponent of a key in adb's binary form (to check [androidPubkey], and a peer's key). */
        fun parseAndroidPubkey(b: ByteArray): Pair<BigInteger, BigInteger>? = runCatching {
            val buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
            if (b.size != 524 || buf.int != 64) return null
            buf.int
            val n = ByteArray(256).also { buf.get(it) }
            buf.position(buf.position() + 256)
            BigInteger(1, n.reversedArray()) to BigInteger.valueOf(buf.int.toLong() and 0xffffffffL)
        }.getOrNull()

        private fun littleEndian(v: BigInteger, size: Int): ByteArray {
            val be = v.toByteArray()
            return ByteArray(size) { i -> val j = be.size - 1 - i; if (j >= 0) be[j] else 0 }
        }

        /** A self-signed X.509 v3 certificate, CN=00 (as Shizuku's), from 2020 to 2049, signed with SHA-256 and RSA. */
        internal fun selfSigned(priv: PrivateKey, pub: RSAPublicKey): X509Certificate {
            val sha256WithRsa = Der.seq(Der.oid(1, 2, 840, 113549, 1, 1, 11), Der.NULL)
            val name = Der.seq(Der.set(Der.seq(Der.oid(2, 5, 4, 3), Der.utf8("00"))))
            val tbs = Der.seq(
                Der.explicit(0, Der.integer(BigInteger.valueOf(2))),
                Der.integer(BigInteger.ONE),
                sha256WithRsa,
                name,
                Der.seq(Der.utcTime("200101000000Z"), Der.utcTime("491231235959Z")),
                name,
                pub.encoded,
            )
            val sig = Signature.getInstance("SHA256withRSA").run { initSign(priv); update(tbs); sign() }
            val der = Der.seq(tbs, sha256WithRsa, Der.bitString(sig))
            return CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate
        }
    }
}

/** Just enough DER for a certificate. */
internal object Der {
    val NULL = byteArrayOf(0x05, 0x00)
    fun tlv(tag: Int, body: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        write(tag)
        val n = body.size
        when {
            n < 0x80 -> write(n)
            n < 0x100 -> { write(0x81); write(n) }
            n < 0x10000 -> { write(0x82); write(n shr 8); write(n and 0xff) }
            else -> { write(0x83); write(n shr 16); write((n shr 8) and 0xff); write(n and 0xff) }
        }
        write(body)
    }.toByteArray()
    fun seq(vararg parts: ByteArray) = tlv(0x30, parts.fold(ByteArray(0)) { a, b -> a + b })
    fun set(vararg parts: ByteArray) = tlv(0x31, parts.fold(ByteArray(0)) { a, b -> a + b })
    fun integer(v: BigInteger) = tlv(0x02, v.toByteArray())
    fun utf8(s: String) = tlv(0x0c, s.toByteArray())
    fun utcTime(s: String) = tlv(0x17, s.toByteArray(Charsets.US_ASCII))
    fun bitString(b: ByteArray) = tlv(0x03, byteArrayOf(0) + b)
    fun explicit(n: Int, inner: ByteArray) = tlv(0xa0 or n, inner)
    fun oid(vararg arcs: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (a in arcs.drop(2)) {
            val chunks = mutableListOf<Int>(); var v = a
            do { chunks.add(0, v and 0x7f); v = v ushr 7 } while (v > 0)
            chunks.forEachIndexed { i, c -> out.write(if (i < chunks.size - 1) c or 0x80 else c) }
        }
        return tlv(0x06, out.toByteArray())
    }
}
