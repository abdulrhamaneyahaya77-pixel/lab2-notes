package edu.androidsec.notes.domain

/** Заметка. `id == 0` означает ещё не сохранённую заметку. */
data class Note(
    val id: Long = 0L,
    val title: String = "",
    val body: String = "",
    /** Абсолютный путь к копии фото во внутреннем хранилище приложения или null. */
    val photoPath: String? = null,
    val updatedAt: Long = 0L,
    /** ЛР3: до 5 тегов из `a-z`, `0-9` и `-` (правила — в [NoteRules]). */
    val tags: List<String> = emptyList(),
    /** ЛР3: секретная заметка — без скриншотов, без текста в списке, без заголовка в напоминании. */
    val isSecret: Boolean = false,
) {
    val isNew: Boolean get() = id == 0L
}

/** Пара «идентификатор — заголовок» для списка и для провайдера заголовков. */
data class NoteTitle(
    val id: Long,
    val title: String,
)
