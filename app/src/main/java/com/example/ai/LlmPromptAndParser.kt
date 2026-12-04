package com.example.ai

import com.example.data.local.MerchantRuleEntity
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.PendingAiProposal
import com.example.model.SupportedCurrencies
import com.example.ui.i18n.AppLanguage
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

data class HistoricalLedgerExample(
    val title: String,
    val fromAccountId: String,
    val toAccountId: String,
    val currencyCode: String
)

data class BuiltPromptContext(
    val prompt: String,
    val indexToAccount: Map<Int, Account>,
    val totalUsableAccounts: Int,
    val selectedAccountCount: Int,
    val estimatedPromptTokens: Int,
    val matchedHistoryCount: Int = 0
)

object LlmPromptAndParser {

    private val GENERIC_ROOT_NAMES = setOf(
        "root", "root account", "kok", "kok hesap", "gnucash", "template root"
    )

    /**
     * Builds a tree-aware, strictly token-budgeted prompt for on-device LLMs even on large
     * 140–500+ account GnuCash ledgers:
     * 1. Indexes EVERY account with its FULL ancestor hierarchy path (e.g. `Giderler > Kişisel > Takı`)
     *    and uses Turkish stem matching + 25+ financial synonym clusters + the user's OWN historical
     *    transactions & learned merchant memory to surface the exact right branches and sibling leaves.
     * 2. Formats selected accounts as a compact **grouped hierarchical tree** (sharing parent paths
     *    across siblings to save ~45% tokens), letting 28–85 accounts fit cleanly with full hierarchy.
     * 3. Injects up to 3 matching historical examples from the user's own ledger as micro-few-shot
     *    guidance and frames accounting purely as money flow (`from` -> `to`).
     */
    fun buildPromptContext(
        memoText: String,
        accounts: List<Account>,
        language: AppLanguage,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        maxModelTokens: Int = 1280,
        accountUsageCounts: Map<String, Int> = emptyMap(),
        historicalExamples: List<HistoricalLedgerExample> = emptyList(),
        merchantRules: List<MerchantRuleEntity> = emptyList()
    ): BuiltPromptContext {
        val usableAccounts = accounts.filter { !it.isPlaceholder && !it.isHidden }
            .ifEmpty { accounts.filter { !it.isPlaceholder } }
        val accountById = accounts.associateBy { it.id }

        // Full ancestor folder path per account (e.g., "Giderler > Kişisel > Giyim")
        val ancestorPathById = usableAccounts.associate { acc ->
            acc.id to buildAncestorFolderPath(acc, accountById)
        }

        // Dynamic context budget: utilize ~55-60% of KV window safely, leaving >= 450 tokens for JSON output
        val maxAccountsForModel = when {
            maxModelTokens <= 1536 -> 30
            maxModelTokens <= 2560 -> 50
            else -> 80
        }
        val maxPromptChars = when {
            maxModelTokens <= 1536 -> 2250
            maxModelTokens <= 2560 -> 3800
            else -> 5800
        }

        val matchingExamples = findMatchingHistoricalExamples(
            memoText = memoText,
            historicalExamples = historicalExamples,
            merchantRules = merchantRules,
            maxExamples = 4
        )

        val selected = selectRelevantAccountsTreeAware(
            usableAccounts = usableAccounts,
            ancestorPathById = ancestorPathById,
            memoText = memoText,
            maxAccounts = maxAccountsForModel,
            usageCounts = accountUsageCounts,
            matchingExamples = matchingExamples
        )

        val safeMemo = memoText.trim().take(240)
        val langLine = if (language == AppLanguage.TURKISH) {
            "Lang:TR, Default:$defaultCurrency (TL/lira=TRY, dolar=USD, euro=EUR, altin=XAU)."
        } else {
            "Lang:EN, Default:$defaultCurrency."
        }

        val headerTemplate = """
Convert the finance note into ONE raw JSON object (or JSON array if multiple items). No markdown, no extra text.
$langLine
Money always flows FROM one account TO another (Expense: from=Asset/Liability -> to=Expense; Income: from=Income -> to=Asset; Transfer/Card Payment: from=Source -> to=Target).
Use ONLY numeric account ids from the Chart of Accounts tree below:
""".trimIndent()

        // Order accounts by type section & parent folder path so the LLM sees the real tree hierarchy
        val typeOrder = mapOf(
            AccountType.ASSET to 0,
            AccountType.LIABILITY to 1,
            AccountType.EXPENSE to 2,
            AccountType.INCOME to 3,
            AccountType.EQUITY to 4
        )
        val orderedForTree = selected.sortedWith(
            compareBy<Account> { typeOrder[it.type] ?: 9 }
                .thenBy { ancestorPathById[it.id].orEmpty() }
                .thenBy { it.name }
        )

        val indexToAccount = linkedMapOf<Int, Account>()
        val idToIndex = hashMapOf<String, Int>()

        // Reserve space for header, footer, and optional user history hints
        val sampleFromIdx = orderedForTree.indexOfFirst { it.type == AccountType.ASSET || it.type == AccountType.LIABILITY }
            .let { if (it >= 0) it + 1 else 1 }
        val sampleToIdx = orderedForTree.indexOfFirst { it.type == AccountType.EXPENSE }
            .let { if (it >= 0) it + 1 else minOf(2, orderedForTree.size.coerceAtLeast(1)) }

        val footerTemplate = """

Schema: {"title":"<short title from note>","amount":<plain number, e.g. 50000>,"currency":"$defaultCurrency","from":$sampleFromIdx,"to":$sampleToIdx,"note":"<details>","reasoning":"<why these accounts>"}
Rules: Raw JSON only (no markdown, no \" escapes). No dots for thousands in amount. Pick the most specific leaf account from the tree. Title MUST describe the note.
Note: "$safeMemo"
JSON:
""".trimIndent()

        val reservedHistoryChars = if (matchingExamples.isNotEmpty()) 210 else 0
        val reservedChars = headerTemplate.length + footerTemplate.length + reservedHistoryChars + 24

        // Build grouped tree lines:
        // [EXPENSE]
        // Giderler > Kişisel: 5:Giyim(TRY), 6:Takı(TRY)
        val treeBuilder = StringBuilder()
        var currentSection: AccountType? = null
        var currentFolder: String? = null
        var lineHasItem = false

        for (acc in orderedForTree) {
            val nextIdx = indexToAccount.size + 1
            val folderPath = ancestorPathById[acc.id].orEmpty().take(34)
            val cleanName = acc.name.replace('|', ' ').replace('\n', ' ').trim().take(24)
            val itemText = "$nextIdx:$cleanName(${acc.currency})"

            val sectionHeaderNeeded = acc.type != currentSection
            val folderHeaderNeeded = sectionHeaderNeeded || folderPath != currentFolder

            val addition = buildString {
                if (sectionHeaderNeeded) {
                    if (treeBuilder.isNotEmpty()) append('\n')
                    append(sectionLabelForType(acc.type, language))
                }
                if (folderHeaderNeeded) {
                    append('\n')
                    if (folderPath.isNotBlank()) {
                        append(folderPath)
                        append(": ")
                    }
                    append(itemText)
                } else {
                    append(", ")
                    append(itemText)
                }
            }

            if (reservedChars + treeBuilder.length + addition.length > maxPromptChars && indexToAccount.size >= 6) {
                break
            }

            treeBuilder.append(addition)
            indexToAccount[nextIdx] = acc
            idToIndex[acc.id] = nextIdx
            currentSection = acc.type
            currentFolder = folderPath
            lineHasItem = true
        }
        @Suppress("UNUSED_VALUE")
        lineHasItem = lineHasItem

        // Build compact micro-few-shot hints from the user's OWN ledger when both accounts are in context
        val historySnippets = matchingExamples.mapNotNull { ex ->
            val fIdx = idToIndex[ex.fromAccountId] ?: return@mapNotNull null
            val tIdx = idToIndex[ex.toAccountId] ?: return@mapNotNull null
            val shortTitle = ex.title.replace('"', '\'').replace('\n', ' ').trim().take(24)
            if (shortTitle.isBlank()) null else "\"$shortTitle\"->from:$fIdx,to:$tIdx"
        }.distinct().take(3)

        val prompt = buildString {
            append(headerTemplate)
            append('\n')
            append(treeBuilder)
            if (historySnippets.isNotEmpty()) {
                append("\nPast ledger matches: ")
                append(historySnippets.joinToString("; "))
            }
            append(footerTemplate)
        }

        // Conservative estimate (~3.2 chars/token for Turkish + symbols)
        val estimatedTokens = (prompt.length / 3.2).toInt() + 24

        return BuiltPromptContext(
            prompt = prompt,
            indexToAccount = indexToAccount,
            totalUsableAccounts = usableAccounts.size,
            selectedAccountCount = indexToAccount.size,
            estimatedPromptTokens = estimatedTokens,
            matchedHistoryCount = historySnippets.size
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

    private fun sectionLabelForType(type: AccountType, language: AppLanguage): String {
        return if (language == AppLanguage.TURKISH) {
            when (type) {
                AccountType.ASSET -> "[VARLIK / KAYNAK]"
                AccountType.LIABILITY -> "[BORÇ / KREDİ KARTI]"
                AccountType.EXPENSE -> "[GİDER / HARCAMA]"
                AccountType.INCOME -> "[GELİR]"
                AccountType.EQUITY -> "[ÖZKAYNAK]"
            }
        } else {
            when (type) {
                AccountType.ASSET -> "[ASSET / SOURCE]"
                AccountType.LIABILITY -> "[LIABILITY / CARD]"
                AccountType.EXPENSE -> "[EXPENSE]"
                AccountType.INCOME -> "[INCOME]"
                AccountType.EQUITY -> "[EQUITY]"
            }
        }
    }

    /**
     * Walks up parentId links to produce the full human-readable folder hierarchy above [account],
     * omitting generic GnuCash root placeholders like "Root Account".
     */
    internal fun buildAncestorFolderPath(
        account: Account,
        accountById: Map<String, Account>
    ): String {
        val parts = mutableListOf<String>()
        val visited = hashSetOf(account.id)
        var currParentId = account.parentId
        var depth = 0
        while (currParentId != null && depth < 6 && visited.add(currParentId)) {
            val parent = accountById[currParentId] ?: break
            val clean = parent.name.replace('|', ' ').replace('\n', ' ').trim()
            if (clean.isNotBlank() && normalizeForMatch(clean) !in GENERIC_ROOT_NAMES) {
                parts.add(clean.take(16))
            }
            currParentId = parent.parentId
            depth++
        }
        return parts.asReversed().joinToString(" > ")
    }

    private fun findMatchingHistoricalExamples(
        memoText: String,
        historicalExamples: List<HistoricalLedgerExample>,
        merchantRules: List<MerchantRuleEntity>,
        maxExamples: Int
    ): List<HistoricalLedgerExample> {
        val memoStems = extractSearchStems(memoText)
        if (memoStems.isEmpty()) return emptyList()

        val scored = mutableListOf<Pair<HistoricalLedgerExample, Int>>()

        // 1. Learned merchant rules (highest trust)
        for (rule in merchantRules) {
            val ruleStems = extractSearchStems("${rule.normalizedKeyword} ${rule.displayTitle}")
            val overlap = countStemOverlap(memoStems, ruleStems)
            if (overlap > 0) {
                scored.add(
                    HistoricalLedgerExample(
                        title = rule.displayTitle,
                        fromAccountId = rule.fromAccountId,
                        toAccountId = rule.toAccountId,
                        currencyCode = rule.currencyCode
                    ) to (overlap * 40 + rule.hitCount.coerceAtMost(10) * 3)
                )
            }
        }

        // 2. Historical ledger transactions imported from GnuCash / previously recorded
        for (ex in historicalExamples) {
            val exStems = extractSearchStems(ex.title)
            val overlap = countStemOverlap(memoStems, exStems)
            if (overlap > 0) {
                scored.add(ex to (overlap * 25))
            }
        }

        return scored
            .sortedByDescending { it.second }
            .distinctBy { "${it.first.fromAccountId}|${it.first.toAccountId}" }
            .take(maxExamples)
            .map { it.first }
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

    private fun selectRelevantAccountsTreeAware(
        usableAccounts: List<Account>,
        ancestorPathById: Map<String, String>,
        memoText: String,
        maxAccounts: Int,
        usageCounts: Map<String, Int>,
        matchingExamples: List<HistoricalLedgerExample>
    ): List<Account> {
        if (usableAccounts.size <= maxAccounts) return usableAccounts

        val normalizedMemo = normalizeForMatch(memoText)
        val memoTokens = extractSearchStems(memoText)
        val intent = detectMemoIntent(normalizedMemo)
        val detectedCurr = detectCurrencyFromText(memoText)

        // Expand memo tokens with domain synonyms (Turkish & English)
        val expandedKeywords = mutableSetOf<String>()
        expandedKeywords.addAll(memoTokens)
        for ((triggers, targets) in DOMAIN_SYNONYMS) {
            if (triggers.any { t -> normalizedMemo.contains(t) || memoTokens.any { stemMatch(it, t) } }) {
                expandedKeywords.addAll(targets)
            }
        }

        // Accounts directly backed by user's own historical transactions / learned memory
        val historyAccountBoost = mutableMapOf<String, Double>()
        matchingExamples.forEachIndexed { idx, ex ->
            val weight = 75.0 - idx * 12.0
            historyAccountBoost[ex.toAccountId] = (historyAccountBoost[ex.toAccountId] ?: 0.0) + weight
            historyAccountBoost[ex.fromAccountId] = (historyAccountBoost[ex.fromAccountId] ?: 0.0) + (weight * 0.75)
        }

        // Pass 1: Direct semantic + full-ancestor-tree + historical scoring
        val baseScores = HashMap<String, Double>(usableAccounts.size)
        for (acc in usableAccounts) {
            val fullFolder = ancestorPathById[acc.id].orEmpty()
            val normName = normalizeForMatch(acc.name)
            val normFullPath = normalizeForMatch("$fullFolder ${acc.name} ${acc.description}")
            val accTokens = extractSearchStems(normFullPath)

            var score = historyAccountBoost[acc.id] ?: 0.0

            // 1. Direct & Turkish-stem matches on leaf name AND full hierarchy path
            for (token in memoTokens) {
                if (token.length >= 3) {
                    when {
                        normName == token -> score += 52.0
                        normName.contains(token) -> score += 36.0
                        normFullPath.contains(token) -> score += 26.0
                        accTokens.any { stemMatch(it, token) } -> score += 20.0
                    }
                }
            }

            // 2. Semantic synonym match across leaf name AND full hierarchy path
            for (kw in expandedKeywords) {
                if (kw.length >= 3) {
                    when {
                        normName.contains(kw) -> score += 24.0
                        normFullPath.contains(kw) -> score += 16.0
                        accTokens.any { stemMatch(it, kw) } -> score += 11.0
                    }
                }
            }

            // 3. Currency match boost
            if (detectedCurr.isNotBlank() && acc.currency.equals(detectedCurr, ignoreCase = true)) {
                score += 6.0
            }

            // 4. Historical frequency boost (mild log-scale so routine accounts don't drown semantic matches)
            val usage = usageCounts[acc.id] ?: 0
            if (usage > 0) {
                score += kotlin.math.ln(usage.toDouble() + 1.0) * 3.0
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

            baseScores[acc.id] = score
        }

        // Pass 2: Sibling Branch Boost — when a folder has a strong match, lift sibling leaves
        // in that same folder so the LLM sees the full relevant subtree and picks the exact leaf!
        val folderTopScore = mutableMapOf<String, Double>()
        for (acc in usableAccounts) {
            val pid = acc.parentId ?: continue
            val sc = baseScores[acc.id] ?: 0.0
            if (sc > (folderTopScore[pid] ?: 0.0)) {
                folderTopScore[pid] = sc
            }
        }
        val scored = usableAccounts.map { acc ->
            var finalScore = baseScores[acc.id] ?: 0.0
            val siblingPeak = acc.parentId?.let { folderTopScore[it] } ?: 0.0
            if (siblingPeak >= 24.0 && finalScore < siblingPeak) {
                finalScore += (siblingPeak * 0.35).coerceAtMost(18.0)
            }
            acc to finalScore
        }.sortedByDescending { it.second }

        val chosen = LinkedHashSet<Account>(maxAccounts)

        // First guarantee any accounts directly referenced by matching historical examples
        val accountById = usableAccounts.associateBy { it.id }
        for (ex in matchingExamples) {
            if (chosen.size >= maxAccounts) break
            accountById[ex.fromAccountId]?.let { chosen.add(it) }
            if (chosen.size < maxAccounts) {
                accountById[ex.toAccountId]?.let { chosen.add(it) }
            }
        }

        fun pickByTypes(types: Set<AccountType>, count: Int) {
            var added = 0
            for ((acc, _) in scored) {
                if (added >= count || chosen.size >= maxAccounts) break
                if (acc.type in types && chosen.add(acc)) {
                    added++
                }
            }
        }

        // Guarantee balanced coverage of BOTH sides of the flow (Source -> Destination)
        when (intent) {
            MemoIntent.EXPENSE -> {
                pickByTypes(setOf(AccountType.ASSET), minOf(5, maxAccounts / 4))
                pickByTypes(setOf(AccountType.LIABILITY), minOf(4, maxAccounts / 5).coerceAtLeast(1))
                pickByTypes(setOf(AccountType.EXPENSE), maxAccounts - chosen.size - 1)
                pickByTypes(setOf(AccountType.INCOME), 1)
            }
            MemoIntent.INCOME -> {
                pickByTypes(setOf(AccountType.INCOME), minOf(8, maxAccounts / 3))
                pickByTypes(setOf(AccountType.ASSET), minOf(8, maxAccounts / 3))
                pickByTypes(setOf(AccountType.EXPENSE, AccountType.LIABILITY), maxAccounts - chosen.size)
            }
            MemoIntent.TRANSFER -> {
                pickByTypes(setOf(AccountType.ASSET), maxAccounts / 2)
                pickByTypes(setOf(AccountType.LIABILITY), minOf(6, maxAccounts / 4))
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

    private fun extractSearchStems(text: String): List<String> {
        return normalizeForMatch(text)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in STEM_STOP_WORDS }
            .distinct()
    }

    private fun stemMatch(a: String, b: String): Boolean {
        if (a == b) return true
        val minLen = minOf(a.length, b.length)
        if (minLen < 4) return false
        val rootA = turkishRoot(a)
        val rootB = turkishRoot(b)
        if (rootA == rootB) return true
        val prefixLen = minOf(5, minOf(rootA.length, rootB.length))
        return prefixLen >= 4 && (rootA.startsWith(rootB.take(prefixLen)) || rootB.startsWith(rootA.take(prefixLen)))
    }

    private fun turkishRoot(token: String): String {
        var s = token
        val suffixes = listOf(
            "lerden", "lardan", "lerine", "larina", "inden", "indan", "unden", "undan",
            "iyle", "iyla", "uyle", "uyla", "leri", "lari", "ler", "lar",
            "den", "dan", "ten", "tan", "nin", "nin", "nun", "nun", "yle", "yla", "ile", "lik", "luk"
        )
        for (suf in suffixes) {
            if (s.length > suf.length + 3 && s.endsWith(suf)) {
                s = s.dropLast(suf.length)
                break
            }
        }
        // Reverse common Turkish consonant softening at stem boundary (yuzug -> yuzuk, ekmeg -> ekmek)
        return when {
            s.length >= 4 && s.endsWith('g') -> s.dropLast(1) + 'k'
            s.length >= 4 && s.endsWith('b') -> s.dropLast(1) + 'p'
            s.length >= 4 && s.endsWith('d') -> s.dropLast(1) + 't'
            else -> s
        }
    }

    private fun countStemOverlap(stemsA: List<String>, stemsB: List<String>): Int {
        var count = 0
        for (a in stemsA) {
            if (stemsB.any { b -> stemMatch(a, b) }) count++
        }
        return count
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
        if (text.length >= 2 && text.startsWith("\"") && text.endsWith("\"") &&
            (text.contains("\\\"") || text.contains("\\n"))
        ) {
            val unwrapped = runCatching { LenientJsonParser(text).parseValue() as? String }.getOrNull()
            if (!unwrapped.isNullOrBlank()) {
                text = unwrapped.trim()
            }
        }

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

    private val STEM_STOP_WORDS = setOf(
        "tl", "try", "lira", "kurus", "usd", "eur", "gbp", "ile", "icin", "bir", "ve", "bu", "su",
        "aldim", "odedim", "harcadim", "verdim", "yaptim", "bugun", "dun", "tane", "adet",
        "paid", "spent", "bought", "with", "for", "from", "the", "and"
    )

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

        // 1. Resolve short numeric alias first (e.g., "1", "1.0", "#1", "1:Cüzdan")
        if (indexToAccount.isNotEmpty()) {
            for (cand in candidates) {
                val pureNum = cand.removePrefix("#").removePrefix("A").removePrefix("a")
                    .substringBefore('.').substringBefore(':').substringBefore('|').trim().toIntOrNull()
                if (pureNum != null) {
                    indexToAccount[pureNum]?.let { return it }
                }
            }
        }

        // 2. Exact ID match
        for (cand in candidates) {
            usableAccounts.firstOrNull { it.id.equals(cand, ignoreCase = true) }?.let { return it }
        }

        // 3. Normalized exact name/id match
        for (cand in candidates) {
            val cleanedCand = cand.substringAfterLast('>').substringAfterLast(':').substringBefore('(').trim()
            val normCand = normalizeForMatch(cleanedCand)
            usableAccounts.firstOrNull { normalizeForMatch(it.name) == normCand }?.let { return it }
            usableAccounts.firstOrNull { normalizeForMatch(it.id) == normCand }?.let { return it }
        }

        // 4. Substring containment match
        for (cand in candidates) {
            val cleanedCand = cand.substringAfterLast('>').substringAfterLast(':').substringBefore('(').trim()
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

    // Rich Turkish + English financial domain synonym clusters for tree-aware account retrieval
    private val DOMAIN_SYNONYMS: List<Pair<List<String>, List<String>>> = listOf(
        listOf("ekmek", "firin", "simit", "pogaca", "sut", "yumurta", "peynir", "et", "tavuk", "meyve", "sebze", "manav", "bakkal", "migros", "bim", "a101", "sok", "carrefour", "market", "mutfak", "bread", "grocery", "groceries", "supermarket") to
            listOf("market", "gida", "mutfak", "yiyecek", "bakkal", "firin", "grocer", "food", "supermarket"),
        listOf("kahve", "yemek", "restoran", "lokanta", "kafe", "cafe", "doner", "kebap", "pizza", "burger", "starbucks", "yemeksepeti", "getir", "coffee", "lunch", "dinner", "restaurant", "dining") to
            listOf("restoran", "yemek", "kafe", "disari", "dining", "restaurant", "cafe", "food"),
        listOf("benzin", "mazot", "motorin", "yakit", "lpg", "otobus", "metro", "tramvay", "taksi", "uber", "marti", "istanbulkart", "otopark", "kopru", "hgs", "ucak", "bilet", "servis", "tamir", "lastik", "muayene", "kasko", "fuel", "gas", "taxi", "transport", "car") to
            listOf("ulasim", "yakit", "arac", "otomobil", "benzin", "taksi", "transport", "fuel", "auto", "car", "travel"),
        listOf("elektrik", "su", "dogalgaz", "internet", "telefon", "turkcell", "vodafone", "turk telekom", "fatura", "aidat", "utility", "bill", "electric", "water", "gas") to
            listOf("fatura", "elektrik", "dogalgaz", "internet", "telefon", "aidat", "utilit", "bill"),
        listOf("kira", "ev", "konut", "emlak", "mobilya", "esya", "dekorasyon", "tadilat", "boya", "rent", "housing", "mortgage", "furniture") to
            listOf("kira", "konut", "ev", "mobilya", "esya", "rent", "hous", "home"),
        listOf("eczane", "ilac", "doktor", "hastane", "dis", "muayene", "saglik", "gozluk", "lens", "vitamin", "pharmacy", "doctor", "hospital", "health") to
            listOf("saglik", "eczane", "hastane", "tedavi", "health", "medical", "pharmacy"),
        listOf("kiyafet", "ayakkabi", "giyim", "pantolon", "tisort", "gomlek", "mont", "ceket", "elbise", "magaza", "zara", "lcw", "trendyol", "hepsiburada", "amazon", "clothes", "shoes", "shopping") to
            listOf("giyim", "alisveris", "kisisel", "kiyafet", "cloth", "shop", "apparel"),
        listOf("yuzuk", "gumus", "taki", "mucevher", "kolye", "bileklik", "kupe", "saat", "aksesuar", "hediye", "cicek", "parfum", "kozmetik", "berber", "kuafor", "ring", "silver", "jewelry", "watch", "gift", "personal") to
            listOf("taki", "aksesuar", "kisisel", "hediye", "alisveris", "giyim", "bakim", "kuyum", "gumus", "altin", "jewelry", "gift", "personal", "shop"),
        listOf("telefon", "bilgisayar", "laptop", "tablet", "kulaklik", "elektronik", "teknoloji", "sarj", "kablosu", "apple", "samsung", "mediamarkt", "teknosa", "electronics", "tech") to
            listOf("elektronik", "teknoloji", "cihaz", "bilgisayar", "alisveris", "tech", "electron"),
        listOf("kitap", "kurs", "egitim", "okul", "universite", "kirtasiye", "udemy", "defter", "book", "education", "school", "course") to
            listOf("egitim", "kitap", "okul", "kurs", "kirtasiye", "education", "book"),
        listOf("netflix", "spotify", "youtube", "icloud", "abonelik", "uyelik", "oyun", "sinema", "tiyatro", "konser", "eglence", "tatil", "otel", "subscription", "entertainment", "hotel", "movie") to
            listOf("abonelik", "eglence", "hobi", "tatil", "seyahat", "dijital", "subscription", "entertain", "travel", "hobby"),
        listOf("vergi", "mtv", "harci", "noter", "sigorta", "sgk", "devlet", "belediye", "ceza", "tax", "insurance", "fine") to
            listOf("vergi", "sigorta", "resmi", "harclar", "tax", "insurance"),
        listOf("altin", "gram", "ceyrek", "dolar", "euro", "hisse", "borsa", "fon", "kripto", "yatirim", "birikim", "mevduat", "gold", "stock", "invest", "saving") to
            listOf("yatirim", "birikim", "altin", "doviz", "hisse", "fon", "invest", "saving", "gold"),
        listOf("kedi", "kopek", "mama", "veteriner", "pet", "evcil") to
            listOf("evcil", "hayvan", "pet", "veteriner"),
        listOf("cocuk", "bebek", "bez", "oyuncak", "kres", "aile", "child", "baby", "family") to
            listOf("cocuk", "aile", "bebek", "family", "child"),
        listOf("spor", "salon", "fitness", "gym", "havuz", "bisiklet", "kamp") to
            listOf("spor", "hobi", "saglik", "sport", "fitness", "hobby"),
        listOf("maas", "ucret", "prim", "ikramiye", "gelir", "serbest", "danismanlik", "temettu", "faiz", "salary", "payroll", "income", "freelance") to
            listOf("maas", "gelir", "salary", "income"),
        listOf("kredi kart", "kartla", "visa", "mastercard", "troy", "taksit", "ekstre", "card", "credit") to
            listOf("kredi kart", "kart", "credit", "card", "visa", "master", "bonus", "maximum", "axess", "world"),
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
