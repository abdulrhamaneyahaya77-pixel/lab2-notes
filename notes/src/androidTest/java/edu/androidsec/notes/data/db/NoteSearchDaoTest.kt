package edu.androidsec.notes.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.androidsec.notes.data.LikePattern
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** ЛР3, пункт 4: Room-тесты поиска (LIKE … ESCAPE '\') и двух готовых сортировок. */
@RunWith(AndroidJUnit4::class)
class NoteSearchDaoTest {

    private lateinit var db: NotesDatabase
    private lateinit var dao: NoteDao

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NotesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.noteDao()
        listOf(
            note(1, "Скидка 100%", "к чёрной пятнице", updatedAt = 10),
            note(2, "Скидка 1000", "просто число", updatedAt = 20),
            note(3, "file_name", "подчёркивание", updatedAt = 30),
            note(4, "fileXname", "без подчёркивания", updatedAt = 40),
            note(5, "Путь", "C:\\notes\\lab", updatedAt = 50),
            note(6, "apple", "молоко и хлеб", updatedAt = 60),
            note(7, "Banana", "и тут молоко", updatedAt = 70),
        ).forEach { dao.upsert(it) }
    }

    @After
    fun tearDown() = db.close()

    private fun note(id: Long, title: String, body: String, updatedAt: Long) =
        NoteEntity(id = id, title = title, body = body, photoPath = null, updatedAt = updatedAt)

    private fun search(query: String) = runBlocking {
        dao.searchOrderByUpdatedDesc(LikePattern.contains(query)).first().map { it.id }.sorted()
    }

    @Test
    fun percent_isLiteral() {
        assertEquals(listOf(1L), search("100%"))
        assertEquals(listOf(1L), search("%"))
    }

    @Test
    fun underscore_isLiteral() {
        assertEquals(listOf(3L), search("_"))
        assertEquals(listOf(3L), search("file_"))
    }

    @Test
    fun backslash_isLiteral() {
        assertEquals(listOf(5L), search("\\"))
        assertEquals(listOf(5L), search("C:\\notes"))
    }

    @Test
    fun searchMatchesTitleAndBody() {
        assertEquals(listOf(6L, 7L), search("молоко"))
        assertEquals(listOf(6L), search("apple"))
    }

    @Test
    fun sqlLikeInput_isJustText() {
        assertEquals(emptyList<Long>(), search("' OR 1=1 --"))
        assertEquals(7, search("").size)
    }

    @Test
    fun deletedNotes_areNotFound() = runBlocking {
        dao.markDeleted(6, at = 100)
        assertEquals(listOf(7L), search("молоко"))
    }

    @Test
    fun secretNotes_areExcludedFromSearch() = runBlocking {
        dao.upsert(NoteEntity(id = 8, title = "", body = "", photoPath = null, updatedAt = 80, isSecret = true))
        assertEquals(7, search("").size)
    }

    @Test
    fun sortByTitle_isAlphabeticalIgnoringCase() = runBlocking {
        val ids = dao.searchOrderByTitle(LikePattern.contains("")).first().map { it.title }
        assertEquals(listOf("apple", "Banana", "file_name", "fileXname", "Путь", "Скидка 100%", "Скидка 1000"), ids)
    }

    @Test
    fun sortByUpdated_isNewestFirst() = runBlocking {
        val ids = dao.searchOrderByUpdatedDesc(LikePattern.contains("")).first().map { it.id }
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L, 2L, 1L), ids)
    }
}
