package edu.androidsec.notes.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.androidsec.notes.data.NotesRepository
import edu.androidsec.notes.data.PendingDeletion
import edu.androidsec.notes.data.PendingDeletions
import edu.androidsec.notes.domain.Note
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class NotesListViewModel(
    repository: NotesRepository,
    private val pendingDeletions: PendingDeletions,
) : ViewModel() {

    /** Список заметок из Room; `null` — список ещё загружается. */
    val notes: StateFlow<List<Note>?> = repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** ЛР3, пункт 5: последнее удаление, которое ещё можно отменить. */
    val pendingDeletion: StateFlow<PendingDeletion?> = pendingDeletions.latest

    fun delete(id: Long) = pendingDeletions.delete(id)

    fun undoDelete(id: Long) = pendingDeletions.undo(id)
}
