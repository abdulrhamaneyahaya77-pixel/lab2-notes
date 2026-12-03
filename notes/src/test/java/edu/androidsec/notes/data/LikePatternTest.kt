package edu.androidsec.notes.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LikePatternTest {

    @Test
    fun plainText_isWrappedInPercents() {
        assertEquals("%молоко%", LikePattern.contains("молоко"))
    }

    @Test
    fun wildcardsAndEscape_areEscaped() {
        assertEquals("%100\\%%", LikePattern.contains("100%"))
        assertEquals("%a\\_b%", LikePattern.contains("a_b"))
        assertEquals("%c:\\\\dir%", LikePattern.contains("c:\\dir"))
    }

    @Test
    fun emptyQuery_matchesEverything() {
        assertEquals("%%", LikePattern.contains(""))
    }
}
