package edu.androidsec.notes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ЛР3, пункт 2: правила полей заметки. */
class NoteRulesTest {

    // ---------- допустимые значения ----------

    @Test
    fun validNote_hasNoErrors() {
        val note = Note(
            title = "Покупки",
            body = "Молоко, хлеб",
            tags = listOf("home", "todo-1", "a", "x".repeat(20), "2026"),
        )
        assertTrue(NoteRules.validate(note).isEmpty())
    }

    @Test
    fun boundaryLengths_areAccepted() {
        assertNull(NoteRules.checkTitle("t".repeat(100)))
        assertNull(NoteRules.checkBody("b".repeat(5000)))
        assertNull(NoteRules.checkTags(listOf("t".repeat(20))))
        assertNull(NoteRules.checkTags(List(5) { "tag$it" }))
    }

    @Test
    fun emptyFields_areAccepted() {
        assertNull(NoteRules.checkTitle(""))
        assertNull(NoteRules.checkBody(""))
        assertNull(NoteRules.checkTags(emptyList()))
        assertNull(NoteRules.checkTagsInput(""))
    }

    @Test
    fun tagsInput_allowsTrailingSpaceWhileTyping() {
        assertNull(NoteRules.checkTagsInput("home "))
        assertEquals(listOf("home", "work"), NoteRules.parseTags("home work "))
    }

    // ---------- превышение длины ----------

    @Test
    fun titleOver100_isRejected() {
        assertEquals(NoteError.TITLE_TOO_LONG, NoteRules.checkTitle("t".repeat(101)))
    }

    @Test
    fun bodyOver5000_isRejected() {
        assertEquals(NoteError.BODY_TOO_LONG, NoteRules.checkBody("b".repeat(5001)))
    }

    @Test
    fun tagOver20_isRejected() {
        assertEquals(NoteError.TAG_TOO_LONG, NoteRules.checkTags(listOf("t".repeat(21))))
        assertEquals(NoteError.TAG_TOO_LONG, NoteRules.checkTagsInput("ok " + "t".repeat(21)))
    }

    // ---------- недопустимые символы ----------

    @Test
    fun titleWithNewline_isRejected() {
        assertEquals(NoteError.TITLE_MULTILINE, NoteRules.checkTitle("строка 1\nстрока 2"))
        assertEquals(NoteError.TITLE_MULTILINE, NoteRules.checkTitle("a\rb"))
    }

    @Test
    fun tagsInputWithForbiddenChars_isRejected() {
        listOf("Home", "дом", "a_b", "a,b", "a#", "tag;drop", "a\tb", "a\nb").forEach { input ->
            assertEquals(input, NoteError.TAG_INVALID_CHARS, NoteRules.checkTagsInput(input))
        }
    }

    // ---------- недопустимый тег ----------

    @Test
    fun invalidTagInList_isRejected() {
        assertEquals(NoteError.TAG_INVALID_CHARS, NoteRules.checkTags(listOf("ok", "Bad")))
        assertEquals(NoteError.TAG_INVALID_CHARS, NoteRules.checkTags(listOf("with space")))
        assertEquals(NoteError.TAG_EMPTY, NoteRules.checkTags(listOf("ok", "")))
    }

    @Test
    fun emptyTagInInput_isRejected() {
        assertEquals(NoteError.TAG_EMPTY, NoteRules.checkTagsInput(" home"))
        assertEquals(NoteError.TAG_EMPTY, NoteRules.checkTagsInput("home  work"))
    }

    // ---------- слишком много тегов ----------

    @Test
    fun sixTags_areRejected() {
        val six = List(6) { "t$it" }
        assertEquals(NoteError.TOO_MANY_TAGS, NoteRules.checkTags(six))
        assertEquals(NoteError.TOO_MANY_TAGS, NoteRules.checkTagsInput(six.joinToString(" ")))
    }

    @Test
    fun validate_reportsEveryBrokenField() {
        val note = Note(title = "t".repeat(101), body = "b".repeat(5001), tags = listOf("BAD"))
        assertEquals(
            listOf(NoteError.TITLE_TOO_LONG, NoteError.BODY_TOO_LONG, NoteError.TAG_INVALID_CHARS),
            NoteRules.validate(note),
        )
    }
}
