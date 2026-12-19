package com.engar.paperledger

import com.engar.paperledger.LedgerParser.Kind
import java.math.BigDecimal

/** Display-only results placed after marker lines. Never part of the document. */
object GhostText {

    data class Insertion(val offset: Int, val text: String)

    fun build(text: String, calculations: List<LedgerCalculator.Calculation>): List<Insertion> {
        val lineEnds = mutableListOf<Int>()
        text.forEachIndexed { index, char -> if (char == '\n') lineEnds += index }
        lineEnds += text.length

        return calculations.map { Insertion(lineEnds[it.lineNumber - 1], render(it)) }
    }

    private fun render(calculation: LedgerCalculator.Calculation): String {
        val warning = if (calculation.errorLines.isEmpty()) "" else "  ⚠"
        val total = isolate(sums(calculation.total)) + warning
        if (calculation.kind != Kind.GROUP_BY_SIGN) return "  $total"

        val rows = calculation.rows.joinToString("") { row ->
            val label = row.label.ifEmpty { "بدون شرح" }
            "\n    ${isolate(sums(row.sums))}   $label"
        }
        return "$rows\n    $total"
    }

    fun sums(sums: LedgerCalculator.Sums): String {
        val positive = sums.positive.signum() != 0
        val negative = sums.negative.signum() != 0
        return when {
            positive && negative ->
                "${signed(sums.positive)} ${signed(sums.negative)} = ${signed(sums.net)}"
            else -> "= ${signed(sums.net)}"
        }
    }

    private fun signed(value: BigDecimal): String {
        if (value.signum() == 0) return "0"
        val plain = value.stripTrailingZeros().toPlainString()
        return if (value.signum() > 0) "+$plain" else plain
    }

    // Keeps the signs in order inside a right-to-left line.
    private fun isolate(text: String) = "\u2066$text\u2069"

    fun toDisplay(offset: Int, insertions: List<Insertion>): Int =
        offset + insertions.sumOf { if (it.offset < offset) it.text.length else 0 }

    fun toSource(offset: Int, insertions: List<Insertion>): Int {
        var added = 0
        for (insertion in insertions) {
            val start = insertion.offset + added
            if (offset <= start) break
            if (offset <= start + insertion.text.length) return insertion.offset
            added += insertion.text.length
        }
        return offset - added
    }

    /** Index of the source line containing [offset]; lineStarts is sorted. */
    fun lineIndexAt(offset: Int, lineStarts: List<Int>): Int {
        val found = lineStarts.binarySearch(offset)
        return if (found >= 0) found else -found - 2
    }
}
