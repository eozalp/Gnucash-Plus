package com.example.ai

import com.example.data.local.MerchantRuleEntity
import com.example.model.Account
import com.example.model.AccountType
import com.example.ui.i18n.AppLanguage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToLong

data class InlineMathEvaluation(
    val expression: String,
    val result: Double,
    val formattedResult: String,
    val range: IntRange
)

data class InlineMathPreprocessResult(
    val resolvedText: String,
    val evaluations: List<InlineMathEvaluation>
)

data class ResolvedDateSigil(
    val timestampMs: Long,
    val labelTr: String,
    val labelEn: String,
    val rawToken: String
) {
    fun label(language: AppLanguage): String =
        if (language == AppLanguage.TURKISH) labelTr else labelEn
}

/**
 * Deterministic `^date` sigil parser supporting:
 *   - `^bugün` / `^bugun` / `^today`
 *   - `^dün` / `^dun` / `^yesterday`
 *   - `^evvelsi` (2 days ago)
 *   - `^-2g`, `^-3d`, `-5g` (relative days ago)
 *   - `^12.04`, `^12/04`, `^12-04` (day & month in current year)
 *   - `^12.04.2026`, `^2026-04-12` (full date)
 */
object SmartDateParser {

    private val DATE_SIGIL_REGEX = Regex("""\^([^\s,;+/:]+)""")

    fun extractDateSigil(input: String, nowMs: Long): Pair<String, ResolvedDateSigil?> {
        val suffixIdx = SmartLedgerParser.findFirstSuffixIndex(input)
        val body = if (suffixIdx >= 0) input.substring(0, suffixIdx) else input
        val suffix = if (suffixIdx >= 0) input.substring(suffixIdx) else ""

        val match = DATE_SIGIL_REGEX.find(body) ?: return input to null
        val token = match.groupValues[1].trim()
        val resolved = parseDateToken(token, nowMs) ?: return input to null

        val cleanedBody = (body.substring(0, match.range.first) + " " + body.substring(match.range.last + 1))
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        val rebuilt = if (suffix.isNotEmpty()) "$cleanedBody $suffix".trim() else cleanedBody
        return rebuilt to resolved
    }

    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val REL_DATE_REGEX = Regex("""^-(\d{1,3})([gdwh]?)$""")
    private val ISO_DATE_REGEX = Regex("""^(\d{4})[./-](\d{1,2})[./-](\d{1,2})$""")
    private val DMY_DATE_REGEX = Regex("""^(\d{1,2})[./-](\d{1,2})(?:[./-](\d{2,4}))?$""")
    private val TR_LOCALE = Locale.forLanguageTag("tr-TR")

    private val shortDateTr = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd MMM", TR_LOCALE)
    }
    private val shortDateEn = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd MMM", Locale.ENGLISH)
    }
    private val fullDateTr = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd MMM yyyy", TR_LOCALE)
    }
    private val fullDateEn = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
    }

    fun parseDateToken(rawToken: String, nowMs: Long): ResolvedDateSigil? {
        val norm = SmartLedgerParser.normalizeText(rawToken)
        if (norm.isBlank()) return null

        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val fmtTr = shortDateTr.get()!!
        val fmtEn = shortDateEn.get()!!

        when (norm) {
            "bugun", "today", "0", "0g", "0d" -> {
                val ts = cal.timeInMillis
                return ResolvedDateSigil(ts, "Bugün", "Today", "^$rawToken")
            }
            "dun", "yesterday", "-1", "-1g", "-1d" -> {
                cal.add(Calendar.DAY_OF_YEAR, -1)
                val ts = cal.timeInMillis
                return ResolvedDateSigil(
                    ts,
                    "Dün · ${fmtTr.format(Date(ts))}",
                    "Yesterday · ${fmtEn.format(Date(ts))}",
                    "^$rawToken"
                )
            }
            "evvelsi", "-2", "-2g", "-2d" -> {
                cal.add(Calendar.DAY_OF_YEAR, -2)
                val ts = cal.timeInMillis
                return ResolvedDateSigil(
                    ts,
                    "2 gün önce · ${fmtTr.format(Date(ts))}",
                    "2d ago · ${fmtEn.format(Date(ts))}",
                    "^$rawToken"
                )
            }
        }

        // Relative offset: `-3g`, `-5d`, `-1h`/`-1w` (weeks)
        val relMatch = REL_DATE_REGEX.matchEntire(norm)
        if (relMatch != null) {
            val amount = relMatch.groupValues[1].toIntOrNull() ?: return null
            val unit = relMatch.groupValues[2]
            val days = if (unit == "w" || unit == "h") amount * 7 else amount
            if (days in 0..3650) {
                cal.add(Calendar.DAY_OF_YEAR, -days)
                val ts = cal.timeInMillis
                return ResolvedDateSigil(
                    ts,
                    "$days gün önce · ${fmtTr.format(Date(ts))}",
                    "${days}d ago · ${fmtEn.format(Date(ts))}",
                    "^$rawToken"
                )
            }
        }

        // ISO full date: `YYYY-MM-DD`
        val isoMatch = ISO_DATE_REGEX.matchEntire(rawToken)
        if (isoMatch != null) {
            val y = isoMatch.groupValues[1].toIntOrNull() ?: return null
            val m = isoMatch.groupValues[2].toIntOrNull() ?: return null
            val d = isoMatch.groupValues[3].toIntOrNull() ?: return null
            if (m in 1..12 && d in 1..31 && y in 1990..2100) {
                cal.set(Calendar.YEAR, y)
                cal.set(Calendar.MONTH, m - 1)
                cal.set(Calendar.DAY_OF_MONTH, d)
                val ts = cal.timeInMillis
                return ResolvedDateSigil(
                    ts,
                    fullDateTr.get()!!.format(Date(ts)),
                    fullDateEn.get()!!.format(Date(ts)),
                    "^$rawToken"
                )
            }
        }

        // Day.Month(.Year): `12.04` or `12/04/2026`
        val dmyMatch = DMY_DATE_REGEX.matchEntire(rawToken)
        if (dmyMatch != null) {
            val d = dmyMatch.groupValues[1].toIntOrNull() ?: return null
            val m = dmyMatch.groupValues[2].toIntOrNull() ?: return null
            val yRaw = dmyMatch.groupValues[3]
            if (m in 1..12 && d in 1..31) {
                if (yRaw.isNotEmpty()) {
                    val y = yRaw.toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: return null
                    cal.set(Calendar.YEAR, y)
                }
                cal.set(Calendar.MONTH, m - 1)
                cal.set(Calendar.DAY_OF_MONTH, d)
                val ts = cal.timeInMillis
                val hasYear = yRaw.isNotEmpty()
                return ResolvedDateSigil(
                    ts,
                    (if (hasYear) fullDateTr.get()!! else fmtTr).format(Date(ts)),
                    (if (hasYear) fullDateEn.get()!! else fmtEn).format(Date(ts)),
                    "^$rawToken"
                )
            }
        }

        return null
    }
}

/**
 * Deterministic, safe recursive-descent inline math evaluator for transaction entries.
 *
 * Supports:
 *   - Operators: `+`, `-` (`−`), `*` (`×`, `x` between numbers), `/` (`÷`), parentheses `( )`, and percentages (`%`)
 *   - Quantity × unit shorthand: `3x450` -> `1350`, `2x1.250+50` -> `2550`
 *   - Percentage arithmetic: `1000-10%` -> `900`, `450+18%` -> `531`, `500*20%` -> `100`
 *   - Turkish thousands & decimals: `1.500*2` -> `3000`, `12,5*4` -> `50`
 *   - Strictly protects flow arrows (`->`, `<-`), dates (`12/04/2026`, `^12.04`), `//` notes,
 *     leading income `+5000`, and multi-item `+` (`700 yüzük + 800 kolye`).
 */
object InlineMathEvaluator {

    private val DATE_REGEX = Regex("""(?:\^)?\b\d{1,2}[./-]\d{1,2}(?:[./-]\d{2,4})?\b|\^\d{4}[./-]\d{1,2}[./-]\d{1,2}""")

    // Matches candidate math spans starting with a digit or '(' and continuing with numbers/math operators.
    // Supports `x`/`X` directly between digits/parentheses (`3x450`, `2x(500+100)`).
    private val MATH_SPAN_REGEX = Regex(
        """(?<![\p{L}\p{N}@#>^])(?:\(\s*)*\d+(?:[.,]\d+)?%?(?:\s*(?:[+\-−*×/÷]|(?<=[\d)%])[xX](?=[\d(])|(?=\())\s*(?:\(\s*)*\d+(?:[.,]\d+)?%?\s*\)*|\s*\))+"""
    )

    // Matches a standalone trailing/active math expression right before the cursor (for the Calculator '=' button)
    private val ACTIVE_MATH_AT_CURSOR_REGEX = Regex(
        """(?:(?:\(\s*)*\d+(?:[.,]\d+)?%?(?:\s*(?:[+\-−*×/÷]|(?<=[\d)%])[xX](?=[\d(]))\s*(?:\(\s*)*\d+(?:[.,]\d+)?%?\s*\)*|\s*\))+)$"""
    )

    fun preprocessInlineMath(input: String): InlineMathPreprocessResult {
        if (input.isBlank()) return InlineMathPreprocessResult(input, emptyList())

        val suffixIdx = SmartLedgerParser.findFirstSuffixIndex(input)
        val body = if (suffixIdx >= 0) input.substring(0, suffixIdx) else input
        val suffix = if (suffixIdx >= 0) input.substring(suffixIdx) else ""

        val dateRanges = DATE_REGEX.findAll(body).map { it.range }.toList()
        val quotedRanges = findQuotedRanges(body)
        val found = mutableListOf<InlineMathEvaluation>()

        for (match in MATH_SPAN_REGEX.findAll(body)) {
            val range = match.range
            if (quotedRanges.any { qr -> range.first <= qr.last && range.last >= qr.first }) continue
            if (dateRanges.any { dr -> range.first >= dr.first && range.last <= dr.last }) continue

            var start = range.first
            var end = range.last
            while (start <= end && body[start].isWhitespace()) start++
            while (end >= start && body[end].isWhitespace()) end--
            if (start > end) continue
            var rawExpr = body.substring(start, end + 1)

            // Trim trailing '-' if it belongs to a flow arrow `->` right after this match
            if (end + 1 < body.length && body[end] == '-' && body[end + 1] == '>') {
                end -= 1
                while (end >= start && body[end].isWhitespace()) end--
                if (start > end) continue
                rawExpr = body.substring(start, end + 1)
            }
            if (!containsMathOperator(rawExpr)) continue
            if (Regex("""^[+\-−]?\d+(?:[.,]\d+)?$""").matches(rawExpr)) continue
            if (end + 1 < body.length && body[end + 1] == '>') continue
            if (start > 0 && (body[start - 1] == '@' || body[start - 1] == '#' || body[start - 1] == '^')) continue

            val evaluated = evaluateExpression(rawExpr) ?: continue
            if (!evaluated.isFinite() || evaluated <= 0.0) continue

            val formatted = formatNumberClean(evaluated)
            found.add(
                InlineMathEvaluation(
                    expression = rawExpr,
                    result = evaluated,
                    formattedResult = formatted,
                    range = start..end
                )
            )
        }

        if (found.isEmpty()) return InlineMathPreprocessResult(input, emptyList())

        val sb = StringBuilder(body)
        for (ev in found.asReversed()) {
            sb.replace(ev.range.first, ev.range.last + 1, ev.formattedResult)
        }
        return InlineMathPreprocessResult(
            resolvedText = sb.toString() + suffix,
            evaluations = found
        )
    }

    /**
     * Finds all valid inline math ranges in [input] for real-time syntax highlighting.
     */
    fun findMathHighlightRanges(input: String): List<IntRange> {
        return preprocessInlineMath(input).evaluations.map { it.range }
    }

    fun findActiveMathAtCursor(text: String, cursorPos: Int): InlineMathEvaluation? {
        val safeCursor = cursorPos.coerceIn(0, text.length)
        val before = text.substring(0, safeCursor)
        val activeBlock = SmartAutocompleteEngine.extractActiveColonBlock(before)
        if (SmartLedgerParser.findFirstSuffixIndex(activeBlock) >= 0) return null
        // Never evaluate math while typing inside a quoted account name (`@"# 121-2 Nakit"`)
        if (before.count { it == '"' } % 2 == 1) return null
        val match = ACTIVE_MATH_AT_CURSOR_REGEX.find(before) ?: return null
        var start = match.range.first
        var end = match.range.last
        while (start <= end && before[start].isWhitespace()) start++
        while (end >= start && before[end].isWhitespace()) end--
        if (start > end) return null
        if (start > 0 && before[start - 1] == '^') return null
        val raw = before.substring(start, end + 1)
        if (!containsMathOperator(raw)) return null
        if (DATE_REGEX.matches(raw)) return null
        val value = evaluateExpression(raw) ?: return null
        if (!value.isFinite()) return null
        return InlineMathEvaluation(
            expression = raw,
            result = value,
            formattedResult = formatNumberClean(value),
            range = start..end
        )
    }

    fun evaluateExpression(rawExpr: String): Double? {
        val cleaned = normalizeMathExpression(rawExpr)
        if (cleaned.isBlank()) return null
        return try {
            val parser = RecursiveDescentParser(cleaned)
            val result = parser.parseExpression()
            if (parser.isAtEnd() && result.isFinite()) result else null
        } catch (_: Exception) {
            null
        }
    }

    fun formatNumberClean(value: Double): String {
        val roundedCents = (value * 100.0).roundToLong()
        val rounded = roundedCents / 100.0
        return if (abs(rounded - rounded.roundToLong().toDouble()) < 0.0001) {
            rounded.roundToLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    private fun findQuotedRanges(text: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        var openIdx = -1
        for (i in text.indices) {
            if (text[i] == '"') {
                if (openIdx < 0) {
                    openIdx = i
                } else {
                    ranges.add(openIdx..i)
                    openIdx = -1
                }
            }
        }
        if (openIdx >= 0) ranges.add(openIdx until text.length)
        return ranges
    }

    private fun containsMathOperator(expr: String): Boolean =
        expr.any { it == '+' || it == '-' || it == '−' || it == '*' || it == '×' || it == '/' || it == '÷' || it == '%' } ||
            Regex("""[\d)%][xX][\d(]""").containsMatchIn(expr)

    private fun normalizeMathExpression(raw: String): String {
        var s = raw
            .replace('×', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace(" ", "")
            .replace(Regex("""(?<=[\d)%])[xX](?=[\d(])"""), "*")

        val numRegex = Regex("""\d+(?:[.,]\d+)+""")
        s = numRegex.replace(s) { m ->
            val tok = m.value
            val hasDot = tok.contains('.')
            val hasComma = tok.contains(',')
            when {
                hasDot && hasComma -> {
                    if (tok.lastIndexOf(',') > tok.lastIndexOf('.')) {
                        tok.replace(".", "").replace(',', '.')
                    } else {
                        tok.replace(",", "")
                    }
                }
                hasDot -> {
                    val before = tok.substringBeforeLast('.')
                    val after = tok.substringAfterLast('.')
                    if (after.length == 3 && before.isNotEmpty() && !before.startsWith('0') && before.all { it.isDigit() }) {
                        tok.replace(".", "")
                    } else {
                        tok
                    }
                }
                hasComma -> {
                    val before = tok.substringBeforeLast(',')
                    val after = tok.substringAfterLast(',')
                    if (after.length == 3 && before.isNotEmpty() && !before.startsWith('0') && before.all { it.isDigit() }) {
                        tok.replace(",", "")
                    } else {
                        tok.replace(',', '.')
                    }
                }
                else -> tok
            }
        }
        return s
    }

    private class RecursiveDescentParser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        private fun peek(): Char? = if (pos < input.length) input[pos] else null

        private fun consume(): Char = input[pos++]

        fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                val op = peek()
                if (op == '+' || op == '-') {
                    consume()
                    val (rightVal, isPercent) = parseTermWithPercentFlag()
                    left = if (isPercent) {
                        val delta = left * (rightVal / 100.0)
                        if (op == '+') left + delta else left - delta
                    } else {
                        if (op == '+') left + rightVal else left - rightVal
                    }
                } else {
                    break
                }
            }
            return left
        }

        private fun parseTerm(): Double = parseTermWithPercentFlag().first

        private fun parseTermWithPercentFlag(): Pair<Double, Boolean> {
            val (firstVal, firstPct) = parseFactorWithPercentFlag()
            var left = firstVal
            var standalonePercent = firstPct
            while (true) {
                val op = peek()
                if (op == '*' || op == '/') {
                    standalonePercent = false
                    if (firstPct && left == firstVal) {
                        left /= 100.0
                    }
                    consume()
                    val (rightVal, rightPct) = parseFactorWithPercentFlag()
                    val effectiveRight = if (rightPct) rightVal / 100.0 else rightVal
                    if (op == '*') {
                        left *= effectiveRight
                    } else {
                        if (abs(effectiveRight) < 1e-12) throw ArithmeticException("Division by zero")
                        left /= effectiveRight
                    }
                } else {
                    break
                }
            }
            return left to standalonePercent
        }

        private fun parseFactorWithPercentFlag(): Pair<Double, Boolean> {
            val ch = peek() ?: throw IllegalArgumentException("Unexpected end")
            if (ch == '+') {
                consume()
                return parseFactorWithPercentFlag()
            }
            if (ch == '-') {
                consume()
                val (v, pct) = parseFactorWithPercentFlag()
                return -v to pct
            }
            if (ch == '(') {
                consume()
                val inner = parseExpression()
                if (peek() == ')') consume()
                var isPct = false
                if (peek() == '%') {
                    consume()
                    isPct = true
                }
                return inner to isPct
            }
            val start = pos
            var seenDot = false
            while (pos < input.length) {
                val c = input[pos]
                if (c.isDigit()) {
                    pos++
                } else if (c == '.' && !seenDot) {
                    seenDot = true
                    pos++
                } else {
                    break
                }
            }
            if (pos == start) throw IllegalArgumentException("Expected number at $pos")
            val num = input.substring(start, pos).toDouble()
            var isPct = false
            if (peek() == '%') {
                consume()
                isPct = true
            }
            return num to isPct
        }
    }
}

// -----------------------------------------------------------------------------
// Context-Aware Smart Autocomplete & Guided Flow Assistant (0ms, Cursor-Aware)
// -----------------------------------------------------------------------------

enum class SuggestionKind {
    SOURCE_ACCOUNT,
    TARGET_ACCOUNT,
    FOLDER_DRILLDOWN,
    MERCHANT_RULE,
    DATE_SHORTCUT,
    ACTION_HINT
}

data class SmartSuggestion(
    val id: String,
    val label: String,
    val subtitle: String,
    val insertText: String,
    val replaceRange: IntRange,
    val kind: SuggestionKind,
    val accountId: String? = null,
    val currencyCode: String? = null,
    val keepCursorTight: Boolean = false
)

data class SmartAutocompleteResult(
    val contextLabel: String = "",
    val suggestions: List<SmartSuggestion> = emptyList(),
    val isEnterArmed: Boolean = true
)

object SmartAutocompleteEngine {

    private val DELIMITERS = setOf(' ', '\n', ',', ';', '+', ':')

    fun suggestWithContext(
        text: String,
        cursorPos: Int,
        accounts: List<Account>,
        merchantRules: List<MerchantRuleEntity> = emptyList(),
        usageCounts: Map<String, Int> = emptyMap(),
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap(),
        language: AppLanguage = AppLanguage.TURKISH,
        maxSuggestions: Int = 9
    ): SmartAutocompleteResult {
        if (accounts.isEmpty()) return SmartAutocompleteResult()
        val isTr = language == AppLanguage.TURKISH
        val safeCursor = cursorPos.coerceIn(0, text.length)
        val beforeCursor = text.substring(0, safeCursor)

        // Inside `/ description` or `// note` of the ACTIVE leg -> no account autocomplete suggestions.
        // Earlier `:` blocks OR completed `+` legs (e.g. `450 #market / migros + `) never suppress suggestions
        // in the new leg! Inside `// note`, ` + ` stays in note mode unless the tail starts a new leg token.
        val activeColonBlock = extractActiveColonBlock(beforeCursor)
        val activeSplitLeg = SmartKeyboardAdvisor.extractActiveSplitSegment(activeColonBlock)
        if (SmartLedgerParser.findFirstSuffixIndex(activeSplitLeg) >= 0) {
            return SmartAutocompleteResult()
        }
        val activeLegOffset = activeColonBlock.length - activeSplitLeg.length
        if (activeLegOffset > 0) {
            val beforeActiveLeg = activeColonBlock.substring(0, activeLegOffset)
            val prevBlockHadNote = Regex("""(?<!:)//""").containsMatchIn(beforeActiveLeg)
            val trimmedLeg = activeSplitLeg.trimStart()
            if (prevBlockHadNote &&
                trimmedLeg.isNotEmpty() &&
                trimmedLeg[0] !in charArrayOf('#', '@', '?', '^') &&
                !trimmedLeg[0].isDigit()
            ) {
                return SmartAutocompleteResult()
            }
        }

        val accountById = accounts.associateBy { it.id }
        val childrenByParent = accounts.groupBy { it.parentId }
        val usableAccounts = accounts.filter { !it.isPlaceholder && !it.isHidden }
            .ifEmpty { accounts.filter { !it.isPlaceholder } }
        val activeAccounts = accounts.filter { !it.isHidden }

        // 1. Empty input -> Quick-start funding sources + top learned shortcuts
        if (beforeCursor.isBlank()) {
            val starters = buildStarterSuggestions(
                usableAccounts = usableAccounts,
                accountById = accountById,
                merchantRules = merchantRules,
                usageCounts = usageCounts,
                accountFlowRoles = accountFlowRoles,
                maxSuggestions = maxSuggestions
            )
            return SmartAutocompleteResult(
                contextLabel = if (isTr) "Başla" else "Start",
                suggestions = starters
            )
        }

        // Quote-aware & path-aware active token detection
        val tokenStart = findActiveTokenStart(beforeCursor)
        val rawToken = beforeCursor.substring(tokenStart, safeCursor)
        val replaceRange = tokenStart until safeCursor

        // 2. Active `^date` sigil context (`^`, `^d`, `^-`)
        if (rawToken.startsWith("^")) {
            val query = rawToken.drop(1)
            return SmartAutocompleteResult(
                contextLabel = if (isTr) "Tarih" else "Date",
                suggestions = buildDateSuggestions(query, replaceRange, isTr)
            )
        }

        // 3. Active `@source` tag context (`@`, `@na`, `@"Garanti`, `@"120 Para>`)
        if (rawToken.startsWith("@")) {
            val hasOpenQuote = rawToken.length >= 2 && rawToken[1] == '"'
            val query = rawToken.drop(1).trimStart('"').trimEnd('"')
            val list = suggestForSourceTag(
                query = query,
                replaceRange = replaceRange,
                activeAccounts = activeAccounts,
                usableAccounts = usableAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                accountFlowRoles = accountFlowRoles,
                maxSuggestions = maxSuggestions,
                preserveQuotes = hasOpenQuote
            )
            val label = if (query.contains('>')) "${query.substringBeforeLast('>')} ›" else if (isTr) "Kaynak @" else "From @"
            return SmartAutocompleteResult(contextLabel = label, suggestions = list)
        }

        // 4. Active `#target` tag context (`#`, `#ye`, `#"110 Mal>`)
        if (rawToken.startsWith("#")) {
            val hasOpenQuote = rawToken.length >= 2 && rawToken[1] == '"'
            val query = rawToken.drop(1).trimStart('"').trimEnd('"')
            val list = suggestForTargetTag(
                query = query,
                replaceRange = replaceRange,
                prefix = "#",
                activeAccounts = activeAccounts,
                usableAccounts = usableAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                accountFlowRoles = accountFlowRoles,
                maxSuggestions = maxSuggestions,
                preserveQuotes = hasOpenQuote
            )
            val label = if (query.contains('>')) "${query.substringBeforeLast('>')} ›" else if (isTr) "Hedef #" else "To #"
            return SmartAutocompleteResult(contextLabel = label, suggestions = list)
        }

        // 5. Nested path drill-down anywhere (`110 Mal>`, `mal>yüz`, `travel>fl`)
        if (rawToken.contains('>')) {
            val cleanPath = rawToken.trimStart('"').trimEnd('"')
            val list = suggestNestedPathChildren(
                rawPath = cleanPath,
                prefix = "",
                replaceRange = replaceRange,
                activeAccounts = activeAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                maxSuggestions = maxSuggestions
            )
            val folderLabel = cleanPath.substringBeforeLast('>').substringAfterLast('>').ifBlank { if (isTr) "Alt Hesap" else "Path" }
            return SmartAutocompleteResult(contextLabel = "$folderLabel ›", suggestions = list)
        }

        // 5b. Right after `:` source-block separator (handles `:`, `: `, `: na`, and `@banka -> 450:`,
        //     while still skipping clock times `14:30`, URLs `https://`, prose colons inside `// notes`, and `5000:`)
        val activeColonStart = findActiveColonBlockStart(beforeCursor)
        if (beforeCursor.count { it == '"' } % 2 == 0 &&
            activeColonStart > 0 &&
            beforeCursor[activeColonStart - 1] == ':'
        ) {
            val tailAfterColon = beforeCursor.substring(activeColonStart)
            val afterColonMatch = Regex("""^(\s*)(@?"?[^\s,+;:]*)$""").matchEntire(tailAfterColon)
            if (afterColonMatch != null) {
                val spaceAfterColon = afterColonMatch.groupValues[1]
                val rawQ = afterColonMatch.groupValues[2]
                val hasAt = rawQ.startsWith("@")
                val stripped = if (hasAt) rawQ.drop(1) else rawQ
                val hasOpenQuote = stripped.startsWith("\"")
                val query = stripped.trimStart('"').trimEnd('"')
                val qStart = safeCursor - rawQ.length
                val needsLeadingSpace = spaceAfterColon.isEmpty() && rawQ.isEmpty()
                val rawList = suggestForSourceTag(
                    query = query,
                    replaceRange = qStart until safeCursor,
                    activeAccounts = activeAccounts,
                    usableAccounts = usableAccounts,
                    accountById = accountById,
                    childrenByParent = childrenByParent,
                    usageCounts = usageCounts,
                    accountFlowRoles = accountFlowRoles,
                    maxSuggestions = maxSuggestions,
                    includeAtPrefix = true,
                    preserveQuotes = hasOpenQuote
                )
                val list = if (needsLeadingSpace) {
                    rawList.map { it.copy(insertText = " ${it.insertText}") }
                } else {
                    rawList
                }
                return SmartAutocompleteResult(
                    contextLabel = if (isTr) "Kaynak :" else "From :",
                    suggestions = list
                )
            }
        }

        // 6. Right after `->` or `<-` arrow (even with 0 chars typed!)
        //    Skip when user is actively typing an amount/math/wildcard token (e.g. `-> 450`, `-> 5k`, `-> ?`)
        //    so Enter never overwrites the user's amount with an account chip.
        val afterForwardArrow = Regex("""(?:->|=>|➔)\s*("?[^\s,+;:]*)$""").find(beforeCursor)
        if (afterForwardArrow != null) {
            val rawQ = afterForwardArrow.groupValues[1]
            val typingAmountOrWildcard = rawQ.isNotEmpty() &&
                !rawQ.startsWith("\"") &&
                (rawQ[0].isDigit() || rawQ[0] == '?' || rawQ[0] == '(' || rawQ[0] in charArrayOf('₺', '$', '€', '£'))
            if (!typingAmountOrWildcard) {
                val query = rawQ.trimStart('"')
                val qStart = safeCursor - rawQ.length
                val list = suggestForTargetTag(
                    query = query,
                    replaceRange = qStart until safeCursor,
                    prefix = "#",
                    activeAccounts = activeAccounts,
                    usableAccounts = usableAccounts,
                    accountById = accountById,
                    childrenByParent = childrenByParent,
                    usageCounts = usageCounts,
                    accountFlowRoles = accountFlowRoles,
                    maxSuggestions = maxSuggestions
                )
                return SmartAutocompleteResult(
                    contextLabel = if (isTr) "Hedef ➔" else "To ➔",
                    suggestions = list
                )
            }
        }
        val afterReverseArrow = Regex("""(?:<-|<=|←)\s*("?[^\s,+;:]*)$""").find(beforeCursor)
        if (afterReverseArrow != null) {
            val rawQ = afterReverseArrow.groupValues[1]
            val typingAmountOrWildcard = rawQ.isNotEmpty() &&
                !rawQ.startsWith("\"") &&
                (rawQ[0].isDigit() || rawQ[0] == '?' || rawQ[0] == '(' || rawQ[0] in charArrayOf('₺', '$', '€', '£'))
            if (!typingAmountOrWildcard) {
                val query = rawQ.trimStart('"')
                val qStart = safeCursor - rawQ.length
                val list = suggestForSourceTag(
                    query = query,
                    replaceRange = qStart until safeCursor,
                    activeAccounts = activeAccounts,
                    usableAccounts = usableAccounts,
                    accountById = accountById,
                    childrenByParent = childrenByParent,
                    usageCounts = usageCounts,
                    accountFlowRoles = accountFlowRoles,
                    maxSuggestions = maxSuggestions,
                    includeAtPrefix = false
                )
                return SmartAutocompleteResult(
                    contextLabel = if (isTr) "Kaynak ←" else "From ←",
                    suggestions = list
                )
            }
        }

        // 7. Guided Next-Step Suggestions when user just finished a token with a trailing space!
        val trimmedBefore = beforeCursor.trimEnd()
        val normQuery = SmartLedgerParser.normalizeText(rawToken.trim('"'))
        if (beforeCursor.endsWith(" ") && trimmedBefore.isNotBlank()) {
            return buildGuidedNextStepSuggestions(
                trimmedBefore = trimmedBefore,
                cursorPos = safeCursor,
                activeAccounts = activeAccounts,
                usableAccounts = usableAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                accountFlowRoles = accountFlowRoles,
                isTr = isTr,
                maxSuggestions = maxSuggestions
            )
        }

        // 8. General free-typing autocomplete (when typing >= 2 letters, not pure digits)
        if (normQuery.length < 2 || normQuery.all { it.isDigit() || it == '.' || it == ',' }) {
            return SmartAutocompleteResult()
        }

        val out = mutableListOf<SmartSuggestion>()

        // 8. Matching folders (for drill-down) & leaf accounts (never offer old entries)
        val scoredAccounts = rankAccountsForAutocomplete(
            query = normQuery,
            pool = activeAccounts,
            accountById = accountById,
            childrenByParent = childrenByParent,
            usageCounts = usageCounts,
            preferSources = false
        )
        for ((acc, _) in scoredAccounts) {
            if (out.size >= maxSuggestions) break
            val hasChildren = !childrenByParent[acc.id].isNullOrEmpty()
            val folder = SmartLedgerParser.buildCompactFolderPath(acc, accountById)
            val isFolderDrill = acc.isPlaceholder || hasChildren
            val insert = if (isFolderDrill) formatPathPrefix(acc.name) else "${formatBareAccountInsertion(acc.name)} "
            out.add(
                SmartSuggestion(
                    id = "acc_${acc.id}",
                    label = if (isFolderDrill) "${acc.name} ›" else acc.name,
                    subtitle = folder.ifBlank { languageTypeLabel(acc.type, language) },
                    insertText = insert,
                    replaceRange = replaceRange,
                    kind = if (isFolderDrill) SuggestionKind.FOLDER_DRILLDOWN else {
                        if (isLikelySourceAccount(acc, accountById, accountFlowRoles)) SuggestionKind.SOURCE_ACCOUNT
                        else SuggestionKind.TARGET_ACCOUNT
                    },
                    accountId = acc.id,
                    currencyCode = acc.currency,
                    keepCursorTight = isFolderDrill
                )
            )
        }

        return SmartAutocompleteResult(
            contextLabel = if (isTr) "Öneri" else "Match",
            suggestions = out.take(maxSuggestions)
        )
    }

    /** Backwards-compatible wrapper returning only the suggestion list. */
    fun suggest(
        text: String,
        cursorPos: Int,
        accounts: List<Account>,
        merchantRules: List<MerchantRuleEntity> = emptyList(),
        usageCounts: Map<String, Int> = emptyMap(),
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap(),
        language: AppLanguage = AppLanguage.TURKISH,
        maxSuggestions: Int = 8
    ): List<SmartSuggestion> = suggestWithContext(
        text = text,
        cursorPos = cursorPos,
        accounts = accounts,
        merchantRules = merchantRules,
        usageCounts = usageCounts,
        accountFlowRoles = accountFlowRoles,
        language = language,
        maxSuggestions = maxSuggestions
    ).suggestions

    private fun buildStarterSuggestions(
        usableAccounts: List<Account>,
        accountById: Map<String, Account>,
        merchantRules: List<MerchantRuleEntity>,
        usageCounts: Map<String, Int>,
        accountFlowRoles: Map<String, Pair<Int, Int>>,
        maxSuggestions: Int
    ): List<SmartSuggestion> {
        val out = mutableListOf<SmartSuggestion>()

        val sources = usableAccounts
            .filter { isLikelySourceAccount(it, accountById, accountFlowRoles) }
            .ifEmpty { usableAccounts }
            .sortedByDescending { acc ->
                val usage = usageCounts[acc.id] ?: 0
                val flowOut = accountFlowRoles[acc.id]?.first ?: 0
                val cashBoost = if (SmartLedgerParser.normalizeText(acc.name).let {
                        it.contains("nakit") || it.contains("cash") || it.contains("banka") || it.contains("kart")
                    }) 15 else 0
                usage * 3 + flowOut * 2 + cashBoost
            }
            .take(5)

        sources.forEach { acc ->
            val tagToken = formatTagInsertion("@", acc.name)
            out.add(
                SmartSuggestion(
                    id = "start_${acc.id}",
                    label = "@${acc.name}",
                    subtitle = acc.currency,
                    insertText = "$tagToken ",
                    replaceRange = 0 until 0,
                    kind = SuggestionKind.SOURCE_ACCOUNT,
                    accountId = acc.id,
                    currencyCode = acc.currency
                )
            )
        }

        return out.take(maxSuggestions)
    }

    const val DATE_CALENDAR_PICKER_ID = "date_pick_calendar"

    private fun buildDateSuggestions(
        query: String,
        replaceRange: IntRange,
        isTr: Boolean
    ): List<SmartSuggestion> {
        val norm = SmartLedgerParser.normalizeText(query)
        val calendarPickSuggestion = SmartSuggestion(
            id = DATE_CALENDAR_PICKER_ID,
            label = if (isTr) "Tarih Seç..." else "Pick Date...",
            subtitle = if (isTr) "Takvim" else "Calendar",
            insertText = "",
            replaceRange = replaceRange,
            kind = SuggestionKind.DATE_SHORTCUT
        )
        val presets = if (isTr) {
            listOf(
                Triple("^bugün", "Bugün", "bugun"),
                Triple("^dün", "Dün (-1g)", "dun"),
                Triple("^-2g", "2 gün önce", "-2g"),
                Triple("^-3g", "3 gün önce", "-3g"),
                Triple("^-7g", "1 hafta önce", "-7g")
            )
        } else {
            listOf(
                Triple("^today", "Today", "today"),
                Triple("^yesterday", "Yesterday (-1d)", "yesterday"),
                Triple("^-2d", "2 days ago", "-2d"),
                Triple("^-3d", "3 days ago", "-3d"),
                Triple("^-7d", "1 week ago", "-7d")
            )
        }
        val filtered = if (norm.isBlank()) presets else {
            presets.filter { (tok, sub, key) ->
                key.contains(norm) || SmartLedgerParser.normalizeText(sub).contains(norm) || tok.contains(norm, ignoreCase = true)
            }.ifEmpty { presets }
        }
        val presetSuggestions = filtered.map { (tok, sub, key) ->
            SmartSuggestion(
                id = "date_$key",
                label = tok,
                subtitle = sub,
                insertText = "$tok ",
                replaceRange = replaceRange,
                kind = SuggestionKind.DATE_SHORTCUT
            )
        }
        return listOf(calendarPickSuggestion) + presetSuggestions
    }

    internal fun extractActiveColonBlock(text: String): String {
        val boundary = findActiveColonBlockStart(text)
        return text.substring(boundary).trim()
    }

    /**
     * Finds the start index of the active top-level flow block (`\n`, `;`, or source separator `:`).
     * Keeps prose colons inside `// notes` (e.g. `// Fiş no: 42`) inside the note unless preceded by
     * whitespace (` : `) as an explicit new source-block separator.
     */
    internal fun findActiveColonBlockStart(text: String): Int {
        var inQuotes = false
        var inDoubleSlashNote = false
        var lastBoundary = 0
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '"') {
                inQuotes = !inQuotes
                i++
                continue
            }
            if (!inQuotes && ch == '/' && i + 1 < text.length && text[i + 1] == '/') {
                if (i == 0 || text[i - 1] != ':') {
                    inDoubleSlashNote = true
                }
                i += 2
                continue
            }
            if (!inQuotes) {
                if (ch == '\n' || ch == ';') {
                    lastBoundary = i + 1
                    inDoubleSlashNote = false
                } else if (ch == ':') {
                    val prev = text.getOrNull(i - 1)
                    val next = text.getOrNull(i + 1)
                    val isTime = prev?.isDigit() == true && next?.isDigit() == true
                    val isUrl = next == '/' && text.getOrNull(i + 2) == '/'
                    val isLeadingBudget = prev?.isDigit() == true &&
                        text.substring(lastBoundary, i).trim().matches(Regex("""^[₺$€£]?\d+(?:[.,]\d+)?$"""))
                    val isExplicitBlockInNote = inDoubleSlashNote && prev?.isWhitespace() == true
                    if (!isTime && !isUrl && !isLeadingBudget && (!inDoubleSlashNote || isExplicitBlockInNote)) {
                        lastBoundary = i + 1
                        inDoubleSlashNote = false
                    }
                }
            }
            i++
        }
        return lastBoundary
    }

    private fun blockHasSourceBudgetWithoutWildcard(activeBlock: String): Boolean {
        val arrowMatch = Regex("""->|=>|➔""").find(activeBlock) ?: return false
        if (arrowMatch.range.first <= 0) return false
        val lhs = activeBlock.substring(0, arrowMatch.range.first)
        val rhs = activeBlock.substring(arrowMatch.range.last + 1)
        if (Regex("""(?:^|\s)\?(?:\s|#|@|$)""").containsMatchIn(rhs)) return false
        return SmartKeyboardAdvisor.segmentHasAmount(lhs)
    }

    private fun segmentEndsWithAmountToken(segment: String): Boolean {
        val trimmed = segment.trimEnd()
        if (trimmed.isEmpty()) return false
        // Quoted account names or date sigils at the end are NEVER trailing amounts
        if (trimmed.endsWith("\"")) return false
        val lastToken = trimmed.substringAfterLast(' ')
        if (lastToken.startsWith("@") || lastToken.startsWith("#") || lastToken.startsWith("^")) return false
        // Allow trailing currency word right after a number (e.g. `450 tl `)
        val withoutTrailingCurrency = trimmed.replace(
            Regex("""(?i)\s+(?:tl|try|usd|eur|gbp|chf|lira|dolar|euro|₺|\$|€|£)$"""),
            ""
        ).trimEnd()
        val finalTok = withoutTrailingCurrency.substringAfterLast(' ')
        if (finalTok.startsWith("@") || finalTok.startsWith("#") || finalTok.startsWith("^") || finalTok.endsWith("\"")) {
            return false
        }
        return Regex("""(?:\d[kKmM]?|\)|\?)$""").containsMatchIn(finalTok)
    }

    private fun buildGuidedNextStepSuggestions(
        trimmedBefore: String,
        cursorPos: Int,
        activeAccounts: List<Account>,
        usableAccounts: List<Account>,
        accountById: Map<String, Account>,
        childrenByParent: Map<String?, List<Account>>,
        usageCounts: Map<String, Int>,
        accountFlowRoles: Map<String, Pair<Int, Int>>,
        isTr: Boolean,
        maxSuggestions: Int
    ): SmartAutocompleteResult {
        val activeBlock = extractActiveColonBlock(trimmedBefore)
        val activeLeg = SmartKeyboardAdvisor.extractActiveSplitSegment(activeBlock).trim()
        val justTypedPlus = activeBlock.trimEnd().endsWith("+")
        val hasForwardArrow = activeBlock.contains("->") || activeBlock.contains("=>") || activeBlock.contains("➔")
        val hasReverseArrow = activeBlock.contains("<-") || activeBlock.contains("<=") || activeBlock.contains("←")
        val hasArrow = hasForwardArrow || hasReverseArrow
        val hasAt = activeBlock.contains("@")
        val hasDate = activeBlock.contains("^")
        val legHasAmount = SmartKeyboardAdvisor.segmentHasAmount(activeLeg)
        val blockHasAmount = SmartKeyboardAdvisor.segmentHasAmount(activeBlock)
        val legEndsWithNumber = segmentEndsWithAmountToken(activeLeg)
        val insRange = cursorPos until cursorPos

        // Case 0: Right after `+ ` split delimiter (e.g. `@banka -> 450 #market + ` or `#market <- 450 @banka + `)
        // Never repeat `+ Kalem Ekle` — immediately guide into the next leg (`? Kalan` when budgeted + `#Target` / `@Source`)!
        if (justTypedPlus) {
            val list = mutableListOf<SmartSuggestion>()
            if (blockHasSourceBudgetWithoutWildcard(activeBlock)) {
                list.add(
                    SmartSuggestion(
                        id = "guide_plus_remainder",
                        label = "? ${if (isTr) "Kalan" else "Rest"}",
                        subtitle = if (isTr) "Kalan tutarı aktar" else "Auto remainder",
                        insertText = "? ",
                        replaceRange = insRange,
                        kind = SuggestionKind.ACTION_HINT
                    )
                )
            }
            if (hasReverseArrow) {
                list.addAll(
                    suggestForSourceTag(
                        query = "",
                        replaceRange = insRange,
                        activeAccounts = activeAccounts,
                        usableAccounts = usableAccounts,
                        accountById = accountById,
                        childrenByParent = childrenByParent,
                        usageCounts = usageCounts,
                        accountFlowRoles = accountFlowRoles,
                        maxSuggestions = (maxSuggestions - list.size).coerceAtLeast(4),
                        includeAtPrefix = true
                    )
                )
                return SmartAutocompleteResult(
                    contextLabel = if (isTr) "Yeni Kaynak" else "Next Source",
                    suggestions = list.take(maxSuggestions),
                    isEnterArmed = true
                )
            } else {
                list.addAll(
                    suggestForTargetTag(
                        query = "",
                        replaceRange = insRange,
                        prefix = "#",
                        activeAccounts = activeAccounts,
                        usableAccounts = usableAccounts,
                        accountById = accountById,
                        childrenByParent = childrenByParent,
                        usageCounts = usageCounts,
                        accountFlowRoles = accountFlowRoles,
                        maxSuggestions = (maxSuggestions - list.size).coerceAtLeast(4)
                    )
                )
                return SmartAutocompleteResult(
                    contextLabel = if (isTr) "Yeni Kalem" else "Next Leg",
                    suggestions = list.take(maxSuggestions),
                    isEnterArmed = true
                )
            }
        }

        // Case A: User picked `@Source ` (optionally preceded by a budget `val`, e.g. `2000 @banka `)
        // and hasn't inserted `->` yet -> leftmost Enter-armed suggestion is `-> Akış`!
        if (hasAt && !hasArrow && !legEndsWithNumber) {
            val actions = mutableListOf<SmartSuggestion>()
            actions.add(
                SmartSuggestion(
                    id = "guide_arrow",
                    label = "-> ${if (isTr) "Akış" else "Flow"}",
                    subtitle = if (isTr) "Hedefe yönlendir" else "Direct to target",
                    insertText = "-> ",
                    replaceRange = insRange,
                    kind = SuggestionKind.ACTION_HINT
                )
            )
            val targets = suggestForTargetTag(
                query = "",
                replaceRange = insRange,
                prefix = "#",
                activeAccounts = activeAccounts,
                usableAccounts = usableAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                accountFlowRoles = accountFlowRoles,
                maxSuggestions = (maxSuggestions - 1).coerceAtLeast(4)
            )
            return SmartAutocompleteResult(
                contextLabel = if (isTr) "Sonraki" else "Next",
                suggestions = actions + targets,
                isEnterArmed = true
            )
        }

        // Case B: Active split leg (or block) already has an amount or `?` wildcard
        if (legHasAmount || blockHasAmount) {
            val list = mutableListOf<SmartSuggestion>()
            if (legEndsWithNumber) {
                // Standardized `val #target` (or reverse `val @source`) rhythm right after amount!
                if (hasReverseArrow) {
                    list.addAll(
                        suggestForSourceTag(
                            query = "",
                            replaceRange = insRange,
                            activeAccounts = activeAccounts,
                            usableAccounts = usableAccounts,
                            accountById = accountById,
                            childrenByParent = childrenByParent,
                            usageCounts = usageCounts,
                            accountFlowRoles = accountFlowRoles,
                            maxSuggestions = 5,
                            includeAtPrefix = true
                        )
                    )
                } else {
                    val targets = suggestForTargetTag(
                        query = "",
                        replaceRange = insRange,
                        prefix = "#",
                        activeAccounts = activeAccounts,
                        usableAccounts = usableAccounts,
                        accountById = accountById,
                        childrenByParent = childrenByParent,
                        usageCounts = usageCounts,
                        accountFlowRoles = accountFlowRoles,
                        maxSuggestions = 5
                    )
                    if (!hasAt && !hasArrow) {
                        // User started with a budget/amount (`2000 `): offer top `#target`s AND `@ Kaynak` for `val @kaynak -> ...`
                        list.addAll(targets.take(2))
                        list.add(
                            SmartSuggestion(
                                id = "guide_at_src_budget",
                                label = "@ ${if (isTr) "Kaynak" else "From"}",
                                subtitle = if (isTr) "Bütçe kaynağı" else "Budget source",
                                insertText = "@",
                                replaceRange = insRange,
                                kind = SuggestionKind.ACTION_HINT,
                                keepCursorTight = true
                            )
                        )
                        list.addAll(targets.drop(2))
                    } else {
                        list.addAll(targets)
                    }
                }
                return SmartAutocompleteResult(
                    contextLabel = if (hasReverseArrow) (if (isTr) "Kaynak" else "Source") else (if (isTr) "Hedef" else "Target"),
                    suggestions = list.take(maxSuggestions),
                    isEnterArmed = true
                )
            } else {
                // Completed a `val #target` leg -> offer optional extensions (`+ Kalem`, `+ ? Kalan`, `: Kaynak`, `^dün`, `/`, `//`)
                // Disarm Enter (`isEnterArmed = false`) so pressing Enter submits the finished transaction immediately!
                list.add(
                    SmartSuggestion(
                        id = "guide_split_plus",
                        label = "+ ${if (isTr) "Kalem Ekle" else "Add Split"}",
                        subtitle = if (isTr) "Yeni tutar" else "Next leg",
                        insertText = "+ ",
                        replaceRange = insRange,
                        kind = SuggestionKind.ACTION_HINT
                    )
                )
                if (blockHasSourceBudgetWithoutWildcard(activeBlock)) {
                    list.add(
                        SmartSuggestion(
                            id = "guide_split_remainder",
                            label = "+ ? ${if (isTr) "Kalan" else "Rest"}",
                            subtitle = if (isTr) "Kalan tutarı aktar" else "Auto remainder",
                            insertText = "+ ? ",
                            replaceRange = insRange,
                            kind = SuggestionKind.ACTION_HINT
                        )
                    )
                }
                list.add(
                    SmartSuggestion(
                        id = "guide_colon_source",
                        label = ": ${if (isTr) "Yeni Kaynak" else "Next Source"}",
                        subtitle = if (isTr) "Başka @hesap" else "Switch @source",
                        insertText = ": ",
                        replaceRange = insRange,
                        kind = SuggestionKind.ACTION_HINT
                    )
                )
                if (!hasArrow && !hasAt) {
                    list.add(
                        SmartSuggestion(
                            id = "guide_at_src",
                            label = "@ ${if (isTr) "Kaynak" else "Source"}",
                            subtitle = if (isTr) "Ödeme hesabı" else "From account",
                            insertText = "@",
                            replaceRange = insRange,
                            kind = SuggestionKind.ACTION_HINT,
                            keepCursorTight = true
                        )
                    )
                }
                if (!hasDate) {
                    list.add(
                        SmartSuggestion(
                            id = "guide_date_yesterday",
                            label = if (isTr) "^dün" else "^yesterday",
                            subtitle = if (isTr) "Tarih ekle" else "Backdate",
                            insertText = if (isTr) "^dün " else "^yesterday ",
                            replaceRange = insRange,
                            kind = SuggestionKind.DATE_SHORTCUT
                        )
                    )
                }
                list.add(
                    SmartSuggestion(
                        id = "guide_description",
                        label = "/ ${if (isTr) "Açıklama" else "Desc"}",
                        subtitle = if (isTr) "İşlem başlığı" else "Entry title",
                        insertText = "/ ",
                        replaceRange = insRange,
                        kind = SuggestionKind.ACTION_HINT
                    )
                )
                list.add(
                    SmartSuggestion(
                        id = "guide_note",
                        label = "// ${if (isTr) "Not" else "Note"}",
                        subtitle = if (isTr) "Ek not ekle" else "Add memo",
                        insertText = "// ",
                        replaceRange = insRange,
                        kind = SuggestionKind.ACTION_HINT
                    )
                )
                return SmartAutocompleteResult(
                    contextLabel = if (isTr) "Devam" else "Extend",
                    suggestions = list.take(maxSuggestions),
                    isEnterArmed = false
                )
            }
        }

        // Case C: Typed a word without `@` or amount yet (e.g. `nakit `) -> offer `->` flow arrow!
        if (!hasArrow) {
            return SmartAutocompleteResult(
                contextLabel = if (isTr) "Akış" else "Flow",
                suggestions = listOf(
                    SmartSuggestion(
                        id = "guide_word_arrow",
                        label = "-> ${if (isTr) "Akış" else "Flow"}",
                        subtitle = if (isTr) "Kaynak -> Hedef" else "From -> To",
                        insertText = "-> ",
                        replaceRange = insRange,
                        kind = SuggestionKind.ACTION_HINT
                    ),
                    SmartSuggestion(
                        id = "guide_word_rev",
                        label = "<- ${if (isTr) "Ters Akış" else "From"}",
                        subtitle = if (isTr) "Hedef <- Kaynak" else "To <- From",
                        insertText = "<- ",
                        replaceRange = insRange,
                        kind = SuggestionKind.ACTION_HINT
                    )
                ),
                isEnterArmed = true
            )
        }

        return SmartAutocompleteResult()
    }

    private fun suggestForSourceTag(
        query: String,
        replaceRange: IntRange,
        activeAccounts: List<Account>,
        usableAccounts: List<Account>,
        accountById: Map<String, Account>,
        childrenByParent: Map<String?, List<Account>>,
        usageCounts: Map<String, Int>,
        accountFlowRoles: Map<String, Pair<Int, Int>>,
        maxSuggestions: Int,
        includeAtPrefix: Boolean = true,
        preserveQuotes: Boolean = false
    ): List<SmartSuggestion> {
        val prefix = if (includeAtPrefix) "@" else ""
        if (query.contains('>')) {
            return suggestNestedPathChildren(
                rawPath = query,
                prefix = prefix,
                replaceRange = replaceRange,
                activeAccounts = activeAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                maxSuggestions = maxSuggestions,
                forceQuotes = preserveQuotes
            )
        }

        val normQuery = SmartLedgerParser.normalizeText(query)
        val sourcePool = usableAccounts.filter { isLikelySourceAccount(it, accountById, accountFlowRoles) }
            .ifEmpty { usableAccounts }

        val candidates = if (normQuery.isBlank()) {
            sourcePool.sortedByDescending { acc ->
                (usageCounts[acc.id] ?: 0) * 3 + (accountFlowRoles[acc.id]?.first ?: 0) * 2
            }.map { it to 10.0 }
        } else {
            val primary = rankAccountsForAutocomplete(normQuery, sourcePool, accountById, childrenByParent, usageCounts, preferSources = true)
            if (primary.size >= 3) primary
            else (primary + rankAccountsForAutocomplete(normQuery, activeAccounts, accountById, childrenByParent, usageCounts, preferSources = true))
                .distinctBy { it.first.id }
        }

        return candidates.take(maxSuggestions).map { (acc, _) ->
            val hasChildren = !childrenByParent[acc.id].isNullOrEmpty()
            val isFolderDrill = acc.isPlaceholder || (hasChildren && normQuery.isNotBlank() &&
                SmartLedgerParser.normalizeText(acc.name).contains(normQuery))
            val folder = SmartLedgerParser.buildCompactFolderPath(acc, accountById)
            val insert = when {
                isFolderDrill && includeAtPrefix -> formatOpenPathTag("@", acc.name)
                isFolderDrill -> formatPathPrefix(acc.name)
                includeAtPrefix -> "${formatTagInsertion("@", acc.name)} "
                else -> "${formatBareAccountInsertion(acc.name)} "
            }
            SmartSuggestion(
                id = "src_${acc.id}",
                label = if (isFolderDrill) "${acc.name} ›" else if (includeAtPrefix) "@${acc.name}" else acc.name,
                subtitle = folder.ifBlank { acc.currency },
                insertText = insert,
                replaceRange = replaceRange,
                kind = if (isFolderDrill) SuggestionKind.FOLDER_DRILLDOWN else SuggestionKind.SOURCE_ACCOUNT,
                accountId = acc.id,
                currencyCode = acc.currency,
                keepCursorTight = isFolderDrill
            )
        }
    }

    private fun suggestForTargetTag(
        query: String,
        replaceRange: IntRange,
        prefix: String,
        activeAccounts: List<Account>,
        usableAccounts: List<Account>,
        accountById: Map<String, Account>,
        childrenByParent: Map<String?, List<Account>>,
        usageCounts: Map<String, Int>,
        accountFlowRoles: Map<String, Pair<Int, Int>>,
        maxSuggestions: Int,
        preserveQuotes: Boolean = false
    ): List<SmartSuggestion> {
        if (query.contains('>')) {
            return suggestNestedPathChildren(
                rawPath = query,
                prefix = prefix,
                replaceRange = replaceRange,
                activeAccounts = activeAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                maxSuggestions = maxSuggestions,
                forceQuotes = preserveQuotes
            )
        }

        val normQuery = SmartLedgerParser.normalizeText(query)
        val targetPool = usableAccounts.filter { acc ->
            acc.type == AccountType.EXPENSE ||
                (acc.type == AccountType.ASSET && !isLikelySourceAccount(acc, accountById, accountFlowRoles)) ||
                acc.type == AccountType.INCOME
        }.ifEmpty { usableAccounts }

        val candidates = if (normQuery.isBlank()) {
            val topLeaves = targetPool.sortedByDescending { (usageCounts[it.id] ?: 0) * 3 + (accountFlowRoles[it.id]?.second ?: 0) * 2 }
                .take((maxSuggestions - 2).coerceAtLeast(3))
            val topFolders = activeAccounts
                .filter { acc -> (acc.isPlaceholder || !childrenByParent[acc.id].isNullOrEmpty()) && acc.parentId != null }
                .take(2)
            (topLeaves + topFolders).distinctBy { it.id }.map { it to 10.0 }
        } else {
            rankAccountsForAutocomplete(normQuery, activeAccounts, accountById, childrenByParent, usageCounts, preferSources = false)
        }

        return candidates.take(maxSuggestions).map { (acc, _) ->
            val hasChildren = !childrenByParent[acc.id].isNullOrEmpty()
            val isFolderDrill = acc.isPlaceholder || (hasChildren && normQuery.isNotBlank() &&
                SmartLedgerParser.normalizeText(acc.name).contains(normQuery))
            val folder = SmartLedgerParser.buildCompactFolderPath(acc, accountById)
            val insert = when {
                isFolderDrill && prefix.isNotEmpty() -> formatOpenPathTag(prefix, acc.name)
                isFolderDrill -> formatPathPrefix(acc.name)
                prefix.isNotEmpty() -> "${formatTagInsertion(prefix, acc.name)} "
                else -> "${formatBareAccountInsertion(acc.name)} "
            }
            SmartSuggestion(
                id = "tgt_${acc.id}",
                label = if (isFolderDrill) "${acc.name} ›" else if (prefix.isNotEmpty()) "$prefix${acc.name}" else acc.name,
                subtitle = folder.ifBlank { acc.currency },
                insertText = insert,
                replaceRange = replaceRange,
                kind = if (isFolderDrill) SuggestionKind.FOLDER_DRILLDOWN else SuggestionKind.TARGET_ACCOUNT,
                accountId = acc.id,
                currencyCode = acc.currency,
                keepCursorTight = isFolderDrill
            )
        }
    }

    private fun suggestNestedPathChildren(
        rawPath: String,
        prefix: String,
        replaceRange: IntRange,
        activeAccounts: List<Account>,
        accountById: Map<String, Account>,
        childrenByParent: Map<String?, List<Account>>,
        usageCounts: Map<String, Int>,
        maxSuggestions: Int,
        forceQuotes: Boolean = false
    ): List<SmartSuggestion> {
        val lastGt = rawPath.lastIndexOf('>')
        val parentPathPart = rawPath.substring(0, lastGt)
        val childQuery = SmartLedgerParser.normalizeText(rawPath.substring(lastGt + 1))
        val parentSegments = parentPathPart.split('>').map { SmartLedgerParser.normalizeText(it) }.filter { it.isNotBlank() }

        val matchedFolder = activeAccounts
            .filter { acc -> !childrenByParent[acc.id].isNullOrEmpty() }
            .mapNotNull { folder ->
                val normFull = SmartLedgerParser.normalizeText(
                    SmartLedgerParser.buildAncestorFolderPath(folder, accountById) + " " + folder.name
                )
                val normName = SmartLedgerParser.normalizeText(folder.name)
                val lastSeg = parentSegments.lastOrNull() ?: return@mapNotNull null
                var score = 0
                if (normName == lastSeg) score += 100
                else if (normName.contains(lastSeg)) score += 60
                if (parentSegments.all { seg -> normFull.contains(seg) }) score += 40
                if (score > 0) folder to score else null
            }
            .maxByOrNull { it.second }
            ?.first

        val children = if (matchedFolder != null) {
            childrenByParent[matchedFolder.id].orEmpty().filter { !it.isHidden }
        } else {
            emptyList()
        }

        val filtered = if (childQuery.isBlank()) {
            children.sortedByDescending { usageCounts[it.id] ?: 0 }
        } else {
            children.filter { child ->
                SmartLedgerParser.normalizeText(child.name).contains(childQuery)
            }.sortedByDescending { usageCounts[it.id] ?: 0 }
        }

        return filtered.take(maxSuggestions).map { child ->
            val hasGrandChildren = !childrenByParent[child.id].isNullOrEmpty()
            val fullPathInsert = "$parentPathPart>${child.name}"
            val isSubFolder = child.isPlaceholder || hasGrandChildren
            val needsQuote = forceQuotes || fullPathInsert.any {
                it.isWhitespace() || it == '#' || it == '@' || it == '+' || it == ',' || it == ';' || it == ':'
            }
            val insert = when {
                isSubFolder && prefix.isNotEmpty() -> if (needsQuote) "$prefix\"$fullPathInsert>" else "$prefix$fullPathInsert>"
                isSubFolder -> if (needsQuote) "\"$fullPathInsert>" else "$fullPathInsert>"
                prefix.isNotEmpty() -> "${formatTagInsertion(prefix, fullPathInsert)} "
                else -> if (needsQuote) "\"$fullPathInsert\" " else "$fullPathInsert "
            }
            SmartSuggestion(
                id = "child_${child.id}",
                label = if (isSubFolder) "${child.name} ›" else child.name,
                subtitle = matchedFolder?.name ?: "",
                insertText = insert,
                replaceRange = replaceRange,
                kind = if (isSubFolder) SuggestionKind.FOLDER_DRILLDOWN else SuggestionKind.TARGET_ACCOUNT,
                accountId = child.id,
                currencyCode = child.currency,
                keepCursorTight = isSubFolder
            )
        }
    }

    private fun rankAccountsForAutocomplete(
        query: String,
        pool: List<Account>,
        accountById: Map<String, Account>,
        childrenByParent: Map<String?, List<Account>>,
        usageCounts: Map<String, Int>,
        preferSources: Boolean
    ): List<Pair<Account, Double>> {
        val out = mutableListOf<Pair<Account, Double>>()
        for (acc in pool) {
            val normName = SmartLedgerParser.normalizeText(acc.name)
            val normPath = SmartLedgerParser.normalizeText(
                SmartLedgerParser.buildAncestorFolderPath(acc, accountById) + " " + acc.name
            )
            var sc = 0.0
            when {
                normName == query -> sc += 120.0
                normName.startsWith(query) -> sc += 90.0
                normName.split(Regex("""\s+""")).any { it.startsWith(query) } -> sc += 75.0
                normName.contains(query) -> sc += 55.0
                normPath.contains(query) -> sc += 32.0
            }
            if (sc <= 0.0) continue

            val hasChildren = !childrenByParent[acc.id].isNullOrEmpty()
            if (!acc.isPlaceholder && !hasChildren) sc += 10.0
            if (preferSources && (acc.type == AccountType.ASSET || acc.type == AccountType.LIABILITY)) sc += 14.0
            sc += ln((usageCounts[acc.id] ?: 0).toDouble() + 1.0) * 4.0
            out.add(acc to sc)
        }
        return out.sortedByDescending { it.second }
    }

    private fun isLikelySourceAccount(
        acc: Account,
        accountById: Map<String, Account>,
        accountFlowRoles: Map<String, Pair<Int, Int>>
    ): Boolean {
        if (acc.type == AccountType.LIABILITY) return true
        if (acc.type != AccountType.ASSET) return false
        val norm = SmartLedgerParser.normalizeText(
            SmartLedgerParser.buildAncestorFolderPath(acc, accountById) + " " + acc.name
        )
        val liquidWords = listOf("nakit", "kasa", "para", "cuzdan", "banka", "vadesiz", "cash", "bank", "wallet", "checking", "savings", "garanti", "akbank", "isbank", "ziraat", "yapikredi", "enpara", "papara")
        if (liquidWords.any { norm.contains(it) }) return true
        val role = accountFlowRoles[acc.id]
        return role != null && role.first >= 2 && role.first >= role.second
    }

    /**
     * Quote-aware & arrow-aware active token finder:
     * - Inside `@"120 Para>Na`, keeps the full token starting at `@`!
     * - After `->` or `<-` without space, starts right after the arrow.
     * - Otherwise stops at whitespace or `,` `;` `+`.
     */
    private fun findActiveTokenStart(beforeCursor: String): Int {
        // Check if cursor is currently inside an unclosed `@"..."` or `#"..."` quoted sigil
        val quoteCount = beforeCursor.count { it == '"' }
        if (quoteCount % 2 == 1) {
            val openQuoteIdx = beforeCursor.lastIndexOf('"')
            if (openQuoteIdx > 0 && (beforeCursor[openQuoteIdx - 1] == '@' || beforeCursor[openQuoteIdx - 1] == '#')) {
                return openQuoteIdx - 1
            }
            if (openQuoteIdx >= 0) return openQuoteIdx
        }

        var i = beforeCursor.length - 1
        while (i >= 0) {
            val ch = beforeCursor[i]
            if (ch in DELIMITERS) return i + 1
            if (ch == '>' && i > 0 && (beforeCursor[i - 1] == '-' || beforeCursor[i - 1] == '=')) return i + 1
            if (ch == '-' && i > 0 && beforeCursor[i - 1] == '<') return i + 1
            i--
        }
        return 0
    }

    private val SPECIAL_ACCOUNT_CHARS = setOf(
        '#', '@', '+', ',', ';', ':', '$', '€', '£', '₺', '?', '/', '^', '>', '<', '*', '(', ')', '='
    )

    private fun sanitizeAccountForQuotes(raw: String): String =
        raw.trim().replace('"', '\'')

    fun formatTagInsertion(prefix: String, value: String): String {
        val clean = sanitizeAccountForQuotes(value)
        val needsQuotes = clean.any { it.isWhitespace() || it in SPECIAL_ACCOUNT_CHARS || it.isDigit() }
        return if (needsQuotes) "$prefix\"$clean\"" else "$prefix$clean"
    }

    private fun formatOpenPathTag(prefix: String, folderName: String): String {
        val clean = sanitizeAccountForQuotes(folderName)
        val needsQuotes = clean.any { it.isWhitespace() || it in SPECIAL_ACCOUNT_CHARS }
        return if (needsQuotes) "$prefix\"$clean>" else "$prefix$clean>"
    }

    private fun formatPathPrefix(folderName: String): String {
        val clean = sanitizeAccountForQuotes(folderName)
        val needsQuotes = clean.any { it.isWhitespace() || it in SPECIAL_ACCOUNT_CHARS }
        return if (needsQuotes) "\"$clean>" else "$clean>"
    }

    private fun formatBareAccountInsertion(accountName: String): String {
        val clean = sanitizeAccountForQuotes(accountName)
        val needsQuotes = clean.any { it in SPECIAL_ACCOUNT_CHARS }
        return if (needsQuotes) "\"$clean\"" else clean
    }

    private fun languageTypeLabel(type: AccountType, language: AppLanguage): String = when (language) {
        AppLanguage.TURKISH -> when (type) {
            AccountType.ASSET -> "Varlık"
            AccountType.LIABILITY -> "Borç/Kart"
            AccountType.INCOME -> "Gelir"
            AccountType.EXPENSE -> "Gider"
            AccountType.EQUITY -> "Özkaynak"
        }
        AppLanguage.ENGLISH -> when (type) {
            AccountType.ASSET -> "Asset"
            AccountType.LIABILITY -> "Card/Liab"
            AccountType.INCOME -> "Income"
            AccountType.EXPENSE -> "Expense"
            AccountType.EQUITY -> "Equity"
        }
    }
}
