package com.engar.paperledger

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
        GROUP_BY_DESCRIPTION,
        GROUP_BY_SIGN,
        FINAL_BALANCE,
        CLOSE_ACCOUNT,
        CLOSE_CATEGORY
    }

    data class Diagnostic(
        val lineNumber: Int,
        val message: String
    )

    data class Node(
        val lineNumber: Int,
        val kind: Kind,
        val marker: String,
        val content: String,
        val amount: Double? = null,
        val settled: Boolean = false,
        val settlementAmount: Double? = null,
        val children: MutableList<Node> = mutableListOf()
    )

    data class Result(
        val roots: List<Node>,
        val diagnostics: List<Diagnostic>
    )

    private data class Frame(
        val node: Node,
        val kind: Kind
    )

    fun parse(text: String): Result {
        val roots = mutableListOf<Node>()
        val diagnostics = mutableListOf<Diagnostic>()
        val scopes = mutableListOf<Frame>()

        // Calculation nodes act as parents for the following result lines.
        val calculations = mutableListOf<Node>()

        fun currentParent(): MutableList<Node> =
            calculations.lastOrNull()?.children
                ?: scopes.lastOrNull()?.node?.children
                ?: roots

        fun clearCalculations() {
            calculations.clear()
        }

        fun closeScope(kind: Kind, lineNumber: Int) {
            val index = scopes.indexOfLast { it.kind == kind }

            if (index < 0) {
                diagnostics += Diagnostic(
                    lineNumber,
                    if (kind == Kind.ACCOUNT)
                        "حساب بازی برای بستن وجود ندارد."
                    else
                        "دسته‌بندی بازی برای بستن وجود ندارد."
                )
                return
            }

            // Closing a scope also ends calculation contexts nested inside it.
            while (scopes.size > index) {
                scopes.removeAt(scopes.lastIndex)
            }
            clearCalculations()
        }

        text.split('\n').forEachIndexed { index, rawLine ->
            val lineNumber = index + 1
            val line = rawLine.removeSuffix("\r")

            if (line.isBlank()) return@forEachIndexed

            when {
                line == "**" -> {
                    clearCalculations()
                    val node = Node(
                        lineNumber, Kind.CLOSE_ACCOUNT, "**", ""
                    )
                    currentParent().add(node)
                    closeScope(Kind.ACCOUNT, lineNumber)
                }

                line == "*" -> {
                    clearCalculations()
                    val node = Node(
                        lineNumber, Kind.CLOSE_CATEGORY, "*", ""
                    )
                    currentParent().add(node)
                    closeScope(Kind.CATEGORY, lineNumber)
                }

                line.startsWith("** ") -> {
                    clearCalculations()
                    val node = Node(
                        lineNumber, Kind.ACCOUNT, "**",
                        line.substring(3).trim()
                    )
                    currentParent().add(node)
                    scopes.add(Frame(node, Kind.ACCOUNT))
                }

                line.startsWith("* ") -> {
                    clearCalculations()
                    val node = Node(
                        lineNumber, Kind.CATEGORY, "*",
                        line.substring(2).trim()
                    )
                    currentParent().add(node)
                    scopes.add(Frame(node, Kind.CATEGORY))
                }

                line == "===" -> {
                    clearCalculations()
                    val node = Node(
                        lineNumber, Kind.FINAL_BALANCE, "===", ""
                    )
                    currentParent().add(node)
                    calculations.add(node)
                }

                line == "==" -> {
                    clearCalculations()
                    val node = Node(
                        lineNumber, Kind.GROUP_BY_SIGN, "==", ""
                    )
                    currentParent().add(node)
                    calculations.add(node)
                }

                line == "=" -> {
                    clearCalculations()
                    val node = Node(
                        lineNumber, Kind.GROUP_BY_DESCRIPTION, "=", ""
                    )
                    currentParent().add(node)
                    calculations.add(node)
                }

                line.startsWith("+") || line.startsWith("-") -> {
                    val marker = line.substring(0, 1)
                              val body = line.substring(1).trim()
                    val atIndex = body.indexOf('@')
                    val settled = atIndex >= 0

                    val amountBody = if (settled) {
                        body.substring(0, atIndex).trim()
                    } else {
                        body
                    }

                    val settlementBody = if (settled) {
                        body.substring(atIndex + 1).trim()
                    } else {
                        ""
                    }

                    val amountRegex = Regex(
                        """^[+-]?\s*[\d۰-۹٠-٩]+(?:[.,٬٫][\d۰-۹٠-٩]+)*"""
                    )

                    fun parseNumericAmount(raw: String): Double? {
                        val match = amountRegex.find(raw) ?: return null

                        val normalized = match.value
                            .filterNot { it.isWhitespace() }
                            .replace('٫', '.')
                            .replace("٬", "")
                            .replace(",", ".")
                            .map { char ->
                                when (char) {
                                    in '۰'..'۹' ->
                                        ('0'.code + char.code - '۰'.code).toChar()
                                    in '٠'..'٩' ->
                                        ('0'.code + char.code - '٠'.code).toChar()
                                    else -> char
                                }
                            }
                            .joinToString("")

                        return normalized.toDoubleOrNull()
                    }

                    val parsedAmount = parseNumericAmount(amountBody)
                    val amount = parsedAmount?.let {
                        if (marker == "-") -kotlin.math.abs(it)
                        else kotlin.math.abs(it)
                    }

                    val settlementAmount = if (settled && settlementBody.isNotEmpty()) {
                        parseNumericAmount(settlementBody)?.let {
                            kotlin.math.abs(it)
                        }
                    } else {
                        null
                    }

                    val amountMatch = amountRegex.find(amountBody)
                    val description = if (amountMatch != null) {
                        amountBody.substring(amountMatch.range.last + 1).trim()
                    } else {
                        amountBody
                    }

                    val node = Node(
                        lineNumber = lineNumber,
                        kind = Kind.TRANSACTION,
                        marker = marker,
                        content = description,
                        amount = amount,
                        settled = settled,
                        settlementAmount = settlementAmount
                    )
                    currentParent().add(node)

                    if (amount == null) {
                        diagnostics += Diagnostic(
                            lineNumber,
                            "مبلغ تراکنش قابل تشخیص نیست."
                        )
                    }
                }

                else -> {
                    clearCalculations()
                    currentParent().add(
                        Node(
                            lineNumber = lineNumber,
                            kind = Kind.DESCRIPTION,
                            marker = "",
                            content = line
                        )
                    )
                }
            }
        }

        scopes.forEach { frame ->
            diagnostics += Diagnostic(
                frame.node.lineNumber,
                when (frame.kind) {
                    Kind.ACCOUNT -> "حساب باز مانده و بسته نشده است."
                    Kind.CATEGORY -> "دسته‌بندی باز مانده و بسته نشده است."
                    else -> "ساختار باز مانده است."
                }
            )
        }

        return Result(roots, diagnostics)
    }
}
