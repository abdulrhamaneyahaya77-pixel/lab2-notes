package edu.androidsec.notes.share

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import edu.androidsec.notes.R
import edu.androidsec.notes.domain.Note
import java.io.File

/**
 * ipc-5: экспорт заметки файлом через FileProvider.
 *
 * Файл лежит в приватном `cacheDir/exports/`. Наружу уходит не путь (`file://` запрещён с
 * API 24), а `content://`-URI от FileProvider. Провайдер не экспортирован, поэтому сам по себе
 * URI ничего не даёт: получатель читает файл только благодаря
 * `FLAG_GRANT_READ_URI_PERMISSION` — временному праву на чтение именно этого URI, которое
 * живёт, пока жива задача получателя. Записи (`WRITE`) не выдаём.
 */
object ShareNote {
    const val AUTHORITY = "edu.androidsec.notes.files"
    private const val TAG = "ShareNote"

    fun shareNoteAsFile(context: Context, note: Note): File {
        val file = NoteExporter.export(context, note)
        val uri = FileProvider.getUriForFile(context, AUTHORITY, file)

        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, note.title)
            // clipData нужен, чтобы право на URI дошло до получателя через chooser.
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, context.getString(R.string.share_chooser_title))
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        try {
            context.startActivity(chooser)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No activity to share ${file.name}", e)
        }
        return file
    }
}
