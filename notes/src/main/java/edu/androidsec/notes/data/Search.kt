package edu.androidsec.notes.data

/** ЛР3, пункт 4: фиксированный список сортировок; у каждой — свой готовый запрос в DAO. */
enum class SortOrder { TITLE, UPDATED_DESC }

/**
 * Строка поиска → шаблон для `LIKE … ESCAPE '\'`.
 * `%`, `_` и `\` в запросе пользователя экранируются и ищутся буквально.
 */
object LikePattern {
    const val ESCAPE_CHAR = '\\'

    fun contains(query: String): String = buildString(query.length + 2) {
        append('%')
        for (c in query) {
            if (c == '%' || c == '_' || c == ESCAPE_CHAR) append(ESCAPE_CHAR)
            append(c)
        }
        append('%')
    }
}
