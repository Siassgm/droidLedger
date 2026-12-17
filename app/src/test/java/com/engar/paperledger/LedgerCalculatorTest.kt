package com.engar.paperledger

import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class LedgerCalculatorTest {

    private fun calculate(vararg lines: String) =
        LedgerCalculator.calculate(LedgerParser.parse(lines.joinToString("\n")))

    private fun assertSums(positive: Int, negative: Int, sums: LedgerCalculator.Sums) {
        assertEquals(0, BigDecimal(positive).compareTo(sums.positive))
        assertEquals(0, BigDecimal(negative).compareTo(sums.negative))
    }

    @Test
    fun settlementAddsOppositeAmount() {
        fun net(line: String) = calculate(line, "=").single().total.net.toInt()

        assertEquals(30, net("+ 100 @ 70"))
        assertEquals(-30, net("- 100 @ 70"))
        assertEquals(20, net("- 100 @ 120"))
        assertEquals(-30, net("+ 100 @ 130"))
        assertEquals(0, net("+ 100 @"))
    }

    @Test
    fun groupsByDescriptionAndSign() {
        val result = calculate(
            "+ 100 قهوه", "- 60 قهوه", "+ 120 شیر", "- 30 قهوه", "=="
        ).single()

        assertEquals(listOf("قهوه", "شیر"), result.rows.map { it.label })
        assertSums(100, -90, result.rows[0].sums)
        assertSums(220, -90, result.total)
    }

    @Test
    fun markersRespectLevelsAndDoNotCutRanges() {
        val results = calculate(
            "** حساب", "+ 10", "* کافه", "+ 200", "- 100", "=", "* /کافه",
            "* مهراد", "- 300", "+ 100", "* /مهراد",
            "=", "==", "===", "+ 5", "=", "** /حساب"
        )

        assertSums(200, -100, results[0].total)
        assertSums(10, 0, results[1].total)
        assertEquals(listOf("", "کافه", "مهراد"), results[2].rows.map { it.label })
        assertSums(310, -400, results[2].total)
        assertSums(310, -400, results[3].total)
        assertSums(15, 0, results[4].total)
    }

    @Test
    fun reportsLinesThatCouldNotBeCounted() {
        val result = calculate("+ 1,5", "+ 10", "=").single()

        assertEquals(listOf(1), result.errorLines)
        assertSums(10, 0, result.total)
    }
}
