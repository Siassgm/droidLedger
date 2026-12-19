package com.engar.paperledger

import java.math.BigDecimal

/**
 * Converts notebook text into a structural tree.
 *
 * The original text is never modified.
 * Parsing and financial calculations are separate responsibilities.
 */
object LedgerParser {

    enum class Kind {
        ACCOUNT,
        CATEGORY,
        TRANSACTION,
        DESCRIPTION,
        COMMENT,
        GROUP_BY_DESCRIPTION,
        GROUP_BY_SIGN,
        FINAL_BALANCE,
        CLOSE_ACCOUNT,
        CLOSE_CATEGORY
    }

    enum class Severity { WARNING, ERROR }

    data class Diagnostic(
        val lineNumber: Int,
        val message: String,
        val severity: Severity = Severity.ERROR
    )

    /** Opening and closing line of one scope. closeLine is null while unclosed. */
    data class ScopePair(
        val kind: Kind,
        val name: String,
        val openLine: Int,
        val closeLine: Int?
    )

    data class Node(
        val lineNumber: Int,
        val kind: Kind,
        val marker: String,
        val content: String,
        val amount: BigDecimal? = null,
        val settled: Boolean = false,
        /** null with settled = true means the whole amount is settled. */
        val settlementAmount: BigDecimal? = null,
        val children: MutableList<Node> = mutableListOf()
    )

    data class Result(
        val roots: List<Node>,
        val diagnostics: List<Diagnostic>,
        val pairs: List<ScopePair>
    )

    private const val DIGIT = "[0-9۰-۹٠-٩]"

    // "," and "٬" group thousands; "." and "٫" mark decimals.
    private val validNumber =
        Regex("(?:$DIGIT{1,3}(?:[,٬]$DIGIT{3})+|$DIGIT+)(?:[.٫]$DIGIT+)?")
    private val numberToken = Regex("^$DIGIT(?:[0-9۰-۹٠-٩.,٫٬]*$DIGIT)?")

    /** Returns the leading number and the remaining text, or null if invalid. */
    private fun readNumber(text: String): Pair<BigDecimal, String>? {
        val token = numberToken.find(text)?.value ?: return null
        if (!validNumber.matches(token)) return null

        val normalized = buildString {
            for (char in token) {
                when (char) {
                    ',', '٬' -> {}
                    '٫' -> append('.')
                    '.' -> append('.')
                    else -> append(Character.digit(char, 10))
                }
            }
        }
        return BigDecimal(normalized) to text.substring(token.length).trim()
    }

    // "شرح + 2000" or "شرح - 2000 @ 500": sign and amount at the end of the line.
    private val trailingTransaction = Regex(
        "^(.*\\S)\\s+([+-])\\s*($DIGIT[0-9۰-۹٠-٩.,٫٬]*)" +
            "(?:\\s*(@)(?:\\s*($DIGIT[0-9۰-۹٠-٩.,٫٬]*))?)?$"
    )

    /** Rewrites the trailing form into the leading one, for parsing only. */
    private fun leadingForm(line: String): String {
        if (line.first() in "+-*=#") return line
        val match = trailingTransaction.find(line) ?: return line
        val (description, sign, amount, at, settlement) = match.destructured
        return "$sign $amount $description" +
            (if (at.isEmpty()) "" else " @ $settlement")
    }

    private fun clean(text: String): String =
        text.trim { it.isWhitespace() || it == '\u200E' || it == '\u200F' }

    private fun description(text: String): String =
        clean(text).replace(Regex("\\s+"), " ")

    fun parse(text: String): Result {
        val roots = mutableListOf<Node>()
        val diagnostics = mutableListOf<Diagnostic>()
        val pairs = mutableListOf<ScopePair>()
        val scopes = mutableListOf<Node>()

        fun currentParent(): MutableList<Node> =
            scopes.lastOrNull()?.children ?: roots

        fun warn(lineNumber: Int, message: String) {
            diagnostics += Diagnostic(lineNumber, message, Severity.WARNING)
        }

        fun label(kind: Kind) =
            if (kind == Kind.ACCOUNT) "حساب" else "دسته‌بندی"

        fun finish(node: Node, closeLine: Int?) {
            pairs += ScopePair(node.kind, node.content, node.lineNumber, closeLine)
            if (closeLine == null) {
                warn(node.lineNumber, "${label(node.kind)} باز مانده و بسته نشده است.")
            }
        }

        fun closeScope(kind: Kind, name: String, lineNumber: Int) {
            val index = scopes.indexOfLast { it.kind == kind }

            if (index < 0) {
                diagnostics += Diagnostic(
                    lineNumber,
                    "${label(kind)} بازی برای بستن وجود ندارد."
                )
                return
            }

            // Scopes opened inside the closed one are left unclosed.
            while (scopes.size > index + 1) {
                finish(scopes.removeAt(scopes.lastIndex), null)
            }

            val opened = scopes.removeAt(index)
            if (name.isNotEmpty() && name != opened.content) {
                warn(
                    lineNumber,
                    "نام خط بستن با «${opened.content}» (خط ${opened.lineNumber}) یکی نیست."
                )
            }
            finish(opened, lineNumber)
        }

        fun add(lineNumber: Int, kind: Kind, marker: String, content: String = "") =
            Node(lineNumber, kind, marker, content).also { currentParent().add(it) }

        text.split('\n').forEachIndexed { index, rawLine ->
            val lineNumber = index + 1
            val cleaned = clean(rawLine)

            if (cleaned.isEmpty()) return@forEachIndexed
            val line = leadingForm(cleaned)

            val stars = line.takeWhile { it == '*' }.length
            val afterStars = line.substring(stars)
            val isScopeLine = stars in 1..2 &&
                (afterStars.isEmpty() || afterStars.first().isWhitespace())

            when {
                line.startsWith("#") ->
                    add(lineNumber, Kind.COMMENT, "#", description(line.removePrefix("#")))
                isScopeLine -> {
                    val kind = if (stars == 2) Kind.ACCOUNT else Kind.CATEGORY
                    val marker = "*".repeat(stars)
                    val rest = description(afterStars)

                    if (rest.isEmpty() || rest.startsWith("/")) {
                        val name = description(rest.removePrefix("/"))
                        add(
                            lineNumber,
                            if (stars == 2) Kind.CLOSE_ACCOUNT else Kind.CLOSE_CATEGORY,
                            marker,
                            name
                        )
                        closeScope(kind, name, lineNumber)
                    } else {
                        scopes.add(add(lineNumber, kind, marker, rest))
                    }
                }

                line == "===" -> add(lineNumber, Kind.FINAL_BALANCE, line)
                line == "==" -> add(lineNumber, Kind.GROUP_BY_SIGN, line)
                line == "=" -> add(lineNumber, Kind.GROUP_BY_DESCRIPTION, line)

                line.startsWith("+") || line.startsWith("-") -> {
                    val marker = line.substring(0, 1)
                    val body = clean(line.substring(1))
                    val atIndex = body.indexOf('@')
                    val amountBody =
                        if (atIndex >= 0) clean(body.substring(0, atIndex)) else body
                    val settlementBody =
                        if (atIndex >= 0) clean(body.substring(atIndex + 1)) else ""

                    val main = readNumber(amountBody)
                    var content = main?.second ?: amountBody
                    var settled = atIndex >= 0
                    var settlementAmount: BigDecimal? = null

                    if (main == null) {
                        diagnostics += Diagnostic(lineNumber, "مبلغ تراکنش قابل تشخیص نیست.")
                    }

                    if (settlementBody.isNotEmpty()) {
                        val settlement = readNumber(settlementBody)
                        if (settlement == null) {
                            // Never read a mistyped amount as a full settlement.
                            settled = false
                            diagnostics += Diagnostic(lineNumber, "مبلغ تسویه قابل تشخیص نیست.")
                        } else {
                            settlementAmount = settlement.first
                            content = "$content ${settlement.second}"
                            if (main != null && settlement.first > main.first) {
                                warn(lineNumber, "مبلغ تسویه از مبلغ تراکنش بیشتر است.")
                            }
                        }
                    }

                    currentParent().add(
                        Node(
                            lineNumber = lineNumber,
                            kind = Kind.TRANSACTION,
                            marker = marker,
                            content = description(content),
                            amount = main?.first?.let { if (marker == "-") it.negate() else it },
                            settled = settled,
                            settlementAmount = settlementAmount
                        )
                    )
                }

                else -> add(lineNumber, Kind.DESCRIPTION, "", line)
            }
        }

        while (scopes.isNotEmpty()) {
            finish(scopes.removeAt(scopes.lastIndex), null)
        }

        return Result(roots, diagnostics, pairs.sortedBy { it.openLine })
    }
}
