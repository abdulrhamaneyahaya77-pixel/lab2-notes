package edu.androidsec.notes.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import edu.androidsec.notes.crypto.CipherFields
import edu.androidsec.notes.crypto.Sealed
import edu.androidsec.notes.crypto.TextCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.GeneralSecurityException
import java.util.Base64

/** Файл `files/datastore/secret_template.preferences_pb` — исключён из резервного копирования. */
private val Context.secretTemplateDataStore: DataStore<Preferences> by preferencesDataStore(
    name = SecretTemplateStore.FILE_NAME,
)

/**
 * ЛР4, пункт 5: шаблон новой секретной заметки в Preferences DataStore.
 * В файле лежат только шифртекст AES-GCM и IV (в Base64), открытого текста шаблона нет.
 */
class SecretTemplateStore(context: Context, private val cipher: TextCipher) {

    private val dataStore = context.applicationContext.secretTemplateDataStore

    /** Расшифрованный шаблон; пустая строка — шаблон не задан или не расшифровывается. */
    val template: Flow<String> = dataStore.data.map { prefs ->
        val ciphertext = prefs[KEY_CIPHERTEXT]
        val iv = prefs[KEY_IV]
        if (ciphertext == null || iv == null) {
            ""
        } else {
            try {
                cipher.decrypt(Sealed(decode(ciphertext), decode(iv)), CipherFields.TEMPLATE)
            } catch (e: GeneralSecurityException) {
                Log.w(TAG, "Cannot decrypt template", e)
                ""
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Corrupted template", e)
                ""
            }
        }
    }

    suspend fun save(template: String) {
        if (template.isEmpty()) {
            dataStore.edit { it.remove(KEY_CIPHERTEXT); it.remove(KEY_IV) }
            return
        }
        val sealed = cipher.encrypt(template, CipherFields.TEMPLATE)
        dataStore.edit { prefs ->
            prefs[KEY_CIPHERTEXT] = encode(sealed.ciphertext)
            prefs[KEY_IV] = encode(sealed.iv)
        }
    }

    private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    private fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)

    companion object {
        const val FILE_NAME = "secret_template"
        private const val TAG = "SecretTemplateStore"
        private val KEY_CIPHERTEXT = stringPreferencesKey("template_ct")
        private val KEY_IV = stringPreferencesKey("template_iv")
    }
}
