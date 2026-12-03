package edu.androidsec.notes.ui.input

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import edu.androidsec.notes.domain.NoteError

/**
 * ЛР3, пункт 1: белый список для поля ввода.
 *
 * [check] получает текст поля ПОСЛЕ правки пользователя. Если правка недопустима, она
 * отклоняется целиком (`revertAllChanges`), а не «исправляется» (никакого обрезания хвоста,
 * перевода в нижний регистр или выкидывания символов). Причина отказа уходит в [onResult],
 * чтобы экран показал её под полем; `null` — правка принята, сообщение скрывается.
 *
 * Программные изменения (`setTextAndPlaceCursorAtEnd` при загрузке заметки) через
 * InputTransformation не проходят — их проверяет репозиторий при сохранении.
 */
class RejectingInputTransformation(
    private val check: (String) -> NoteError?,
    private val onResult: (NoteError?) -> Unit,
) : InputTransformation {

    override fun TextFieldBuffer.transformInput() {
        val error = check(asCharSequence().toString())
        if (error != null) revertAllChanges()
        onResult(error)
    }
}
