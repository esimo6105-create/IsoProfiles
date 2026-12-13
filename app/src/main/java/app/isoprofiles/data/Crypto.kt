package app.isoprofiles.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** مفتاح AES-GCM داخل Android Keystore. لا يغادر المفتاح الجهاز. */
class KeystoreManager(private val alias: String = "isoprofiles_master") {
    private val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun key(): SecretKey {
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain)
        return c.iv + ct                       // IV (12 بايت) ثم النص المشفر
    }

    fun decrypt(blob: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob.copyOfRange(0, 12)))
        return c.doFinal(blob, 12, blob.size - 12)
    }
}

/** أسرار عشوائية مغلّفة بمفتاح Keystore ومحفوظة خارج النسخ الاحتياطي. */
class SecretStore(private val ctx: Context, private val km: KeystoreManager) {
    private fun bytes(name: String, size: Int): ByteArray {
        val f = File(ctx.noBackupFilesDir, name)
        if (f.exists()) return km.decrypt(f.readBytes())
        val raw = ByteArray(size).also { SecureRandom().nextBytes(it) }
        f.writeBytes(km.encrypt(raw))
        return raw
    }

    fun dbPassphrase(): ByteArray = bytes("db.key", 32)
    fun ipSalt(): ByteArray = bytes("ip.salt", 16)
}
