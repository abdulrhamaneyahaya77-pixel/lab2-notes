package edu.androidsec.notes.domain

/** Поле заметки, к которому относится ошибка. */
enum class NoteField { TITLE, BODY, TAGS }

/** Почему ввод или заметка отклонены. */
enum class NoteError(val field: NoteField) {
    TITLE_TOO_LONG(NoteField.TITLE),
    TITLE_MULTILINE(NoteField.TITLE),
    BODY_TOO_LONG(NoteField.BODY),
    TAG_INVALID_CHARS(NoteField.TAGS),
    TAG_TOO_LONG(NoteField.TAGS),
    TAG_EMPTY(NoteField.TAGS),
    TOO_MANY_TAGS(NoteField.TAGS),
}

/** Заметка не прошла проверку в репозитории. */
class InvalidNoteException(val errors: List<NoteError>) :
    IllegalArgumentException("Invalid note: $errors")

/**
 * ЛР3, пункты 1–2: единые правила для полей заметки.
 *
 * Одни и те же функции использует и экран (InputTransformation отклоняет правку целиком),
 * и репозиторий (повторная проверка при сохранении), поэтому обойти правила, минуя экран,
 * нельзя. Подход — белый список: разрешено только то, что явно описано.
 */
object NoteRules {
    const val TITLE_MAX_LENGTH = 100
    const val BODY_MAX_LENGTH = 5000
    const val TAGS_MAX_COUNT = 5
    const val TAG_MAX_LENGTH = 20

    private val TAG = Regex("^[a-z0-9-]{1,$TAG_MAX_LENGTH}$")
    private val TAGS_INPUT_CHARS = Regex("^[a-z0-9 -]*$")

    /** Заголовок: до 100 символов, одна строка. */
    fun checkTitle(title: String): NoteError? = when {
        title.any { it == '\n' || it == '\r' } -> NoteError.TITLE_MULTILINE
        title.length > TITLE_MAX_LENGTH -> NoteError.TITLE_TOO_LONG
        else -> null
    }

    /** Текст: до 5000 символов. */
    fun checkBody(body: String): NoteError? =
        if (body.length > BODY_MAX_LENGTH) NoteError.BODY_TOO_LONG else null

    /**
     * Поле «Теги» во время ввода: теги через пробел. Допускается незаконченный ввод
     * (пробел в конце, пустое поле), но не два пробела подряд и не пробел в начале.
     */
    fun checkTagsInput(input: String): NoteError? {
        if (!TAGS_INPUT_CHARS.matches(input)) return NoteError.TAG_INVALID_CHARS
        if (input.startsWith(' ') || input.contains("  ")) return NoteError.TAG_EMPTY
        return checkTags(parseTags(input))
    }

    /** Список тегов при сохранении. */
    fun checkTags(tags: List<String>): NoteError? {
        for (tag in tags) {
            when {
                tag.isEmpty() -> return NoteError.TAG_EMPTY
                tag.length > TAG_MAX_LENGTH -> return NoteError.TAG_TOO_LONG
                !TAG.matches(tag) -> return NoteError.TAG_INVALID_CHARS
            }
        }
        return if (tags.size > TAGS_MAX_COUNT) NoteError.TOO_MANY_TAGS else null
    }

    /** Строка поля ввода → список тегов. */
    fun parseTags(input: String): List<String> = input.split(' ').filter { it.isNotEmpty() }

    /** Все ошибки заметки; пустой список — заметку можно сохранять. */
    fun validate(note: Note): List<NoteError> =
        listOfNotNull(checkTitle(note.title), checkBody(note.body), checkTags(note.tags))
}
