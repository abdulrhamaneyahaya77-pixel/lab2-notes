package edu.androidsec.notes.ui.navigation

import kotlinx.serialization.Serializable

/** Типобезопасные маршруты Navigation Compose. */

@Serializable
data object ListRoute

/** ЛР3: экран поиска и сортировки. */
@Serializable
data object SearchRoute

/** ЛР4: настройки (шаблон секретной заметки). */
@Serializable
data object SettingsRoute

/** Экран заметки; `id == NEW_NOTE_ID` — новая заметка. */
@Serializable
data class NoteRoute(val id: Long) {
    companion object {
        const val NEW_NOTE_ID = 0L
    }
}
