package com.noor.app.watchinstall.adb

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** (0.35) The AES-128-GCM of the pairing's PeerInfo: HKDF against RFC 5869, and the counted nonces as adb's. */
class PairingCipherTest {
    @Test fun hkdfRfc5869CaseThree() {
        // RFC 5869, A.3: SHA-256, no salt, no info.
        val okm = PairingCipher.hkdfSha256(ByteArray(22) { 0x0b }, ByteArray(0), 42)
        assertEquals("8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8", okm.toHex())
    }

    @Test fun sealsInOrder() {
        val key = ByteArray(64) { (it * 7).toByte() }
        val a = PairingCipher(key); val b = PairingCipher(key)
        val one = a.encrypt("first".toByteArray()); val two = a.encrypt("second".toByteArray())
        assertEquals(5 + 16, one.size)
        assertArrayEquals("first".toByteArray(), b.decrypt(one))
        assertArrayEquals("second".toByteArray(), b.decrypt(two))
        // Out of order, tampered or under another key: refused.
        val c = PairingCipher(key)
        assertNull(c.decrypt(two))
        val d = PairingCipher(key)
        assertNull(d.decrypt(one.copyOf().also { it[0] = (it[0] + 1).toByte() }))
        assertArrayEquals("first".toByteArray(), d.decrypt(one))
        assertNull(PairingCipher(ByteArray(64)).decrypt(one))
    }
}
