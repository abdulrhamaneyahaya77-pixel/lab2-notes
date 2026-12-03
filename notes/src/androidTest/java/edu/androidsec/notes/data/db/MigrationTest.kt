package edu.androidsec.notes.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** ЛР3, пункт 3: заметки, созданные в версии 1 (ЛР2), сохраняются после миграции на версию 2. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-test.db"

    @Before
    @After
    fun clean() {
        context.deleteDatabase(name)
    }

    @Test
    fun migrate1To2_keepsNotes() = runBlocking {
        // База ровно такой, какой её создавала версия 1.
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { v1 ->
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, `body` TEXT NOT NULL, `photo_path` TEXT, `updated_at` INTEGER NOT NULL)"
            )
            v1.execSQL("INSERT INTO notes VALUES (42, 'Старая заметка', 'из ЛР2', NULL, 123)")
            v1.version = 1
        }

        val db = Room.databaseBuilder(context, NotesDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2)
            .build()
        try {
            val note = db.noteDao().getById(42)
            assertNotNull(note)
            assertEquals("Старая заметка", note!!.title)
            assertEquals("из ЛР2", note.body)
            assertEquals(123L, note.updatedAt)
            assertEquals("", note.tags)
            assertFalse(note.isSecret)
        } finally {
            db.close()
        }
    }
}
