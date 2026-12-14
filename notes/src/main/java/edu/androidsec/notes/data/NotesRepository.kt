package edu.androidsec.notes.data

import edu.androidsec.notes.crypto.TextCipher
import edu.androidsec.notes.data.db.NoteCodec
import edu.androidsec.notes.data.db.NoteDao
import edu.androidsec.notes.domain.InvalidNoteException
import edu.androidsec.notes.domain.Note
import edu.androidsec.notes.domain.NoteRules
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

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

/**
 * ЛР4: шифрование и расшифровка секретных заметок происходят здесь, через [NoteCodec],
 * вне главного потока ([cryptoDispatcher]). Остальной код видит обычные [Note].
 */
class RoomNotesRepository(
    private val dao: NoteDao,
    cipher: TextCipher,
    private val clock: () -> Long = System::currentTimeMillis,
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : NotesRepository {

    private val codec = NoteCodec(cipher)

    override fun observeAll(): Flow<List<Note>> =
        dao.observeAll().map { list -> list.map(codec::toDomain) }.flowOn(cryptoDispatcher)

    override fun search(query: String, sort: SortOrder): Flow<List<Note>> {
        val pattern = LikePattern.contains(query)
        val rows = when (sort) {
            SortOrder.TITLE -> dao.searchOrderByTitle(pattern)
            SortOrder.UPDATED_DESC -> dao.searchOrderByUpdatedDesc(pattern)
        }
        return rows.map { list -> list.map(codec::toDomain) }.flowOn(cryptoDispatcher)
    }

    override suspend fun get(id: Long): Note? {
        val entity = dao.getById(id) ?: return null
        return withContext(cryptoDispatcher) { codec.toDomain(entity) }
    }

    override suspend fun save(note: Note): Long {
        // ЛР3, пункт 2: те же правила, что и на экране, — экран можно обойти, репозиторий нет.
        val errors = NoteRules.validate(note)
        if (errors.isNotEmpty()) throw InvalidNoteException(errors)
        val stamped = note.copy(updatedAt = clock())
        // ЛР4: секретная заметка шифруется (новый IV на каждое поле), открытые колонки пустые.
        val entity = withContext(cryptoDispatcher) { codec.toEntity(stamped) }
        val rowId = dao.upsert(entity)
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
