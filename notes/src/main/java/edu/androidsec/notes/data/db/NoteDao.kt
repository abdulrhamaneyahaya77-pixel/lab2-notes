package edu.androidsec.notes.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import edu.androidsec.notes.domain.NoteTitle
import kotlinx.coroutines.flow.Flow

/**
 * Все запросы — фиксированные строки в @Query. Пользовательские данные попадают в SQL только
 * как параметры (`:pattern`, `:id`), а не склейкой строк; @RawQuery не используется.
 * Заметки, удалённые с возможностью отмены (`deleted_at IS NOT NULL`), нигде не показываются.
 */
@Dao
interface NoteDao {

    @Query("SELECT * FROM notes WHERE deleted_at IS NULL ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: Long): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity): Long

    // ---------- ЛР3, пункт 4: поиск. Одна сортировка — один готовый запрос. ----------
    // ЛР4: секретные заметки в поиск не попадают — их поля в базе зашифрованы.

    /** [pattern] уже экранирован ([edu.androidsec.notes.data.LikePattern]): `\` — escape-символ. */
    @Query(
        """
        SELECT * FROM notes
        WHERE deleted_at IS NULL
          AND is_secret = 0
          AND (title LIKE :pattern ESCAPE '\' OR body LIKE :pattern ESCAPE '\')
        ORDER BY title COLLATE NOCASE ASC, id ASC
        """
    )
    fun searchOrderByTitle(pattern: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE deleted_at IS NULL
          AND is_secret = 0
          AND (title LIKE :pattern ESCAPE '\' OR body LIKE :pattern ESCAPE '\')
        ORDER BY updated_at DESC, id DESC
        """
    )
    fun searchOrderByUpdatedDesc(pattern: String): Flow<List<NoteEntity>>

    // ---------- ЛР3, пункт 5: удаление с отменой ----------

    @Query("UPDATE notes SET deleted_at = :at WHERE id = :id AND deleted_at IS NULL")
    suspend fun markDeleted(id: Long, at: Long): Int

    @Query("UPDATE notes SET deleted_at = NULL WHERE id = :id")
    suspend fun restore(id: Long): Int

    /** Окончательное удаление: только если заметку всё ещё не восстановили. */
    @Query("DELETE FROM notes WHERE id = :id AND deleted_at IS NOT NULL")
    suspend fun purgeDeleted(id: Long): Int

    /** После перезапуска процесса: удаления, не дожившие до конца 5 секунд, отменяются. */
    @Query("UPDATE notes SET deleted_at = NULL WHERE deleted_at IS NOT NULL AND deleted_at < :before")
    suspend fun restoreInterrupted(before: Long): Int

    /**
     * Синхронный запрос заголовков: вызывается из `ContentProvider.query()`,
     * который работает в binder-потоке, а не в главном.
     * ЛР3: секретные и удалённые заметки другим приложениям не отдаются.
     */
    @Query("SELECT id, title FROM notes WHERE is_secret = 0 AND deleted_at IS NULL ORDER BY id")
    fun titlesBlocking(): List<NoteTitle>
}
