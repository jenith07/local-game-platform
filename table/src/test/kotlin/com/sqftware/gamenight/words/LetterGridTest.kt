package com.sqftware.gamenight.words

import com.sqftware.gamenight.table.letterDice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LetterGridTest {
    private val grid = LetterGrid(letterDice("STAR EINE QTSG XZVU"))

    @Test
    fun aWordGoesFromDieToDieAcrossDownOrCornerToCorner() {
        assertEquals(listOf(0, 1, 2, 3), grid.path("STAR"))
        assertEquals(listOf(0, 5, 10), grid.path("SIS"))
        assertNull("not next to each other", grid.path("SAX"))
        assertNull("no row goes on into the next", grid.path("REI"))
    }

    @Test
    fun aDieIsNotUsedTwice() = assertNull(grid.path("STATE"))

    @Test
    fun aQComesWithItsU() {
        assertEquals(listOf(8, 5, 1), grid.path("QUIT"))
        assertEquals("QUIT", grid.spelled(listOf(8, 5, 1)))
        assertNull(grid.path("QIT"))
    }

    @Test
    fun aTouchGoesOnOrBackOrStartsAnew() {
        assertEquals(listOf(0), grid.touched(emptyList(), 0))
        assertEquals(listOf(0, 1), grid.touched(listOf(0), 1))
        assertEquals(listOf(0), grid.touched(listOf(0, 1), 1))
        assertEquals(listOf(0), grid.touched(listOf(0, 1, 2), 0))
        assertEquals(listOf(15), grid.touched(listOf(0, 1), 15))
    }
}
