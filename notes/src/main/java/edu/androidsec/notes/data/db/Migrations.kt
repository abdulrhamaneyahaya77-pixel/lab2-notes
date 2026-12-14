package edu.androidsec.notes.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import edu.androidsec.notes.crypto.CipherFields
import edu.androidsec.notes.crypto.TextCipher

/**
 * ЛР3, пункт 3: версия 1 → 2. Только ALTER TABLE ADD COLUMN: существующие строки остаются,
 * новые колонки получают значения по умолчанию. fallbackToDestructiveMigration не используется.
 *
 * - `tags`       — теги через пробел, у старых заметок пустая строка;
 * - `is_secret`  — 0/1, старые заметки не секретные;
 * - `deleted_at` — время «мягкого» удаления (удаление с отменой), у старых заметок NULL.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE notes ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE notes ADD COLUMN is_secret INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE notes ADD COLUMN deleted_at INTEGER")
    }
}

/**
 * ЛР4, пункт 2: версия 2 → 3 — шифрование секретных заметок.
 *
 * Room выполняет миграцию внутри одной транзакции открытия базы, поэтому добавление колонок,
 * шифрование и затирание открытых полей либо проходят целиком, либо не проходят вовсе
 * (база останется версии 2 со всеми данными). Сохраняются id, `updated_at`, `deleted_at`,
 * `is_secret`, `photo_path`. Строки обычных заметок не меняются.
 */
class Migration2To3(private val cipher: TextCipher) : Migration(2, 3) {

    private class PlainRow(val id: Long, val title: String, val body: String, val tags: String)

    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE notes ADD COLUMN title_ct BLOB")
        db.execSQL("ALTER TABLE notes ADD COLUMN title_iv BLOB")
        db.execSQL("ALTER TABLE notes ADD COLUMN body_ct BLOB")
        db.execSQL("ALTER TABLE notes ADD COLUMN body_iv BLOB")
        db.execSQL("ALTER TABLE notes ADD COLUMN tags_ct BLOB")
        db.execSQL("ALTER TABLE notes ADD COLUMN tags_iv BLOB")

        val secret = mutableListOf<PlainRow>()
        db.query("SELECT id, title, body, tags FROM notes WHERE is_secret = 1").use { c ->
            while (c.moveToNext()) {
                secret += PlainRow(c.getLong(0), c.getString(1), c.getString(2), c.getString(3))
            }
        }
        for (row in secret) {
            val title = cipher.encrypt(row.title, CipherFields.TITLE)
            val body = cipher.encrypt(row.body, CipherFields.BODY)
            val tags = cipher.encrypt(row.tags, CipherFields.TAGS)
            db.execSQL(
                "UPDATE notes SET title = '', body = '', tags = '', " +
                    "title_ct = ?, title_iv = ?, body_ct = ?, body_iv = ?, tags_ct = ?, tags_iv = ? " +
                    "WHERE id = ?",
                arrayOf<Any?>(
                    title.ciphertext, title.iv,
                    body.ciphertext, body.iv,
                    tags.ciphertext, tags.iv,
                    row.id,
                ),
            )
        }
    }
}
