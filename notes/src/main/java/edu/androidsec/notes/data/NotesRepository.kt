package edu.androidsec.notes.data

import edu.androidsec.notes.data.db.NoteDao
import edu.androidsec.notes.data.db.toDomain
import edu.androidsec.notes.data.db.toEntity
import edu.androidsec.notes.domain.InvalidNoteException
import edu.androidsec.notes.domain.Note
import edu.androidsec.notes.domain.NoteRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Порт доступа к заметкам. ViewModel-и зависят только от него. */
interface NotesRepository {
    fun observeAll(): Flow<List<Note>>
    fun search(query: String, sort: SortOrder): Flow<List<Note>>
    suspend fun get(id: Long): Note?

    /**
     * Сохраняет заметку и возвращает её id (для новой заметки — только что выданный).
     * @throws InvalidNoteException если заметка нарушает [NoteRules] — в базу она не попадёт.
     */
    suspend fun save(note: Note): Long

    suspend fun markDeleted(id: Long)
    suspend fun restore(id: Long)
    suspend fun purgeDeleted(id: Long)
    suspend fun restoreInterruptedDeletions(before: Long)
}

class RoomNotesRepository(
    private val dao: NoteDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : NotesRepository {

    override fun observeAll(): Flow<List<Note>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun search(query: String, sort: SortOrder): Flow<List<Note>> {
        val pattern = LikePattern.contains(query)
        val rows = when (sort) {
            SortOrder.TITLE -> dao.searchOrderByTitle(pattern)
            SortOrder.UPDATED_DESC -> dao.searchOrderByUpdatedDesc(pattern)
        }
        return rows.map { list -> list.map { it.toDomain() } }
    }

    override suspend fun get(id: Long): Note? = dao.getById(id)?.toDomain()

    override suspend fun save(note: Note): Long {
        // ЛР3, пункт 2: те же правила, что и на экране, — экран можно обойти, репозиторий нет.
        val errors = NoteRules.validate(note)
        if (errors.isNotEmpty()) throw InvalidNoteException(errors)
        val stamped = note.copy(updatedAt = clock())
        val rowId = dao.upsert(stamped.toEntity())
        return if (note.isNew) rowId else note.id
    }

    override suspend fun markDeleted(id: Long) {
        dao.markDeleted(id, clock())
    }

    override suspend fun restore(id: Long) {
        dao.restore(id)
    }

    override suspend fun purgeDeleted(id: Long) {
        dao.purgeDeleted(id)
    }

    override suspend fun restoreInterruptedDeletions(before: Long) {
        dao.restoreInterrupted(before)
    }
}
