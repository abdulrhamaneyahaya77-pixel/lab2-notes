package edu.androidsec.notes.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Строка таблицы `notes`.
 *
 * ЛР4: у секретной заметки `title`, `body`, `tags` пустые, а их значения лежат в `*_ct`
 * (шифртекст AES-GCM) и `*_iv` (IV этого шифрования). У обычной заметки `*_ct`/`*_iv` — NULL.
 * Преобразование «строка ↔ заметка» — в [NoteCodec], потому что ему нужен шифр.
 */
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val body: String,
    @ColumnInfo(name = "photo_path") val photoPath: String?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** ЛР3: теги через пробел (каждый уже проверен [edu.androidsec.notes.domain.NoteRules]). */
    @ColumnInfo(name = "tags") val tags: String = "",
    /** ЛР3: секретная заметка. */
    @ColumnInfo(name = "is_secret") val isSecret: Boolean = false,
    /** ЛР3: время удаления с возможностью отмены; null — заметка не удалена. */
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    // ЛР4: зашифрованные поля секретной заметки.
    @ColumnInfo(name = "title_ct") val titleCt: ByteArray? = null,
    @ColumnInfo(name = "title_iv") val titleIv: ByteArray? = null,
    @ColumnInfo(name = "body_ct") val bodyCt: ByteArray? = null,
    @ColumnInfo(name = "body_iv") val bodyIv: ByteArray? = null,
    @ColumnInfo(name = "tags_ct") val tagsCt: ByteArray? = null,
    @ColumnInfo(name = "tags_iv") val tagsIv: ByteArray? = null,
)
