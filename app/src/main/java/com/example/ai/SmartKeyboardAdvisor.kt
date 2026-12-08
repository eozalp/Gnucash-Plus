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
 * Predictable, non-fighting transitions:
 * - Forward flow `->` (operator chip, Enter suggestion, or typed `-> `) -> [SmartKeyboardMode.CALCULATOR] for `val #target`
 * - Split `+` (operator chip, Enter suggestion, or typed ` + ` after an amount) -> [SmartKeyboardMode.CALCULATOR]
 * - Picking a target/merchant chip when the active leg still lacks an amount -> [SmartKeyboardMode.CALCULATOR]
 * - Picking a target/merchant chip when the leg already has an amount -> [SmartKeyboardMode.TEXT]
 * - Picking a `@source` chip -> stays calmly in [SmartKeyboardMode.TEXT] so user can accept `->` without keyboard bounce
 * - Typing unambiguous inline math (`3*`, `450×`, `1000÷`, `450+`) -> [SmartKeyboardMode.CALCULATOR]
 * - Tapping Space on the calculator after an amount when the leg still needs a target -> [SmartKeyboardMode.TEXT]
 * - Tapping text-oriented operators (`:`, `@`, `#`, `<-`, `>`, `/`, `//`, `?`) or folder drill-down -> [SmartKeyboardMode.TEXT]
 *
 * Never interrupts:
 * - Cursor repositioning taps (`CURSOR_MOVED`, unless moving inside `/ desc` or `// note`)
 * - Backspacing / deletions (`DELETED_TEXT`)
 * - Typing `-` (so `->` never triggers calculator) or `/` (so dates/descriptions never trigger calculator)
 * - Picking dates or tapping `^`
 * - Manual `[ABC]` / `[Calc]` toggles
 */
object SmartKeyboardAdvisor {

    private val DATE_SIGIL_REGEX = Regex("""\^[^\s,;+:]*""")
    private val QUOTED_TAG_REGEX = Regex("""[@#]"[^"]*"""")
    private val UNQUOTED_TAG_REGEX = Regex("""[@#][^\s,;+:]+""")
    private val STANDALONE_AMOUNT_REGEX = Regex("""(?<![\p{L}\p{N}@#^])(?:\d+(?:[.,]\d+)?|\?)""")
    private val UNAMBIGUOUS_MATH_TRIGGER_REGEX = Regex("""(?:\d|\))[*×÷+]$""")
    private val ARROW_SPACE_TRIGGER_REGEX = Regex("""(?:->|=>|➔)\s$""")
    private val NUMERIC_TOKEN_REGEX = Regex("""^\d[\d.,*×÷/\-+()%]*$""")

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

        // Inside a `/ description` or `// note` of the ACTIVE split leg -> always Text keyboard
        val activeColonBlock = SmartAutocompleteEngine.extractActiveColonBlock(beforeCursor)
        val activeSplitLeg = extractActiveSplitSegment(activeColonBlock)
        if (SmartLedgerParser.findFirstSuffixIndex(activeSplitLeg) >= 0) {
            return SmartKeyboardMode.TEXT
        }

        // Empty field -> stay calm if cleared inside calculator, otherwise Text
        if (newText.isBlank()) {
            return if (trigger == SmartInputTrigger.CALC_KEY) currentMode else SmartKeyboardMode.TEXT
        }

        return when (trigger) {
            SmartInputTrigger.CALC_KEY,
            SmartInputTrigger.CALC_EVALUATE -> SmartKeyboardMode.CALCULATOR

            // Never yank keyboard mode when deleting characters or repositioning the cursor
            SmartInputTrigger.DELETED_TEXT,
            SmartInputTrigger.CURSOR_MOVED -> currentMode

            SmartInputTrigger.CALC_SPACE -> {
                // Flip to Text only when the user just finished an amount AND this leg still needs
                // a target account or description (avoid popping IME on already-complete entries).
                val trimmedBefore = beforeCursor.trimEnd()
                val lastChar = trimmedBefore.lastOrNull()
                val endedWithNumber = lastChar != null &&
                    (lastChar.isDigit() || lastChar == '%' || lastChar == ')')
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
                    SuggestionKind.SOURCE_ACCOUNT -> {
                        // Stay in TEXT after picking `@source` so the user can accept `-> Akış`
                        // smoothly (which opens CALCULATOR for `val #target`) without keyboard bounce.
                        SmartKeyboardMode.TEXT
                    }
                    SuggestionKind.TARGET_ACCOUNT,
                    SuggestionKind.MERCHANT_RULE -> {
                        // Check whether the active split leg ALREADY had an amount BEFORE inserting
                        // this suggestion (immune to numbered accounts like "121 Nakit").
                        val prevBeforeCursor = previousText.substring(0, previousCursorPos.coerceIn(0, previousText.length))
                        val prevSegment = extractActiveSplitSegment(prevBeforeCursor)
                        if (segmentHasAmount(prevSegment)) {
                            // Amount already exists — hand off to TEXT so user can add note/desc/send cleanly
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
                //    Never triggers on `-` (breaks `->`) or `/` (breaks dates/descriptions).
                if (!lastToken.startsWith("^") &&
                    !isCursorInsideQuotes(newText, safeCursor) &&
                    UNAMBIGUOUS_MATH_TRIGGER_REGEX.containsMatchIn(beforeCursor)
                ) {
                    return SmartKeyboardMode.CALCULATOR
                }

                // 2. Explicit forward flow arrow followed by space (`@banka -> `) -> ready for `val #target`!
                if (!isCursorInsideQuotes(newText, safeCursor) &&
                    ARROW_SPACE_TRIGGER_REGEX.containsMatchIn(beforeCursor)
                ) {
                    return SmartKeyboardMode.CALCULATOR
                }

                // 3. Explicit split leg separator ` + ` typed after a segment that already had an amount
                //    (unless the user is writing prose inside a `// note`)
                if (Regex("""\S\s+\+\s$""").containsMatchIn(beforeCursor)) {
                    val beforePlus = beforeCursor.substringBeforeLast('+').trimEnd()
                    val beforePlusLeg = extractActiveSplitSegment(beforePlus)
                    val insideNote = Regex("""(?<!:)//""").containsMatchIn(beforePlusLeg)
                    if (!insideNote && segmentHasAmount(beforePlusLeg)) {
                        return SmartKeyboardMode.CALCULATOR
                    }
                }

                currentMode
            }
        }
    }

    /**
     * Finds the inclusive range of a standalone numeric/math token touching [cursorPos],
     * used by the numpad `AC` key so it clears only the current number rather than wiping
     * an entire multi-split draft.
     */
    fun findNumericTokenRangeAtCursor(text: String, cursorPos: Int): IntRange? {
        if (text.isEmpty()) return null
        val safeCursor = cursorPos.coerceIn(0, text.length)
        if (isCursorInsideQuotes(text, safeCursor)) return null

        var start = safeCursor
        while (start > 0 && !text[start - 1].isWhitespace() && text[start - 1] !in charArrayOf(',', ';', ':')) {
            start--
        }
        var end = safeCursor
        while (end < text.length && !text[end].isWhitespace() && text[end] !in charArrayOf(',', ';', ':')) {
            end++
        }
        if (start >= end) return null
        val token = text.substring(start, end)
        if (token.startsWith("@") || token.startsWith("#") || token.startsWith("^")) return null
        return if (NUMERIC_TOKEN_REGEX.matches(token) && token.any { it.isDigit() }) {
            start until end
        } else {
            null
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
