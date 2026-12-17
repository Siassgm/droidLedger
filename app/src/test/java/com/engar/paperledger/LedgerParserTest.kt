package com.engar.paperledger

import org.junit.Assert.*
import org.junit.Test

class LedgerParserTest {

    @Test
    fun parsesAccountCategoryAndTransactions() {
        val result = LedgerParser.parse(
            """
            ** حساب شخصی
            * کافه
            + ۱۹۰ خرید
            - ۱۲۰ هزینه
            *
            **
            """.trimIndent()
        )

        val account = result.roots.first {
            it.kind == LedgerParser.Kind.ACCOUNT
        }
        val category = account.children.first {
            it.kind == LedgerParser.Kind.CATEGORY
        }
        val transactions = category.children.filter {
            it.kind == LedgerParser.Kind.TRANSACTION
        }

        assertEquals("حساب شخصی", account.content)
        assertEquals("کافه", category.content)
        assertEquals(2, transactions.size)
        assertEquals(190.0, transactions[0].amount!!, 0.001)
        assertEquals(-120.0, transactions[1].amount!!, 0.001)
        assertTrue(result.diagnostics.isEmpty())
    }

    @Test
    fun parsesWesternDigitsAndSettlementMarker() {
        val result = LedgerParser.parse("+ 195 noodles @")
        val transaction = result.roots.first()

        assertEquals(LedgerParser.Kind.TRANSACTION, transaction.kind)
        assertEquals(195.0, transaction.amount!!, 0.001)
        assertEquals("noodles", transaction.content)
        assertTrue(transaction.settled)
    }

    @Test
    fun reportsInvalidTransactionAmount() {
        val result = LedgerParser.parse("- cost without amount")

        assertTrue(
            result.diagnostics.any {
                it.lineNumber == 1 &&
                    it.message.contains("مبلغ")
            }
        )
    }

    @Test
    fun reportsUnclosedAccountAndCategory() {
        val result = LedgerParser.parse(
            """
            ** حساب
            * کافه
            """.trimIndent()
        )

        assertTrue(
            result.diagnostics.any {
                it.message.contains("حساب")
            }
        )
        assertTrue(
            result.diagnostics.any {
                it.message.contains("دسته‌بندی")
            }
        )
    }

    @Test
    fun reportsClosingMarkerWithoutOpenScope() {
        val result = LedgerParser.parse("**")

        assertTrue(result.diagnostics.isNotEmpty())
    }

    @Test
    fun distinguishesThreeCalculationMarkers() {
        val result = LedgerParser.parse(
            """
            * کافه
            =
            ==
            ===
            *
            """.trimIndent()
        )

        val calculationNodes = result.roots
            .first { it.kind == LedgerParser.Kind.CATEGORY }
            .children
            .filter {
                it.kind == LedgerParser.Kind.GROUP_BY_DESCRIPTION ||
                it.kind == LedgerParser.Kind.GROUP_BY_SIGN ||
                it.kind == LedgerParser.Kind.FINAL_BALANCE
            }

        assertEquals(3, calculationNodes.size)
        assertEquals(
            LedgerParser.Kind.GROUP_BY_DESCRIPTION,
            calculationNodes[0].kind
        )
        assertEquals(
            LedgerParser.Kind.GROUP_BY_SIGN,
            calculationNodes[1].kind
        )
        assertEquals(
            LedgerParser.Kind.FINAL_BALANCE,
            calculationNodes[2].kind
        )
    }


    @Test
    fun parsesIndependentSettlementAmount() {
        val result = LedgerParser.parse(
            """
            + 100 noodles @ 70
            - 100 cost @ 70
            """.trimIndent()
        )

        val transactions = result.roots.filter {
            it.kind == LedgerParser.Kind.TRANSACTION
        }

        assertEquals(2, transactions.size)

        assertEquals(100.0, transactions[0].amount!!, 0.001)
        assertTrue(transactions[0].settled)
        assertEquals(70.0, transactions[0].settlementAmount!!, 0.001)

        assertEquals(-100.0, transactions[1].amount!!, 0.001)
        assertTrue(transactions[1].settled)
        assertEquals(70.0, transactions[1].settlementAmount!!, 0.001)
    }

    @Test
    fun parsesPersianDigitsInSettlementAmount() {
        val result = LedgerParser.parse("+ ۱۰۰ خرید @ ۷۰")
        val transaction = result.roots.first()

        assertEquals(100.0, transaction.amount!!, 0.001)
        assertEquals("خرید", transaction.content)
        assertTrue(transaction.settled)
        assertEquals(70.0, transaction.settlementAmount!!, 0.001)
    }
}
