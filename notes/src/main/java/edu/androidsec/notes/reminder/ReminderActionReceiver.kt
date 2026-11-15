package edu.androidsec.notes.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import edu.androidsec.notes.R
import edu.androidsec.notes.appContainer

/**
 * ipc-4: ресивер кнопки «Готово» в уведомлении.
 *
 * В манифесте объявлен с `exported="false"` и без intent-filter: его вызывает только наш
 * PendingIntent (система отправляет интент от имени нашего приложения).
 * Действие и extras всё равно проверяются: это недоверенный ввод, даже если ресивер закрыт.
 */
class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DONE) return
        val noteId = intent.getLongExtra(EXTRA_NOTE_ID, INVALID_ID)
        if (noteId <= 0L) return

        // Тег и текст фиксированы заданием: по ним работает scripts/check.sh.
        Log.i(TAG, "DONE received for note $noteId")

        NotificationManagerCompat.from(context).cancel(noteId.toInt())
        context.appContainer.reminderScheduler.cancel(noteId)
        Toast.makeText(context, R.string.reminder_done_toast, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val TAG = "ReminderActionReceiver"
        const val ACTION_DONE = "edu.androidsec.notes.action.DONE"
        const val EXTRA_NOTE_ID = "edu.androidsec.notes.extra.NOTE_ID"
        private const val INVALID_ID = -1L
    }
}
