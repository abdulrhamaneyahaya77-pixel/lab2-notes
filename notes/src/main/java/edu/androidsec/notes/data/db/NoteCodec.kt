package edu.androidsec.notes.data.db

import android.util.Log
import edu.androidsec.notes.crypto.CipherFields
import edu.androidsec.notes.crypto.Sealed
import edu.androidsec.notes.crypto.TextCipher
import edu.androidsec.notes.domain.Note
import java.security.GeneralSecurityException

/**
 * ЛР4, пункт 3: заметка ↔ строка базы.
 *
 * Секретная заметка: заголовок, текст и теги шифруются, каждый со своим новым IV; открытые
 * колонки очищаются. Обычная заметка хранится как раньше. Снятие «секретности» записывает
 * поля обратно открытым текстом и стирает шифртексты.
 */
class NoteCodec(private val cipher: TextCipher) {

    fun toEntity(note: Note): NoteEntity {
        val tags = note.tags.joinToString(" ")
        if (!note.isSecret) {
            return NoteEntity(
                id = note.id,
                title = note.title,
                body = note.body,
                photoPath = note.photoPath,
                updatedAt = note.updatedAt,
                tags = tags,
                isSecret = false,
            )
        }
        val title = cipher.encrypt(note.title, CipherFields.TITLE)
        val body = cipher.encrypt(note.body, CipherFields.BODY)
        val sealedTags = cipher.encrypt(tags, CipherFields.TAGS)
        return NoteEntity(
            id = note.id,
            title = "",
            body = "",
            photoPath = note.photoPath,
            updatedAt = note.updatedAt,
            tags = "",
            isSecret = true,
            titleCt = title.ciphertext,
            titleIv = title.iv,
            bodyCt = body.ciphertext,
            bodyIv = body.iv,
            tagsCt = sealedTags.ciphertext,
            tagsIv = sealedTags.iv,
        )
    }

    fun toDomain(entity: NoteEntity): Note {
        val base = Note(
            id = entity.id,
            photoPath = entity.photoPath,
            updatedAt = entity.updatedAt,
            isSecret = entity.isSecret,
        )
        if (!entity.isSecret || entity.titleCt == null) {
            return base.copy(title = entity.title, body = entity.body, tags = splitTags(entity.tags))
        }
        return try {
            base.copy(
                title = open(entity.titleCt, entity.titleIv, CipherFields.TITLE),
                body = open(entity.bodyCt, entity.bodyIv, CipherFields.BODY),
                tags = splitTags(open(entity.tagsCt, entity.tagsIv, CipherFields.TAGS)),
            )
        } catch (e: GeneralSecurityException) {
            // Ключ потерян или данные изменены: GCM не отдаст подделку, показываем пустую заметку.
            Log.w(TAG, "Cannot decrypt note ${entity.id}", e)
            base
        }
    }

    private fun open(ciphertext: ByteArray?, iv: ByteArray?, field: String): String {
        if (ciphertext == null || iv == null) throw GeneralSecurityException("Missing $field")
        return cipher.decrypt(Sealed(ciphertext, iv), field)
    }

    private fun splitTags(tags: String): List<String> = tags.split(' ').filter { it.isNotEmpty() }

    private companion object {
        const val TAG = "NoteCodec"
    }
}
