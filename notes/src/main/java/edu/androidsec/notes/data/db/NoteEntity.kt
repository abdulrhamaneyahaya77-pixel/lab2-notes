package edu.androidsec.notes.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import edu.androidsec.notes.domain.Note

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
)

fun NoteEntity.toDomain(): Note = Note(
    id = id,
    title = title,
    body = body,
    photoPath = photoPath,
    updatedAt = updatedAt,
    tags = tags.split(' ').filter { it.isNotEmpty() },
    isSecret = isSecret,
)

fun Note.toEntity(): NoteEntity = NoteEntity(
    id = id,
    title = title,
    body = body,
    photoPath = photoPath,
    updatedAt = updatedAt,
    tags = tags.joinToString(" "),
    isSecret = isSecret,
    deletedAt = null,
)
