package com.engar.paperledger

import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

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
        assertAmount("190", transactions[0].amount)
        assertAmount("-120", transactions[1].amount)
        assertTrue(result.diagnostics.isEmpty())
    }

    @Test
    fun parsesWesternDigitsAndSettlementMarker() {
        val result = LedgerParser.parse("+ 195 noodles @")
        val transaction = result.roots.first()

        assertEquals(LedgerParser.Kind.TRANSACTION, transaction.kind)
        assertAmount("195", transaction.amount)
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

        assertAmount("100", transactions[0].amount)
        assertTrue(transactions[0].settled)
        assertAmount("70", transactions[0].settlementAmount)

        assertAmount("-100", transactions[1].amount)
        assertTrue(transactions[1].settled)
        assertAmount("70", transactions[1].settlementAmount)
    }

    @Test
    fun parsesPersianDigitsInSettlementAmount() {
        val result = LedgerParser.parse("+ ۱۰۰ خرید @ ۷۰")
        val transaction = result.roots.first()

        assertAmount("100", transaction.amount)
        assertEquals("خرید", transaction.content)
        assertTrue(transaction.settled)
        assertAmount("70", transaction.settlementAmount)
    }

    private fun assertAmount(expected: String, actual: BigDecimal?) {
        assertNotNull(actual)
        assertEquals(0, BigDecimal(expected).compareTo(actual))
    }

    private fun first(text: String) = LedgerParser.parse(text).roots.first()

    @Test
    fun readsThousandsAndDecimals() {
        assertAmount("1000", first("+ 1,000").amount)
        assertAmount("1000000", first("+ ۱٬۰۰۰٬۰۰۰").amount)
        assertAmount("2.5", first("+ ۲٫۵ شیر").amount)
        assertNull(first("+ 1,5").amount)
    }

    @Test
    fun ignoresSurroundingSpaces() {
        val result = LedgerParser.parse("  * کافه  \n   + 5\n* ")
        assertEquals(3, result.pairs.single().closeLine)
        assertTrue(result.diagnostics.isEmpty())
    }

    @Test
    fun pairsNamedClosers() {
        val result = LedgerParser.parse(
            "** حساب\n* کافه\n* شیر\n* /شیر\n* /کافه\n** /حساب"
        )
        assertEquals(listOf(6, 5, 4), result.pairs.map { it.closeLine })
        assertTrue(result.diagnostics.isEmpty())
    }

    @Test
    fun warnsOnMismatchAndUnclosedInner() {
        assertEquals(1, LedgerParser.parse("* کافه\n* /مهراد").diagnostics.size)

        val result = LedgerParser.parse("** حساب\n* کافه\n** /حساب")
        assertEquals(2, result.diagnostics.single().lineNumber)
        assertNull(result.pairs[1].closeLine)
    }

    @Test
    fun calculationMarkerDoesNotAdoptFollowingLines() {
        val category = first("* کافه\n=\n+ 5\n* /کافه")
        assertEquals(
            LedgerParser.Kind.TRANSACTION,
            category.children[1].kind
        )
        assertTrue(category.children[0].children.isEmpty())
    }

    @Test
    fun checksSettlementAmount() {
        val over = LedgerParser.parse("+ 100 @ 130")
        assertEquals(LedgerParser.Severity.WARNING, over.diagnostics.single().severity)

        val bad = LedgerParser.parse("+ 100 @ abc")
        assertFalse(bad.roots.first().settled)
        assertEquals(1, bad.diagnostics.size)
    }

    @Test
    fun acceptsSignAndAmountAtEndOfLine() {
        val trailing = first("پارسا + ۲۰۰۰")
        assertEquals(LedgerParser.Kind.TRANSACTION, trailing.kind)
        assertAmount("2000", trailing.amount)
        assertEquals("پارسا", trailing.content)

        val settled = first("قهوه - 100 @ 30")
        assertAmount("-100", settled.amount)
        assertAmount("30", settled.settlementAmount)
        assertEquals("قهوه", settled.content)

        assertTrue(first("قهوه + 5 @").settled)
    }

    @Test
    fun plainTextStaysDescription() {
        assertEquals(LedgerParser.Kind.DESCRIPTION, first("کافه - شعبه دو").kind)
        assertEquals(LedgerParser.Kind.DESCRIPTION, first("سال ۱۴۰۴").kind)
        assertEquals(LedgerParser.Kind.DESCRIPTION, first("a+5 b").kind)
    }

    @Test
    fun commentedTrailingTransactionStaysComment() {
        assertEquals(LedgerParser.Kind.COMMENT, first("# پارسا + 2000").kind)
    }
}
