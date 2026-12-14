package edu.androidsec.notes.di

import android.content.Context
import edu.androidsec.notes.crypto.AesGcmTextCipher
import edu.androidsec.notes.crypto.TextCipher
import edu.androidsec.notes.data.NotesRepository
import edu.androidsec.notes.data.PendingDeletions
import edu.androidsec.notes.data.RoomNotesRepository
import edu.androidsec.notes.data.db.NotesDatabase
import edu.androidsec.notes.photo.PhotoStore
import edu.androidsec.notes.reminder.ReminderScheduler
import edu.androidsec.notes.settings.SecretTemplateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Ручной DI-контейнер: один экземпляр на процесс, живёт в [edu.androidsec.notes.NotesApp].
 * Сторонние DI-библиотеки в лабораторной не используются, чтобы все зависимости были читаемы.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Время старта процесса: удаления, помеченные раньше, считаются прерванными. */
    val processStartedAt: Long = System.currentTimeMillis()

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** ЛР4: отдельные ключи Android Keystore для полей заметок и для шаблона. */
    val noteCipher: TextCipher by lazy { AesGcmTextCipher.androidKeyStore(NOTE_KEY_ALIAS) }
    private val templateCipher: TextCipher by lazy { AesGcmTextCipher.androidKeyStore(TEMPLATE_KEY_ALIAS) }

    val database: NotesDatabase by lazy { NotesDatabase.create(appContext, noteCipher) }

    val notesRepository: NotesRepository by lazy { RoomNotesRepository(database.noteDao(), noteCipher) }

    val pendingDeletions: PendingDeletions by lazy { PendingDeletions(notesRepository, appScope) }

    val secretTemplateStore: SecretTemplateStore by lazy { SecretTemplateStore(appContext, templateCipher) }

    val photoStore: PhotoStore by lazy { PhotoStore(appContext) }

    val reminderScheduler: ReminderScheduler by lazy { ReminderScheduler(appContext, appScope) }

    private companion object {
        const val NOTE_KEY_ALIAS = "notes_secret_fields_v1"
        const val TEMPLATE_KEY_ALIAS = "notes_secret_template_v1"
    }
}
