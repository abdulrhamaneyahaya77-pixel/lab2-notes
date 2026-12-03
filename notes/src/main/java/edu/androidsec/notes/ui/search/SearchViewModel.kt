package edu.androidsec.notes.ui.search

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.androidsec.notes.data.NotesRepository
import edu.androidsec.notes.data.SortOrder
import edu.androidsec.notes.domain.Note
import edu.androidsec.notes.domain.NoteError
import edu.androidsec.notes.domain.NoteRules
import edu.androidsec.notes.ui.input.RejectingInputTransformation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** ЛР3, пункт 4: поиск по заголовку и тексту + выбор сортировки из фиксированного списка. */
class SearchViewModel(private val repository: NotesRepository) : ViewModel() {

    val query = TextFieldState()

    /** Строка поиска — одна строка не длиннее заголовка; остальное отклоняется. */
    val queryTransformation = RejectingInputTransformation(
        check = { text -> if (text.length > NoteRules.TITLE_MAX_LENGTH || '\n' in text) NoteError.TITLE_TOO_LONG else null },
        onResult = {},
    )

    private val _sort = MutableStateFlow(SortOrder.UPDATED_DESC)
    val sort: StateFlow<SortOrder> = _sort.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val results: StateFlow<List<Note>?> =
        combine(snapshotFlow { query.text.toString() }, _sort) { text, sort -> text.trim() to sort }
            .flatMapLatest { (text, sort) -> repository.search(text, sort) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun onSortChange(sort: SortOrder) {
        _sort.value = sort
    }
}
