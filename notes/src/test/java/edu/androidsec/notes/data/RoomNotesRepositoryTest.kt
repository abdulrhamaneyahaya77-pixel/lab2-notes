package edu.androidsec.notes.data

import edu.androidsec.notes.data.db.NoteDao
import edu.androidsec.notes.data.db.NoteEntity
import edu.androidsec.notes.domain.InvalidNoteException
import edu.androidsec.notes.domain.Note
import edu.androidsec.notes.domain.NoteError
import edu.androidsec.notes.domain.NoteTitle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** ЛР3, пункт 2: репозиторий не пишет в базу заметку, нарушающую правила, даже минуя экран. */
class RoomNotesRepositoryTest {

    private class RecordingDao : NoteDao {
        val inserted = mutableListOf<NoteEntity>()
        override fun observeAll(): Flow<List<NoteEntity>> = flowOf(inserted)
        override suspend fun getById(id: Long): NoteEntity? = inserted.find { it.id == id }
        override suspend fun upsert(note: NoteEntity): Long {
            inserted += note
            return inserted.size.toLong()
        }
        override fun searchOrderByTitle(pattern: String): Flow<List<NoteEntity>> = flowOf(emptyList())
        override fun searchOrderByUpdatedDesc(pattern: String): Flow<List<NoteEntity>> = flowOf(emptyList())
        override suspend fun markDeleted(id: Long, at: Long): Int = 0
        override suspend fun restore(id: Long): Int = 0
        override suspend fun purgeDeleted(id: Long): Int = 0
        override suspend fun restoreInterrupted(before: Long): Int = 0
        override fun titlesBlocking(): List<NoteTitle> = emptyList()
    }

    private val dao = RecordingDao()
    private val repository = RoomNotesRepository(dao, clock = { 1_000L })

    @Test
    fun validNote_isSaved() = runBlocking {
        repository.save(Note(title = "ok", body = "text", tags = listOf("a", "b-2")))
        assertEquals(1, dao.inserted.size)
        assertEquals("a b-2", dao.inserted.single().tags)
    }

    @Test
    fun invalidNote_isNotSaved() = runBlocking {
        val bad = listOf(
            Note(title = "t".repeat(101)),
            Note(title = "a\nb"),
            Note(body = "b".repeat(5001)),
            Note(tags = listOf("DROP TABLE")),
            Note(tags = List(6) { "t$it" }),
        )
        bad.forEach { note ->
            try {
                repository.save(note)
                fail("Saved invalid note $note")
            } catch (e: InvalidNoteException) {
                assertTrue(e.errors.isNotEmpty())
            }
        }
        assertTrue(dao.inserted.isEmpty())
    }

    @Test
    fun exception_namesTheBrokenRule() = runBlocking {
        try {
            repository.save(Note(tags = List(6) { "t$it" }))
            fail()
        } catch (e: InvalidNoteException) {
            assertEquals(listOf(NoteError.TOO_MANY_TAGS), e.errors)
        }
    }
}
