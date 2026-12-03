package edu.androidsec.notes.reminder

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import edu.androidsec.notes.MainActivity
import edu.androidsec.notes.R
import edu.androidsec.notes.deeplink.NoteDeepLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Планировщик напоминаний. Для лабораторной достаточно задержки в корутине уровня процесса:
 * настоящие напоминания делаются через AlarmManager/WorkManager, это тема другой работы.
 *
 * ipc-4: оба PendingIntent — с `FLAG_IMMUTABLE` и ЯВНЫМ интентом (компонент указан классом).
 * PendingIntent — это право выполнить интент от имени нашего приложения. Если бы он был
 * изменяемым или неявным, получатель (система уведомлений, другое приложение) мог бы дописать
 * в него компонент, действие или extras и выполнить чужой интент с нашими правами.
 */
class ReminderScheduler(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val jobs = HashMap<Long, Job>()

    fun schedule(
        noteId: Long,
        title: String,
        isSecret: Boolean = false,
        delayMillis: Long = DEFAULT_DELAY_MILLIS,
    ) {
        // ЛР3, пункт 6: заголовок секретной заметки в уведомление не попадает.
        val text = if (isSecret) {
            context.getString(R.string.reminder_secret_text)
        } else {
            title.ifBlank { context.getString(R.string.note_untitled) }
        }
        synchronized(jobs) {
            jobs.remove(noteId)?.cancel()
            jobs[noteId] = scope.launch {
                delay(delayMillis)
                showNotification(noteId, text, isSecret)
            }
        }
    }

    fun cancel(noteId: Long) {
        synchronized(jobs) { jobs.remove(noteId)?.cancel() }
    }

    private fun showNotification(noteId: Long, title: String, isSecret: Boolean) {
        if (!context.hasNotificationPermission()) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted, reminder for note $noteId dropped")
            return
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.reminder_notification_title))
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setVisibility(
                if (isSecret) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE,
            )
            .setContentIntent(openNotePendingIntent(noteId))
            .addAction(
                0,
                context.getString(R.string.reminder_action_done),
                donePendingIntent(noteId),
            )
            .build()

        NotificationManagerCompat.from(context).notify(noteId.toInt(), notification)
    }

    /** Нажатие на уведомление: явный интент на MainActivity с той же ссылкой, что и deep link. */
    private fun openNotePendingIntent(noteId: Long): PendingIntent {
        val intent = Intent(
            Intent.ACTION_VIEW,
            NoteDeepLink.uriFor(noteId),
            context,
            MainActivity::class.java,
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, noteId.toInt(), intent, PENDING_FLAGS)
    }

    /** Кнопка «Готово»: явный интент на закрытый ресивер. */
    private fun donePendingIntent(noteId: Long): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java)
            .setAction(ReminderActionReceiver.ACTION_DONE)
            .putExtra(ReminderActionReceiver.EXTRA_NOTE_ID, noteId)
        // requestCode = id заметки: extras не участвуют в сравнении PendingIntent,
        // без разного requestCode все уведомления делили бы один PendingIntent.
        return PendingIntent.getBroadcast(context, noteId.toInt(), intent, PENDING_FLAGS)
    }

    companion object {
        const val TAG = "ReminderScheduler"
        /** Id канала фиксирован заданием. */
        const val CHANNEL_ID = "reminders"
        const val DEFAULT_DELAY_MILLIS = 10_000L
        private const val PENDING_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}
