package edu.androidsec.notes.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Удаление, которое ещё можно отменить до [deadline]. */
data class PendingDeletion(val noteId: Long, val deadline: Long)

/**
 * ЛР3, пункт 5: удаление с отменой.
 *
 * 1. «Удалить» только помечает заметку (`deleted_at`): она пропадает из списка, но остаётся в базе.
 * 2. Через [UNDO_WINDOW_MS] строка удаляется окончательно, если её не восстановили.
 * 3. «Отменить» снимает пометку — заметка возвращается целиком (заголовок, текст, фото, теги).
 * 4. Если процесс убит раньше 5 секунд, при следующем запуске [recoverInterrupted] снимает
 *    все такие пометки: заметка не теряется.
 *
 * Работает в области видимости процесса ([scope]), а не экрана: закрытие экрана не отменяет
 * таймер, а уход со списка не мешает показать снэкбар снова.
 */
class PendingDeletions(
    private val repository: NotesRepository,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val jobs = HashMap<Long, Job>()

    private val _latest = MutableStateFlow<PendingDeletion?>(null)

    /** Последнее удаление, которое можно отменить; по нему список показывает снэкбар. */
    val latest: StateFlow<PendingDeletion?> = _latest.asStateFlow()

    fun delete(noteId: Long) {
        val pending = PendingDeletion(noteId, clock() + UNDO_WINDOW_MS)
        val job = scope.launch {
            repository.markDeleted(noteId)
            delay(UNDO_WINDOW_MS)
            repository.purgeDeleted(noteId)
            synchronized(jobs) { jobs.remove(noteId) }
            _latest.update { if (it?.noteId == noteId) null else it }
        }
        synchronized(jobs) { jobs.put(noteId, job)?.cancel() }
        _latest.value = pending
    }

    fun undo(noteId: Long) {
        val job = synchronized(jobs) { jobs.remove(noteId) }
        _latest.update { if (it?.noteId == noteId) null else it }
        scope.launch {
            job?.cancelAndJoin()
            repository.restore(noteId)
        }
    }

    /** Вызывается при старте процесса: незавершённые удаления отменяются. */
    suspend fun recoverInterrupted(processStartedAt: Long) {
        repository.restoreInterruptedDeletions(processStartedAt)
    }

    companion object {
        const val UNDO_WINDOW_MS = 5_000L
    }
}
