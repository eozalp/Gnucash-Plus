package com.example.ai

/**
 * Active input keyboard mode for [com.example.ui.components.SmartEntryDock].
 */
enum class SmartKeyboardMode {
    /** Standard Android system text keyboard (accounts, keywords, notes, dates). */
    TEXT,

    /** Built-in full numeric & inline math calculator keyboard (amounts, splits, math). */
    CALCULATOR
}

/**
 * Semantic user action that mutated the Smart Entry draft, allowing [SmartKeyboardAdvisor]
 * to switch smoothly between [SmartKeyboardMode.TEXT] and [SmartKeyboardMode.CALCULATOR]
 * without fighting mid-word typing, arrows (`->`), dates, or backspacing.
 */
enum class SmartInputTrigger {
    /** User typed characters on the Android system keyboard. */
    TYPED_TEXT,

    /** User deleted characters (backspace / cut) on the system keyboard. */
    DELETED_TEXT,

    /** User tapped an autocomplete or quick-start suggestion chip. */
    PICKED_SUGGESTION,

    /** User tapped an operator chip from the syntax ribbon (`@`, `#`, `->`, `+`, `//`, etc.). */
    INSERTED_OPERATOR,

    /** User tapped the Space key on the built-in calculator keyboard. */
    CALC_SPACE,

    /** User tapped `= Result` on the built-in calculator keyboard. */
    CALC_EVALUATE,

    /** User tapped a digit, math operator, currency, or delete key on the calculator keyboard. */
    CALC_KEY,

    /** User tapped inside the input field to reposition the cursor without changing text. */
    CURSOR_MOVED
}

/**
 * Deterministic, 0ms context-aware keyboard router for Alvetak Ledger's Smart Entry Dock.
 *
 * Smart & non-fighting transitions:
 * - Picking a source/target/merchant chip when the current split leg still lacks an amount -> [SmartKeyboardMode.CALCULATOR]
 * - Picking a source/target/merchant chip when the leg already has an amount -> [SmartKeyboardMode.TEXT]
 * - Tapping `+` split operator (or typing ` + ` after an amount) -> [SmartKeyboardMode.CALCULATOR]
 * - Typing `*`, `×`, `÷`, or tight `+` right after a digit/paren on system IME -> [SmartKeyboardMode.CALCULATOR]
 * - Typing a standalone currency symbol (`₺`, `$`, `€`, `£`) when leg lacks an amount -> [SmartKeyboardMode.CALCULATOR]
 * - Tapping Space on the calculator after an amount when the current leg still needs a target/label -> [SmartKeyboardMode.TEXT]
 * - Tapping text-oriented operators (`@`, `#`, `->`, `<-`, `>`, `//`, `?`) or folder drill-down -> [SmartKeyboardMode.TEXT]
 * - Moving cursor onto text/tag/note while Calculator is open -> [SmartKeyboardMode.TEXT]; moving cursor inside a standalone amount while Text is open -> [SmartKeyboardMode.CALCULATOR]
 *
 * Never interrupts:
 * - Typing `-` (so `500 -> yemek` or `100-Varlıklar` never triggers calculator)
 * - Typing `/` (so `12/04` dates never trigger calculator)
 * - Picking dates or tapping `^` (lets the date strip + calendar picker work without keyboard bounce)
 * - Typing multi-word phrases or `@tag ` on the system keyboard
 * - Pressing Space on the calculator when the leg already has a target/item word
 */
object SmartKeyboardAdvisor {

    private val DATE_SIGIL_REGEX = Regex("""\^[^\s,;+:]*""")
    private val QUOTED_TAG_REGEX = Regex("""[@#]"[^"]*"""")
    private val UNQUOTED_TAG_REGEX = Regex("""[@#][^\s,;+:]+""")
    private val STANDALONE_AMOUNT_REGEX = Regex("""(?<![\p{L}\p{N}@#^])(?:\d+(?:[.,]\d+)?|\?)""")
    private val UNAMBIGUOUS_MATH_TRIGGER_REGEX = Regex("""(?:\d|\))[*×÷+]$""")
    private val STANDALONE_CURRENCY_TRIGGER_REGEX = Regex("""(?:^|\s)[₺$€£]$""")
    private val ARROW_SPACE_TRIGGER_REGEX = Regex("""(?:->|=>|➔)\s$""")
    private val NUMERIC_TOKEN_REGEX = Regex("""^[₺$€£]?\d[\d.,*×÷/\-+()%]*[₺$€£%]?$""")
    private val CURRENCY_CHARS = setOf('₺', '$', '€', '£')

    fun recommendMode(
        newText: String,
        newCursorPos: Int,
        currentMode: SmartKeyboardMode,
        trigger: SmartInputTrigger,
        previousText: String = "",
        previousCursorPos: Int = 0,
        suggestionKind: SuggestionKind? = null,
        insertedText: String = "",
        operatorSymbol: String? = null
    ): SmartKeyboardMode {
        val safeCursor = newCursorPos.coerceIn(0, newText.length)
        val beforeCursor = newText.substring(0, safeCursor)

        // Inside a `/ description` or `// note` -> always Text keyboard
        if (SmartLedgerParser.findFirstSuffixIndex(beforeCursor) >= 0) {
            return SmartKeyboardMode.TEXT
        }

        // Empty field -> stay calm if cleared inside calculator, otherwise Text
        if (newText.isBlank()) {
            return if (trigger == SmartInputTrigger.CALC_KEY) currentMode else SmartKeyboardMode.TEXT
        }

        return when (trigger) {
            SmartInputTrigger.CALC_KEY,
            SmartInputTrigger.CALC_EVALUATE -> SmartKeyboardMode.CALCULATOR

            SmartInputTrigger.DELETED_TEXT -> currentMode

            SmartInputTrigger.CURSOR_MOVED -> {
                recommendForCursorPosition(newText, safeCursor, currentMode)
            }

            SmartInputTrigger.CALC_SPACE -> {
                // Only flip to Text when the user just finished an amount AND this leg still needs
                // a target account or item description (avoid popping IME on already-complete entries).
                val trimmedBefore = beforeCursor.trimEnd()
                val lastChar = trimmedBefore.lastOrNull()
                val endedWithNumber = lastChar != null &&
                    (lastChar.isDigit() || lastChar == '%' || lastChar == ')' || lastChar in CURRENCY_CHARS)
                if (endedWithNumber && !segmentHasTargetOrDescription(extractActiveSplitSegment(trimmedBefore))) {
                    SmartKeyboardMode.TEXT
                } else {
                    currentMode
                }
            }

            SmartInputTrigger.INSERTED_OPERATOR -> {
                when (operatorSymbol) {
                    // Standardized `val #target` flow: `->` and `+` are immediately followed by a target amount (`val`)
                    "->" -> SmartKeyboardMode.CALCULATOR
                    "+" -> if (previousText.isNotBlank()) SmartKeyboardMode.CALCULATOR else currentMode
                    // `:` starts a new `@source` block, so switch straight to TEXT for `@kaynak2`
                    ":", "@", "#", "<-", ">", "/", "//", "?" -> SmartKeyboardMode.TEXT
                    // `^` shows date chips + calendar picker right above; don't bounce the keyboard!
                    "^" -> currentMode
                    else -> currentMode
                }
            }

            SmartInputTrigger.PICKED_SUGGESTION -> {
                when (suggestionKind) {
                    SuggestionKind.FOLDER_DRILLDOWN -> SmartKeyboardMode.TEXT
                    // Picking a date chip should never unexpectedly jump keyboards
                    SuggestionKind.DATE_SHORTCUT -> currentMode
                    SuggestionKind.ACTION_HINT -> {
                        val trimmed = insertedText.trim()
                        when {
                            trimmed.startsWith("+ ?") -> SmartKeyboardMode.TEXT
                            trimmed == "+" || trimmed == "->" -> SmartKeyboardMode.CALCULATOR
                            trimmed == ":" -> SmartKeyboardMode.TEXT
                            else -> SmartKeyboardMode.TEXT
                        }
                    }
                    SuggestionKind.SOURCE_ACCOUNT,
                    SuggestionKind.TARGET_ACCOUNT,
                    SuggestionKind.MERCHANT_RULE -> {
                        // Check whether the active split leg ALREADY had an amount BEFORE inserting
                        // this suggestion (immune to numbered accounts like "121 Nakit").
                        val prevBeforeCursor = previousText.substring(0, previousCursorPos.coerceIn(0, previousText.length))
                        val prevSegment = extractActiveSplitSegment(prevBeforeCursor)
                        if (segmentHasAmount(prevSegment)) {
                            // Amount already exists — hand off to TEXT so user can add note/target/send cleanly
                            SmartKeyboardMode.TEXT
                        } else {
                            SmartKeyboardMode.CALCULATOR
                        }
                    }
                    null -> currentMode
                }
            }

            SmartInputTrigger.TYPED_TEXT -> {
                // Only auto-switch on strictly unambiguous signals while typing on system IME.
                val lastToken = beforeCursor.substringAfterLast(' ')

                // 1. Explicit math right after a digit/paren (`3*`, `450×`, `1000÷`, `450+`)
                //    Never triggers on `-` (breaks `->`) or `/` (breaks dates).
                if (!lastToken.startsWith("^") &&
                    !isCursorInsideQuotes(newText, safeCursor) &&
                    UNAMBIGUOUS_MATH_TRIGGER_REGEX.containsMatchIn(beforeCursor)
                ) {
                    return SmartKeyboardMode.CALCULATOR
                }

                // 2. Standalone currency symbol (`₺`, `$`, `€`, `£`) when leg doesn't have an amount yet
                if (!isCursorInsideQuotes(newText, safeCursor) &&
                    STANDALONE_CURRENCY_TRIGGER_REGEX.containsMatchIn(beforeCursor) &&
                    !segmentHasAmount(extractActiveSplitSegment(beforeCursor))
                ) {
                    return SmartKeyboardMode.CALCULATOR
                }

                // 3. Explicit forward flow arrow followed by space (`@banka -> `) -> ready for `val #target`!
                if (!isCursorInsideQuotes(newText, safeCursor) &&
                    ARROW_SPACE_TRIGGER_REGEX.containsMatchIn(beforeCursor)
                ) {
                    return SmartKeyboardMode.CALCULATOR
                }

                // 4. Explicit split leg separator ` + ` typed after a segment that already had an amount
                if (Regex("""\S\s+\+\s$""").containsMatchIn(beforeCursor)) {
                    val beforePlus = beforeCursor.substringBeforeLast('+').trimEnd()
                    if (segmentHasAmount(extractActiveSplitSegment(beforePlus))) {
                        return SmartKeyboardMode.CALCULATOR
                    }
                }

                currentMode
            }
        }
    }

    private fun isCursorInsideQuotes(text: String, cursor: Int): Boolean {
        var inQuotes = false
        val limit = cursor.coerceIn(0, text.length)
        for (i in 0 until limit) {
            if (text[i] == '"') inQuotes = !inQuotes
        }
        return inQuotes
    }

    private fun recommendForCursorPosition(
        text: String,
        cursor: Int,
        currentMode: SmartKeyboardMode
    ): SmartKeyboardMode {
        if (isCursorInsideQuotes(text, cursor)) {
            return SmartKeyboardMode.TEXT
        }

        // Identify the non-whitespace token touching the cursor
        var start = cursor
        while (start > 0 && !text[start - 1].isWhitespace() && text[start - 1] != ',' && text[start - 1] != ';' && text[start - 1] != ':') {
            start--
        }
        var end = cursor
        while (end < text.length && !text[end].isWhitespace() && text[end] != ',' && text[end] != ';' && text[end] != ':') {
            end++
        }
        val token = text.substring(start, end)
        if (token.isEmpty()) return currentMode

        // Tags, dates, arrows, or alphabetic words -> TEXT when calculator is open
        if (token.startsWith("@") || token.startsWith("#") || token.startsWith("^") ||
            token == "->" || token == "<-" || token.any { it.isLetter() }
        ) {
            return if (currentMode == SmartKeyboardMode.CALCULATOR) SmartKeyboardMode.TEXT else currentMode
        }

        // Pure standalone numeric/math token -> CALCULATOR when text keyboard is open
        if (NUMERIC_TOKEN_REGEX.matches(token) && token.any { it.isDigit() }) {
            return SmartKeyboardMode.CALCULATOR
        }

        return currentMode
    }

    /**
     * Extracts the currently active split leg before the cursor, ignoring separators inside quotes.
     */
    internal fun extractActiveSplitSegment(beforeCursor: String): String {
        var inQuotes = false
        var lastSplitBoundary = 0
        var i = 0
        while (i < beforeCursor.length) {
            val ch = beforeCursor[i]
            if (ch == '"') {
                inQuotes = !inQuotes
            } else if (!inQuotes) {
                if (ch == ',' || ch == ';' || ch == '\n') {
                    lastSplitBoundary = i + 1
                } else if (ch == ':') {
                    val prev = beforeCursor.getOrNull(i - 1)
                    val next = beforeCursor.getOrNull(i + 1)
                    val isTime = prev?.isDigit() == true && next?.isDigit() == true
                    val isUrl = next == '/' && beforeCursor.getOrNull(i + 2) == '/'
                    if (!isTime && !isUrl) {
                        lastSplitBoundary = i + 1
                    }
                } else if (ch == '+') {
                    val prevIsSpace = i > 0 && beforeCursor[i - 1].isWhitespace()
                    val nextIsSpaceOrEnd = i + 1 >= beforeCursor.length || beforeCursor[i + 1].isWhitespace()
                    if (prevIsSpace && nextIsSpaceOrEnd) {
                        lastSplitBoundary = i + 1
                    }
                }
            }
            i++
        }
        return beforeCursor.substring(lastSplitBoundary)
    }

    /**
     * Checks if a split segment already contains a monetary amount or `?` wildcard,
     * strictly ignoring digits inside `@"121 Nakit"`, `#"110 Mal"`, or `^12.04` sigils.
     */
    internal fun segmentHasAmount(segment: String): Boolean {
        val stripped = segment
            .replace(DATE_SIGIL_REGEX, " ")
            .replace(QUOTED_TAG_REGEX, " ")
            .replace(UNQUOTED_TAG_REGEX, " ")
        return STANDALONE_AMOUNT_REGEX.containsMatchIn(stripped)
    }

    /**
     * Checks whether the current split segment already contains a `#target` tag or a non-numeric
     * description/account word (excluding `@source` tags, `^date` sigils, arrows, and currency labels).
     */
    internal fun segmentHasTargetOrDescription(segment: String): Boolean {
        if (segment.contains('#')) return true
        val stripped = segment
            .replace(DATE_SIGIL_REGEX, " ")
            .replace(Regex("""@"[^"]*""""), " ")
            .replace(Regex("""@[^\s,;+]+"""), " ")
            .replace(Regex("""->|<-|=>|<=|➔|←"""), " ")
        return stripped
            .split(Regex("""[\s,;+()/*×÷\-−%]+"""))
            .any { tok ->
                val clean = tok.trim('"', '\'', '₺', '$', '€', '£')
                clean.length >= 2 &&
                    clean.any { it.isLetter() } &&
                    clean.lowercase() !in setOf("tl", "try", "usd", "eur", "gbp", "lira")
            }
    }
}
