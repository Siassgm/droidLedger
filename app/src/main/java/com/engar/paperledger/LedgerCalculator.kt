package com.engar.paperledger

import com.engar.paperledger.LedgerParser.Kind
import com.engar.paperledger.LedgerParser.Node
import java.math.BigDecimal

/** Evaluates "=", "==" and "===" as defined in SPEC.md. */
object LedgerCalculator {

    data class Sums(
        val positive: BigDecimal = BigDecimal.ZERO,
        val negative: BigDecimal = BigDecimal.ZERO
    ) {
        val net: BigDecimal get() = positive + negative

        operator fun plus(value: BigDecimal) =
            if (value.signum() < 0) copy(negative = negative + value)
            else copy(positive = positive + value)
    }

    /** One line of a "==" summary: a description, or a child account/category. */
    data class Row(val label: String, val isScope: Boolean, val sums: Sums)

    data class Calculation(
        val lineNumber: Int,
        val kind: Kind,
        val total: Sums,
        /** Filled only for "==". */
        val rows: List<Row>,
        /** Lines in range with errors, so the total may be wrong. */
        val errorLines: List<Int>
    )

    private data class Entry(
        val label: String,
        val isScope: Boolean,
        val lineNumber: Int,
        val node: Node
    )

    fun calculate(parsed: LedgerParser.Result): List<Calculation> {
        val errors = parsed.diagnostics
            .filter { it.severity == LedgerParser.Severity.ERROR }
            .map { it.lineNumber }
            .toSet()
        val results = mutableListOf<Calculation>()

        fun visit(siblings: List<Node>) {
            siblings.forEachIndexed { index, node ->
                when (node.kind) {
                    Kind.ACCOUNT, Kind.CATEGORY -> visit(node.children)
                    Kind.GROUP_BY_DESCRIPTION,
                    Kind.GROUP_BY_SIGN,
                    Kind.FINAL_BALANCE ->
                        results += evaluate(node, siblings.subList(0, index), errors)
                    else -> {}
                }
            }
        }

        visit(parsed.roots)
        return results.sortedBy { it.lineNumber }
    }

    private fun evaluate(marker: Node, before: List<Node>, errors: Set<Int>): Calculation {
        val entries = mutableListOf<Entry>()

        fun collect(node: Node, scope: Node?) {
            when (node.kind) {
                Kind.TRANSACTION -> entries += Entry(
                    scope?.content ?: node.content,
                    scope != null,
                    node.lineNumber,
                    node
                )
                Kind.ACCOUNT, Kind.CATEGORY ->
                    // "=" sees only its own level.
                    if (marker.kind != Kind.GROUP_BY_DESCRIPTION) {
                        node.children.forEach { collect(it, scope ?: node) }
                    }
                else -> {}
            }
        }

        before.forEach { collect(it, null) }

        fun sum(list: List<Entry>) =
            list.flatMap { effects(it.node) }.fold(Sums()) { sums, value -> sums + value }

        val rows =
            if (marker.kind != Kind.GROUP_BY_SIGN) emptyList()
            else entries.groupBy { it.isScope to it.label }
                .map { (key, list) -> Row(key.second, key.first, sum(list)) }

        return Calculation(
            marker.lineNumber,
            marker.kind,
            sum(entries),
            rows,
            entries.map { it.lineNumber }.filter { it in errors }
        )
    }

    /** The transaction itself and, for "@", the opposite settlement. */
    private fun effects(node: Node): List<BigDecimal> {
        val amount = node.amount ?: return emptyList()
        if (!node.settled) return listOf(amount)

        val settlement = node.settlementAmount ?: amount.abs()
        return listOf(
            amount,
            if (node.marker == "-") settlement else settlement.negate()
        )
    }
}
