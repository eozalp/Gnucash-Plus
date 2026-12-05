package com.example.ai

import com.example.data.local.MerchantRuleEntity
import com.example.model.Account
import com.example.model.AccountType
import com.example.ui.i18n.AppLanguage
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

/**
 * Deterministic, safe recursive-descent inline math evaluator for transaction entries.
 *
 * Supports:
 *   - Operators: `+`, `-` (`−`), `*` (`×`), `/` (`÷`), parentheses `( )`, and percentages (`%`)
 *   - Percentage arithmetic: `1000-10%` -> `900`, `450+18%` -> `531`, `500*20%` -> `100`
 *   - Turkish thousands & decimals: `1.500*2` -> `3000`, `12,5*4` -> `50`
 *   - Strictly protects flow arrows (`->`, `<-`), dates (`12/04/2026`), `//` notes,
 *     leading income `+5000`, and multi-item `+` (`700 yüzük + 800 kolye`).
 */
object InlineMathEvaluator {

    private val DATE_REGEX = Regex("""\b\d{1,2}[./-]\d{1,2}[./-]\d{2,4}\b""")

    // Matches candidate math spans starting with a digit or '(' and continuing with numbers/math operators.
    // Excludes '->' and '<-' arrows and stops before letters or multi-item words.
    private val MATH_SPAN_REGEX = Regex(
        """(?<![\p{L}\p{N}@#>])(?:\(\s*)*\d+(?:[.,]\d+)?%?(?:\s*(?:[+\-−*×/÷]|(?=\())\s*(?:\(\s*)*\d+(?:[.,]\d+)?%?\s*\)*|\s*\))+"""
    )

    // Matches a standalone trailing/active math expression right before the cursor (for the Calculator '=' button)
    private val ACTIVE_MATH_AT_CURSOR_REGEX = Regex(
        """(?:(?:\(\s*)*\d+(?:[.,]\d+)?%?(?:\s*[+\-−*×/÷]\s*(?:\(\s*)*\d+(?:[.,]\d+)?%?\s*\)*|\s*\))+)$"""
    )

    fun preprocessInlineMath(input: String): InlineMathPreprocessResult {
        if (input.isBlank()) return InlineMathPreprocessResult(input, emptyList())

        // Never evaluate inside `//` notes
        val noteIdx = input.indexOf("//")
        val body = if (noteIdx >= 0) input.substring(0, noteIdx) else input
        val suffix = if (noteIdx >= 0) input.substring(noteIdx) else ""

        val dateRanges = DATE_REGEX.findAll(body).map { it.range }.toList()
        val found = mutableListOf<InlineMathEvaluation>()

        for (match in MATH_SPAN_REGEX.findAll(body)) {
            val range = match.range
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
            // Skip if the expression has no actual math operator (*, ×, /, ÷, +, -, −, %)
            if (!containsMathOperator(rawExpr)) continue
            // Skip if it's just a negative/positive single number without binary op or %
            if (Regex("""^[+\-−]?\d+(?:[.,]\d+)?$""").matches(rawExpr)) continue
            // Skip if followed directly by `>` (nested account path like `110 mal>`)
            if (end + 1 < body.length && body[end + 1] == '>') continue
            // Skip if preceded by `@` or `#` (account tag)
            if (start > 0 && (body[start - 1] == '@' || body[start - 1] == '#')) continue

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

        // Rebuild body from right to left so indices remain exact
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
     * Finds an evaluable inline math expression immediately before [cursorPos] so the
     * Calculator `=` button can show a live preview and collapse it in-place on 1 tap.
     */
    fun findActiveMathAtCursor(text: String, cursorPos: Int): InlineMathEvaluation? {
        val safeCursor = cursorPos.coerceIn(0, text.length)
        val before = text.substring(0, safeCursor)
        if (before.contains("//")) return null
        val match = ACTIVE_MATH_AT_CURSOR_REGEX.find(before) ?: return null
        var start = match.range.first
        var end = match.range.last
        while (start <= end && before[start].isWhitespace()) start++
        while (end >= start && before[end].isWhitespace()) end--
        if (start > end) return null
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

    private fun containsMathOperator(expr: String): Boolean =
        expr.any { it == '+' || it == '-' || it == '−' || it == '*' || it == '×' || it == '/' || it == '÷' || it == '%' }

    private fun normalizeMathExpression(raw: String): String {
        var s = raw
            .replace('×', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace(" ", "")

        // Normalize Turkish thousands dot (e.g. `1.500` -> `1500`) and decimal comma (`12,5` -> `12.5`)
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
                    val after = tok.substringAfterLast('.')
                    if (after.length == 3 && tok.substringBeforeLast('.').all { it.isDigit() }) {
                        tok.replace(".", "")
                    } else {
                        tok
                    }
                }
                hasComma -> {
                    val after = tok.substringAfterLast(',')
                    if (after.length == 3 && tok.substringBeforeLast(',').all { it.isDigit() }) {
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
                        // e.g. `20%*500` -> `0.20 * 500`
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
// Context-Aware Smart Autocomplete & Autosuggestion Engine (0ms, Cursor-Aware)
// -----------------------------------------------------------------------------

enum class SuggestionKind {
    SOURCE_ACCOUNT,
    TARGET_ACCOUNT,
    FOLDER_DRILLDOWN,
    MERCHANT_RULE
}

data class SmartSuggestion(
    val id: String,
    val label: String,
    val subtitle: String,
    val insertText: String,
    val replaceRange: IntRange,
    val kind: SuggestionKind,
    val currencyCode: String? = null,
    val keepCursorTight: Boolean = false // true for folder drill-down (`110 Mal>`) so user immediately sees children
)

object SmartAutocompleteEngine {

    private val DELIMITERS = setOf(' ', '\n', ',', ';', '+')

    fun suggest(
        text: String,
        cursorPos: Int,
        accounts: List<Account>,
        merchantRules: List<MerchantRuleEntity> = emptyList(),
        usageCounts: Map<String, Int> = emptyMap(),
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap(),
        language: AppLanguage = AppLanguage.TURKISH,
        maxSuggestions: Int = 8
    ): List<SmartSuggestion> {
        if (accounts.isEmpty()) return emptyList()
        val safeCursor = cursorPos.coerceIn(0, text.length)
        val beforeCursor = text.substring(0, safeCursor)

        // Inside `//` note -> no account suggestions
        if (beforeCursor.contains("//")) return emptyList()

        val accountById = accounts.associateBy { it.id }
        val childrenByParent = accounts.groupBy { it.parentId }
        val usableAccounts = accounts.filter { !it.isPlaceholder && !it.isHidden }
            .ifEmpty { accounts.filter { !it.isPlaceholder } }
        val activeAccounts = accounts.filter { !it.isHidden }

        // 1. Empty input -> show quick-start top funding sources (`@Nakit`, `@Banka`, `@Kart`)
        if (beforeCursor.isBlank()) {
            return buildStarterSourceSuggestions(usableAccounts, accountById, usageCounts, accountFlowRoles, maxSuggestions)
        }

        // Locate active token starting from last delimiter (or after `->` / `<-`)
        val tokenStart = findActiveTokenStart(beforeCursor)
        val rawToken = beforeCursor.substring(tokenStart, safeCursor)
        val replaceRange = tokenStart until safeCursor

        // 2. Active `@source` tag context (e.g. `@`, `@na`, `@garanti`, `@120>`)
        if (rawToken.startsWith("@")) {
            val query = rawToken.drop(1).trimStart('"')
            return suggestForSourceTag(
                query = query,
                replaceRange = replaceRange,
                activeAccounts = activeAccounts,
                usableAccounts = usableAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                accountFlowRoles = accountFlowRoles,
                maxSuggestions = maxSuggestions
            )
        }

        // 3. Active `#target` tag context (e.g. `#`, `#ye`, `#110 mal>`)
        if (rawToken.startsWith("#")) {
            val query = rawToken.drop(1).trimStart('"')
            return suggestForTargetTag(
                query = query,
                replaceRange = replaceRange,
                prefix = "#",
                activeAccounts = activeAccounts,
                usableAccounts = usableAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                accountFlowRoles = accountFlowRoles,
                maxSuggestions = maxSuggestions
            )
        }

        // 4. Nested path drill-down anywhere (`110 mal>`, `mal>yüz`, `travel>fl`)
        if (rawToken.contains('>')) {
            return suggestNestedPathChildren(
                rawPath = rawToken,
                prefix = "",
                replaceRange = replaceRange,
                activeAccounts = activeAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                maxSuggestions = maxSuggestions
            )
        }

        // 5. Right after `->` or `<-` arrow (even with 0 chars typed after space!)
        val trimmedBefore = beforeCursor.trimEnd()
        val afterForwardArrow = Regex("""(?:->|=>|➔)\s*([^\s,+;]*)$""").find(beforeCursor)
        if (afterForwardArrow != null) {
            val query = afterForwardArrow.groupValues[1]
            val qStart = safeCursor - query.length
            return suggestForTargetTag(
                query = query,
                replaceRange = qStart until safeCursor,
                prefix = "",
                activeAccounts = activeAccounts,
                usableAccounts = usableAccounts,
                accountById = accountById,
                childrenByParent = childrenByParent,
                usageCounts = usageCounts,
                accountFlowRoles = accountFlowRoles,
                maxSuggestions = maxSuggestions
            )
        }
        val afterReverseArrow = Regex("""(?:<-|<=|←)\s*([^\s,+;]*)$""").find(beforeCursor)
        if (afterReverseArrow != null) {
            val query = afterReverseArrow.groupValues[1]
            val qStart = safeCursor - query.length
            return suggestForSourceTag(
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
        }

        // 6. General free-typing autocomplete (when typing >= 2 letters, not pure digits)
        val normQuery = SmartLedgerParser.normalizeText(rawToken)
        if (normQuery.length < 2 || normQuery.all { it.isDigit() || it == '.' || it == ',' }) {
            // If user finished typing a number + space and hasn't picked a target yet, offer top frequent targets
            if (trimmedBefore.isNotBlank() && beforeCursor.endsWith(" ")) {
                val hasAmount = Regex("""\d""").containsMatchIn(trimmedBefore)
                if (hasAmount) {
                    return suggestForTargetTag(
                        query = "",
                        replaceRange = safeCursor until safeCursor,
                        prefix = "",
                        activeAccounts = activeAccounts,
                        usableAccounts = usableAccounts,
                        accountById = accountById,
                        childrenByParent = childrenByParent,
                        usageCounts = usageCounts,
                        accountFlowRoles = accountFlowRoles,
                        maxSuggestions = maxSuggestions.coerceAtMost(6)
                    )
                }
            }
            return emptyList()
        }

        val out = mutableListOf<SmartSuggestion>()

        // 6a. Learned Merchant Rules first
        val matchingRules = merchantRules
            .filter { rule ->
                rule.normalizedKeyword.contains(normQuery) ||
                    SmartLedgerParser.normalizeText(rule.displayTitle).contains(normQuery)
            }
            .sortedByDescending { it.hitCount }
            .take(2)
        for (rule in matchingRules) {
            val toAcc = accountById[rule.toAccountId]
            val sub = if (toAcc != null) "➔ ${toAcc.name}" else ""
            out.add(
                SmartSuggestion(
                    id = "rule_${rule.normalizedKeyword}",
                    label = "⚡ ${rule.displayTitle}",
                    subtitle = sub,
                    insertText = "${rule.displayTitle} ",
                    replaceRange = replaceRange,
                    kind = SuggestionKind.MERCHANT_RULE
                )
            )
        }

        // 6b. Matching folders (for drill-down) & leaf accounts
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
            val insert = if (isFolderDrill) "${acc.name}>" else "${acc.name} "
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
                    currencyCode = acc.currency,
                    keepCursorTight = isFolderDrill
                )
            )
        }

        return out.take(maxSuggestions)
    }

    private fun buildStarterSourceSuggestions(
        usableAccounts: List<Account>,
        accountById: Map<String, Account>,
        usageCounts: Map<String, Int>,
        accountFlowRoles: Map<String, Pair<Int, Int>>,
        maxSuggestions: Int
    ): List<SmartSuggestion> {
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
            .take(maxSuggestions.coerceAtMost(6))

        return sources.map { acc ->
            val tagToken = formatTagInsertion("@", acc.name)
            SmartSuggestion(
                id = "start_${acc.id}",
                label = "@${acc.name}",
                subtitle = acc.currency,
                insertText = "$tagToken ",
                replaceRange = 0 until 0,
                kind = SuggestionKind.SOURCE_ACCOUNT,
                currencyCode = acc.currency
            )
        }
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
        includeAtPrefix: Boolean = true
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
                maxSuggestions = maxSuggestions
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
            else (primary + rankAccountsForAutocomplete(normQuery, usableAccounts, accountById, childrenByParent, usageCounts, preferSources = true))
                .distinctBy { it.first.id }
        }

        return candidates.take(maxSuggestions).map { (acc, _) ->
            val folder = SmartLedgerParser.buildCompactFolderPath(acc, accountById)
            val insert = if (includeAtPrefix) "${formatTagInsertion("@", acc.name)} " else "${acc.name} "
            SmartSuggestion(
                id = "src_${acc.id}",
                label = if (includeAtPrefix) "@${acc.name}" else acc.name,
                subtitle = folder.ifBlank { acc.currency },
                insertText = insert,
                replaceRange = replaceRange,
                kind = SuggestionKind.SOURCE_ACCOUNT,
                currencyCode = acc.currency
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
        maxSuggestions: Int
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
                maxSuggestions = maxSuggestions
            )
        }

        val normQuery = SmartLedgerParser.normalizeText(query)
        val targetPool = usableAccounts.filter { acc ->
            acc.type == AccountType.EXPENSE ||
                (acc.type == AccountType.ASSET && !isLikelySourceAccount(acc, accountById, accountFlowRoles)) ||
                acc.type == AccountType.INCOME
        }.ifEmpty { usableAccounts }

        val candidates = if (normQuery.isBlank()) {
            // Mix top used leaf accounts + top parent folders with children for fast nested navigation
            val topLeaves = targetPool.sortedByDescending { (usageCounts[it.id] ?: 0) * 3 + (accountFlowRoles[it.id]?.second ?: 0) * 2 }
                .take(maxSuggestions - 2)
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
                isFolderDrill -> if (prefix.isNotEmpty()) "$prefix${acc.name}>" else "${acc.name}>"
                prefix.isNotEmpty() -> "${formatTagInsertion(prefix, acc.name)} "
                else -> "${acc.name} "
            }
            SmartSuggestion(
                id = "tgt_${acc.id}",
                label = if (isFolderDrill) "${acc.name} ›" else if (prefix.isNotEmpty()) "$prefix${acc.name}" else acc.name,
                subtitle = folder.ifBlank { acc.currency },
                insertText = insert,
                replaceRange = replaceRange,
                kind = if (isFolderDrill) SuggestionKind.FOLDER_DRILLDOWN else SuggestionKind.TARGET_ACCOUNT,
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
        maxSuggestions: Int
    ): List<SmartSuggestion> {
        val lastGt = rawPath.lastIndexOf('>')
        val parentPathPart = rawPath.substring(0, lastGt)
        val childQuery = SmartLedgerParser.normalizeText(rawPath.substring(lastGt + 1))
        val parentSegments = parentPathPart.split('>').map { SmartLedgerParser.normalizeText(it) }.filter { it.isNotBlank() }

        // Find the deepest folder matching parentSegments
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
            val insert = when {
                isSubFolder -> "$prefix$fullPathInsert>"
                prefix.isNotEmpty() -> "${formatTagInsertion(prefix, fullPathInsert)} "
                else -> "$fullPathInsert "
            }
            SmartSuggestion(
                id = "child_${child.id}",
                label = if (isSubFolder) "${child.name} ›" else child.name,
                subtitle = matchedFolder?.name ?: "",
                insertText = insert,
                replaceRange = replaceRange,
                kind = if (isSubFolder) SuggestionKind.FOLDER_DRILLDOWN else SuggestionKind.TARGET_ACCOUNT,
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

            // Slightly prefer leaf accounts unless user matched a folder name directly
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

    private fun findActiveTokenStart(beforeCursor: String): Int {
        var i = beforeCursor.length - 1
        while (i >= 0) {
            val ch = beforeCursor[i]
            if (ch in DELIMITERS) return i + 1
            // Stop right after `->` or `<-` even without space
            if (ch == '>' && i > 0 && (beforeCursor[i - 1] == '-' || beforeCursor[i - 1] == '=')) return i + 1
            if (ch == '-' && i > 0 && beforeCursor[i - 1] == '<') return i + 1
            i--
        }
        return 0
    }

    private fun formatTagInsertion(prefix: String, value: String): String {
        val clean = value.trim()
        return if (clean.contains(' ')) "$prefix\"$clean\"" else "$prefix$clean"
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
