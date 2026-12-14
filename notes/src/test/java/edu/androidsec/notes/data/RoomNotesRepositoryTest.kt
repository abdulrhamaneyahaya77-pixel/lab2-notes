package edu.androidsec.notes.data

import edu.androidsec.notes.crypto.AesGcmTextCipher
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import javax.crypto.KeyGenerator

/**
 * ЛР3, пункт 2: недопустимая заметка не попадает в базу.
 * ЛР4, пункт 3: секретная заметка попадает в базу только зашифрованной.
 */
class RoomNotesRepositoryTest {

    private class RecordingDao : NoteDao {
        val rows = linkedMapOf<Long, NoteEntity>()
        override fun observeAll(): Flow<List<NoteEntity>> = flowOf(rows.values.toList())
        override suspend fun getById(id: Long): NoteEntity? = rows[id]
        override suspend fun upsert(note: NoteEntity): Long {
            val id = if (note.id == 0L) rows.size + 1L else note.id
            rows[id] = note.copy(id = id)
            return id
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
    private val cipher = AesGcmTextCipher { KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() }
    private val repository = RoomNotesRepository(dao, cipher, clock = { 1_000L })

    @Test
    fun validNote_isSaved() = runBlocking {
        repository.save(Note(title = "ok", body = "text", tags = listOf("a", "b-2")))
        assertEquals(1, dao.rows.size)
        assertEquals("a b-2", dao.rows.values.single().tags)
    }

    @Test
    fun invalidNote_isNotSaved() = runBlocking {
        val bad = listOf(
            Note(title = "t".repeat(101)),
            Note(title = "a\nb"),
            Note(body = "b".repeat(5001)),
            Note(tags = listOf("DROP TABLE")),
            Note(tags = List(6) { "t$it" }),
            Note(title = "t".repeat(101), isSecret = true),
        )
        bad.forEach { note ->
            try {
                repository.save(note)
                fail("Saved invalid note $note")
            } catch (e: InvalidNoteException) {
                assertTrue(e.errors.isNotEmpty())
            }
        }
        assertTrue(dao.rows.isEmpty())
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

    @Test
    fun secretNote_isStoredEncrypted_andReadBackDecrypted() = runBlocking {
        val note = Note(title = "PIN карты", body = "1234", tags = listOf("bank"), isSecret = true)
        val id = repository.save(note)

        val row = dao.rows.getValue(id)
        assertEquals("", row.title)
        assertEquals("", row.body)
        assertEquals("", row.tags)
        assertNotNull(row.titleCt); assertNotNull(row.bodyCt); assertNotNull(row.tagsCt)
        assertEquals(12, row.titleIv!!.size)
        assertTrue(!row.titleIv!!.contentEquals(row.bodyIv!!))

        val read = repository.get(id)!!
        assertEquals(note.title, read.title)
        assertEquals(note.body, read.body)
        assertEquals(note.tags, read.tags)
        assertTrue(read.isSecret)
    }

    @Test
    fun markingSecret_encrypts_andUnmarking_decrypts() = runBlocking {
        val id = repository.save(Note(title = "обычная", body = "текст"))
        assertEquals("обычная", dao.rows.getValue(id).title)

        repository.save(repository.get(id)!!.copy(isSecret = true))
        assertEquals("", dao.rows.getValue(id).title)
        assertNotNull(dao.rows.getValue(id).titleCt)

        repository.save(repository.get(id)!!.copy(isSecret = false))
        assertEquals("обычная", dao.rows.getValue(id).title)
        assertNull(dao.rows.getValue(id).titleCt)
    }
}
