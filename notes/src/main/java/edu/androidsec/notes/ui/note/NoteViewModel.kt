package edu.androidsec.notes.ui.note

import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.androidsec.notes.R
import edu.androidsec.notes.data.NotesRepository
import edu.androidsec.notes.data.PendingDeletions
import edu.androidsec.notes.domain.InvalidNoteException
import edu.androidsec.notes.domain.Note
import edu.androidsec.notes.domain.NoteError
import edu.androidsec.notes.domain.NoteField
import edu.androidsec.notes.domain.NoteRules
import edu.androidsec.notes.photo.PhotoStore
import edu.androidsec.notes.reminder.ReminderScheduler
import edu.androidsec.notes.settings.SecretTemplateStore
import edu.androidsec.notes.ui.input.RejectingInputTransformation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Всё, что экран заметки рисует, кроме текста полей (он живёт в [TextFieldState] во ViewModel).
 * `noteId == 0` — новая, ещё не сохранённая заметка.
 */
data class NoteUiState(
    val noteId: Long,
    val isLoading: Boolean = true,
    val photoPath: String? = null,
    /** ipc-3: заметки с таким id нет (deep link на удалённую или несуществующую заметку). */
    val notFound: Boolean = false,
    /** ЛР3, пункт 6. */
    val isSecret: Boolean = false,
    /** ЛР3, пункт 1: почему последняя правка поля отклонена (показывается под полем). */
    val titleError: NoteError? = null,
    val bodyError: NoteError? = null,
    val tagsError: NoteError? = null,
) {
    val isNew: Boolean get() = noteId == 0L
}

/** Одноразовые события для экрана: показать сообщение или закрыть экран. */
sealed interface NoteEvent {
    data class Message(@param:StringRes val resId: Int) : NoteEvent
    data object Close : NoteEvent
}

class NoteViewModel(
    noteId: Long,
    private val repository: NotesRepository,
    private val photoStore: PhotoStore,
    private val reminderScheduler: ReminderScheduler,
    private val pendingDeletions: PendingDeletions,
    private val templateStore: SecretTemplateStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NoteUiState(noteId = noteId))
    val uiState: StateFlow<NoteUiState> = _uiState.asStateFlow()

    private val _events = Channel<NoteEvent>(Channel.BUFFERED)
    val events: Flow<NoteEvent> = _events.receiveAsFlow()

    // ЛР3, пункт 1: поля — TextFieldState, ввод ограничен InputTransformation по белому списку.
    val title = TextFieldState()
    val body = TextFieldState()
    val tags = TextFieldState()

    val titleTransformation = RejectingInputTransformation(NoteRules::checkTitle) { error ->
        _uiState.update { it.copy(titleError = error) }
    }
    val bodyTransformation = RejectingInputTransformation(NoteRules::checkBody) { error ->
        _uiState.update { it.copy(bodyError = error) }
    }
    val tagsTransformation = RejectingInputTransformation(NoteRules::checkTagsInput) { error ->
        _uiState.update { it.copy(tagsError = error) }
    }

    init {
        load(noteId)
    }

    private fun load(noteId: Long) {
        if (noteId == 0L) {
            _uiState.update { it.copy(isLoading = false) }
            return
        }
        viewModelScope.launch {
            val note = repository.get(noteId)
            if (note == null) {
                // ipc-3: заметки с таким id нет. Редактор не открываем: экран показывает
                // «Заметка не найдена», а сохранение/удаление/напоминание заблокированы,
                // иначе «Сохранить» создало бы запись с чужим id.
                _uiState.update { it.copy(isLoading = false, notFound = true) }
                return@launch
            }
            title.setTextAndPlaceCursorAtEnd(note.title)
            body.setTextAndPlaceCursorAtEnd(note.body)
            tags.setTextAndPlaceCursorAtEnd(note.tags.joinToString(" "))
            _uiState.update {
                it.copy(isLoading = false, photoPath = note.photoPath, isSecret = note.isSecret)
            }
        }
    }

    /** Заметка в том виде, в каком она сейчас на экране. */
    fun currentNote(): Note {
        val state = _uiState.value
        return Note(
            id = state.noteId,
            title = title.text.toString(),
            body = body.text.toString(),
            photoPath = state.photoPath,
            tags = NoteRules.parseTags(tags.text.toString()),
            isSecret = state.isSecret,
        )
    }

    fun onSecretChange(secret: Boolean) {
        _uiState.update { it.copy(isSecret = secret) }
        // ЛР4, пункт 5: новая секретная заметка с пустым текстом получает шаблон из настроек.
        if (secret && _uiState.value.isNew && body.text.isEmpty()) {
            viewModelScope.launch {
                val template = templateStore.template.first()
                if (template.isNotEmpty() && body.text.isEmpty() && _uiState.value.isSecret) {
                    body.setTextAndPlaceCursorAtEnd(template)
                }
            }
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.notFound || state.isLoading) return
        val note = currentNote()
        viewModelScope.launch {
            try {
                val id = repository.save(note)
                _uiState.update { it.copy(noteId = id) }
                _events.send(NoteEvent.Message(R.string.note_saved))
            } catch (e: InvalidNoteException) {
                // ЛР3, пункт 2: репозиторий отказал — показываем причины под полями.
                _uiState.update { current ->
                    current.copy(
                        titleError = e.errors.firstOrNull { it.field == NoteField.TITLE },
                        bodyError = e.errors.firstOrNull { it.field == NoteField.BODY },
                        tagsError = e.errors.firstOrNull { it.field == NoteField.TAGS },
                    )
                }
                _events.send(NoteEvent.Message(R.string.note_invalid))
            }
        }
    }

    /** ЛР3, пункт 5: удаление с отменой — снэкбар «Отменить» показывает список. */
    fun delete() {
        val state = _uiState.value
        if (state.notFound) return
        if (!state.isNew) pendingDeletions.delete(state.noteId)
        _events.trySend(NoteEvent.Close)
    }

    /** Выбор фото вернул `content://`-URI: копируем файл к себе, право на чтение URI временное. */
    fun onPhotoPicked(uri: Uri) {
        if (_uiState.value.notFound) return
        viewModelScope.launch {
            runCatching { photoStore.copyToPrivateStorage(uri) }
                .onSuccess { path -> _uiState.update { it.copy(photoPath = path) } }
                .onFailure {
                    Log.w(TAG, "Cannot store photo", it)
                    _events.send(NoteEvent.Message(R.string.note_photo_failed))
                }
        }
    }

    fun removePhoto() = _uiState.update { it.copy(photoPath = null) }

    /** Вызывается экраном, когда разрешение на уведомления уже получено. */
    fun scheduleReminder() {
        val state = _uiState.value
        if (state.isNew || state.notFound) return
        // ЛР3, пункт 6: у секретной заметки напоминание не показывает заголовок.
        reminderScheduler.schedule(state.noteId, title.text.toString(), isSecret = state.isSecret)
        _events.trySend(NoteEvent.Message(R.string.reminder_scheduled))
    }

    private companion object {
        const val TAG = "NoteViewModel"
    }
}
