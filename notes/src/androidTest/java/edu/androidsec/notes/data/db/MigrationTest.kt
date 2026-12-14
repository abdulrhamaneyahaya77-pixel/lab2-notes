package edu.androidsec.notes.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.androidsec.notes.crypto.AesGcmTextCipher
import edu.androidsec.notes.crypto.CipherFields
import edu.androidsec.notes.crypto.Sealed
import edu.androidsec.notes.data.RoomNotesRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * ЛР3: заметки версии 1 (ЛР2) переживают миграцию.
 * ЛР4: миграция 2 → 3 шифрует секретные заметки и не трогает обычные.
 * Шифр настоящий — AES-GCM с ключом в Android Keystore устройства.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-test.db"
    private val cipher = AesGcmTextCipher.androidKeyStore("migration_test_key")

    @Before
    @After
    fun clean() {
        context.deleteDatabase(name)
    }

    private fun openRoom() = Room.databaseBuilder(context, NotesDatabase::class.java, name)
        .addMigrations(MIGRATION_1_2, Migration2To3(cipher))
        .build()

    @Test
    fun migrate1To3_keepsNotes() = runBlocking {
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { v1 ->
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, `body` TEXT NOT NULL, `photo_path` TEXT, `updated_at` INTEGER NOT NULL)"
            )
            v1.execSQL("INSERT INTO notes VALUES (42, 'Старая заметка', 'из ЛР2', NULL, 123)")
            v1.version = 1
        }

        val db = openRoom()
        try {
            val note = db.noteDao().getById(42)
            assertNotNull(note)
            assertEquals("Старая заметка", note!!.title)
            assertEquals("из ЛР2", note.body)
            assertEquals(123L, note.updatedAt)
            assertEquals("", note.tags)
            assertFalse(note.isSecret)
            assertNull(note.titleCt)
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate2To3_encryptsSecretNote_andKeepsNormalNote() = runBlocking {
        // База ровно такой, какой её создавала версия 2 (ЛР3).
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { v2 ->
            v2.execSQL(
                "CREATE TABLE IF NOT EXISTS `notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, `body` TEXT NOT NULL, `photo_path` TEXT, `updated_at` INTEGER NOT NULL, " +
                    "`tags` TEXT NOT NULL, `is_secret` INTEGER NOT NULL, `deleted_at` INTEGER)"
            )
            v2.execSQL("INSERT INTO notes VALUES (1, 'Покупки', 'Молоко', NULL, 100, 'home', 0, NULL)")
            v2.execSQL("INSERT INTO notes VALUES (2, 'Пароль от Wi-Fi', 'qwerty123', NULL, 200, 'home wifi', 1, NULL)")
            v2.version = 2
        }

        val db = openRoom()
        try {
            val dao = db.noteDao()

            // Обычная заметка: строка не изменилась.
            val normal = dao.getById(1)!!
            assertEquals("Покупки", normal.title)
            assertEquals("Молоко", normal.body)
            assertEquals("home", normal.tags)
            assertEquals(100L, normal.updatedAt)
            assertFalse(normal.isSecret)
            assertNull(normal.titleCt)
            assertNull(normal.bodyIv)

            // Секретная: открытые поля стёрты, id/дата/флаг сохранены, есть шифртекст и IV на каждое поле.
            val secret = dao.getById(2)!!
            assertEquals(2L, secret.id)
            assertEquals(200L, secret.updatedAt)
            assertTrue(secret.isSecret)
            assertNull(secret.deletedAt)
            assertEquals("", secret.title)
            assertEquals("", secret.body)
            assertEquals("", secret.tags)
            assertEquals(12, secret.titleIv!!.size)
            assertFalse(secret.titleIv!!.contentEquals(secret.bodyIv!!))
            assertFalse(secret.bodyIv!!.contentEquals(secret.tagsIv!!))
            assertEquals("Пароль от Wi-Fi", cipher.decrypt(Sealed(secret.titleCt!!, secret.titleIv!!), CipherFields.TITLE))
            assertEquals("qwerty123", cipher.decrypt(Sealed(secret.bodyCt!!, secret.bodyIv!!), CipherFields.BODY))
            assertEquals("home wifi", cipher.decrypt(Sealed(secret.tagsCt!!, secret.tagsIv!!), CipherFields.TAGS))

            // Через репозиторий заметка читается как раньше.
            val read = RoomNotesRepository(dao, cipher).get(2)!!
            assertEquals("Пароль от Wi-Fi", read.title)
            assertEquals(listOf("home", "wifi"), read.tags)
        } finally {
            db.close()
        }

    }
}
