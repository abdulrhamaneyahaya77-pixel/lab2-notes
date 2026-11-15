package edu.androidsec.notes.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Process
import android.provider.BaseColumns
import android.util.Log
import edu.androidsec.notes.appContainer

/**
 * ipc-6: провайдер заголовков «для своих».
 *
 * Экспортирован, но закрыт разрешением [PERMISSION] уровня `signature` (см. манифест):
 * вызвать его может только приложение, подписанное тем же ключом. Проверку делает система до
 * вызова наших методов; в [query] она продублирована (defence in depth).
 *
 * Только чтение, только путь `/notes`, только колонки `_id` и `title`. `selection` и
 * `sortOrder` игнорируются и в SQL не попадают, поэтому SQL-инъекция через них невозможна,
 * а текст заметок и путь к фото наружу не уходят.
 */
class TitlesProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val context = context ?: return null
        val callingUid = Binder.getCallingUid()
        Log.i(TAG, "query $uri from uid=$callingUid package=$callingPackage")

        // Свой процесс разрешение не запрашивает; для всех остальных — обязательная проверка.
        if (callingUid != Process.myUid() &&
            context.checkCallingPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("Permission Denial: reading $AUTHORITY requires $PERMISSION")
        }

        if (MATCHER.match(uri) != CODE_NOTES) {
            throw IllegalArgumentException("Unknown URI: $uri")
        }

        val columns = projection?.map { it } ?: ALL_COLUMNS
        columns.forEach { column ->
            require(column in ALL_COLUMNS) { "Unknown column: $column" }
        }

        val cursor = MatrixCursor(columns.toTypedArray())
        context.appContainer.database.noteDao().titlesBlocking().forEach { note ->
            val row = cursor.newRow()
            columns.forEach { column ->
                when (column) {
                    BaseColumns._ID -> row.add(note.id)
                    COLUMN_TITLE -> row.add(note.title)
                }
            }
        }
        return cursor
    }

    override fun getType(uri: Uri): String? =
        if (MATCHER.match(uri) == CODE_NOTES) MIME_TYPE else null

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("TitlesProvider is read-only")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("TitlesProvider is read-only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("TitlesProvider is read-only")

    companion object {
        const val TAG = "TitlesProvider"
        const val AUTHORITY = "edu.androidsec.notes.provider"
        const val PERMISSION = "edu.androidsec.notes.permission.READ_NOTES"
        const val PATH_NOTES = "notes"
        const val COLUMN_TITLE = "title"

        private const val CODE_NOTES = 1
        private const val MIME_TYPE = "vnd.android.cursor.dir/vnd.$AUTHORITY.$PATH_NOTES"
        private val ALL_COLUMNS = listOf(BaseColumns._ID, COLUMN_TITLE)
        private val MATCHER = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, PATH_NOTES, CODE_NOTES)
        }
    }
}
