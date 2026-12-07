package com.noor.app.watchinstall.adb

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom

/*
 * (0.35) The password exchange of Android's Wireless debugging pairing, in Kotlin: BoringSSL's SPAKE2 over Ed25519
 * (crypto/curve25519/spake25519.cc, Apache License 2.0, © The BoringSSL Authors), as adb uses it
 * (packages/modules/adb/pairing_auth, Apache License 2.0, © The Android Open Source Project). Written from those
 * sources so the phone needs no native library; checked against BoringSSL's own tables of its M and N points
 * (Spake2Test) and against the real adb program pairing with it (AdbPairingInteropTest).
 *
 * Not constant-time: a pairing is one exchange, over a connection the user opened a minute ago, for a code the
 * watch shows once.
 */

/** Ed25519's group: points in extended coordinates (X:Y:Z:T), x = X/Z, y = Y/Z, x·y = T/Z. */
internal object Ed25519 {
    val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    /** The order of the prime-order subgroup. */
    val L: BigInteger = BigInteger.ONE.shiftLeft(252).add(BigInteger("27742317777372353535851937790883648493"))
    private val D: BigInteger = BigInteger.valueOf(-121665).mod(P).multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P)
    private val D2: BigInteger = D.shiftLeft(1).mod(P)
    private val SQRT_M1: BigInteger = BigInteger.valueOf(2).modPow(P.subtract(BigInteger.ONE).shiftRight(2), P)

    class Point(val x: BigInteger, val y: BigInteger, val z: BigInteger, val t: BigInteger)

    val IDENTITY = Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)

    /** The base point: y = 4/5, x even. */
    val BASE: Point = run {
        val y = BigInteger.valueOf(4).multiply(BigInteger.valueOf(5).modInverse(P)).mod(P)
        val enc = toLittleEndian(y)
        decode(enc) ?: error("base point")
    }

    private fun m(a: BigInteger, b: BigInteger) = a.multiply(b).mod(P)

    /** a + b (the unified formula for a = −1: also right for doubling). */
    fun add(a: Point, b: Point): Point {
        val aa = m(a.y.subtract(a.x), b.y.subtract(b.x))
        val bb = m(a.y.add(a.x), b.y.add(b.x))
        val cc = m(m(a.t, D2), b.t)
        val dd = m(a.z.shiftLeft(1), b.z)
        val e = bb.subtract(aa); val f = dd.subtract(cc); val g = dd.add(cc); val h = bb.add(aa)
        return Point(m(e, f), m(g, h), m(f, g), m(e, h))
    }

    fun negate(a: Point) = Point(P.subtract(a.x).mod(P), a.y, a.z, P.subtract(a.t).mod(P))

    /** k·a for any k ≥ 0 (the integer itself, not reduced modulo [L]: the points here need not be of prime order). */
    fun multiply(k: BigInteger, a: Point): Point {
        require(k.signum() >= 0)
        var r = IDENTITY
        for (i in k.bitLength() - 1 downTo 0) {
            r = add(r, r)
            if (k.testBit(i)) r = add(r, a)
        }
        return r
    }

    fun affine(a: Point): Pair<BigInteger, BigInteger> {
        val zi = a.z.modInverse(P)
        return m(a.x, zi) to m(a.y, zi)
    }

    /** The standard 32-byte encoding: y little-endian, the top bit the parity of x. */
    fun encode(a: Point): ByteArray {
        val (x, y) = affine(a)
        val out = toLittleEndian(y)
        if (x.testBit(0)) out[31] = (out[31].toInt() or 0x80).toByte()
        return out
    }

    /** The point [s] encodes, or null if it is none. */
    fun decode(s: ByteArray): Point? {
        if (s.size != 32) return null
        val b = s.copyOf()
        val sign = (b[31].toInt() ushr 7) and 1
        b[31] = (b[31].toInt() and 0x7f).toByte()
        val y = fromLittleEndian(b)
        if (y >= P) return null
        val yy = m(y, y)
        val u = yy.subtract(BigInteger.ONE).mod(P)
        val v = m(D, yy).add(BigInteger.ONE).mod(P)
        val x2 = m(u, v.modInverse(P))
        var x = x2.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3), P)
        if (m(x, x) != x2) x = m(x, SQRT_M1)
        if (m(x, x) != x2) return null
        if ((if (x.testBit(0)) 1 else 0) != sign) x = P.subtract(x).mod(P)
        return Point(x, y, BigInteger.ONE, m(x, y))
    }

    fun toLittleEndian(n: BigInteger): ByteArray {
        val be = n.toByteArray()
        val out = ByteArray(32)
        for (i in be.indices) { val j = be.size - 1 - i; if (i < 32) out[i] = be[j] }
        return out
    }

    fun fromLittleEndian(b: ByteArray): BigInteger = BigInteger(1, b.reversedArray())
}

/**
 * One side of a SPAKE2 exchange, as BoringSSL's SPAKE2_generate_msg and SPAKE2_process_msg (with its "password scalar
 * hack" on, as adb leaves it). [privateSeed]: 64 random bytes (given only by tests).
 */
internal class Spake2(
    private val alice: Boolean,
    private val myName: ByteArray,
    private val theirName: ByteArray,
    password: ByteArray,
    privateSeed: ByteArray = ByteArray(64).also { SecureRandom().nextBytes(it) },
) {
    private val privateKey: BigInteger
    private val passwordHash: ByteArray = MessageDigest.getInstance("SHA-512").digest(password)
    private val passwordScalar: BigInteger
    /** The message for the other side: 32 bytes. */
    val message: ByteArray

    init {
        require(privateSeed.size == 64)
        // A random scalar, times the cofactor 8 (to clear it from the peer's point later).
        privateKey = Ed25519.fromLittleEndian(privateSeed).mod(Ed25519.L).shiftLeft(3)
        passwordScalar = passwordScalar(passwordHash)
        val mask = Ed25519.multiply(passwordScalar, if (alice) M else N)
        message = Ed25519.encode(Ed25519.add(Ed25519.multiply(privateKey, Ed25519.BASE), mask))
    }

    /** The 64 bytes of key both sides arrive at (the same only if the passwords were), or null if [theirs] is no point. */
    fun finish(theirs: ByteArray): ByteArray? {
        if (theirs.size != 32) return null
        val q = Ed25519.decode(theirs) ?: return null
        val peersMask = Ed25519.multiply(passwordScalar, if (alice) N else M)
        val shared = Ed25519.encode(Ed25519.multiply(privateKey, Ed25519.add(q, Ed25519.negate(peersMask))))
        val sha = MessageDigest.getInstance("SHA-512")
        fun put(b: ByteArray) {
            val len = ByteArray(8); var l = b.size.toLong()
            for (i in 0 until 8) { len[i] = (l and 0xff).toByte(); l = l ushr 8 }
            sha.update(len); sha.update(b)
        }
        if (alice) { put(myName); put(theirName); put(message); put(theirs) }
        else { put(theirName); put(myName); put(theirs); put(message) }
        put(shared)
        put(passwordHash)
        return sha.digest()
    }

    companion object {
        /** BoringSSL's points M and N ("edwards25519 point generation seed (M)" and "(N)", hashed until on the curve). */
        val M: Ed25519.Point = Ed25519.decode(hex("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e"))!!
        val N: Ed25519.Point = Ed25519.decode(hex("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778"))!!

        /**
         * The hash reduced modulo L, then (BoringSSL's fix for a missing multiplication by eight) multiples of L added
         * until it is a multiple of eight: the same point on the prime-order part, nothing on the small one.
         */
        internal fun passwordScalar(hash: ByteArray): BigInteger {
            var s = Ed25519.fromLittleEndian(hash).mod(Ed25519.L)
            if (s.testBit(0)) s = s.add(Ed25519.L)
            if (s.testBit(1)) s = s.add(Ed25519.L.shiftLeft(1))
            if (s.testBit(2)) s = s.add(Ed25519.L.shiftLeft(2))
            return s
        }

        fun hex(s: String): ByteArray = ByteArray(s.length / 2) { s.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    }
}
