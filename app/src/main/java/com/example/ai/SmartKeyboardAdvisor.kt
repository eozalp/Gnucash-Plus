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
 * Progressive grammar prediction of the next expected shorthand slot at the cursor.
 */
enum class SmartNextSlot(val preferredMode: SmartKeyboardMode) {
    /** Beginning of input — accept account, keyword, or budget amount. */
    START(SmartKeyboardMode.TEXT),

    /** Expecting a `@source` account (e.g. after `:`, `#market <- 550 `, or `550 #market <- `). */
    SOURCE_ACCOUNT(SmartKeyboardMode.TEXT),

    /** Expecting either `@source` or `#target` after a leading amount (e.g. `550 `). */
    SOURCE_OR_TARGET(SmartKeyboardMode.TEXT),

    /** Expecting `->` flow arrow (Enter-armed) or target after `@source `. */
    FLOW_ARROW_OR_AMOUNT(SmartKeyboardMode.TEXT),

    /** Expecting a numeric amount or math expression (e.g. `@banka ->`, `#market <-`, `+ `, `#market `). */
    AMOUNT(SmartKeyboardMode.CALCULATOR),

    /** Expecting a `#target` account after an amount (e.g. `@banka -> 550 `, `@banka 550 `). */
    TARGET_ACCOUNT(SmartKeyboardMode.TEXT),

    /** Cursor is inside `/ description` or `// note`. */
    DESCRIPTION_OR_NOTE(SmartKeyboardMode.TEXT),

    /** Active leg already has source, target, and amount — ready for send, `+`, `:`, `^date`, `/`, `//`. */
    COMPLETE(SmartKeyboardMode.TEXT)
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
    CURSOR_MOVED,

    /** A template, external draft, or preview quick-picker populated/replaced the draft text. */
    DRAFT_LOADED
}

/**
 * Deterministic, 0ms progressive grammar-aware keyboard router for Alvetak Ledger's Smart Entry Dock.
 *
 * Progressively predicts the next expected token slot ([SmartNextSlot]) from the active block's
 * LHS/RHS flow structure and switches cleanly between [SmartKeyboardMode.TEXT] and
 * [SmartKeyboardMode.CALCULATOR]:
 * - `@banka ->` or `@banka -> ` (typed, tapped, or Enter-accepted) -> [SmartKeyboardMode.CALCULATOR]
 * - `550 ` (Space on calculator after a leading amount) -> [SmartKeyboardMode.TEXT] for `@source` / `#target`
 * - `@banka -> 550 ` or `550 @banka -> 300 ` (Space after leg amount) -> [SmartKeyboardMode.TEXT] for `#target`
 * - `#market <- ` (no amount on LHS) -> [SmartKeyboardMode.CALCULATOR]; `550 #market <- ` -> [SmartKeyboardMode.TEXT]
 * - `#market <- 550 ` (Space after reverse-flow amount) -> [SmartKeyboardMode.TEXT] for `@source`
 * - Split `+` (operator, suggestion, or typed ` +` after a leg with amount) -> [SmartKeyboardMode.CALCULATOR]
 * - Split remainder `+ ?` or new source block `:` -> [SmartKeyboardMode.TEXT]
 * - Picking a target/merchant chip when the active leg lacks an amount -> [SmartKeyboardMode.CALCULATOR]
 * - Picking a `@source` chip in reverse flow (`#market <- @banka `) without amount -> [SmartKeyboardMode.CALCULATOR]
 * - Typing unambiguous inline math (`3*`, `450×`, `1000÷`, `450+`) -> [SmartKeyboardMode.CALCULATOR]
 * - Inside `/ description` or `// note` -> always [SmartKeyboardMode.TEXT]
 *
 * Never interrupts:
 * - Cursor repositioning taps (`CURSOR_MOVED`, unless moving inside `/ desc` or `// note`)
 * - Backspacing / deletions (`DELETED_TEXT`)
 * - Typing `-` (so `->` never misfires), `/` (dates/descriptions), plain words, or `@nakit `
 * - Picking dates or tapping `^`
 * - Manual `[ABC]` / `[Calc]` toggles
 */
object SmartKeyboardAdvisor {

    private enum class FlowDirection { NONE, FORWARD, REVERSE }

    private data class ActiveBlockAnalysis(
        val block: String,
        val flow: FlowDirection,
        val lhs: String,
        val rhs: String,
        val activeLeg: String,
        val isFirstRhsLeg: Boolean,
        val justEndedWithArrow: Boolean,
        val justEndedWithSplitPlus: Boolean,
        val justEndedWithColonBlock: Boolean
    )

    private val DATE_SIGIL_REGEX = Regex("""\^[^\s,;+:]*""")
    private val QUOTED_TAG_REGEX = Regex("""[@#]"[^"]*"""")
    private val UNQUOTED_TAG_REGEX = Regex("""[@#][^\s,;+:]+""")
    private val QUOTED_SOURCE_REGEX = Regex("""@"[^"]*"""")
    private val UNQUOTED_SOURCE_REGEX = Regex("""@[^\s,;+]+""")
    private val STANDALONE_AMOUNT_REGEX = Regex("""(?<![\p{L}\p{N}@#^])(?:\d+(?:[.,]\d+)?|\?)""")
    private val UNAMBIGUOUS_MATH_TRIGGER_REGEX = Regex("""(?:\d|\))[*×÷+]$""")
    private val FORWARD_ARROW_END_REGEX = Regex("""(?:->|=>|➔|→)\s*$""")
    private val REVERSE_ARROW_END_REGEX = Regex("""(?:<-|<=|←)\s*$""")
    private val SPLIT_PLUS_END_REGEX = Regex("""\S\s+\+\s*$""")
    private val NUMERIC_TOKEN_REGEX = Regex("""^\d[\d.,*×÷/\-+()%]*$""")
    private val NEED_SPACE_BEFORE_CALC_DIGIT_REGEX = Regex("""(?:->|=>|➔|→|<-|<=|←|\s\+)$""")

    /**
     * Predicts the next semantic shorthand slot at the end of [beforeCursor].
     * Used both for progressive keyboard routing and for subtle UI handoff cues.
     */
    fun predictNextSlot(beforeCursor: String): SmartNextSlot {
        if (beforeCursor.isBlank()) return SmartNextSlot.START

        val activeColonBlock = SmartAutocompleteEngine.extractActiveColonBlock(beforeCursor)
        val activeSplitLeg = extractActiveSplitSegment(activeColonBlock)
        if (SmartLedgerParser.findFirstSuffixIndex(activeSplitLeg) >= 0) {
            return SmartNextSlot.DESCRIPTION_OR_NOTE
        }

        val analysis = analyzeActiveBlock(beforeCursor, activeColonBlock)

        if (analysis.justEndedWithColonBlock) {
            return SmartNextSlot.SOURCE_ACCOUNT
        }

        // Actively typing an `@` or `#` tag token (only while no trailing space has committed it yet)
        if (!beforeCursor.last().isWhitespace()) {
            val currentToken = beforeCursor.substringAfterLast(' ')
            if (currentToken.startsWith("@")) return SmartNextSlot.SOURCE_ACCOUNT
            if (currentToken.startsWith("#")) return SmartNextSlot.TARGET_ACCOUNT
        }

        return when (analysis.flow) {
            FlowDirection.FORWARD -> {
                val leg = analysis.activeLeg
                val lhsHasAmount = segmentHasAmount(analysis.lhs)
                val legHasAmount = segmentHasAmount(leg)
                val legHasTarget = segmentHasTargetOrDescription(leg)
                val legHasWildcard = hasRemainderWildcard(leg)

                when {
                    analysis.justEndedWithArrow -> SmartNextSlot.AMOUNT
                    analysis.justEndedWithSplitPlus -> SmartNextSlot.AMOUNT
                    legHasWildcard -> if (legHasTarget) SmartNextSlot.COMPLETE else SmartNextSlot.TARGET_ACCOUNT
                    legHasAmount -> if (legHasTarget) SmartNextSlot.COMPLETE else SmartNextSlot.TARGET_ACCOUNT
                    legHasTarget -> {
                        if (analysis.isFirstRhsLeg && lhsHasAmount) {
                            SmartNextSlot.COMPLETE
                        } else {
                            SmartNextSlot.AMOUNT
                        }
                    }
                    else -> SmartNextSlot.AMOUNT
                }
            }

            FlowDirection.REVERSE -> {
                val leg = analysis.activeLeg
                val lhsHasAmount = segmentHasAmount(analysis.lhs)
                val legHasAmount = segmentHasAmount(leg)
                val legHasSource = segmentHasSourceTag(leg)
                val legHasWildcard = hasRemainderWildcard(leg)

                when {
                    analysis.justEndedWithArrow -> {
                        if (lhsHasAmount) SmartNextSlot.SOURCE_ACCOUNT else SmartNextSlot.AMOUNT
                    }
                    analysis.justEndedWithSplitPlus -> SmartNextSlot.AMOUNT
                    legHasWildcard -> if (legHasSource) SmartNextSlot.COMPLETE else SmartNextSlot.SOURCE_ACCOUNT
                    legHasAmount -> if (legHasSource) SmartNextSlot.COMPLETE else SmartNextSlot.SOURCE_ACCOUNT
                    legHasSource -> {
                        if (analysis.isFirstRhsLeg && lhsHasAmount) {
                            SmartNextSlot.COMPLETE
                        } else {
                            SmartNextSlot.AMOUNT
                        }
                    }
                    else -> if (lhsHasAmount) SmartNextSlot.SOURCE_ACCOUNT else SmartNextSlot.AMOUNT
                }
            }

            FlowDirection.NONE -> {
                val leg = analysis.activeLeg
                val blockHasSource = segmentHasSourceTag(analysis.block)
                val legHasTarget = segmentHasTargetOrDescription(leg)
                val legHasAmount = segmentHasAmount(leg)

                when {
                    analysis.justEndedWithSplitPlus -> SmartNextSlot.AMOUNT
                    legHasAmount && !blockHasSource && !legHasTarget -> SmartNextSlot.SOURCE_OR_TARGET
                    legHasAmount && blockHasSource && !legHasTarget -> SmartNextSlot.TARGET_ACCOUNT
                    legHasAmount && !blockHasSource && legHasTarget -> SmartNextSlot.SOURCE_ACCOUNT
                    legHasAmount && blockHasSource && legHasTarget -> SmartNextSlot.COMPLETE
                    !legHasAmount && blockHasSource && !legHasTarget -> SmartNextSlot.FLOW_ARROW_OR_AMOUNT
                    !legHasAmount && legHasTarget -> SmartNextSlot.AMOUNT
                    else -> SmartNextSlot.START
                }
            }
        }
    }

    /**
     * Returns true when inserting a calculator digit/paren right at [beforeCursor] should
     * auto-prepend a single space so syntax stays crisp (e.g. `@banka ->` + `5` -> `@banka -> 5`).
     */
    fun needsLeadingSpaceBeforeCalculatorInput(beforeCursor: String): Boolean {
        if (beforeCursor.isEmpty() || beforeCursor.last().isWhitespace()) return false
        return NEED_SPACE_BEFORE_CALC_DIGIT_REGEX.containsMatchIn(beforeCursor)
    }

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

            SmartInputTrigger.DRAFT_LOADED -> {
                predictNextSlot(beforeCursor).preferredMode
            }

            SmartInputTrigger.CALC_SPACE -> {
                // Progressively hand off to TEXT whenever the user finishes a numeric token
                // AND the active flow still needs `@source`, `#target`, or `@source/#target`
                // (e.g. `550 `, `@banka -> 550 `, `#market <- 550 `, `550 @banka -> 300 `).
                // Stay calmly in CALCULATOR if the leg already has source + target + amount.
                val trimmedBefore = beforeCursor.trimEnd()
                val lastChar = trimmedBefore.lastOrNull()
                val endedWithNumber = lastChar != null &&
                    (lastChar.isDigit() || lastChar == '%' || lastChar == ')')
                if (!endedWithNumber) return currentMode

                when (predictNextSlot(beforeCursor)) {
                    SmartNextSlot.SOURCE_OR_TARGET,
                    SmartNextSlot.SOURCE_ACCOUNT,
                    SmartNextSlot.TARGET_ACCOUNT,
                    SmartNextSlot.DESCRIPTION_OR_NOTE -> SmartKeyboardMode.TEXT
                    else -> currentMode
                }
            }

            SmartInputTrigger.INSERTED_OPERATOR -> {
                when (operatorSymbol) {
                    // Forward flow `->` expects `val #target` immediately
                    "->" -> SmartKeyboardMode.CALCULATOR
                    // Reverse flow `<-`: if LHS lacks an amount (`#market <- `), open CALCULATOR;
                    // if LHS already has an amount (`550 #market <- `), switch to TEXT for `@source`.
                    "<-" -> if (predictNextSlot(beforeCursor) == SmartNextSlot.AMOUNT) {
                        SmartKeyboardMode.CALCULATOR
                    } else {
                        SmartKeyboardMode.TEXT
                    }
                    "+" -> if (previousText.isNotBlank()) SmartKeyboardMode.CALCULATOR else currentMode
                    // `:` starts a new `@source` block, so switch straight to TEXT for `@kaynak2`
                    ":", "@", "#", ">", "/", "//", "?" -> SmartKeyboardMode.TEXT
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
                            trimmed.startsWith("+ ?") || trimmed == "?" -> SmartKeyboardMode.TEXT
                            trimmed == "+" || trimmed == "->" -> SmartKeyboardMode.CALCULATOR
                            trimmed == "<-" -> if (predictNextSlot(beforeCursor) == SmartNextSlot.AMOUNT) {
                                SmartKeyboardMode.CALCULATOR
                            } else {
                                SmartKeyboardMode.TEXT
                            }
                            trimmed == ":" -> SmartKeyboardMode.TEXT
                            else -> SmartKeyboardMode.TEXT
                        }
                    }
                    SuggestionKind.SOURCE_ACCOUNT -> {
                        // In reverse flow (`#market <- @banka `) when no amount exists yet, open CALCULATOR.
                        // Otherwise stay calmly in TEXT so user can accept `-> Akış` without bounce.
                        if (predictNextSlot(beforeCursor) == SmartNextSlot.AMOUNT) {
                            SmartKeyboardMode.CALCULATOR
                        } else {
                            SmartKeyboardMode.TEXT
                        }
                    }
                    SuggestionKind.TARGET_ACCOUNT,
                    SuggestionKind.MERCHANT_RULE -> {
                        // Check whether the active leg ALREADY had an amount BEFORE inserting
                        // this suggestion (immune to numbered accounts like "110 Mal").
                        val prevBeforeCursor = previousText.substring(
                            0,
                            previousCursorPos.coerceIn(0, previousText.length)
                        )
                        val prevBlock = SmartAutocompleteEngine.extractActiveColonBlock(prevBeforeCursor)
                        val prevAnalysis = analyzeActiveBlock(prevBeforeCursor, prevBlock)
                        val legAlreadyHasAmount = segmentHasAmount(prevAnalysis.activeLeg) ||
                            (prevAnalysis.flow == FlowDirection.FORWARD &&
                                prevAnalysis.isFirstRhsLeg &&
                                segmentHasAmount(prevAnalysis.lhs))
                        if (legAlreadyHasAmount) {
                            SmartKeyboardMode.TEXT
                        } else {
                            SmartKeyboardMode.CALCULATOR
                        }
                    }
                    null -> currentMode
                }
            }

            SmartInputTrigger.TYPED_TEXT -> {
                val insideQuotes = isCursorInsideQuotes(newText, safeCursor)
                val lastToken = beforeCursor.substringAfterLast(' ')

                // 1. Explicit math right after a digit/paren (`3*`, `450×`, `1000÷`, `450+`)
                //    Never triggers on `-` (breaks `->`) or `/` (breaks dates/descriptions).
                if (!insideQuotes &&
                    !lastToken.startsWith("^") &&
                    UNAMBIGUOUS_MATH_TRIGGER_REGEX.containsMatchIn(beforeCursor)
                ) {
                    return SmartKeyboardMode.CALCULATOR
                }

                // 2. Forward flow arrow (`@banka ->`, `@banka -> `, `550 @banka ->`, `=>`, `➔`, `→`)
                //    Triggers immediately without waiting for a trailing space!
                if (!insideQuotes && FORWARD_ARROW_END_REGEX.containsMatchIn(beforeCursor)) {
                    return SmartKeyboardMode.CALCULATOR
                }

                // 3. Reverse flow arrow (`#market <-`, `550 #market <-`, `<=`, `←`)
                //    Progressive: CALCULATOR when LHS has no amount yet, TEXT when LHS already has amount.
                if (!insideQuotes && REVERSE_ARROW_END_REGEX.containsMatchIn(beforeCursor)) {
                    return if (predictNextSlot(beforeCursor) == SmartNextSlot.AMOUNT) {
                        SmartKeyboardMode.CALCULATOR
                    } else {
                        SmartKeyboardMode.TEXT
                    }
                }

                // 4. Split leg separator ` +` or ` + ` typed after a leg that already has an amount
                //    (outside quotes and notes)
                if (!insideQuotes && SPLIT_PLUS_END_REGEX.containsMatchIn(beforeCursor)) {
                    val beforePlus = beforeCursor.substringBeforeLast('+').trimEnd()
                    val beforePlusLeg = extractActiveSplitSegment(beforePlus)
                    val insideNote = Regex("""(?<!:)//""").containsMatchIn(beforePlusLeg)
                    if (!insideNote && segmentHasAmount(beforePlusLeg)) {
                        return SmartKeyboardMode.CALCULATOR
                    }
                }

                // 5. If somehow still in CALCULATOR while typing text sigils or letters (e.g. hardware keyboard)
                if (currentMode == SmartKeyboardMode.CALCULATOR && !insideQuotes) {
                    val lastCh = beforeCursor.lastOrNull()
                    if (lastCh != null && (lastCh.isLetter() || lastCh in charArrayOf('@', '#', ':', '?'))) {
                        return SmartKeyboardMode.TEXT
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

    private fun analyzeActiveBlock(beforeCursor: String, activeColonBlock: String): ActiveBlockAnalysis {
        val blockStart = SmartAutocompleteEngine.findActiveColonBlockStart(beforeCursor)
        val justEndedWithColonBlock = blockStart > 0 && activeColonBlock.isBlank() &&
            beforeCursor.substring(0, blockStart).trimEnd().endsWith(":")

        val arrow = findFlowArrowOutsideQuotes(activeColonBlock)
        if (arrow != null) {
            val lhs = activeColonBlock.substring(0, arrow.range.first)
            val rhs = activeColonBlock.substring(arrow.range.last + 1)
            val rhsTrimmed = rhs.trimEnd()
            val justEndedWithArrow = rhsTrimmed.isEmpty()
            val justEndedWithSplitPlus = !justEndedWithArrow && isTrailingStandalonePlus(rhsTrimmed)
            val rhsLegs = splitLegsOutsideQuotes(rhs)
            val activeLeg = rhsLegs.lastOrNull().orEmpty()
            return ActiveBlockAnalysis(
                block = activeColonBlock,
                flow = arrow.direction,
                lhs = lhs,
                rhs = rhs,
                activeLeg = activeLeg,
                isFirstRhsLeg = rhsLegs.size <= 1,
                justEndedWithArrow = justEndedWithArrow,
                justEndedWithSplitPlus = justEndedWithSplitPlus,
                justEndedWithColonBlock = justEndedWithColonBlock
            )
        }

        val blockTrimmed = activeColonBlock.trimEnd()
        val justEndedWithSplitPlus = isTrailingStandalonePlus(blockTrimmed)
        val legs = splitLegsOutsideQuotes(activeColonBlock)
        val activeLeg = legs.lastOrNull().orEmpty()
        return ActiveBlockAnalysis(
            block = activeColonBlock,
            flow = FlowDirection.NONE,
            lhs = "",
            rhs = activeColonBlock,
            activeLeg = activeLeg,
            isFirstRhsLeg = legs.size <= 1,
            justEndedWithArrow = false,
            justEndedWithSplitPlus = justEndedWithSplitPlus,
            justEndedWithColonBlock = justEndedWithColonBlock
        )
    }

    private data class ArrowMatch(val direction: FlowDirection, val range: IntRange)

    private fun findFlowArrowOutsideQuotes(block: String): ArrowMatch? {
        var inQuotes = false
        var i = 0
        while (i < block.length) {
            val ch = block[i]
            if (ch == '"') {
                inQuotes = !inQuotes
                i++
                continue
            }
            if (!inQuotes) {
                val next = block.getOrNull(i + 1)
                when {
                    (ch == '-' || ch == '=') && next == '>' ->
                        return ArrowMatch(FlowDirection.FORWARD, i..(i + 1))
                    ch == '➔' || ch == '→' ->
                        return ArrowMatch(FlowDirection.FORWARD, i..i)
                    ch == '<' && (next == '-' || next == '=') ->
                        return ArrowMatch(FlowDirection.REVERSE, i..(i + 1))
                    ch == '←' ->
                        return ArrowMatch(FlowDirection.REVERSE, i..i)
                }
            }
            i++
        }
        return null
    }

    private fun isTrailingStandalonePlus(trimmed: String): Boolean {
        if (!trimmed.endsWith("+")) return false
        val idx = trimmed.lastIndex
        return idx > 0 && trimmed[idx - 1].isWhitespace()
    }

    private fun splitLegsOutsideQuotes(text: String): List<String> {
        val result = mutableListOf<String>()
        var inQuotes = false
        var segStart = 0
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '"') {
                inQuotes = !inQuotes
            } else if (!inQuotes) {
                if (ch == ',' || ch == ';' || ch == '\n') {
                    result.add(text.substring(segStart, i))
                    segStart = i + 1
                } else if (ch == '+') {
                    val prevIsSpace = i > 0 && text[i - 1].isWhitespace()
                    val nextIsSpaceOrEnd = i + 1 >= text.length || text[i + 1].isWhitespace()
                    if (prevIsSpace && nextIsSpaceOrEnd) {
                        result.add(text.substring(segStart, i))
                        segStart = i + 1
                    }
                }
            }
            i++
        }
        result.add(text.substring(segStart))
        return result
    }

    private fun hasRemainderWildcard(segment: String): Boolean {
        val stripped = segment
            .replace(DATE_SIGIL_REGEX, " ")
            .replace(QUOTED_TAG_REGEX, " ")
            .replace(UNQUOTED_TAG_REGEX, " ")
        return Regex("""(?:^|\s)\?(?:\s|$)""").containsMatchIn(stripped)
    }

    private fun segmentHasSourceTag(segment: String): Boolean {
        return QUOTED_SOURCE_REGEX.containsMatchIn(segment) ||
            UNQUOTED_SOURCE_REGEX.containsMatchIn(segment)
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
            .replace(QUOTED_SOURCE_REGEX, " ")
            .replace(UNQUOTED_SOURCE_REGEX, " ")
            .replace(Regex("""->|<-|=>|<=|➔|→|←"""), " ")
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
