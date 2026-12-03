package edu.androidsec.notes.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
