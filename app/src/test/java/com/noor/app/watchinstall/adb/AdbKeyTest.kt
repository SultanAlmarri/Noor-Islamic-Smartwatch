package com.noor.app.watchinstall.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.file.Files
import java.util.Base64

/** (0.35) The phone's adb key: in adb's own binary form (as `adb keygen` writes it), and its certificate. */
class AdbKeyTest {
    @Test fun publicKeyAsAdbWritesIt() {
        assumeTrue("no Android SDK here", AdbTool.binary != null)
        val home = Files.createTempDirectory("adbkey").toFile()
        try {
            val (code, out) = AdbTool.run(home, AdbTool.freePort(), "keygen", home.resolve("adbkey").absolutePath)
            assertEquals(out, 0, code)
            val pem = home.resolve("adbkey").readText()
            val der = Base64.getMimeDecoder().decode(pem.substringAfter("-----BEGIN PRIVATE KEY-----").substringBefore("-----END PRIVATE KEY-----"))
            val key = AdbKey.fromPkcs8(der)
            val theirs = home.resolve("adbkey.pub").readText().trim().substringBefore(' ')
            val ours = String(key.adbPublicKey()).substringBefore(' ')
            assertEquals("Minhad writes the key exactly as adb does", theirs, ours)
            // And reads it back.
            val (n, e) = AdbKey.parseAndroidPubkey(Base64.getDecoder().decode(theirs))!!
            assertEquals(key.publicKey.modulus, n); assertEquals(key.publicKey.publicExponent, e)
        } finally { home.deleteRecursively() }
    }

    @Test fun certificate() {
        val key = AdbKey.generate()
        val cert = key.certificate
        cert.verify(key.publicKey)
        cert.checkValidity()
        assertEquals(key.publicKey, cert.publicKey)
        assertEquals("CN=00", cert.subjectX500Principal.name)
        assertEquals(3, cert.version)
        assertEquals("SHA256withRSA", cert.sigAlgName)
        val text = String(key.adbPublicKey())
        assertTrue(text.endsWith(" ${AdbKey.NAME}\u0000"))
        // Its own binary form reads back as the key.
        assertEquals(key.publicKey.modulus, AdbKey.parseAndroidPubkey(Base64.getDecoder().decode(text.substringBefore(' ')))!!.first)
        // A key kept as PKCS#8 comes back the same.
        assertEquals(key.privateKey, AdbKey.fromPkcs8(key.privateKey.encoded).privateKey)
    }
}
