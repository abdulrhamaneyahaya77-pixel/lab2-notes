package edu.androidsec.notes.deeplink

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import edu.androidsec.notes.BuildConfig

/** Что пришло во входящем интенте Activity. */
sealed interface IncomingNote {
    /** Открыть заметку с корректным id (существует ли она, проверит экран заметки). */
    data class Open(val id: Long) : IncomingNote

    /** Ссылка на заметку есть, но параметр некорректен: показать сообщение, ничего не открывать. */
    data object Invalid : IncomingNote

    /** Обычный запуск без ссылки. */
    data object None : IncomingNote
}

/**
 * ipc-3: deep link `notes://note/<id>` (и бонус: App Link `https://<host>/note/<id>`).
 *
 * MainActivity экспортирована, поэтому интент может прислать кто угодно, в том числе явным
 * интентом в обход intent-filter. Данные интента — недоверенный ввод: принимается только
 * точный формат, всё остальное — [IncomingNote.Invalid] (сообщение, без падения и без
 * открытия экрана заметки).
 */
object NoteDeepLink {
    const val SCHEME = "notes"
    const val HOST = "note"

    private const val HTTPS = "https"
    private const val HTTPS_PATH = "note"

    /** Только цифры, без знака, пробелов и ведущего «+»; 18 цифр всегда помещаются в Long. */
    private val ID_REGEX = Regex("^[0-9]{1,18}$")

    /** Ссылка на заметку в фиксированном формате `notes://note/<id>`. */
    fun uriFor(noteId: Long): Uri = "$SCHEME://$HOST/$noteId".toUri()

    fun parse(intent: Intent?): IncomingNote {
        // Обычный запуск из лаунчера: действие MAIN, данных нет.
        if (intent == null || intent.action != Intent.ACTION_VIEW) return IncomingNote.None
        val uri = intent.data ?: return IncomingNote.None

        val segments = runCatching { uri.pathSegments }.getOrNull() ?: return IncomingNote.Invalid
        val rawId = when {
            // notes://note/<id>: ровно один сегмент пути.
            uri.scheme == SCHEME && uri.host == HOST && segments.size == 1 -> segments[0]

            // https://<appLinkHost>/note/<id>
            uri.scheme == HTTPS && uri.host == BuildConfig.APP_LINK_HOST &&
                segments.size == 2 && segments[0] == HTTPS_PATH -> segments[1]

            else -> return IncomingNote.Invalid
        }

        if (!ID_REGEX.matches(rawId)) return IncomingNote.Invalid
        val id = rawId.toLongOrNull() ?: return IncomingNote.Invalid
        // id == 0 в приложении означает «новая заметка»: по ссылке её открывать нельзя.
        return if (id > 0L) IncomingNote.Open(id) else IncomingNote.Invalid
    }
}
