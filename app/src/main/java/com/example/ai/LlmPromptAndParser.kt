package com.example.ai

import com.example.model.Account
import com.example.model.AccountType
import com.example.model.PendingAiProposal
import com.example.model.SupportedCurrencies
import com.example.ui.i18n.AppLanguage
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

data class BuiltPromptContext(
    val prompt: String,
    val indexToAccount: Map<Int, Account>,
    val totalUsableAccounts: Int,
    val selectedAccountCount: Int,
    val estimatedPromptTokens: Int
)

object LlmPromptAndParser {

    /**
     * Builds a strictly token-budgeted prompt for on-device LLMs (even with 500+ imported
     * GnuCash accounts and 32-char hex GUIDs):
     * 1. Ranks all usable accounts against [memoText] using Turkish/English semantic keywords,
     *    hierarchical parent paths, and historical transaction frequency ([accountUsageCounts]).
     * 2. Selects a balanced Top-K subset sized dynamically for [maxModelTokens] (e.g., max 14
     *    accounts for ekv1280 models).
     * 3. Replaces verbose 32-char GnuCash GUIDs with 1-token numeric aliases (`1..K`),
     *    cutting context length by ~7x and eliminating native KV-cache overflow crashes.
     */
    fun buildPromptContext(
        memoText: String,
        accounts: List<Account>,
        language: AppLanguage,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        maxModelTokens: Int = 1280,
        accountUsageCounts: Map<String, Int> = emptyMap()
    ): BuiltPromptContext {
        val usableAccounts = accounts.filter { !it.isPlaceholder && !it.isHidden }
            .ifEmpty { accounts.filter { !it.isPlaceholder } }
        val accountById = accounts.associateBy { it.id }

        // Dynamic context budget: reserve at least ~55% of KV window for model overhead + JSON output
        val maxAccountsForModel = when {
            maxModelTokens <= 1536 -> 14
            maxModelTokens <= 2560 -> 20
            else -> 26
        }
        val maxPromptChars = when {
            maxModelTokens <= 1536 -> 1550
            maxModelTokens <= 2560 -> 2300
            else -> 3200
        }

        val selected = selectRelevantAccounts(
            usableAccounts = usableAccounts,
            accountById = accountById,
            memoText = memoText,
            maxAccounts = maxAccountsForModel,
            usageCounts = accountUsageCounts
        )

        val indexToAccount = linkedMapOf<Int, Account>()
        val chartLines = mutableListOf<String>()

        val safeMemo = memoText.trim().take(240)
        val langLine = if (language == AppLanguage.TURKISH) {
            "Lang:TR, Default:$defaultCurrency (TL/lira=TRY, dolar=USD, euro=EUR)."
        } else {
            "Lang:EN, Default:$defaultCurrency."
        }

        val headerTemplate = """
Turn the finance note into ONE raw JSON object (or JSON array if multiple). No markdown, no extra text.
$langLine
Use ONLY numeric account ids from list below. Expense: from=A/L, to=E. Income: from=I, to=A. Transfer: from=src, to=dst.
Accounts (id|name|type|cur):
""".trimIndent()

        val sampleFromIdx = selected.indexOfFirst { it.type == AccountType.ASSET || it.type == AccountType.LIABILITY }
            .let { if (it >= 0) it + 1 else 1 }
        val sampleToIdx = selected.indexOfFirst { it.type == AccountType.EXPENSE }
            .let { if (it >= 0) it + 1 else minOf(2, selected.size.coerceAtLeast(1)) }

        val footerTemplate = """

Schema: {"title":"<short title from note>","amount":<plain number, e.g. 50000>,"currency":"$defaultCurrency","from":$sampleFromIdx,"to":$sampleToIdx,"note":"<details>","reasoning":"<why>"}
Rules: Raw JSON only (no markdown, no \" escapes). No dots for thousands in amount. Title MUST describe the note.
Note: "$safeMemo"
JSON:
""".trimIndent()

        val reservedChars = headerTemplate.length + footerTemplate.length + 16
        var usedAccountChars = 0

        for (acc in selected) {
            val idx = indexToAccount.size + 1
            val shortLabel = buildShortAccountLabel(acc, accountById)
            val typeCode = when (acc.type) {
                AccountType.ASSET -> "A"
                AccountType.LIABILITY -> "L"
                AccountType.EXPENSE -> "E"
                AccountType.INCOME -> "I"
                AccountType.EQUITY -> "Q"
            }
            val line = "$idx|$shortLabel|$typeCode|${acc.currency}"
            if (reservedChars + usedAccountChars + line.length + 1 > maxPromptChars && indexToAccount.size >= 4) {
                break
            }
            indexToAccount[idx] = acc
            chartLines.add(line)
            usedAccountChars += line.length + 1
        }

        val prompt = buildString {
            append(headerTemplate)
            append('\n')
            append(chartLines.joinToString("\n"))
            append(footerTemplate)
        }

        // Conservative estimate (~3.2 chars/token for Turkish + symbols)
        val estimatedTokens = (prompt.length / 3.2).toInt() + 24

        return BuiltPromptContext(
            prompt = prompt,
            indexToAccount = indexToAccount,
            totalUsableAccounts = usableAccounts.size,
            selectedAccountCount = indexToAccount.size,
            estimatedPromptTokens = estimatedTokens
        )
    }

    /** Backwards-compatible helper used by tests & simple callers. */
    fun buildPrompt(
        memoText: String,
        accounts: List<Account>,
        language: AppLanguage,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): String = buildPromptContext(
        memoText = memoText,
        accounts = accounts,
        language = language,
        defaultCurrency = defaultCurrency
    ).prompt

    private fun buildShortAccountLabel(account: Account, accountById: Map<String, Account>): String {
        val cleanName = account.name.replace('|', ' ').replace('\n', ' ').trim()
        val parent = account.parentId?.let { accountById[it] }
        val combined = if (parent != null && !parent.name.equals(cleanName, ignoreCase = true) && cleanName.length <= 16) {
            val shortParent = parent.name.replace('|', ' ').trim().take(10)
            "$shortParent>$cleanName"
        } else {
            cleanName
        }
        return combined.take(26)
    }

    private enum class MemoIntent { EXPENSE, INCOME, TRANSFER }

    private fun detectMemoIntent(normalizedMemo: String): MemoIntent {
        val incomeHints = listOf(
            "maas", "gelir", "prim", "temettu", "kira geliri", "odeme aldim", "geldi", "yatti", "satis",
            "salary", "income", "bonus", "dividend", "received", "earned", "refund", "iade"
        )
        val transferHints = listOf(
            "transfer", "havale", "eft", "virman", "kart odeme", "kredi karti odeme", "ekstre",
            "dolar aldim", "euro aldim", "altin aldim", "doviz", "bozdurdum", "yatirdim", "cektim",
            "atm", "exchange", "bought usd", "bought eur", "paid card"
        )
        if (transferHints.any { normalizedMemo.contains(it) }) return MemoIntent.TRANSFER
        if (incomeHints.any { normalizedMemo.contains(it) }) return MemoIntent.INCOME
        return MemoIntent.EXPENSE
    }

    private fun selectRelevantAccounts(
        usableAccounts: List<Account>,
        accountById: Map<String, Account>,
        memoText: String,
        maxAccounts: Int,
        usageCounts: Map<String, Int>
    ): List<Account> {
        if (usableAccounts.size <= maxAccounts) return usableAccounts

        val normalizedMemo = normalizeForMatch(memoText)
        val memoTokens = normalizedMemo.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
        val intent = detectMemoIntent(normalizedMemo)
        val detectedCurr = detectCurrencyFromText(memoText)

        // Expand memo tokens with domain synonyms (Turkish & English)
        val expandedKeywords = mutableSetOf<String>()
        expandedKeywords.addAll(memoTokens)
        for ((triggers, targets) in DOMAIN_SYNONYMS) {
            if (triggers.any { t -> normalizedMemo.contains(t) }) {
                expandedKeywords.addAll(targets)
            }
        }

        val scored = usableAccounts.map { acc ->
            val parentName = acc.parentId?.let { accountById[it]?.name }.orEmpty()
            val normName = normalizeForMatch(acc.name)
            val normPath = normalizeForMatch("$parentName ${acc.name} ${acc.description}")
            val accTokens = normPath.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }

            var score = 0.0

            // 1. Direct exact / substring matches from user's spoken words
            for (token in memoTokens) {
                if (token.length >= 3) {
                    if (normName == token) score += 45.0
                    else if (normName.contains(token)) score += 30.0
                    else if (normPath.contains(token)) score += 18.0
                    else if (accTokens.any { it.startsWith(token.take(4)) && token.length >= 4 }) score += 12.0
                }
            }

            // 2. Semantic synonym match (e.g. "ekmek" -> "gida", "market", "firin", "mutfak")
            for (kw in expandedKeywords) {
                if (kw.length >= 3) {
                    if (normName.contains(kw)) score += 22.0
                    else if (normPath.contains(kw)) score += 12.0
                }
            }

            // 3. Currency match boost
            if (detectedCurr.isNotBlank() && acc.currency.equals(detectedCurr, ignoreCase = true)) {
                score += 6.0
            }

            // 4. Historical frequency boost (log-scaled so heavily used accounts bubble up)
            val usage = usageCounts[acc.id] ?: 0
            if (usage > 0) {
                score += kotlin.math.ln(usage.toDouble() + 1.0) * 5.0
            }

            // 5. Intent alignment
            when (intent) {
                MemoIntent.EXPENSE -> {
                    if (acc.type == AccountType.EXPENSE) score += 4.0
                    if (acc.type == AccountType.ASSET || acc.type == AccountType.LIABILITY) score += 2.0
                }
                MemoIntent.INCOME -> {
                    if (acc.type == AccountType.INCOME) score += 8.0
                    if (acc.type == AccountType.ASSET) score += 4.0
                }
                MemoIntent.TRANSFER -> {
                    if (acc.type == AccountType.ASSET || acc.type == AccountType.LIABILITY) score += 6.0
                }
            }

            acc to score
        }.sortedByDescending { it.second }

        val chosen = LinkedHashSet<Account>(maxAccounts)

        fun pickByTypes(types: Set<AccountType>, count: Int) {
            var added = 0
            for ((acc, _) in scored) {
                if (added >= count || chosen.size >= maxAccounts) break
                if (acc.type in types && chosen.add(acc)) {
                    added++
                }
            }
        }

        // Guarantee balanced coverage of BOTH sides of the double-entry journal
        when (intent) {
            MemoIntent.EXPENSE -> {
                pickByTypes(setOf(AccountType.ASSET), minOf(3, maxAccounts / 4))
                pickByTypes(setOf(AccountType.LIABILITY), minOf(2, maxAccounts / 6).coerceAtLeast(1))
                pickByTypes(setOf(AccountType.EXPENSE), maxAccounts - chosen.size - 1)
                pickByTypes(setOf(AccountType.INCOME), 1)
            }
            MemoIntent.INCOME -> {
                pickByTypes(setOf(AccountType.INCOME), minOf(5, maxAccounts / 3))
                pickByTypes(setOf(AccountType.ASSET), minOf(5, maxAccounts / 3))
                pickByTypes(setOf(AccountType.EXPENSE, AccountType.LIABILITY), maxAccounts - chosen.size)
            }
            MemoIntent.TRANSFER -> {
                pickByTypes(setOf(AccountType.ASSET), maxAccounts / 2)
                pickByTypes(setOf(AccountType.LIABILITY), minOf(4, maxAccounts / 4))
                pickByTypes(setOf(AccountType.EXPENSE, AccountType.INCOME), maxAccounts - chosen.size)
            }
        }

        // Fill any leftover slots with top-scored remaining accounts
        for ((acc, _) in scored) {
            if (chosen.size >= maxAccounts) break
            chosen.add(acc)
        }

        return chosen.toList()
    }

    fun parseProposals(
        rawLlmOutput: String,
        sourceMemoId: String,
        sourceText: String,
        accounts: List<Account>,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        indexToAccount: Map<Int, Account> = emptyMap()
    ): List<PendingAiProposal> {
        val usableAccounts = accounts.filter { !it.isPlaceholder }
        if (usableAccounts.isEmpty()) return emptyList()
        if (rawLlmOutput.isBlank()) return emptyList()

        val cleaned = preprocessRawOutput(rawLlmOutput)
        val maps = extractJsonMaps(cleaned)
            .ifEmpty { extractKeyValueFallback(cleaned) }

        if (maps.isEmpty()) return emptyList()

        val defaultFrom = indexToAccount.values.firstOrNull { it.type == AccountType.ASSET }
            ?: usableAccounts.firstOrNull { it.type == AccountType.ASSET }
            ?: usableAccounts.first()
        val defaultTo = indexToAccount.values.firstOrNull { it.type == AccountType.EXPENSE }
            ?: usableAccounts.firstOrNull { it.type == AccountType.EXPENSE }
            ?: usableAccounts.firstOrNull { it.id != defaultFrom.id }
            ?: defaultFrom

        return maps.map { rawMap ->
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

            val fromIdCand = str("from", "fromAccountId", "from_account_id", "sourceAccountId", "creditAccountId", "fromId", "kaynakHesap")
            val fromNameCand = str("fromAccount", "from_account", "source", "credit", "kaynak")
            val resolvedFrom = resolveAccount(fromIdCand, fromNameCand, usableAccounts, indexToAccount) ?: defaultFrom

            val toIdCand = str("to", "toAccountId", "to_account_id", "targetAccountId", "destinationAccountId", "debitAccountId", "toId", "hedefHesap")
            val toNameCand = str("toAccount", "to_account", "destination", "category", "debit", "hedef")
            var resolvedTo = resolveAccount(toIdCand, toNameCand, usableAccounts, indexToAccount) ?: defaultTo

            if (resolvedTo.id == resolvedFrom.id && usableAccounts.size > 1) {
                resolvedTo = indexToAccount.values.firstOrNull {
                    it.id != resolvedFrom.id && it.type == AccountType.EXPENSE
                } ?: usableAccounts.firstOrNull {
                    it.id != resolvedFrom.id && it.type == AccountType.EXPENSE
                } ?: usableAccounts.first { it.id != resolvedFrom.id }
            }

            val rawTitle = str("title", "description", "payee", "merchant", "baslik", "aciklama").trim()
            val title = sanitizeProposalTitle(rawTitle, sourceText)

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

    private val ESCAPED_JSON_KEY_REGEX = Regex("""\\"[a-zA-Z_][a-zA-Z0-9_]*\\"\s*:""")
    private val TURKISH_THOUSANDS_REGEX = Regex("""^[1-9]\d{0,2}(?:\.\d{3})+$""")

    internal fun unescapeEscapedJsonText(input: String): String {
        var text = input.trim()
        // Case 1: Entire response is wrapped as a JSON string literal ("...")
        if (text.length >= 2 && text.startsWith("\"") && text.endsWith("\"") &&
            (text.contains("\\\"") || text.contains("\\n"))
        ) {
            val unwrapped = runCatching { LenientJsonParser(text).parseValue() as? String }.getOrNull()
            if (!unwrapped.isNullOrBlank()) {
                text = unwrapped.trim()
            }
        }

        // Case 2: Model emitted literal backslash-escaped quotes/newlines (common in Qwen2.5 .task MediaPipe builds)
        // Example: ```json\n{\n  \"title\": \"Market\",\n  \"amount\": 50.000\n}\n```
        if (ESCAPED_JSON_KEY_REGEX.containsMatchIn(text)) {
            val sb = StringBuilder(text.length)
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '\\' && i + 1 < text.length) {
                    when (val next = text[i + 1]) {
                        'n' -> { sb.append('\n'); i += 2; continue }
                        'r' -> { sb.append('\r'); i += 2; continue }
                        't' -> { sb.append('\t'); i += 2; continue }
                        '"' -> { sb.append('"'); i += 2; continue }
                        '\\' -> { sb.append('\\'); i += 2; continue }
                        else -> { sb.append(c); sb.append(next); i += 2; continue }
                    }
                }
                sb.append(c)
                i++
            }
            text = sb.toString()
        } else if (text.contains("\\n") && !text.contains('\n')) {
            // Even without escaped quotes, some tokenizers emit literal \n instead of real line breaks
            text = text.replace("\\r\\n", "\n").replace("\\n", "\n").replace("\\t", "\t")
        }
        return text
    }

    private fun sanitizeProposalTitle(rawTitle: String, sourceText: String): String {
        val normSource = normalizeForMatch(sourceText)
        val normTitle = normalizeForMatch(rawTitle)
        val looksLikePlaceholder = rawTitle.isBlank() ||
            rawTitle.startsWith("<") ||
            normTitle in setOf("short title from note", "title", "baslik", "islem", "transaction", "expense") ||
            // Guard against small models echoing an example word like "Market" when it's not in the user's note
            (normTitle == "market" && !normSource.contains("market") && !normSource.contains("bakkal") && !normSource.contains("migros"))

        if (!looksLikePlaceholder) return rawTitle.take(60)

        val cleaned = sourceText
            .replace(Regex("""\b\d{1,3}(?:[.,]\d{3})*(?:[.,]\d{1,2})?\b|\b\d+(?:[.,]\d+)?\b"""), " ")
            .replace(Regex("""[₺$€£]"""), " ")
            .split(Regex("""\s+"""))
            .map { it.trim(',', '.', ';', ':', '-', '!', '?') }
            .filter { tok ->
                val n = normalizeForMatch(tok)
                n.isNotBlank() && n !in TITLE_STOP_WORDS
            }
            .take(5)
            .joinToString(" ")
            .trim()

        return if (cleaned.isNotBlank()) {
            cleaned.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale("tr", "TR")) else ch.toString()
            }.take(60)
        } else {
            sourceText.trim().take(40)
        }
    }

    private val TITLE_STOP_WORDS = setOf(
        "tl", "try", "lira", "liralik", "kurus", "usd", "dolar", "eur", "euro", "gbp", "sterlin",
        "nakit", "kart", "kartla", "karttan", "kredi", "kartiyla", "banka", "bankadan", "cuzdan",
        "ile", "icin", "aldim", "odedim", "harcadim", "verdim", "yaptim", "bugun", "dun",
        "paid", "spent", "bought", "with", "cash", "card", "for", "from"
    )

    private fun preprocessRawOutput(raw: String): String {
        var text = unescapeEscapedJsonText(raw).trim()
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
        // Run unescape once more in case fences hid escaped content
        if (ESCAPED_JSON_KEY_REGEX.containsMatchIn(text)) {
            text = unescapeEscapedJsonText(text).trim()
        }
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
        val fromId = grab("from", "fromAccountId", "from_account_id", "fromAccount", "sourceAccountId", "source", "kaynak")
        val toId = grab("to", "toAccountId", "to_account_id", "toAccount", "targetAccountId", "category", "hedef")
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
        if (!fromId.isNullOrBlank()) map["from"] = fromId
        if (!toId.isNullOrBlank()) map["to"] = toId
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
        usableAccounts: List<Account>,
        indexToAccount: Map<Int, Account>
    ): Account? {
        val candidates = listOf(idCandidate, nameCandidate)
            .map { it.trim().trim('"', '\'') }
            .filter { it.isNotBlank() }

        // 1. Resolve short numeric alias first (e.g., "1", "1.0", "#1", "A1")
        if (indexToAccount.isNotEmpty()) {
            for (cand in candidates) {
                val pureNum = cand.removePrefix("#").removePrefix("A").removePrefix("a")
                    .substringBefore('.').substringBefore('|').trim().toIntOrNull()
                if (pureNum != null) {
                    indexToAccount[pureNum]?.let { return it }
                }
            }
        }

        // 2. Exact ID match
        for (cand in candidates) {
            usableAccounts.firstOrNull { it.id.equals(cand, ignoreCase = true) }?.let { return it }
        }

        // 3. Normalized exact name/id match (handles Turkish diacritics and "Parent>Child" labels)
        for (cand in candidates) {
            val cleanedCand = cand.substringAfterLast('>').trim()
            val normCand = normalizeForMatch(cleanedCand)
            usableAccounts.firstOrNull { normalizeForMatch(it.name) == normCand }?.let { return it }
            usableAccounts.firstOrNull { normalizeForMatch(it.id) == normCand }?.let { return it }
        }

        // 4. Substring containment match
        for (cand in candidates) {
            val cleanedCand = cand.substringAfterLast('>').trim()
            val normCand = normalizeForMatch(cleanedCand)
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

    // Compact Turkish + English financial domain synonym clusters for smart context selection
    private val DOMAIN_SYNONYMS: List<Pair<List<String>, List<String>>> = listOf(
        listOf("ekmek", "firin", "simit", "pogaca", "sut", "yumurta", "peynir", "et", "tavuk", "meyve", "sebze", "manav", "bakkal", "migros", "bim", "a101", "sok", "carrefour", "market", "mutfak", "bread", "grocery", "groceries", "supermarket") to
            listOf("market", "gida", "mutfak", "yiyecek", "bakkal", "firin", "grocer", "food", "supermarket"),
        listOf("kahve", "yemek", "restoran", "lokanta", "kafe", "cafe", "doner", "kebap", "pizza", "burger", "starbucks", "yemeksepeti", "getir", "coffee", "lunch", "dinner", "restaurant", "dining") to
            listOf("restoran", "yemek", "kafe", "disari", "dining", "restaurant", "cafe", "food"),
        listOf("benzin", "mazot", "motorin", "yakit", "lpg", "otobus", "metro", "tramvay", "taksi", "uber", "marti", "istanbulkart", "otopark", "kopru", "hgs", "ucak", "bilet", "fuel", "gas", "taxi", "transport") to
            listOf("ulasim", "yakit", "arac", "benzin", "taksi", "transport", "fuel", "auto", "car", "travel"),
        listOf("elektrik", "su", "dogalgaz", "internet", "telefon", "turkcell", "vodafone", "turk telekom", "fatura", "aidat", "utility", "bill", "electric", "water", "gas") to
            listOf("fatura", "elektrik", "dogalgaz", "internet", "telefon", "aidat", "utilit", "bill"),
        listOf("kira", "ev", "konut", "emlak", "rent", "housing", "mortgage") to
            listOf("kira", "konut", "ev", "rent", "hous"),
        listOf("eczane", "ilac", "doktor", "hastane", "dis", "muayene", "saglik", "pharmacy", "doctor", "hospital", "health") to
            listOf("saglik", "eczane", "hastane", "health", "medical", "pharmacy"),
        listOf("kiyafet", "ayakkabi", "giyim", "pantolon", "tisort", "magaza", "zara", "lcw", "trendyol", "hepsiburada", "amazon", "clothes", "shoes", "shopping", "yuzuk", "gumus", "taki", "mucevher", "kolye", "bileklik", "saat", "aksesuar", "hediye", "ring", "jewelry", "gift") to
            listOf("giyim", "alisveris", "kisisel", "hediye", "aksesuar", "taki", "cloth", "shop", "gift", "personal"),
        listOf("maas", "ucret", "prim", "ikramiye", "gelir", "serbest", "danismanlik", "salary", "payroll", "income", "freelance") to
            listOf("maas", "gelir", "salary", "income"),
        listOf("kredi kart", "kartla", "visa", "mastercard", "troy", "taksit", "card", "credit") to
            listOf("kredi kart", "kart", "credit", "card", "visa"),
        listOf("nakit", "elden", "cuzdan", "bozuk", "cash", "wallet") to
            listOf("nakit", "cuzdan", "kasa", "cash", "wallet"),
        listOf("banka", "vadesiz", "hesap", "havale", "eft", "iban", "bank", "checking") to
            listOf("banka", "vadesiz", "hesap", "bank", "check")
    )

    /**
     * Pure-Kotlin lenient recursive-descent JSON parser.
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
                // Handle Turkish/European thousands separator in bare JSON numbers (e.g. 50.000 or 1.250.000 -> 50000.0)
                // Does NOT alter decimals like 125.5, 125.50, or 0.125 (leading 0)
                TURKISH_THOUSANDS_REGEX.matches(token) -> token.replace(".", "").toDoubleOrNull() ?: token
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
