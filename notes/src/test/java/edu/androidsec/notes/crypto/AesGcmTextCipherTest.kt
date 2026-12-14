package edu.androidsec.notes.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator

/** ЛР4, пункт 1: тот же AES/GCM/NoPadding, что и в приложении, но с программным ключом JVM. */
class AesGcmTextCipherTest {

    private val cipher = AesGcmTextCipher {
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }

    @Test
    fun roundTrip_restoresText() {
        val sealed = cipher.encrypt("Секретный текст ✓", CipherFields.BODY)
        assertEquals("Секретный текст ✓", cipher.decrypt(sealed, CipherFields.BODY))
    }

    @Test
    fun everyEncryption_usesNewIv() {
        val first = cipher.encrypt("same", CipherFields.TITLE)
        val second = cipher.encrypt("same", CipherFields.TITLE)
        assertEquals(12, first.iv.size)
        assertFalse(first.iv.contentEquals(second.iv))
        assertFalse(first.ciphertext.contentEquals(second.ciphertext))
    }

    @Test
    fun ciphertext_doesNotContainPlaintext() {
        val sealed = cipher.encrypt("password123", CipherFields.BODY)
        assertNotEquals("password123", String(sealed.ciphertext, Charsets.ISO_8859_1))
        assertFalse(String(sealed.ciphertext, Charsets.ISO_8859_1).contains("password123"))
    }

    @Test(expected = GeneralSecurityException::class)
    fun tamperedCiphertext_isRejected() {
        val sealed = cipher.encrypt("text", CipherFields.BODY)
        sealed.ciphertext[0] = (sealed.ciphertext[0].toInt() xor 1).toByte()
        cipher.decrypt(sealed, CipherFields.BODY)
    }

    @Test(expected = GeneralSecurityException::class)
    fun fieldSwap_isRejectedByAad() {
        val title = cipher.encrypt("title", CipherFields.TITLE)
        cipher.decrypt(title, CipherFields.BODY)
    }
}
