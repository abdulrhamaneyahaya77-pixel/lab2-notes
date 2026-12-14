package edu.androidsec.notes.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Результат шифрования одного поля: шифртекст (с GCM-тегом в конце) и IV, с которым он получен. */
class Sealed(val ciphertext: ByteArray, val iv: ByteArray)

/** Шифрование строк. `aad` — к какому полю относится шифртекст: подменить title на body не выйдет. */
interface TextCipher {
    fun encrypt(plaintext: String, aad: String): Sealed
    fun decrypt(sealed: Sealed, aad: String): String
}

/**
 * ЛР4, пункт 1: AES/GCM/NoPadding.
 *
 * Новый IV на каждую операцию: `Cipher` создаётся заново и инициализируется БЕЗ IV, его
 * генерирует провайдер (для ключа Android Keystore с `setRandomizedEncryptionRequired(true)`
 * задать свой IV вообще нельзя). IV возвращается вместе с шифртекстом и хранится рядом с ним.
 * Тег аутентификации 128 бит: изменённый шифртекст, IV или AAD дают AEADBadTagException.
 */
class AesGcmTextCipher(keyProvider: () -> SecretKey) : TextCipher {

    private val key: SecretKey by lazy(keyProvider)

    override fun encrypt(plaintext: String, aad: String): Sealed {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Sealed(ciphertext = ciphertext, iv = cipher.iv)
    }

    override fun decrypt(sealed: Sealed, aad: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, sealed.iv))
        cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        return String(cipher.doFinal(sealed.ciphertext), Charsets.UTF_8)
    }

    companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_LENGTH_BITS = 128

        /** Шифр с ключом из Android Keystore: ключ не покидает защищённое хранилище. */
        fun androidKeyStore(alias: String): AesGcmTextCipher =
            AesGcmTextCipher { KeystoreKeys.getOrCreate(alias) }
    }
}

/** Ключи AES-256 в Android Keystore, только для GCM без паддинга. */
object KeystoreKeys {
    private const val PROVIDER = "AndroidKeyStore"

    @Synchronized
    fun getOrCreate(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
            .apply { init(spec) }
            .generateKey()
    }
}

/** AAD для полей секретной заметки и для шаблона. */
object CipherFields {
    const val TITLE = "note.title"
    const val BODY = "note.body"
    const val TAGS = "note.tags"
    const val TEMPLATE = "settings.secret_template"
}
