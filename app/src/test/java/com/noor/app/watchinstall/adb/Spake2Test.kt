package com.noor.app.watchinstall.adb

import com.noor.app.watchinstall.adb.Spake2.Companion.hex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.MessageDigest

/**
 * (0.35) The Kotlin SPAKE2 of Wireless debugging's pairing against BoringSSL's own published values: the points M and N
 * (x and y in decimal, in the comment of crypto/curve25519/spake25519.cc) and entries of its precomputed tables of
 * them (k·M and k·N for k = 1, 2⁶⁴ and 1 + 2⁶⁴ + 2¹²⁸ + 2¹⁹², x and y little-endian). The whole exchange against the real
 * adb program is AdbPairingInteropTest.
 */
class Spake2Test {
    private fun le(s: String) = Ed25519.fromLittleEndian(hex(s))
    private fun affine(p: Ed25519.Point) = Ed25519.affine(p)

    @Test fun curve() {
        // The base point's standard encoding, and its order.
        assertEquals("5866666666666666666666666666666666666666666666666666666666666666", Ed25519.encode(Ed25519.BASE).toHex())
        assertEquals(Ed25519.affine(Ed25519.IDENTITY), affine(Ed25519.multiply(Ed25519.L, Ed25519.BASE)))
        // Encoding and decoding agree.
        val p = Ed25519.multiply(BigInteger.valueOf(123456789), Ed25519.BASE)
        assertEquals(affine(p), affine(Ed25519.decode(Ed25519.encode(p))!!))
        // A y with no x on the curve is refused (y = 2 has none).
        assertNull(Ed25519.decode(Ed25519.toLittleEndian(BigInteger.valueOf(2))))
    }

    @Test fun boringSslPoints() {
        val (mx, my) = affine(Spake2.M)
        assertEquals(BigInteger("31406539342727633121250288103050113562375374900226415211311216773867585644232"), mx)
        assertEquals(BigInteger("21177308356423958466833845032658859666296341766942662650232962324899758529114"), my)
        val (nx, ny) = affine(Spake2.N)
        assertEquals(BigInteger("49918732221787544735331783592030787422991506689877079631459872391322455579424"), nx)
        assertEquals(BigInteger("54629554431565467720832445949441049581317094546788069926228343916274969994000"), ny)

        // kSpakeMSmallPrecomp and kSpakeNSmallPrecomp, entries 1, 2 and 15.
        val k2 = BigInteger.ONE.shiftLeft(64)
        val k15 = BigInteger.ONE.add(BigInteger.ONE.shiftLeft(64)).add(BigInteger.ONE.shiftLeft(128)).add(BigInteger.ONE.shiftLeft(192))
        fun check(p: Ed25519.Point, k: BigInteger, x: String, y: String) {
            val (ax, ay) = affine(Ed25519.multiply(k, p))
            assertEquals("x of $k", le(x), ax); assertEquals("y of $k", le(y), ay)
        }
        check(Spake2.M, BigInteger.ONE, "c8a663c597f1ee40ab6242ee256f326c752ca7d3bd323b1e119cbd04a9786f45", "5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e")
        check(Spake2.M, k2, "0389afc0612d9e35eb0e03e0b7fba5bc44be0c890a0fd659479ee63d369dff44", "5eacabe53ad5b0359f6d7fbac0850ef4703f13904c501aeec5eb69fe9842871d")
        check(Spake2.M, k15, "f3ddecf1a979e9e985d791c731623cd2902c9ca456377bbe4058c0818322e813", "7918db3a1b310d006c22627570d8965999447971a6768128b265e84714c63906")
        check(Spake2.N, BigInteger.ONE, "201bc5b343177110441e73b3ae3fbf9ff544c8138fd101c28a1a6dea4d005d6e", "10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778")
        check(Spake2.N, k2, "93f157976ef06e45374af40b1851f54f673cdcec84edd0ebcafbdbff7feba823", "688713646a10f745e00f3221597c0e50ad56d712697b58f8b93ba5bb4d1b871c")
        check(Spake2.N, k15, "caf5ffe036cef3e2b79c02e99ed2bc872f3d9a1d8fc572b8a201d468b1841610", "f6f35225d9dc4cdd0fd64acf60967ecc420f649d72460407f25bf407d1f45971")
    }

    @Test fun passwordScalarIsAMultipleOfEightOnTheSamePoint() {
        repeat(64) { i ->
            val h = MessageDigest.getInstance("SHA-512").digest("code $i".toByteArray())
            val s = Spake2.passwordScalar(h)
            assertEquals(BigInteger.ZERO, s.mod(BigInteger.valueOf(8)))
            assertEquals(Ed25519.fromLittleEndian(h).mod(Ed25519.L), s.mod(Ed25519.L))
            assertTrue(s < BigInteger.ONE.shiftLeft(256))
        }
    }

    @Test fun twoSidesAgreeOnlyWithTheSamePassword() {
        val c = "adb pair client\u0000".toByteArray(); val sv = "adb pair server\u0000".toByteArray()
        val a = Spake2(true, c, sv, "123456".toByteArray())
        val b = Spake2(false, sv, c, "123456".toByteArray())
        val ka = a.finish(b.message)!!; val kb = b.finish(a.message)!!
        assertEquals(64, ka.size)
        assertArrayEquals(ka, kb)

        val wrongA = Spake2(true, c, sv, "123456".toByteArray())
        val wrongB = Spake2(false, sv, c, "654321".toByteArray())
        assertFalse(wrongA.finish(wrongB.message)!!.contentEquals(wrongB.finish(wrongA.message)!!))

        // The same seed gives the same message (deterministic apart from the randomness).
        val seed = ByteArray(64) { it.toByte() }
        assertArrayEquals(Spake2(true, c, sv, "1".toByteArray(), seed).message, Spake2(true, c, sv, "1".toByteArray(), seed).message)
        // Not a point: refused.
        assertNull(Spake2(true, c, sv, "1".toByteArray()).finish(Ed25519.toLittleEndian(BigInteger.valueOf(2))))
        assertNotNull(Spake2(true, c, sv, "1".toByteArray()).finish(b.message))
    }
}

internal fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
