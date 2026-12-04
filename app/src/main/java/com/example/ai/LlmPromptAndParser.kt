package com.example.ai

import com.example.model.Account
import com.example.model.AccountType
import com.example.model.PendingAiProposal
import com.example.model.SupportedCurrencies
import com.example.ui.i18n.AppLanguage
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

object LlmPromptAndParser {

    private const val MAX_ACCOUNTS_IN_PROMPT = 32

    fun buildPrompt(
        memoText: String,
        accounts: List<Account>,
        language: AppLanguage,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): String {
        val usableAccounts = accounts.filter { !it.isPlaceholder }
        val selectedAccounts = selectCompactAccounts(usableAccounts, memoText)

        // Ultra-compact 1-line-per-account format so even ekv1280 models keep plenty of output tokens
        val chartLines = selectedAccounts.joinToString("\n") { acc ->
            "${acc.id}|${acc.name}|${acc.type.name}|${acc.currency}"
        }

        val sampleFrom = selectedAccounts.firstOrNull { it.type == AccountType.ASSET }?.id
            ?: selectedAccounts.firstOrNull()?.id ?: "acc_cash"
        val sampleTo = selectedAccounts.firstOrNull { it.type == AccountType.EXPENSE }?.id
            ?: selectedAccounts.lastOrNull()?.id ?: "acc_expense"

        val langLine = if (language == AppLanguage.TURKISH) {
            "Language: Turkish. Default currency: $defaultCurrency (TL/lira=TRY, dolar=USD, euro=EUR)."
        } else {
            "Language: English. Default currency: $defaultCurrency."
        }

        return """
Convert the spoken finance note into ONE valid JSON object (or JSON array if multiple transactions). Output ONLY raw JSON, no markdown, no explanation outside JSON.
$langLine
Rules:
- Expense: fromAccountId=ASSET/LIABILITY, toAccountId=EXPENSE.
- Income: fromAccountId=INCOME, toAccountId=ASSET.
- Transfer: fromAccountId=source, toAccountId=destination.
- Use ONLY an exact account id from Accounts below.

Accounts (id|name|type|currency):
$chartLines

Example output:
{"title":"Market","amount":125.5,"currency":"$defaultCurrency","fromAccountId":"$sampleFrom","toAccountId":"$sampleTo","note":"","reasoning":"Expense from cash"}

Spoken note: "$memoText"
JSON:
""".trimIndent()
    }

    private fun selectCompactAccounts(usableAccounts: List<Account>, memoText: String): List<Account> {
        if (usableAccounts.size <= MAX_ACCOUNTS_IN_PROMPT) return usableAccounts
        val normalizedMemo = normalizeForMatch(memoText)
        val memoTokens = normalizedMemo.split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }.toSet()

        val matched = usableAccounts.filter { acc ->
            val hay = normalizeForMatch("${acc.name} ${acc.description}")
            memoTokens.any { token -> hay.contains(token) }
        }
        val ordered = LinkedHashSet<Account>(MAX_ACCOUNTS_IN_PROMPT)
        ordered.addAll(matched.take(MAX_ACCOUNTS_IN_PROMPT))

        val typePriority = listOf(
            AccountType.ASSET,
            AccountType.LIABILITY,
            AccountType.EXPENSE,
            AccountType.INCOME,
            AccountType.EQUITY
        )
        for (type in typePriority) {
            val quota = when (type) {
                AccountType.ASSET -> 8
                AccountType.LIABILITY -> 4
                AccountType.EXPENSE -> 14
                AccountType.INCOME -> 4
                AccountType.EQUITY -> 2
            }
            usableAccounts.filter { it.type == type }.take(quota).forEach { acc ->
                if (ordered.size < MAX_ACCOUNTS_IN_PROMPT) ordered.add(acc)
            }
        }
        usableAccounts.forEach { acc ->
            if (ordered.size < MAX_ACCOUNTS_IN_PROMPT) ordered.add(acc)
        }
        return ordered.toList()
    }

    fun parseProposals(
        rawLlmOutput: String,
        sourceMemoId: String,
        sourceText: String,
        accounts: List<Account>,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): List<PendingAiProposal> {
        val usableAccounts = accounts.filter { !it.isPlaceholder }
        if (usableAccounts.isEmpty()) return emptyList()
        if (rawLlmOutput.isBlank()) return emptyList()

        val cleaned = preprocessRawOutput(rawLlmOutput)
        val maps = extractJsonMaps(cleaned)
            .ifEmpty { extractKeyValueFallback(cleaned) }

        if (maps.isEmpty()) return emptyList()

        val defaultFrom = usableAccounts.firstOrNull { it.type == AccountType.ASSET }
            ?: usableAccounts.first()
        val defaultTo = usableAccounts.firstOrNull { it.type == AccountType.EXPENSE }
            ?: usableAccounts.firstOrNull { it.id != defaultFrom.id }
            ?: defaultFrom

        return maps.map { rawMap ->
            // Case-insensitive lookup map
            val map = rawMap.entries.associate { (k, v) -> k.lowercase(Locale.ROOT) to v }

            fun str(vararg keys: String): String {
                for (k in keys) {
                    val v = map[k.lowercase(Locale.ROOT)] ?: continue
                    val s = v.toString().trim()
                    if (s.isNotBlank() && !s.equals("null", ignoreCase = true)) return s
                }
                return ""
            }

            val rawAmountVal = map["amount"]
                ?: map["tutar"]
                ?: map["value"]
                ?: map["price"]
                ?: map["miktar"]
            var rawAmount = parseAmount(rawAmountVal)
            if (rawAmount <= 0.0) {
                rawAmount = extractNumberFromText(sourceText)
            }
            val amountCents = (rawAmount * 100.0).roundToLong().coerceAtLeast(0L)

            val rawCurrency = firstNonBlank(
                str("currency", "currencyCode", "currency_code", "paraBirimi"),
                detectCurrencyFromText(sourceText)
            ).ifBlank { defaultCurrency }
            val currency = SupportedCurrencies.normalizeCode(rawCurrency)

            val fromIdCand = str("fromAccountId", "from_account_id", "sourceAccountId", "creditAccountId", "fromId", "kaynakHesap")
            val fromNameCand = str("fromAccount", "from_account", "from", "source", "credit", "kaynak")
            val resolvedFrom = resolveAccount(fromIdCand, fromNameCand, usableAccounts) ?: defaultFrom

            val toIdCand = str("toAccountId", "to_account_id", "targetAccountId", "destinationAccountId", "debitAccountId", "toId", "hedefHesap")
            val toNameCand = str("toAccount", "to_account", "to", "destination", "category", "debit", "hedef")
            var resolvedTo = resolveAccount(toIdCand, toNameCand, usableAccounts) ?: defaultTo

            if (resolvedTo.id == resolvedFrom.id && usableAccounts.size > 1) {
                resolvedTo = usableAccounts.firstOrNull {
                    it.id != resolvedFrom.id && it.type == AccountType.EXPENSE
                } ?: usableAccounts.first { it.id != resolvedFrom.id }
            }

            val title = str("title", "description", "payee", "merchant", "baslik", "aciklama")
                .ifBlank { sourceText.take(40) }
                .trim()

            val note = str("note", "memo", "not").trim()
            val confidence = when (val c = map["confidence"]) {
                is Number -> c.toDouble()
                is String -> c.replace(',', '.').toDoubleOrNull() ?: 0.80
                else -> 0.80
            }.toFloat().coerceIn(0.1f, 1.0f)

            val reasoning = str("reasoning", "reason", "explanation", "gerekce").trim()

            PendingAiProposal(
                id = UUID.randomUUID().toString(),
                sourceMemoId = sourceMemoId,
                sourceText = sourceText,
                title = title,
                fromAccountId = resolvedFrom.id,
                toAccountId = resolvedTo.id,
                amountCents = amountCents,
                currencyCode = currency,
                note = note,
                confidence = confidence,
                reasoning = reasoning,
                createdAt = System.currentTimeMillis(),
                isSelected = true
            )
        }
    }

    internal fun stripMarkdownFences(input: String): String {
        val fenceRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        val match = fenceRegex.find(input)
        if (match != null) {
            return match.groupValues.getOrNull(1) ?: input
        }
        val openFenceRegex = Regex("^\\s*```(?:json)?\\s*", RegexOption.IGNORE_CASE)
        return openFenceRegex.replace(input, "").replace("```", "")
    }

    private fun preprocessRawOutput(raw: String): String {
        var text = raw.trim()
        // Strip <think>...</think> reasoning blocks emitted by reasoning-tuned models
        text = Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE).replace(text, "").trim()
        if (text.startsWith("<think>", ignoreCase = true)) {
            val jsonStart = listOf(text.indexOf('{'), text.indexOf('['))
                .filter { it >= 0 }
                .minOrNull()
            if (jsonStart != null) {
                text = text.substring(jsonStart)
            }
        }
        text = stripMarkdownFences(text).trim()
        text = text.replace('“', '"').replace('”', '"').replace('„', '"')
        return text
    }

    private fun sanitizeJsonSlice(slice: String): String {
        val noComments = slice.lines().joinToString("\n") { line ->
            val idx = line.indexOf("//")
            if (idx >= 0 && !line.contains("://")) {
                val prefix = line.substring(0, idx)
                val quoteCount = prefix.count { it == '"' }
                if (quoteCount % 2 == 0) prefix else line
            } else {
                line
            }
        }
        return Regex(",\\s*([}\\]])").replace(noComments, "$1").trim()
    }

    private fun extractJsonMaps(text: String): List<Map<String, Any?>> {
        val result = mutableListOf<Map<String, Any?>>()

        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '[' || ch == '{') {
                val end = findMatchingDelimiter(text, i)
                if (end > i) {
                    val rawSlice = text.substring(i, end + 1)
                    val parsed = parseContainer(rawSlice)
                    if (parsed.isNotEmpty()) {
                        result.addAll(parsed)
                    }
                    i = end + 1
                    continue
                } else {
                    // Truncated container (e.g. model hit ekv1280 token ceiling before closing '}')
                    val repaired = tryRepairTruncatedJson(text.substring(i))
                    if (repaired.isNotEmpty()) {
                        result.addAll(repaired)
                    }
                    break
                }
            }
            i++
        }

        if (result.isNotEmpty()) return result

        // Fallback: first '{' to last '}'
        val firstObj = text.indexOf('{')
        val lastObj = text.lastIndexOf('}')
        if (firstObj >= 0 && lastObj > firstObj) {
            val parsed = parseContainer(text.substring(firstObj, lastObj + 1))
            if (parsed.isNotEmpty()) return parsed
        }
        return result
    }

    private fun findMatchingDelimiter(text: String, startIndex: Int): Int {
        val openChar = text[startIndex]
        val closeChar = if (openChar == '{') '}' else ']'
        var depth = 0
        var inQuote: Char? = null
        var escaped = false
        for (idx in startIndex until text.length) {
            val c = text[idx]
            if (inQuote != null) {
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == inQuote) {
                    inQuote = null
                }
            } else {
                when (c) {
                    '"', '\'' -> inQuote = c
                    openChar -> depth++
                    closeChar -> {
                        depth--
                        if (depth == 0) return idx
                    }
                }
            }
        }
        return -1
    }

    private fun parseContainer(rawSlice: String): List<Map<String, Any?>> {
        val cleaned = sanitizeJsonSlice(rawSlice)
        val parsed = runCatching { LenientJsonParser(cleaned).parseValue() }.getOrNull() ?: return emptyList()
        return unwrapTransactionMaps(parsed)
    }

    @Suppress("UNCHECKED_CAST")
    private fun unwrapTransactionMaps(value: Any?): List<Map<String, Any?>> {
        return when (value) {
            is List<*> -> value.mapNotNull { it as? Map<String, Any?> }.filter { looksLikeTransactionMap(it) }
            is Map<*, *> -> {
                val map = value as Map<String, Any?>
                val nestedKey = listOf("transactions", "items", "entries", "proposals").firstOrNull { k ->
                    map.entries.any { it.key.equals(k, ignoreCase = true) && it.value is List<*> }
                }
                if (nestedKey != null) {
                    val list = map.entries.first { it.key.equals(nestedKey, ignoreCase = true) }.value as List<*>
                    list.mapNotNull { it as? Map<String, Any?> }.filter { looksLikeTransactionMap(it) }
                } else if (looksLikeTransactionMap(map)) {
                    listOf(map)
                } else {
                    emptyList()
                }
            }
            else -> emptyList()
        }
    }

    private fun looksLikeTransactionMap(map: Map<String, Any?>): Boolean {
        val lowerKeys = map.keys.map { it.lowercase(Locale.ROOT) }.toSet()
        val expected = setOf(
            "title", "description", "payee", "amount", "tutar", "value", "price", "miktar",
            "fromaccountid", "from_account_id", "fromaccount", "from",
            "toaccountid", "to_account_id", "toaccount", "to", "category"
        )
        return lowerKeys.any { it in expected }
    }

    private fun tryRepairTruncatedJson(truncated: String): List<Map<String, Any?>> {
        val base = sanitizeJsonSlice(truncated)
        if (base.length < 10) return emptyList()

        val candidates = mutableListOf<String>()
        candidates.add(closeOpenJson(base))

        val lastComma = base.lastIndexOf(',')
        if (lastComma > 5) {
            candidates.add(closeOpenJson(base.substring(0, lastComma)))
        }
        val lastNewline = base.lastIndexOf('\n')
        if (lastNewline > 5) {
            candidates.add(closeOpenJson(base.substring(0, lastNewline).trimEnd(',', ' ', '\r')))
        }

        for (candidate in candidates) {
            val parsed = parseContainer(candidate)
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    private fun closeOpenJson(raw: String): String {
        val sb = StringBuilder(raw.trimEnd())
        var inQuote: Char? = null
        var escaped = false
        val stack = ArrayDeque<Char>()

        for (c in sb) {
            if (inQuote != null) {
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == inQuote) {
                    inQuote = null
                }
            } else {
                when (c) {
                    '"', '\'' -> inQuote = c
                    '{' -> stack.addLast('}')
                    '[' -> stack.addLast(']')
                    '}', ']' -> if (stack.isNotEmpty() && stack.last() == c) stack.removeLast()
                }
            }
        }
        if (inQuote != null) {
            if (escaped) sb.append(' ')
            sb.append(inQuote)
        }
        var trimmed = sb.toString().trimEnd()
        while (trimmed.endsWith(",") || trimmed.endsWith(":")) {
            trimmed = trimmed.dropLast(1).trimEnd()
        }
        val out = StringBuilder(trimmed)
        while (stack.isNotEmpty()) {
            out.append(stack.removeLast())
        }
        return out.toString()
    }

    /**
     * Fallback parser for small models that emit key-value lines (YAML/Markdown/broken JSON):
     * e.g.:
     *   title: Ekmek
     *   amount: 500
     *   fromAccountId: acc_asset_cash_try
     *   toAccountId: acc_exp_groceries
     */
    private fun extractKeyValueFallback(text: String): List<Map<String, Any?>> {
        fun grab(vararg keys: String): String? {
            for (k in keys) {
                val pattern = Regex(
                    """["'*]*\b$k\b["'*]*\s*[:=]\s*(?:"([^"\r\n]+)"|'([^'\r\n]+)'|([^\r\n,}\]]+))""",
                    RegexOption.IGNORE_CASE
                )
                val m = pattern.find(text)
                val v = m?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.trim()
                if (!v.isNullOrBlank()) return v.trimEnd(',', ';', '}', '*')
            }
            return null
        }

        val amountStr = grab("amount", "tutar", "value", "price", "miktar")
        val fromId = grab("fromAccountId", "from_account_id", "fromAccount", "from", "sourceAccountId", "source", "kaynak")
        val toId = grab("toAccountId", "to_account_id", "toAccount", "to", "targetAccountId", "category", "hedef")
        val title = grab("title", "description", "payee", "merchant", "baslik", "aciklama")
        val currency = grab("currency", "currencyCode", "paraBirimi")
        val note = grab("note", "memo", "not")
        val reasoning = grab("reasoning", "reason", "explanation", "gerekce")

        val hits = listOf(amountStr, fromId, toId, title).count { !it.isNullOrBlank() }
        if (hits < 2) return emptyList()

        val map = linkedMapOf<String, Any?>()
        if (!title.isNullOrBlank()) map["title"] = title
        if (!amountStr.isNullOrBlank()) map["amount"] = amountStr
        if (!currency.isNullOrBlank()) map["currency"] = currency
        if (!fromId.isNullOrBlank()) map["fromAccountId"] = fromId
        if (!toId.isNullOrBlank()) map["toAccountId"] = toId
        if (!note.isNullOrBlank()) map["note"] = note
        if (!reasoning.isNullOrBlank()) map["reasoning"] = reasoning
        return listOf(map)
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() } ?: ""

    private fun parseAmount(value: Any?): Double {
        return when (value) {
            is Number -> value.toDouble()
            is String -> extractNumberFromText(value)
            else -> 0.0
        }
    }

    private fun extractNumberFromText(text: String): Double {
        val cleaned = text
            .replace("₺", " ")
            .replace("$", " ")
            .replace("€", " ")
            .replace("£", " ")
            .replace("türk lirası", " ", ignoreCase = true)
            .replace("lira", " ", ignoreCase = true)
            .replace("TL", " ", ignoreCase = true)
            .replace("TRY", " ", ignoreCase = true)
            .replace("USD", " ", ignoreCase = true)
            .replace("EUR", " ", ignoreCase = true)
            .trim()
        val match = Regex("""\d+(?:[.,]\d{3})*(?:[.,]\d{1,2})?|\d+(?:[.,]\d+)?""").find(cleaned)
            ?: return 0.0
        val numToken = match.value
        val normalized = if (numToken.contains(',') && numToken.contains('.')) {
            if (numToken.lastIndexOf(',') > numToken.lastIndexOf('.')) {
                numToken.replace(".", "").replace(',', '.')
            } else {
                numToken.replace(",", "")
            }
        } else if (numToken.contains(',')) {
            val parts = numToken.split(',')
            if (parts.size == 2 && parts[1].length == 3 && parts[0].length <= 3) {
                numToken.replace(",", "")
            } else {
                numToken.replace(',', '.')
            }
        } else if (numToken.contains('.')) {
            val parts = numToken.split('.')
            if (parts.size == 2 && parts[1].length == 3 && parts[0].length <= 3) {
                numToken.replace(".", "")
            } else {
                numToken
            }
        } else {
            numToken
        }
        return normalized.toDoubleOrNull() ?: 0.0
    }

    private fun detectCurrencyFromText(text: String): String {
        val lower = text.lowercase(Locale("tr", "TR"))
        return when {
            lower.contains("dolar") || lower.contains("usd") || lower.contains("$") -> "USD"
            lower.contains("euro") || lower.contains("eur") || lower.contains("€") -> "EUR"
            lower.contains("sterlin") || lower.contains("gbp") || lower.contains("£") -> "GBP"
            lower.contains("altın") || lower.contains("altin") || lower.contains("gram") || lower.contains("xau") -> "XAU"
            lower.contains("frank") || lower.contains("chf") -> "CHF"
            lower.contains("lira") || lower.contains("tl") || lower.contains("try") || lower.contains("₺") -> "TRY"
            else -> ""
        }
    }

    private fun resolveAccount(
        idCandidate: String,
        nameCandidate: String,
        usableAccounts: List<Account>
    ): Account? {
        val candidates = listOf(idCandidate, nameCandidate)
            .map { it.trim().trim('"', '\'') }
            .filter { it.isNotBlank() }

        for (cand in candidates) {
            usableAccounts.firstOrNull { it.id.equals(cand, ignoreCase = true) }?.let { return it }
        }
        for (cand in candidates) {
            val normCand = normalizeForMatch(cand)
            usableAccounts.firstOrNull { normalizeForMatch(it.name) == normCand }?.let { return it }
            usableAccounts.firstOrNull { normalizeForMatch(it.id) == normCand }?.let { return it }
        }
        for (cand in candidates) {
            val normCand = normalizeForMatch(cand)
            if (normCand.length >= 3) {
                usableAccounts.firstOrNull { acc ->
                    val normName = normalizeForMatch(acc.name)
                    normName.contains(normCand) || normCand.contains(normName)
                }?.let { return it }
            }
        }
        return null
    }

    private fun normalizeForMatch(text: String): String {
        return text
            .lowercase(Locale.ROOT)
            .replace('ı', 'i')
            .replace('İ', 'i')
            .replace('ş', 's')
            .replace('ğ', 'g')
            .replace('ü', 'u')
            .replace('ö', 'o')
            .replace('ç', 'c')
            .trim()
    }

    /**
     * Pure-Kotlin lenient recursive-descent JSON parser.
     * Supports standard JSON plus common small-LLM quirks (single quotes, unquoted keys,
     * trailing commas, raw newlines inside strings) and runs identically on Android and JVM tests.
     */
    private class LenientJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"', '\'' -> parseString(src[pos])
                else -> parseLiteral()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            val map = linkedMapOf<String, Any?>()
            pos++ // consume '{'
            while (pos < src.length) {
                skipWhitespace()
                if (pos >= src.length) break
                if (src[pos] == '}') {
                    pos++
                    break
                }
                if (src[pos] == ',') {
                    pos++
                    continue
                }
                val key = if (src[pos] == '"' || src[pos] == '\'') {
                    parseString(src[pos])
                } else {
                    parseBareToken(':', '}', ',')
                }
                skipWhitespace()
                if (pos < src.length && (src[pos] == ':' || src[pos] == '=')) {
                    pos++
                } else {
                    throw IllegalArgumentException("Expected ':' after key '$key'")
                }
                val value = parseValue()
                if (key.isNotBlank()) {
                    map[key] = value
                }
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == '}') {
                    pos++
                    break
                }
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            val list = mutableListOf<Any?>()
            pos++ // consume '['
            while (pos < src.length) {
                skipWhitespace()
                if (pos >= src.length) break
                if (src[pos] == ']') {
                    pos++
                    break
                }
                if (src[pos] == ',') {
                    pos++
                    continue
                }
                list.add(parseValue())
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == ']') {
                    pos++
                    break
                }
            }
            return list
        }

        private fun parseString(quote: Char): String {
            pos++ // consume opening quote
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '\\' && pos < src.length) {
                    val esc = src[pos++]
                    when (esc) {
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        '"', '\'', '\\', '/' -> sb.append(esc)
                        'u' -> {
                            if (pos + 4 <= src.length) {
                                val hex = src.substring(pos, pos + 4)
                                hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else if (c == quote) {
                    return sb.toString()
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun parseLiteral(): Any? {
            val token = parseBareToken(',', '}', ']')
            return when {
                token.equals("null", ignoreCase = true) -> null
                token.equals("true", ignoreCase = true) -> true
                token.equals("false", ignoreCase = true) -> false
                else -> token.toDoubleOrNull() ?: token
            }
        }

        private fun parseBareToken(vararg stopChars: Char): String {
            val start = pos
            while (pos < src.length && src[pos] !in stopChars && src[pos] != '\n' && src[pos] != '\r') {
                pos++
            }
            return src.substring(start, pos).trim()
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }
    }
}
