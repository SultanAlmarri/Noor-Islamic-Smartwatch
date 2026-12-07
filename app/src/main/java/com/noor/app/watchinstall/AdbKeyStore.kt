package com.noor.app.watchinstall

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.noor.app.watchinstall.adb.AdbKey
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * (0.35) The phone's adb key ([AdbKey]), made once and kept: the watch knows it once paired, so the next install over
 * Wi-Fi needs no new code (until the watch forgets the pairing, after 7 days unless its developer options say otherwise).
 * Kept in the app's no-backup storage, sealed with an AES key that never leaves Android's keystore; if that key is gone
 * (a restored phone), a new adb key is made and the watch is paired again.
 */
internal class AdbKeyStore(context: Context) {
    private val file = File(context.noBackupFilesDir, "adb/adbkey.sealed")

    @Synchronized fun key(): AdbKey = load() ?: AdbKey.generate().also { save(it) }

    private fun load(): AdbKey? = runCatching {
        if (!file.isFile) return null
        val b = file.readBytes()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, wrapKey(), GCMParameterSpec(128, b, 0, IV))
        AdbKey.fromPkcs8(c.doFinal(b, IV, b.size - IV))
    }.onFailure { Log.w(TAG, "The adb key could not be read; a new one is made", it) }.getOrNull()

    private fun save(key: AdbKey) {
        runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, wrapKey())
            val sealed = c.iv + c.doFinal(key.privateKey.encoded)
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp"); tmp.writeBytes(sealed); tmp.renameTo(file)
        }.onFailure { Log.w(TAG, "The adb key could not be kept: the watch is paired again next time", it) }
    }

    private fun wrapKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
            generateKey()
        }
    }

    private companion object {
        const val TAG = "NoorAdbKey"
        const val ALIAS = "minhad_adbkey_seal"
        const val IV = 12
    }
}
