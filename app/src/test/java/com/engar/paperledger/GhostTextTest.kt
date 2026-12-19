package com.engar.paperledger

import org.junit.Assert.*
import org.junit.Test

class GhostTextTest {

    private fun ghosts(text: String) =
        GhostText.build(text, LedgerCalculator.calculate(LedgerParser.parse(text)))

    @Test
    fun placesResultAtEndOfMarkerLine() {
        val result = ghosts("+ 120\n- 130\n=\n+ 1").single()

        assertEquals(13, result.offset)
        assertTrue(result.text.contains("+120 -130 = -10"))
    }

    @Test
    fun cursorMappingRoundTrips() {
        val text = "+ 1\n=\n+ 2\n==\n"
        val insertions = ghosts(text)
        val shown = text.length + insertions.sumOf { it.text.length }

        for (offset in 0..text.length) {
            val display = GhostText.toDisplay(offset, insertions)
            assertEquals(offset, GhostText.toSource(display, insertions))
        }
        for (offset in 0..shown) {
            assertTrue(GhostText.toSource(offset, insertions) in 0..text.length)
        }
    }

    @Test
    fun findsLineContainingOffset() {
        val starts = listOf(0, 4, 9, 9 + 1)

        assertEquals(0, GhostText.lineIndexAt(0, starts))
        assertEquals(0, GhostText.lineIndexAt(3, starts))
        assertEquals(1, GhostText.lineIndexAt(4, starts))
        assertEquals(1, GhostText.lineIndexAt(8, starts))
        assertEquals(3, GhostText.lineIndexAt(10, starts))
        assertEquals(3, GhostText.lineIndexAt(99, starts))
    }

    @Test
    fun resultRowsBelongToTheirMarkerLine() {
        val text = "+ 1\n==\n+ 2"
        val insertions = ghosts(text)
        val starts = listOf(0, 4, 7)
        // A tap on a result row maps to the end of the "==" line.
        val sourceOffset = GhostText.toSource(7, insertions)

        assertEquals(1, GhostText.lineIndexAt(sourceOffset, starts))
    }
}

