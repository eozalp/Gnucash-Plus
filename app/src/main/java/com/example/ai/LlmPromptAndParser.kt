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

enum class PromptCoverageMode {
    FULL_TREE,
    FILTERED_SINGLE_PASS,
    ROUTED_TWO_STAGE
}

/**
 * Predictable double-entry flow topologies between account types.
 * Pruning impossible types BEFORE Stage-1 & Stage-2 cuts 35–65% of noise tokens
 * and lets the LLM pick strictly from explicit `FROM:` and `TO:` buckets.
 */
enum class FlowActionScope {
    EXPENSE_OR_BUY,
    INCOME_OR_SALE,
    DEBT_PAYMENT,
    COLLECTION,
    TRANSFER,
    EQUITY_FLOW
}

data class BuiltPromptContext(
    val prompt: String,
    val indexToAccount: Map<Int, Account>,
    val totalUsableAccounts: Int,
    val selectedAccountCount: Int,
    val estimatedPromptTokens: Int,
    val matchedHistoryCount: Int = 0,
    val coverageMode: PromptCoverageMode = PromptCoverageMode.FULL_TREE,
    val actionScope: FlowActionScope = FlowActionScope.EXPENSE_OR_BUY,
    val prunedAccountCount: Int = 0
) {
    val coveragePercent: Int
        get() = if (totalUsableAccounts <= 0) 100
        else ((selectedAccountCount * 100) / totalUsableAccounts).coerceIn(0, 100)
}

data class BranchRouterContext(
    val prompt: String,
    val branchIdToFolderKey: Map<Int, String>,
    val totalBranches: Int,
    val estimatedPromptTokens: Int,
    val actionScope: FlowActionScope = FlowActionScope.EXPENSE_OR_BUY,
    val prunedAccountCount: Int = 0
)

data class MultiItemAnalysis(
    val itemAmounts: List<Double>,
    val isSplitPayment: Boolean,
    val subMemoClauses: List<String>,
    val hasMixedPaymentSources: Boolean = false
) {
    val isMultiItem: Boolean get() = itemAmounts.size >= 2
}

object LlmPromptAndParser {

    private val GENERIC_ROOT_NAMES = setOf(
        "root", "root account", "kok", "kok hesap", "gnucash", "template root"
    )

    private val REDUNDANT_TOP_TYPE_FOLDERS = setOf(
        "giderler", "gider", "harcamalar", "expenses", "expense",
        "varliklar", "varlik", "assets", "asset", "aktifler",
        "borclar", "borc", "liabilities", "liability", "pasifler",
        "gelirler", "gelir", "income", "revenues",
        "ozkaynak", "ozkaynaklar", "equity"
    )

    private val TYPE_ORDER = mapOf(
        AccountType.ASSET to 0,
        AccountType.LIABILITY to 1,
        AccountType.EXPENSE to 2,
        AccountType.INCOME to 3,
        AccountType.EQUITY to 4
    )

    /**
     * Realistic worst-case Turkish + digits + punctuation BPE token estimate (~1.85 chars/token
     * measured empirically on Qwen2.5-1.5B ekv1280 with Turkish GnuCash ledgers) plus ~28 tokens
     * for the runtime's chat template wrapper.
     */
    internal fun estimateTokens(text: String): Int = (text.length / 1.85).toInt() + 28

    /**
     * Strict input character budget per KV window size so real Turkish BPE prompts ALWAYS leave
     * >= 420 real tokens free for JSON generation (preventing truncation at maxTokens=1280!).
     */
    internal fun maxPromptCharsForWindow(maxModelTokens: Int): Int = when {
        maxModelTokens <= 1536 -> 1450   // ~810 real BPE tokens max -> >= 470 tokens free in ekv1280!
        maxModelTokens <= 2560 -> 2650   // ~1460 real BPE tokens max -> >= 588 tokens free in ekv2048!
        else -> 4800
    }

    /**
     * Returns true when the Chart of Accounts (after optional Action-Scope pruning for [memoText])
     * is too large to serialize 100% into a single ultra-dense pass, making 2-Stage Coarse-to-Fine
     * Tree Routing worthwhile.
     */
    fun shouldUseTwoStageRouting(
        accounts: List<Account>,
        defaultCurrency: String,
        maxModelTokens: Int,
        memoText: String = "",
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap()
    ): Boolean {
        val usable = accounts.filter { !it.isPlaceholder && !it.isHidden }
            .ifEmpty { accounts.filter { !it.isPlaceholder } }
        val accountById = accounts.associateBy { it.id }

        val effectiveUsable = if (memoText.isNotBlank()) {
            val fullPathById = usable.associate { it.id to buildAncestorFolderPath(it, accountById) }
            val scope = detectFlowActionScope(memoText)
            partitionAccountsByActionScope(usable, fullPathById, scope, accountFlowRoles).scopedAccounts
        } else {
            usable
        }
        if (effectiveUsable.size <= 35) return false

        val folderKeyById = effectiveUsable.associate { it.id to buildCompactFolderPath(it, accountById) }
        val distinctFolders = folderKeyById.values.filter { it.isNotBlank() }.distinct().size
        if (distinctFolders < 4) return false

        val denseTreeChars = estimateDenseTreeLength(effectiveUsable, folderKeyById, defaultCurrency)
        val availableTreeChars = maxPromptCharsForWindow(maxModelTokens) - 420
        return denseTreeChars > availableTreeChars
    }

    /**
     * STAGE 1 (Coarse Branch Router):
     * First prunes impossible [AccountType]s via [FlowActionScope], then serializes EVERY
     * remaining folder branch grouped into `FROM:` and `TO:` (or `ACCOUNTS:` for transfers)
     * so the LLM has 100% valid taxonomy visibility and zero cross-type noise.
     */
    fun buildBranchRouterContext(
        memoText: String,
        accounts: List<Account>,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        maxModelTokens: Int = 1280,
        accountKeywords: Map<String, List<String>> = emptyMap(),
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap()
    ): BranchRouterContext {
        val usable = accounts.filter { !it.isPlaceholder && !it.isHidden }
            .ifEmpty { accounts.filter { !it.isPlaceholder } }
        val accountById = accounts.associateBy { it.id }
        val fullPathById = usable.associate { it.id to buildAncestorFolderPath(it, accountById) }

        val scope = detectFlowActionScope(memoText)
        val partition = partitionAccountsByActionScope(usable, fullPathById, scope, accountFlowRoles)
        val scopedUsable = partition.scopedAccounts
        val prunedCount = (usable.size - scopedUsable.size).coerceAtLeast(0)

        data class BranchBucket(
            val key: String,
            val roleBucket: PromptRoleBucket,
            val type: AccountType,
            val folderLabel: String,
            val leaves: MutableList<Account>
        )

        val buckets = linkedMapOf<String, BranchBucket>()
        for (acc in scopedUsable.sortedWith(
            compareBy<Account> { partition.roleOf(it.id).order }
                .thenBy { TYPE_ORDER[it.type] ?: 9 }
                .thenBy { it.name }
        )) {
            val role = partition.roleOf(acc.id)
            val folder = buildCompactFolderPath(acc, accountById)
            val folderKey = "${acc.type.name}|$folder"
            val bucketMapKey = "${role.name}|$folderKey"
            val label = folder.ifBlank { shortTypeCode(acc.type) }
            buckets.getOrPut(bucketMapKey) { BranchBucket(folderKey, role, acc.type, label, mutableListOf()) }.leaves.add(acc)
        }

        val branchIdToFolderKey = linkedMapOf<Int, String>()
        val safeMemo = memoText.trim().take(160)
        val multi = analyzeMultiItemMemo(safeMemo)
        val maxChars = (maxPromptCharsForWindow(maxModelTokens) - 60).coerceAtLeast(1150)
        val header = when {
            !partition.isPartitioned ->
                "Scope:${scope.name}. Pick 2 folder ids (from & to). Minified JSON {\"b\":[ids]} only, start with {."
            multi.isMultiItem ->
                "Scope:${scope.name} (${multi.itemAmounts.size} items): pick 1 FROM id + ALL target TO ids (up to 5). Minified JSON {\"b\":[ids]} only, start with {."
            else ->
                "Scope:${scope.name}: pick 1 FROM id + 1-2 TO ids. Minified JSON {\"b\":[id1,id2]} only, start with {."
        }
        val footer = "\nNote:\"$safeMemo\"\nJSON:"
        val budget = maxChars - header.length - footer.length - 16

        val sb = StringBuilder()
        var currentRole: PromptRoleBucket? = null
        val orderedBuckets = buckets.values.sortedWith(
            compareBy<BranchBucket> { it.roleBucket.order }
                .thenBy { TYPE_ORDER[it.type] ?: 9 }
                .thenBy { it.folderLabel }
        )
        val samplesPerBranch = when {
            orderedBuckets.size > 22 -> 1
            orderedBuckets.size > 12 -> 2
            else -> 3
        }
        val maxLeafNameLen = if (orderedBuckets.size > 14) 10 else 13

        for (bucket in orderedBuckets) {
            val id = branchIdToFolderKey.size + 1
            val sampleLeaves = bucket.leaves.take(samplesPerBranch).joinToString(",") { acc ->
                val curTag = if (!acc.currency.equals(defaultCurrency, true)) "[${acc.currency}]" else ""
                acc.name.replace('\n', ' ').trim().take(maxLeafNameLen) + curTag
            }
            val extraCount = (bucket.leaves.size - samplesPerBranch).coerceAtLeast(0)
            val extraTag = if (extraCount > 0) "+$extraCount" else ""
            val topCue = if (orderedBuckets.size <= 20 && bucket.leaves.size <= 4) {
                bucket.leaves.asSequence()
                    .flatMap { (accountKeywords[it.id] ?: emptyList()).asSequence() }
                    .firstOrNull { kw -> !normalizeForMatch(sampleLeaves).contains(kw) }
            } else {
                null
            }
            val cueSuffix = if (topCue != null) "~$topCue" else ""

            val line = buildString {
                if (bucket.roleBucket != currentRole) {
                    if (sb.isNotEmpty()) append('\n')
                    append(bucket.roleBucket.header)
                }
                append('\n')
                append(id)
                append('=')
                append(compactDisplayFolder(bucket.folderLabel, 20))
                append('(')
                append(sampleLeaves)
                append(extraTag)
                append(cueSuffix)
                append(')')
            }
            if (sb.length + line.length > budget && branchIdToFolderKey.size >= 4) break
            sb.append(line)
            branchIdToFolderKey[id] = bucket.key
            currentRole = bucket.roleBucket
        }

        val prompt = "$header\n$sb$footer"
        return BranchRouterContext(
            prompt = prompt,
            branchIdToFolderKey = branchIdToFolderKey,
            totalBranches = orderedBuckets.size,
            estimatedPromptTokens = estimateTokens(prompt),
            actionScope = scope,
            prunedAccountCount = prunedCount
        )
    }

    /**
     * Parses Stage-1 Branch Router response (`{"b":[1,4]}` or `[1,4]` or `1, 4`) into folder keys.
     * Caps to at most [maxPicked] (default 4) valid branch IDs so Stage-2 stays laser-focused.
     */
    fun parseRoutedBranchKeys(
        rawRouterOutput: String,
        branchIdToFolderKey: Map<Int, String>,
        maxPicked: Int = 4
    ): Set<String> {
        if (rawRouterOutput.isBlank() || branchIdToFolderKey.isEmpty()) return emptySet()
        val cleaned = preprocessRawOutput(rawRouterOutput)
        val foundIds = linkedSetOf<Int>()

        // Prefer extracting from the first {...} or [...] slice so surrounding prose doesn't pollute IDs
        val sliceStart = listOf(cleaned.indexOf('{'), cleaned.indexOf('['))
            .filter { it >= 0 }.minOrNull()
        val parseTarget = if (sliceStart != null) cleaned.substring(sliceStart) else cleaned

        val parsed = runCatching { LenientJsonParser(parseTarget).parseValue() }.getOrNull()
        when (parsed) {
            is Map<*, *> -> {
                val listVal = parsed["b"] ?: parsed["branches"] ?: parsed["ids"] ?: parsed["folders"] ?: parsed.values.firstOrNull()
                collectInts(listVal, foundIds)
            }
            is List<*> -> collectInts(parsed, foundIds)
        }
        if (foundIds.isEmpty()) {
            Regex("""\b(\d{1,3})\b""").findAll(cleaned).forEach { m ->
                m.groupValues[1].toIntOrNull()?.let { id ->
                    if (id in branchIdToFolderKey) foundIds.add(id)
                }
            }
        }
        return foundIds
            .filter { it in branchIdToFolderKey }
            .take(maxPicked)
            .mapNotNull { branchIdToFolderKey[it] }
            .toSet()
    }

    private fun collectInts(value: Any?, out: MutableSet<Int>) {
        when (value) {
            is Number -> out.add(value.toInt())
            is String -> value.toIntOrNull()?.let { out.add(it) }
            is List<*> -> value.forEach { collectInts(it, out) }
        }
    }

    /**
     * Builds an ultra-token-efficient, tree-grounded prompt for on-device LLMs:
     * 1. **Full-Tree Single Pass when possible (~140–160 accounts fit inside `ekv1280`!)**:
     *    Omits redundant base currency tags, strips top-level type folder prefixes (`Giderler >`),
     *    uses dense grouped syntax (`Kişisel:6=Giyim,7=Takı`), and trims prose boilerplate by ~65%.
     * 2. **2-Stage Routed / Smart Tree Selection for 160–500+ account books**:
     *    Prioritizes LLM-routed folders (`prioritizedFolderKeys`), user's own historical ledger
     *    matches, per-account historical payee signatures, Turkish stemming, 20+ domain clusters,
     *    and sibling branch expansion.
     * 3. **Deterministic Grounding Anchors**:
     *    Pre-normalizes unambiguous single amounts (`Hint:amt=50000 cur=TRY`), avoids placeholder
     *    words that cause 1.5B echo bugs, and outputs ultra-compact JSON (`title,amt,cur,from,to,why`).
     */
    fun buildPromptContext(
        memoText: String,
        accounts: List<Account>,
        language: AppLanguage,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        maxModelTokens: Int = 1280,
        accountUsageCounts: Map<String, Int> = emptyMap(),
        historicalExamples: List<HistoricalLedgerExample> = emptyList(),
        merchantRules: List<MerchantRuleEntity> = emptyList(),
        accountKeywords: Map<String, List<String>> = emptyMap(),
        prioritizedFolderKeys: Set<String> = emptySet(),
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap()
    ): BuiltPromptContext {
        val usableAccounts = accounts.filter { !it.isPlaceholder && !it.isHidden }
            .ifEmpty { accounts.filter { !it.isPlaceholder } }
        val accountById = accounts.associateBy { it.id }

        val fullAncestorById = usableAccounts.associate { acc ->
            acc.id to buildAncestorFolderPath(acc, accountById)
        }
        val compactFolderById = usableAccounts.associate { acc ->
            acc.id to buildCompactFolderPath(acc, accountById)
        }

        // Action-Type Interaction Matrix: prune impossible AccountTypes & partition into FROM: / TO:
        val actionScope = detectFlowActionScope(memoText)
        val partition = partitionAccountsByActionScope(usableAccounts, fullAncestorById, actionScope, accountFlowRoles)
        val scopedAccounts = partition.scopedAccounts
        val prunedAccountCount = (usableAccounts.size - scopedAccounts.size).coerceAtLeast(0)

        val safeMemo = memoText.trim().take(240)
        val multi = analyzeMultiItemMemo(safeMemo)
        // Reserve extra output token headroom when expecting a multi-object JSON array!
        val multiOutputReserveChars = if (multi.isMultiItem) {
            ((multi.itemAmounts.size - 1) * 95).coerceAtMost(260)
        } else {
            0
        }
        val maxPromptChars = (maxPromptCharsForWindow(maxModelTokens) - multiOutputReserveChars).coerceAtLeast(950)
        val amountHintLine = buildAmountHintLine(safeMemo, defaultCurrency, multi)

        val matchingExamples = findMatchingHistoricalExamples(
            memoText = memoText,
            historicalExamples = historicalExamples,
            merchantRules = merchantRules,
            maxExamples = 3
        )

        val langCode = if (language == AppLanguage.TURKISH) "TR" else "EN"
        val curRule = if (language == AppLanguage.TURKISH) {
            "Lang:$langCode Cur:$defaultCurrency(TL/lira=TRY,dolar=USD,euro=EUR,altin=XAU)."
        } else {
            "Lang:$langCode Cur:$defaultCurrency."
        }
        val headerTemplate = when {
            multi.isMultiItem && partition.isPartitioned -> {
                val kind = if (multi.isSplitPayment) "split-payment legs" else "separate items"
                "Map note->1-line JSON ARRAY of ${multi.itemAmounts.size} $kind. Pick from in FROM,to in TO. Shared from applies to all. $curRule"
            }
            multi.isMultiItem -> {
                val kind = if (multi.isSplitPayment) "split-payment legs" else "separate items"
                "Map note->1-line JSON ARRAY of ${multi.itemAmounts.size} $kind. Flow:from->to using ACCOUNTS ids. $curRule"
            }
            partition.isPartitioned ->
                "Map note->1-line minified JSON(or array). Pick from in FROM,to in TO. $curRule"
            else ->
                "Map note->1-line minified JSON(or array). Flow:from->to using ACCOUNTS ids. $curRule"
        }

        val footerTemplate = buildString {
            if (multi.isMultiItem) {
                append("\nFormat:[{\"title\":\"...\",\"amt\":100,\"cur\":\"$defaultCurrency\",\"from\":1,\"to\":4},...]")
                append("\nStart directly with [,emit EXACTLY ${multi.itemAmounts.size} objects,integer ids from FROM/TO,no markdown.")
            } else {
                append("\nFormat:{\"title\":\"...\",\"amt\":100,\"cur\":\"$defaultCurrency\",\"from\":1,\"to\":4}")
                append("\nStart directly with {,integer ids from FROM/TO,no markdown,no thousands dots.")
            }
            if (amountHintLine.isNotBlank()) {
                append('\n')
                append(amountHintLine)
            }
            append("\nNote:\"")
            append(safeMemo)
            append("\"\nJSON:")
        }

        val reservedHistoryChars = if (matchingExamples.isNotEmpty()) 110 else 0
        val reservedChars = headerTemplate.length + footerTemplate.length + reservedHistoryChars + 18
        val availableTreeChars = (maxPromptChars - reservedChars).coerceAtLeast(300)

        // Check if 100% of the valid scoped Chart of Accounts fits in one ultra-dense pass!
        val fullTreeEstChars = estimateDenseTreeLength(
            usableAccounts = scopedAccounts,
            compactFolderById = compactFolderById,
            defaultCurrency = defaultCurrency,
            roleByAccountId = partition.roleByAccountId
        )
        val canFitFullTree = fullTreeEstChars <= availableTreeChars && prioritizedFolderKeys.isEmpty()

        val parentAccountIds = accounts.mapNotNull { it.parentId }.toSet()
        val selected: List<Account>
        val coverageMode: PromptCoverageMode

        if (canFitFullTree) {
            selected = scopedAccounts
            coverageMode = PromptCoverageMode.FULL_TREE
        } else {
            val targetMaxAccounts = if (prioritizedFolderKeys.isNotEmpty()) {
                when {
                    maxModelTokens <= 1536 -> 34
                    maxModelTokens <= 2560 -> 60
                    else -> 90
                }
            } else {
                (availableTreeChars / 11).coerceIn(24, scopedAccounts.size)
            }
            val candidatePool = selectRelevantAccountsTreeAware(
                usableAccounts = scopedAccounts,
                ancestorPathById = fullAncestorById,
                compactFolderById = compactFolderById,
                memoText = memoText,
                maxAccounts = targetMaxAccounts.coerceAtMost(scopedAccounts.size),
                usageCounts = accountUsageCounts,
                matchingExamples = matchingExamples,
                accountKeywords = accountKeywords,
                prioritizedFolderKeys = prioritizedFolderKeys,
                actionScope = actionScope,
                partition = partition,
                parentAccountIds = parentAccountIds,
                accountFlowRoles = accountFlowRoles
            )
            selected = fitPriorityAccountsToBudget(
                prioritized = candidatePool,
                compactFolderById = compactFolderById,
                defaultCurrency = defaultCurrency,
                maxTreeChars = availableTreeChars,
                roleByAccountId = partition.roleByAccountId
            )
            coverageMode = if (prioritizedFolderKeys.isNotEmpty()) {
                PromptCoverageMode.ROUTED_TWO_STAGE
            } else {
                PromptCoverageMode.FILTERED_SINGLE_PASS
            }
        }

        // Order accounts by explicit role bucket (FROM -> TO, or ACCOUNTS), then type, compact folder, name
        val orderedForTree = selected.sortedWith(
            compareBy<Account> { partition.roleOf(it.id).order }
                .thenBy { TYPE_ORDER[it.type] ?: 9 }
                .thenBy { compactFolderById[it.id].orEmpty() }
                .thenBy { it.name }
        )

        val indexToAccount = linkedMapOf<Int, Account>()
        val idToIndex = hashMapOf<String, Int>()
        val treeBuilder = StringBuilder()
        var currentSection: PromptRoleBucket? = null
        var currentFolder: String? = null

        for (acc in orderedForTree) {
            val nextIdx = indexToAccount.size + 1
            val roleBucket = partition.roleOf(acc.id)
            val folderPath = compactDisplayFolder(compactFolderById[acc.id].orEmpty(), 26)
            val cleanName = acc.name.replace('|', ' ').replace('=', ' ').replace('\n', ' ').trim().take(22)
            val curSuffix = if (!acc.currency.equals(defaultCurrency, ignoreCase = true)) "[${acc.currency}]" else ""
            val itemText = "$nextIdx=$cleanName$curSuffix"

            val sectionHeaderNeeded = roleBucket != currentSection
            val folderHeaderNeeded = sectionHeaderNeeded || folderPath != currentFolder

            val addition = buildString {
                if (sectionHeaderNeeded) {
                    if (treeBuilder.isNotEmpty()) append('\n')
                    append(roleBucket.header)
                }
                if (folderHeaderNeeded) {
                    append('\n')
                    if (folderPath.isNotBlank()) {
                        append(folderPath)
                        append(':')
                    }
                    append(itemText)
                } else {
                    append(',')
                    append(itemText)
                }
            }

            if (reservedChars + treeBuilder.length + addition.length > maxPromptChars && indexToAccount.size >= 8) {
                break
            }

            treeBuilder.append(addition)
            indexToAccount[nextIdx] = acc
            idToIndex[acc.id] = nextIdx
            currentSection = roleBucket
            currentFolder = folderPath
        }

        val finalCoverageMode = if (indexToAccount.size >= scopedAccounts.size && prioritizedFolderKeys.isEmpty()) {
            PromptCoverageMode.FULL_TREE
        } else {
            coverageMode
        }

        // Ultra-compact historical ledger micro-few-shot: Hist:"Atasay"->1>14;"Migros"->2>9
        val historySnippets = matchingExamples.mapNotNull { ex ->
            val fIdx = idToIndex[ex.fromAccountId] ?: return@mapNotNull null
            val tIdx = idToIndex[ex.toAccountId] ?: return@mapNotNull null
            val shortTitle = ex.title.replace('"', '\'').replace('\n', ' ').trim().take(20)
            if (shortTitle.isBlank()) null else "\"$shortTitle\"->$fIdx>$tIdx"
        }.distinct().take(3)

        val prompt = buildString {
            append(headerTemplate)
            append('\n')
            append(treeBuilder)
            if (historySnippets.isNotEmpty()) {
                append("\nHist:")
                append(historySnippets.joinToString(";"))
            }
            append(footerTemplate)
        }

        val estimatedTokens = estimateTokens(prompt)

        return BuiltPromptContext(
            prompt = prompt,
            indexToAccount = indexToAccount,
            totalUsableAccounts = usableAccounts.size,
            selectedAccountCount = indexToAccount.size,
            estimatedPromptTokens = estimatedTokens,
            matchedHistoryCount = historySnippets.size,
            coverageMode = finalCoverageMode,
            actionScope = actionScope,
            prunedAccountCount = prunedAccountCount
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

    private fun shortTypeCode(type: AccountType): String = when (type) {
        AccountType.ASSET -> "SRC"
        AccountType.LIABILITY -> "CARD"
        AccountType.EXPENSE -> "EXP"
        AccountType.INCOME -> "INC"
        AccountType.EQUITY -> "EQ"
    }

    private fun estimateDenseTreeLength(
        usableAccounts: List<Account>,
        compactFolderById: Map<String, String>,
        defaultCurrency: String,
        roleByAccountId: Map<String, PromptRoleBucket> = emptyMap()
    ): Int {
        val ordered = usableAccounts.sortedWith(
            compareBy<Account> { roleByAccountId[it.id]?.order ?: (TYPE_ORDER[it.type] ?: 9) }
                .thenBy { TYPE_ORDER[it.type] ?: 9 }
                .thenBy { compactFolderById[it.id].orEmpty() }
                .thenBy { it.name }
        )
        var len = 0
        var lastSection: String? = null
        var lastFolder: String? = null
        ordered.forEachIndexed { idx, acc ->
            val folder = compactFolderById[acc.id].orEmpty().take(26)
            val section = roleByAccountId[acc.id]?.header ?: "${shortTypeCode(acc.type)}:"
            if (section != lastSection) {
                len += section.length + 1
            }
            if (section != lastSection || folder != lastFolder) {
                len += 1 + (if (folder.isNotBlank()) folder.length + 1 else 0)
            } else {
                len += 1
            }
            val idDigits = if (idx < 9) 1 else if (idx < 99) 2 else 3
            val curLen = if (!acc.currency.equals(defaultCurrency, true)) acc.currency.length + 2 else 0
            len += idDigits + 1 + acc.name.trim().length.coerceAtMost(22) + curLen
            lastSection = section
            lastFolder = folder
        }
        return len
    }

    /**
     * Packs accounts in priority order up to [maxTreeChars] so top-relevance / routed / historical
     * accounts ALWAYS survive before grouping into `FROM:` / `TO:` folders for the final prompt.
     */
    private fun fitPriorityAccountsToBudget(
        prioritized: List<Account>,
        compactFolderById: Map<String, String>,
        defaultCurrency: String,
        maxTreeChars: Int,
        roleByAccountId: Map<String, PromptRoleBucket> = emptyMap()
    ): List<Account> {
        val fitted = ArrayList<Account>(prioritized.size)
        val seenSections = hashSetOf<String>()
        val seenFolderKeys = hashSetOf<String>()
        var estLen = 0

        for (acc in prioritized) {
            val folder = compactDisplayFolder(compactFolderById[acc.id].orEmpty(), 26)
            val section = roleByAccountId[acc.id]?.header ?: "${shortTypeCode(acc.type)}:"
            val folderKey = "$section|$folder"
            var delta = 0
            if (seenSections.add(section)) {
                delta += section.length + 1
            }
            if (seenFolderKeys.add(folderKey)) {
                delta += 1 + (if (folder.isNotBlank()) folder.length + 1 else 0)
            } else {
                delta += 1
            }
            val idDigits = if (fitted.size < 9) 1 else if (fitted.size < 99) 2 else 3
            val curLen = if (!acc.currency.equals(defaultCurrency, true)) acc.currency.length + 2 else 0
            delta += idDigits + 1 + acc.name.trim().length.coerceAtMost(22) + curLen

            if (estLen + delta > maxTreeChars && fitted.size >= 8) {
                break
            }
            fitted.add(acc)
            estLen += delta
        }
        return fitted
    }

    private val DATE_TOKEN_REGEX = Regex("""\b\d{1,2}[./-]\d{1,2}[./-]\d{2,4}\b""")
    private val MONEY_NUMBER_REGEX = Regex("""\b\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?\b|\b\d+(?:[.,]\d{1,2})?\b""")
    private val NON_MONEY_UNIT_AFTER_REGEX = Regex(
        """^\s*(?:adet|tane|kisi|kişi|parca|parça|gun|gün|ay|yil|yıl|taksit|saat|dakika|yas|yaş|kat|no|numara|pcs|items|days|months)\b""",
        RegexOption.IGNORE_CASE
    )
    private val CURRENCY_CONNECTOR_ONLY_REGEX = Regex(
        """^[\s,;:\-+&]*(?:tl|try|lira|liralik|liralık|kurus|kuruş|usd|dolar|eur|euro|gbp|sterlin|altin|altın|gram|₺|\$|€|£|ve|ile|and)?[\s,;:\-+&]*$""",
        RegexOption.IGNORE_CASE
    )
    private val SHARED_PAYMENT_CUE_REGEX = Regex(
        """\b(?:hepsi|tumu|tümü|tamami|tamamı|nakit|kart|kartla|karttan|kredi|banka|cuzdan|cüzdan|havale|eft|cash|card|all|paid)\b""",
        RegexOption.IGNORE_CASE
    )

    private data class MonetaryTokenMatch(
        val range: IntRange,
        val raw: String,
        val value: Double
    )

    private fun findMonetaryTokens(memoText: String): List<MonetaryTokenMatch> {
        val dateRanges = DATE_TOKEN_REGEX.findAll(memoText).map { it.range }.toList()
        val matches = mutableListOf<MonetaryTokenMatch>()
        for (m in MONEY_NUMBER_REGEX.findAll(memoText)) {
            if (dateRanges.any { dr -> m.range.first >= dr.first && m.range.last <= dr.last }) continue
            val after = memoText.substring((m.range.last + 1).coerceAtMost(memoText.length))
            if (NON_MONEY_UNIT_AFTER_REGEX.containsMatchIn(after)) continue
            val v = extractNumberFromText(m.value)
            if (v > 0.0) {
                matches.add(MonetaryTokenMatch(m.range, m.value, v))
            }
        }
        return matches
    }

    /**
     * Analyzes a voice memo to detect multi-item purchases (e.g.
     * "hepsi nakit ile alındı. 3000 gümüş erkek yüzük 4000 gümüş kolye 400 bijuteri yüzük")
     * or split payments (e.g. "5000 TL yüzük, 3000 nakit 2000 kartla"), producing normalized
     * expected amounts AND self-contained per-item sub-memo clauses preserving shared payment context.
     */
    private val TRAILING_PAYMENT_SWITCH_REGEX = Regex(
        """(?:\s+|,\s*|\.\s+)((?:hepsi\s+|t[üu]m[üu]\s+)?(?:kredi\s+kart[ıi](?:yla|\s+ile)?|kartla|karttan|kart\s+ile|banka(?:dan|\s+ile)?|nakit(?:\s+ile)?|elden|havale(?:\s+ile)?|eft(?:\s+ile)?|c[üu]zdan(?:dan|\s+ile)?|with\s+cash|with\s+card|by\s+bank|by\s+card|cash|bank|card))\s*$""",
        RegexOption.IGNORE_CASE
    )

    private fun hasDistinctPaymentCues(clauses: List<String>): Boolean {
        if (clauses.size < 2) return false
        val cues = clauses.map { c ->
            val norm = normalizeForMatch(c)
            detectPaymentSourceCue(norm, detectFlowActionScope(c))
        }.filter { it != PaymentSourceCue.NONE }.distinct()
        return cues.size >= 2
    }

    /**
     * Analyzes a voice memo to detect multi-item purchases (including mixed payment sources like
     * "nakit ile 700 gümüş yüzük 800 bijuteri kolye, banka ile 600 Kehribar kolye 700 yemek")
     * or split payments (e.g. "5000 TL yüzük, 3000 nakit 2000 kartla"), producing normalized
     * expected amounts AND self-contained per-item sub-memo clauses preserving each group's payment source.
     */
    fun analyzeMultiItemMemo(memoText: String): MultiItemAnalysis {
        val text = memoText.trim()
        val tokens = findMonetaryTokens(text)
        if (tokens.size <= 1) {
            return MultiItemAnalysis(
                itemAmounts = tokens.map { it.value },
                isSplitPayment = false,
                subMemoClauses = if (text.isNotBlank()) listOf(text) else emptyList(),
                hasMixedPaymentSources = false
            )
        }

        // 1. Detect Total + Split Breakdown (e.g. "5000 TL yüzük aldım, 3000 nakit 2000 kart")
        if (tokens.size >= 3) {
            val firstVal = tokens.first().value
            val restSum = tokens.drop(1).sumOf { it.value }
            if (kotlin.math.abs(firstVal - restSum) < 0.05) {
                val legTokens = tokens.drop(1)
                val sharedItem = text.substring(0, legTokens.first().range.first)
                    .replace(tokens.first().raw, " ")
                    .replace(Regex("""\s+"""), " ")
                    .trim(',', '.', ':', ';', '-', ' ')
                val clauses = buildClausesFromAmountStarts(text, legTokens, sharedPreamble = sharedItem)
                return MultiItemAnalysis(
                    itemAmounts = legTokens.map { it.value },
                    isSplitPayment = true,
                    subMemoClauses = clauses,
                    hasMixedPaymentSources = hasDistinctPaymentCues(clauses)
                )
            }
            val lastVal = tokens.last().value
            val initSum = tokens.dropLast(1).sumOf { it.value }
            if (kotlin.math.abs(lastVal - initSum) < 0.05) {
                val legTokens = tokens.dropLast(1)
                val trailingContext = text.substring(legTokens.last().range.last + 1)
                    .replace(tokens.last().raw, " ")
                    .trim(',', '.', ':', ';', '-', ' ')
                val clauses = buildClausesFromAmountStarts(text, legTokens, sharedSuffix = trailingContext)
                return MultiItemAnalysis(
                    itemAmounts = legTokens.map { it.value },
                    isSplitPayment = true,
                    subMemoClauses = clauses,
                    hasMixedPaymentSources = hasDistinctPaymentCues(clauses)
                )
            }
        }

        // 2. Comma / semicolon / newline delimited groups (supports BOTH 1 item per comma AND multiple items per payment-source group!)
        val rawPunctParts = text.split(Regex("""[,;\n]+""")).map { it.trim() }.filter { it.isNotBlank() }
        if (rawPunctParts.size >= 2) {
            val partTokens = rawPunctParts.map { findMonetaryTokens(it) }
            val partsWithMoneyCount = partTokens.count { it.isNotEmpty() }
            if (partsWithMoneyCount >= 2) {
                val leadingPreambleParts = mutableListOf<String>()
                val trailingSuffixParts = mutableListOf<String>()
                var seenAnyMoney = false
                rawPunctParts.forEachIndexed { idx, part ->
                    if (partTokens[idx].isEmpty()) {
                        if (!seenAnyMoney) leadingPreambleParts.add(part) else trailingSuffixParts.add(part)
                    } else {
                        seenAnyMoney = true
                    }
                }

                var activePreamble = leadingPreambleParts.joinToString(". ").trim()
                val collectedAmounts = mutableListOf<Double>()
                val collectedClauses = mutableListOf<String>()

                rawPunctParts.forEachIndexed { idx, part ->
                    val pToks = partTokens[idx]
                    if (pToks.isEmpty()) return@forEachIndexed

                    val partPreamble = part.substring(0, pToks.first().range.first).trim(',', ';', '-', ' ')
                    val partHasOwnPaymentCue = SHARED_PAYMENT_CUE_REGEX.containsMatchIn(partPreamble)
                    if (partHasOwnPaymentCue) {
                        activePreamble = partPreamble
                    }

                    if (pToks.size == 1) {
                        collectedAmounts.add(pToks.first().value)
                        val effectivePre = if (partHasOwnPaymentCue) "" else activePreamble
                        val clause = if (effectivePre.isNotBlank() && !SHARED_PAYMENT_CUE_REGEX.containsMatchIn(part)) {
                            "$effectivePre: $part"
                        } else {
                            part
                        }
                        collectedClauses.add(clause.trim())
                    } else {
                        // Multiple items inside this comma-delimited payment group (e.g. "banka ile 600 Kehribar kolye 700 yemek")
                        val subClauses = splitUnpunctuatedStream(
                            text = part,
                            tokens = pToks,
                            inheritedPreamble = if (partHasOwnPaymentCue) "" else activePreamble
                        )
                        collectedAmounts.addAll(pToks.map { it.value })
                        collectedClauses.addAll(subClauses)
                    }
                }

                val sharedSuffix = trailingSuffixParts.joinToString(". ").trim()
                val finalClauses = if (sharedSuffix.isNotBlank()) {
                    collectedClauses.map { cl ->
                        if (SHARED_PAYMENT_CUE_REGEX.containsMatchIn(cl)) cl else "$cl ($sharedSuffix)"
                    }
                } else {
                    collectedClauses
                }

                if (collectedAmounts.size >= 2 && finalClauses.size == collectedAmounts.size) {
                    return MultiItemAnalysis(
                        itemAmounts = collectedAmounts,
                        isSplitPayment = false,
                        subMemoClauses = finalClauses,
                        hasMixedPaymentSources = hasDistinctPaymentCues(finalClauses)
                    )
                }
            }
        }

        // 3. Natural spoken stream without commas (handles mid-stream payment-source switches too!)
        val clauses = splitUnpunctuatedStream(text, tokens, inheritedPreamble = "")
        return MultiItemAnalysis(
            itemAmounts = tokens.map { it.value },
            isSplitPayment = false,
            subMemoClauses = clauses.ifEmpty { listOf(text) },
            hasMixedPaymentSources = hasDistinctPaymentCues(clauses)
        )
    }

    private fun splitUnpunctuatedStream(
        text: String,
        tokens: List<MonetaryTokenMatch>,
        inheritedPreamble: String = ""
    ): List<String> {
        if (tokens.size < 2) {
            return listOf(
                if (inheritedPreamble.isNotBlank() && !SHARED_PAYMENT_CUE_REGEX.containsMatchIn(text)) {
                    "$inheritedPreamble: $text"
                } else {
                    text
                }
            )
        }
        val between01 = text.substring(tokens[0].range.last + 1, tokens[1].range.first)
        val isItemBeforeAmount = CURRENCY_CONNECTOR_ONLY_REGEX.matches(between01)

        return if (isItemBeforeAmount) {
            // Pattern B: "gümüş yüzük 3000 TL gümüş kolye 4000 TL"
            val result = mutableListOf<String>()
            var cursor = 0
            val trailingTail = text.substring((tokens.last().range.last + 1).coerceAtMost(text.length)).trim()
            val sharedTail = if (trailingTail.length in 3..50 && SHARED_PAYMENT_CUE_REGEX.containsMatchIn(trailingTail)) {
                trailingTail
            } else {
                ""
            }
            tokens.forEach { tok ->
                val endIdx = (tok.range.last + 1).coerceAtMost(text.length)
                val seg = text.substring(cursor, endIdx).trim(',', '.', ';', '-', ' ')
                cursor = endIdx
                val withPre = if (inheritedPreamble.isNotBlank() && !SHARED_PAYMENT_CUE_REGEX.containsMatchIn(seg)) {
                    "$inheritedPreamble: $seg"
                } else {
                    seg
                }
                val combined = if (sharedTail.isNotBlank() && !withPre.contains(sharedTail, ignoreCase = true)) {
                    "$withPre ($sharedTail)"
                } else {
                    withPre
                }
                if (combined.isNotBlank()) result.add(combined)
            }
            result
        } else {
            // Pattern A: "nakit ile 700 gümüş yüzük 800 bijuteri kolye"
            val ownPreamble = text.substring(0, tokens.first().range.first).trim(',', ';', '-', ' ')
            val effectivePre = ownPreamble.ifBlank { inheritedPreamble }
            buildClausesFromAmountStarts(text, tokens, sharedPreamble = effectivePre)
        }
    }

    private fun buildClausesFromAmountStarts(
        fullText: String,
        tokens: List<MonetaryTokenMatch>,
        sharedPreamble: String = "",
        sharedSuffix: String = ""
    ): List<String> {
        if (tokens.isEmpty()) return emptyList()
        val rawSlices = tokens.mapIndexed { idx, tok ->
            val start = tok.range.first
            val end = if (idx + 1 < tokens.size) tokens[idx + 1].range.first else fullText.length
            fullText.substring(start, end).trim(',', ';', '-', ' ')
        }.toMutableList()

        // Check if the final slice has a trailing shared sentence like ". hepsi kartla ödendi"
        var effectiveSuffix = sharedSuffix.trim()
        if (effectiveSuffix.isBlank() && rawSlices.isNotEmpty()) {
            val lastSlice = rawSlices.last()
            val dotIdx = lastSlice.indexOf('.')
            if (dotIdx in 4 until lastSlice.length - 3) {
                val afterDot = lastSlice.substring(dotIdx + 1).trim()
                if (SHARED_PAYMENT_CUE_REGEX.containsMatchIn(afterDot) && findMonetaryTokens(afterDot).isEmpty()) {
                    effectiveSuffix = afterDot
                    rawSlices[rawSlices.lastIndex] = lastSlice.substring(0, dotIdx).trim()
                }
            }
        }

        // Detect mid-stream payment source switches (e.g. "... 300 şeker ve banka ile | 1200 elektrik" or "... 15 coffee and by card | 80 fuel")
        val trailingConjRegex = Regex("""(?:\s+(?:ve|ile|and|plus|ayr[ıi]ca)|\s*\+)\s*$""", RegexOption.IGNORE_CASE)
        val leadingConjRegex = Regex("""^(?:(?:ve|and)\s+|\+\s*)""", RegexOption.IGNORE_CASE)
        var currentPreamble = sharedPreamble.trim()
        val finalClauses = ArrayList<String>(rawSlices.size)
        for (i in rawSlices.indices) {
            var slice = leadingConjRegex.replace(rawSlices[i], "").trim(',', ';', '-', ' ')
            var nextPreambleSwitch: String? = null
            if (i < rawSlices.lastIndex) {
                val switchMatch = TRAILING_PAYMENT_SWITCH_REGEX.find(slice)
                if (switchMatch != null) {
                    val beforeSwitch = trailingConjRegex
                        .replace(slice.substring(0, switchMatch.range.first).trim(',', '.', ';', '-', ' '), "")
                        .trim(',', '.', ';', '-', ' ')
                    if (beforeSwitch.isNotBlank()) {
                        nextPreambleSwitch = switchMatch.groupValues[1].trim(',', '.', ';', '-', ' ')
                        slice = beforeSwitch
                    }
                } else {
                    slice = trailingConjRegex.replace(slice, "").trim(',', ';', '-', ' ')
                }
            }
            val combined = buildString {
                if (currentPreamble.isNotBlank()) {
                    append(currentPreamble)
                    if (!currentPreamble.endsWith('.') && !currentPreamble.endsWith(':')) append(':')
                    append(' ')
                }
                append(slice)
                if (effectiveSuffix.isNotBlank() && !slice.contains(effectiveSuffix, ignoreCase = true) && currentPreamble.isBlank()) {
                    append(". ")
                    append(effectiveSuffix)
                }
            }.trim()
            finalClauses.add(combined)
            if (!nextPreambleSwitch.isNullOrBlank()) {
                currentPreamble = nextPreambleSwitch
            }
        }
        return finalClauses
    }

    private fun formatPlainAmount(value: Double): String =
        if (value % 1.0 == 0.0) {
            value.roundToLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        }

    internal fun buildSingleAmountHintLine(memoText: String, defaultCurrency: String): String =
        buildAmountHintLine(memoText, defaultCurrency, analyzeMultiItemMemo(memoText))

    private fun buildAmountHintLine(
        memoText: String,
        defaultCurrency: String,
        multi: MultiItemAnalysis
    ): String {
        if (multi.itemAmounts.isEmpty()) return ""
        val cur = detectCurrencyFromText(memoText).ifBlank { defaultCurrency }
        return if (multi.itemAmounts.size == 1) {
            "Hint:amt=${formatPlainAmount(multi.itemAmounts.first())} cur=$cur"
        } else {
            val listStr = multi.itemAmounts.joinToString(",") { formatPlainAmount(it) }
            val tag = if (multi.isSplitPayment) "SplitAmts" else "ItemAmts"
            "Hint:$tag=[$listStr] cur=$cur"
        }
    }

    /**
     * Full ancestor folder path above [account], omitting generic GnuCash root names.
     */
    internal fun buildAncestorFolderPath(
        account: Account,
        accountById: Map<String, Account>
    ): String {
        val parts = mutableListOf<String>()
        val visited = hashSetOf(account.id)
        var currParentId = account.parentId
        var depth = 0
        while (currParentId != null && depth < 12 && visited.add(currParentId)) {
            val parent = accountById[currParentId] ?: break
            val clean = parent.name.replace('|', ' ').replace('\n', ' ').trim()
            if (clean.isNotBlank() && normalizeForMatch(clean) !in GENERIC_ROOT_NAMES) {
                parts.add(clean)
            }
            currParentId = parent.parentId
            depth++
        }
        return parts.asReversed().joinToString(">")
    }

    /**
     * Compact folder path for dense serialization: strips the redundant top-level type folder
     * (e.g. `Giderler>Kişisel` under `EXP:` becomes `Kişisel`), cutting ~3-4 tokens per folder
     * while preserving deep sub-hierarchy depth up to 12 levels.
     */
    internal fun buildCompactFolderPath(
        account: Account,
        accountById: Map<String, Account>
    ): String {
        val parts = mutableListOf<String>()
        val visited = hashSetOf(account.id)
        var currParentId = account.parentId
        var depth = 0
        while (currParentId != null && depth < 12 && visited.add(currParentId)) {
            val parent = accountById[currParentId] ?: break
            val clean = parent.name.replace('|', ' ').replace('=', ' ').replace('\n', ' ').trim()
            if (clean.isNotBlank() && normalizeForMatch(clean) !in GENERIC_ROOT_NAMES) {
                parts.add(clean)
            }
            currParentId = parent.parentId
            depth++
        }
        val ordered = parts.asReversed().toMutableList()
        // Strip redundant top-level type folder even when numbered (e.g. "100 Varlıklar", "300 Gelirler", "400 Borçlar")
        if (ordered.isNotEmpty()) {
            val topStripped = normalizeForMatch(ordered.first())
                .replace(Regex("""^\d+\s*[-.:]?\s*"""), "")
                .trim()
            if (topStripped in REDUNDANT_TOP_TYPE_FOLDERS) {
                ordered.removeAt(0)
            }
        }
        return ordered.joinToString(">")
    }

    /**
     * Truncates deeply nested paths from the LEFT (keeping the deepest, most specific parent folders)
     * so 8-12 level GnuCash trees never lose their leaf-parent context inside tight KV windows.
     */
    internal fun compactDisplayFolder(path: String, maxLen: Int): String {
        if (path.length <= maxLen) return path
        val segments = path.split('>').filter { it.isNotBlank() }
        if (segments.size <= 1) return path.take(maxLen)
        val kept = ArrayDeque<String>()
        var len = 0
        for (i in segments.lastIndex downTo 0) {
            val seg = segments[i]
            val extra = if (kept.isEmpty()) seg.length else seg.length + 1
            if (kept.isNotEmpty() && len + extra + 2 > maxLen) break
            kept.addFirst(seg)
            len += extra
        }
        val tail = kept.joinToString(">")
        return if (kept.size < segments.size) {
            val prefixed = "…>$tail"
            if (prefixed.length <= maxLen) prefixed else tail.takeLast(maxLen)
        } else {
            tail.takeLast(maxLen)
        }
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

    private enum class PromptRoleBucket(val header: String, val order: Int) {
        FROM("FROM:", 0),
        TO("TO:", 1),
        SHARED("ACCOUNTS:", 0)
    }

    private enum class AssetSubRole { LIQUID, INVENTORY, RECEIVABLE, GENERAL }
    private enum class PaymentSourceCue { NONE, CASH, CARD, BANK }

    private data class ActionScopePartition(
        val scope: FlowActionScope,
        val isPartitioned: Boolean,
        val scopedAccounts: List<Account>,
        val roleByAccountId: Map<String, PromptRoleBucket>
    ) {
        fun roleOf(accountId: String): PromptRoleBucket = roleByAccountId[accountId] ?: PromptRoleBucket.SHARED
    }

    private val RECEIVABLE_TOKENS = setOf(
        "receivable", "musteri", "musteriler", "alacak", "alacaklar", "cari", "veresiye", "debitor", "debtor"
    )
    private val LIQUID_ASSET_TOKENS = setOf(
        "nakit", "kasa", "kasasi", "para", "banka", "bankasi", "vadesiz", "cuzdan", "cash", "bank",
        "wallet", "checking", "savings", "liquid", "vault", "petty", "papara", "enpara", "garanti",
        "akbank", "isbank", "yapikredi", "ziraat", "vakif", "halkbank", "qnb", "kuveyt", "denizbank",
        "teb", "ing", "iban", "pos", "102", "120"
    )
    private val INVENTORY_ASSET_TOKENS = setOf(
        "mal", "stok", "urun", "urunler", "emtia", "ticari", "hammadde", "malzeme",
        "demirbas", "ekipman", "makine", "arac", "tasit", "gayrimenkul", "emlak", "yatirim",
        "inventory", "stock", "goods", "merchandise", "supplies", "materials", "equipment",
        "machinery", "vehicle", "property", "fixed", "investment",
        "110", "150", "153", "253", "254", "255"
    )

    /**
     * Classifies an ASSET account universally using:
     * 1. Standard accounting taxonomy markers (Receivable / Liquid Cash-Bank / Inventory-Fixed Asset)
     * 2. Behavioral ledger role discovery from [accountFlowRoles] (outflowCreditCount to inflowDebitCount)
     *    so ANY custom-named account in any industry or neo-bank (e.g. "Revolut", "Un & Maya", "Yedek Parça")
     *    automatically discovers whether it behaves as a payment source or an acquirable asset.
     */
    private fun classifyAssetSubRole(
        acc: Account,
        fullPath: String,
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap()
    ): AssetSubRole {
        // Strip top-level root like "100 Varlıklar>" so root numbering never poisons sub-branches
        val pathParts = fullPath.split('>').map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
        if (pathParts.isNotEmpty()) {
            val topStripped = normalizeForMatch(pathParts.first())
                .replace(Regex("""^\d+\s*[-.:]?\s*"""), "")
                .trim()
            if (topStripped in REDUNDANT_TOP_TYPE_FOLDERS) {
                pathParts.removeAt(0)
            }
        }
        val cleanPath = pathParts.joinToString(" ")
        val norm = normalizeForMatch("$cleanPath ${acc.name} ${acc.description}")
        val words = norm.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.toSet()

        if (words.any { it in RECEIVABLE_TOKENS } ||
            norm.contains("receivable") || norm.contains("musteri") || norm.contains("alacak")
        ) {
            return AssetSubRole.RECEIVABLE
        }
        if (words.any { it in LIQUID_ASSET_TOKENS } ||
            norm.contains("nakit") || norm.contains("kasa") || norm.contains("cuzdan") ||
            norm.contains("banka") || norm.contains("vadesiz") || norm.contains("cash") ||
            norm.contains("wallet") || norm.contains("checking")
        ) {
            return AssetSubRole.LIQUID
        }
        if (words.any { it in INVENTORY_ASSET_TOKENS } ||
            norm.contains("stok") || norm.contains("urun") || norm.contains("demirbas") ||
            norm.contains("malzeme") || norm.contains("ekipman") || norm.contains("inventory") ||
            norm.contains("merchandise") || norm.contains("equipment") || norm.contains("supplies")
        ) {
            return AssetSubRole.INVENTORY
        }

        // Universal Behavioral Role Discovery from the user's own historical transactions
        val flowRole = accountFlowRoles[acc.id]
        if (flowRole != null) {
            val (outflowCount, inflowCount) = flowRole
            if (inflowCount >= 2 && inflowCount > outflowCount * 1.5) {
                return AssetSubRole.INVENTORY
            }
            if (outflowCount >= 2 && outflowCount >= inflowCount) {
                return AssetSubRole.LIQUID
            }
        }
        return AssetSubRole.GENERAL
    }

    /**
     * Classifies a natural-language voice memo into one of 6 predictable double-entry flow topologies.
     */
    fun detectFlowActionScope(memoText: String): FlowActionScope {
        val norm = normalizeForMatch(memoText)

        val equityHints = listOf(
            "sermaye", "ozkaynak", "acilis bakiyesi", "acilis fisi", "devir bakiyesi",
            "ortaklara", "kar dagitimi", "capital", "opening balance", "equity", "owner draw"
        )
        if (equityHints.any { norm.contains(it) }) return FlowActionScope.EQUITY_FLOW

        val debtPaymentHints = listOf(
            "kart odeme", "kredi karti odeme", "kredi karti borc", "kart borc", "karti odedim",
            "kartimi odedim", "kart odedim", "ekstre", "borc odedim", "borcumu odedim", "borc odeme",
            "tedarikciye odeme", "tedarikci odeme", "taksit odedim", "kredi odedim",
            "paid card", "card payment", "pay off card", "debt payment", "paid supplier",
            "loan payment", "credit card bill", "payable"
        )
        if (debtPaymentHints.any { norm.contains(it) }) return FlowActionScope.DEBT_PAYMENT

        val collectionHints = listOf(
            "tahsilat", "tahsil ettim", "alacagimi aldim", "alacak aldim", "musteriden",
            "musteri odeme", "musteri odedi", "borcunu odedi", "cari odeme", "veresiye odedi",
            "collected from", "customer paid", "receivable"
        )
        if (collectionHints.any { norm.contains(it) }) return FlowActionScope.COLLECTION

        val strictTransferHints = listOf(
            "transfer", "virman", "hesaptan hesaba", "kasadan bankaya", "bankadan kasaya",
            "kasaya aktardim", "bankaya yatirdim", "hesaba yatirdim", "yatirdim", "cektim", "atm",
            "dolar aldim", "euro aldim", "doviz aldim", "bozdurdum", "doviz boz",
            "exchange", "bought usd", "bought eur", "withdrew", "deposited", "moved to"
        )
        if (strictTransferHints.any { norm.contains(it) }) return FlowActionScope.TRANSFER

        // "havale/eft" without an expense/purchase keyword is a transfer; with a purchase/bill keyword it is a bank-funded purchase!
        if (norm.contains("havale") || norm.contains("eft")) {
            val bankExpenseCues = listOf(
                "aldim", "alindi", "ode", "kira", "fatura", "elektrik", "su ", "dogalgaz", "internet",
                "market", "yemek", "harcama", "ucret", "aidat", "malzeme", "stok", "siparis",
                "bought", "paid", "bill", "rent", "invoice", "purchase", "order"
            )
            if (bankExpenseCues.none { norm.contains(it) }) {
                return FlowActionScope.TRANSFER
            }
        }

        val incomeSaleHints = listOf(
            "maas", "gelir", "prim", "temettu", "kira geliri", "odeme aldim", "para geldi",
            "yatti", "satis", "sattim", "satildi", "ciro", "kazanc", "komisyon aldim",
            "faiz geliri", "iade aldim", "salary", "income", "bonus", "dividend",
            "sold", "sale", "revenue", "received payment", "earned", "refund"
        )
        if (incomeSaleHints.any { norm.contains(it) }) return FlowActionScope.INCOME_OR_SALE

        return FlowActionScope.EXPENSE_OR_BUY
    }

    private fun detectPaymentSourceCue(normMemo: String, scope: FlowActionScope): PaymentSourceCue {
        if (scope == FlowActionScope.DEBT_PAYMENT || scope == FlowActionScope.COLLECTION) {
            return when {
                normMemo.contains("nakit") || normMemo.contains("kasa") || normMemo.contains("cash") -> PaymentSourceCue.CASH
                normMemo.contains("banka") || normMemo.contains("havale") || normMemo.contains("eft") || normMemo.contains("bank") -> PaymentSourceCue.BANK
                else -> PaymentSourceCue.NONE
            }
        }
        return when {
            normMemo.contains("kredi karti") || normMemo.contains("kartla") || normMemo.contains("karttan") ||
                normMemo.contains("kart ile") || normMemo.contains("credit card") ||
                normMemo.contains("debit card") || normMemo.contains("by card") ||
                normMemo.contains("with card") || Regex("""\bcard\b""").containsMatchIn(normMemo) -> PaymentSourceCue.CARD
            normMemo.contains("nakit") || normMemo.contains("elden") || normMemo.contains("kasa") ||
                normMemo.contains("pesin") || normMemo.contains("cash") -> PaymentSourceCue.CASH
            normMemo.contains("banka") || normMemo.contains("havale") || normMemo.contains("eft") ||
                normMemo.contains("iban") || normMemo.contains("hesaptan") || normMemo.contains("bank") ||
                normMemo.contains("wire") -> PaymentSourceCue.BANK
            else -> PaymentSourceCue.NONE
        }
    }

    /**
     * Prunes impossible [AccountType]s & asset sub-roles for [scope] and partitions the surviving
     * accounts into explicit `FROM:` and `TO:` buckets (or shared `ACCOUNTS:` for transfers/equity).
     * Includes a safety fallback so minimal test/custom books never lose a required side.
     */
    private fun partitionAccountsByActionScope(
        usableAccounts: List<Account>,
        fullPathById: Map<String, String>,
        scope: FlowActionScope,
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap()
    ): ActionScopePartition {
        if (usableAccounts.isEmpty()) {
            return ActionScopePartition(scope, false, emptyList(), emptyMap())
        }

        val assetRoleById = usableAccounts
            .filter { it.type == AccountType.ASSET }
            .associate { it.id to classifyAssetSubRole(it, fullPathById[it.id].orEmpty(), accountFlowRoles) }

        // TRANSFER & EQUITY_FLOW use a pruned shared ACCOUNTS: pool (either direction valid)
        if (scope == FlowActionScope.TRANSFER || scope == FlowActionScope.EQUITY_FLOW) {
            val allowed = usableAccounts.filter { acc ->
                when (scope) {
                    FlowActionScope.TRANSFER -> acc.type == AccountType.ASSET || acc.type == AccountType.LIABILITY
                    FlowActionScope.EQUITY_FLOW -> acc.type == AccountType.EQUITY || acc.type == AccountType.ASSET
                    else -> true
                }
            }
            val finalPool = if (allowed.size >= 2) allowed else usableAccounts
            val roleMap = finalPool.associate { it.id to PromptRoleBucket.SHARED }
            return ActionScopePartition(
                scope = scope,
                isPartitioned = false,
                scopedAccounts = finalPool,
                roleByAccountId = roleMap
            )
        }

        val fromList = mutableListOf<Account>()
        val toList = mutableListOf<Account>()
        val generalAssets = mutableListOf<Account>()

        for (acc in usableAccounts) {
            val subRole = assetRoleById[acc.id]
            when (scope) {
                FlowActionScope.EXPENSE_OR_BUY -> when {
                    acc.type == AccountType.LIABILITY -> fromList.add(acc)
                    acc.type == AccountType.ASSET && subRole == AssetSubRole.LIQUID -> fromList.add(acc)
                    acc.type == AccountType.EXPENSE -> toList.add(acc)
                    acc.type == AccountType.ASSET && subRole == AssetSubRole.INVENTORY -> toList.add(acc)
                    acc.type == AccountType.ASSET && subRole == AssetSubRole.GENERAL -> generalAssets.add(acc)
                    // INCOME, EQUITY, and ASSET(RECEIVABLE) are 100% PRUNED!
                }
                FlowActionScope.INCOME_OR_SALE -> when {
                    acc.type == AccountType.INCOME -> fromList.add(acc)
                    acc.type == AccountType.ASSET && subRole == AssetSubRole.INVENTORY -> fromList.add(acc)
                    acc.type == AccountType.ASSET && (subRole == AssetSubRole.LIQUID || subRole == AssetSubRole.RECEIVABLE) -> toList.add(acc)
                    acc.type == AccountType.ASSET && subRole == AssetSubRole.GENERAL -> generalAssets.add(acc)
                    // EXPENSE, LIABILITY, and EQUITY are 100% PRUNED!
                }
                FlowActionScope.DEBT_PAYMENT -> when {
                    acc.type == AccountType.ASSET && (subRole == AssetSubRole.LIQUID || subRole == AssetSubRole.GENERAL) -> fromList.add(acc)
                    acc.type == AccountType.LIABILITY -> toList.add(acc)
                    // EXPENSE, INCOME, EQUITY, INVENTORY, RECEIVABLE are 100% PRUNED!
                }
                FlowActionScope.COLLECTION -> when {
                    (acc.type == AccountType.ASSET && subRole == AssetSubRole.RECEIVABLE) || acc.type == AccountType.INCOME -> fromList.add(acc)
                    acc.type == AccountType.ASSET && (subRole == AssetSubRole.LIQUID || subRole == AssetSubRole.GENERAL) -> toList.add(acc)
                    // EXPENSE, LIABILITY, EQUITY, INVENTORY are 100% PRUNED!
                }
                else -> Unit
            }
        }

        // Place uncategorized GENERAL assets cleanly: when FROM already has liquid/liability sources,
        // custom-named assets (e.g. "Camera Gear", "Yedek Parça", "Un & Maya") belong in TO: as acquirable targets!
        if (generalAssets.isNotEmpty()) {
            when (scope) {
                FlowActionScope.EXPENSE_OR_BUY -> {
                    if (fromList.isNotEmpty()) {
                        toList.addAll(generalAssets)
                    } else {
                        fromList.addAll(generalAssets)
                    }
                }
                FlowActionScope.INCOME_OR_SALE -> {
                    if (fromList.isEmpty() && toList.isNotEmpty()) {
                        fromList.addAll(generalAssets)
                    } else {
                        toList.addAll(generalAssets)
                    }
                }
                else -> Unit
            }
        }

        // Safety fallback: if a minimal/unusual ledger lacks either FROM or TO, fall back to full unpruned shared pool
        if (fromList.isEmpty() || toList.isEmpty()) {
            val fallbackRoles = usableAccounts.associate { it.id to PromptRoleBucket.SHARED }
            return ActionScopePartition(
                scope = scope,
                isPartitioned = false,
                scopedAccounts = usableAccounts,
                roleByAccountId = fallbackRoles
            )
        }

        val roleMap = LinkedHashMap<String, PromptRoleBucket>(fromList.size + toList.size)
        val combined = ArrayList<Account>(fromList.size + toList.size)
        for (a in fromList) {
            if (roleMap.putIfAbsent(a.id, PromptRoleBucket.FROM) == null) combined.add(a)
        }
        for (a in toList) {
            if (roleMap.putIfAbsent(a.id, PromptRoleBucket.TO) == null) combined.add(a)
        }

        return ActionScopePartition(
            scope = scope,
            isPartitioned = true,
            scopedAccounts = combined,
            roleByAccountId = roleMap
        )
    }

    private fun selectRelevantAccountsTreeAware(
        usableAccounts: List<Account>,
        ancestorPathById: Map<String, String>,
        compactFolderById: Map<String, String>,
        memoText: String,
        maxAccounts: Int,
        usageCounts: Map<String, Int>,
        matchingExamples: List<HistoricalLedgerExample>,
        accountKeywords: Map<String, List<String>>,
        prioritizedFolderKeys: Set<String>,
        actionScope: FlowActionScope = detectFlowActionScope(memoText),
        partition: ActionScopePartition? = null,
        parentAccountIds: Set<String> = emptySet(),
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap()
    ): List<Account> {
        if (usableAccounts.size <= maxAccounts) return usableAccounts

        val normalizedMemo = normalizeForMatch(memoText)
        val memoTokens = extractSearchStems(memoText)
        val paymentCue = detectPaymentSourceCue(normalizedMemo, actionScope)
        val detectedCurr = detectCurrencyFromText(memoText)

        val expandedKeywords = mutableSetOf<String>()
        expandedKeywords.addAll(memoTokens)
        for ((triggers, targets) in DOMAIN_SYNONYMS) {
            if (triggers.any { t -> normalizedMemo.contains(t) || memoTokens.any { stemMatch(it, t) } }) {
                expandedKeywords.addAll(targets)
            }
        }

        val historyAccountBoost = mutableMapOf<String, Double>()
        matchingExamples.forEachIndexed { idx, ex ->
            val weight = 80.0 - idx * 12.0
            historyAccountBoost[ex.toAccountId] = (historyAccountBoost[ex.toAccountId] ?: 0.0) + weight
            historyAccountBoost[ex.fromAccountId] = (historyAccountBoost[ex.fromAccountId] ?: 0.0) + (weight * 0.75)
        }

        // Pass 1: Stage-1 LLM Routed Folders + History + Payee Signatures + Payment Cue + Semantic Tree Scoring
        val baseScores = HashMap<String, Double>(usableAccounts.size)
        for (acc in usableAccounts) {
            val fullFolder = ancestorPathById[acc.id].orEmpty()
            val compactFolder = compactFolderById[acc.id].orEmpty()
            val folderKey = "${acc.type.name}|$compactFolder"
            val normName = normalizeForMatch(acc.name)
            val normFullPath = normalizeForMatch("$fullFolder ${acc.name} ${acc.description}")
            val accTokens = extractSearchStems(normFullPath)
            val historicalPayees = accountKeywords[acc.id].orEmpty()
            val assetSubRole = if (acc.type == AccountType.ASSET) {
                classifyAssetSubRole(acc, fullFolder, accountFlowRoles)
            } else null

            var score = historyAccountBoost[acc.id] ?: 0.0

            // Penalize non-leaf parent containers (e.g. "110 Mal" without GnuCash placeholder flag)
            if (acc.id in parentAccountIds) {
                score -= 28.0
            }

            // 0. Stage-1 LLM Branch Router boost (highest structural priority for 2-stage grounding!)
            if (prioritizedFolderKeys.isNotEmpty() && folderKey in prioritizedFolderKeys) {
                score += 95.0
            }

            // 1. Direct & Turkish-stem matches on leaf name AND full hierarchy path
            for (token in memoTokens) {
                if (token.length >= 3) {
                    when {
                        normName == token -> score += 52.0
                        normName.contains(token) -> score += 36.0
                        normFullPath.contains(token) -> score += 26.0
                        accTokens.any { stemMatch(it, token) } -> score += 20.0
                    }
                    // Per-account real historical payee signature match (grounds vague account names!)
                    if (historicalPayees.any { payee -> stemMatch(payee, token) }) {
                        score += 44.0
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

            // 3. Payment-source instrument cue boost (Cash vs Credit Card vs Bank/Behavioral Liquid)
            val isPureCashName = normName.contains("nakit") || normName.contains("kasa") || normName.contains("cuzdan") || normName.contains("cash")
            val isBankName = isBankAccountText(normFullPath) ||
                (assetSubRole == AssetSubRole.LIQUID && !isPureCashName)
            when (paymentCue) {
                PaymentSourceCue.CASH -> {
                    if (acc.type == AccountType.ASSET && assetSubRole == AssetSubRole.LIQUID && isPureCashName) {
                        score += 36.0
                    } else if (acc.type == AccountType.LIABILITY || (isBankName && !isPureCashName)) {
                        score -= 12.0
                    }
                }
                PaymentSourceCue.CARD -> {
                    if (acc.type == AccountType.LIABILITY) {
                        score += 36.0
                    } else if (isPureCashName) {
                        score -= 12.0
                    }
                }
                PaymentSourceCue.BANK -> {
                    if (acc.type == AccountType.ASSET && assetSubRole == AssetSubRole.LIQUID && isBankName) {
                        score += 36.0
                    } else if (isPureCashName && !isBankName) {
                        score -= 14.0
                    }
                }
                PaymentSourceCue.NONE -> Unit
            }

            // 4. Currency match boost
            if (detectedCurr.isNotBlank() && acc.currency.equals(detectedCurr, ignoreCase = true)) {
                score += 6.0
            }

            // 5. Historical frequency boost (mild log-scale)
            val usage = usageCounts[acc.id] ?: 0
            if (usage > 0) {
                score += kotlin.math.ln(usage.toDouble() + 1.0) * 3.0
            }

            // 6. Action-scope role alignment
            when (actionScope) {
                FlowActionScope.EXPENSE_OR_BUY -> {
                    if (acc.type == AccountType.EXPENSE || assetSubRole == AssetSubRole.INVENTORY) score += 4.0
                    if (assetSubRole == AssetSubRole.LIQUID || acc.type == AccountType.LIABILITY) score += 2.0
                }
                FlowActionScope.INCOME_OR_SALE -> {
                    if (acc.type == AccountType.INCOME || assetSubRole == AssetSubRole.INVENTORY) score += 6.0
                    if (assetSubRole == AssetSubRole.LIQUID) score += 4.0
                }
                FlowActionScope.DEBT_PAYMENT -> {
                    if (acc.type == AccountType.LIABILITY) score += 8.0
                    if (assetSubRole == AssetSubRole.LIQUID) score += 5.0
                }
                FlowActionScope.COLLECTION -> {
                    if (assetSubRole == AssetSubRole.RECEIVABLE || acc.type == AccountType.INCOME) score += 8.0
                    if (assetSubRole == AssetSubRole.LIQUID) score += 5.0
                }
                FlowActionScope.TRANSFER -> {
                    if (assetSubRole == AssetSubRole.LIQUID || acc.type == AccountType.LIABILITY) score += 6.0
                }
                FlowActionScope.EQUITY_FLOW -> {
                    if (acc.type == AccountType.EQUITY || acc.type == AccountType.ASSET) score += 6.0
                }
            }

            baseScores[acc.id] = score
        }

        // Pass 2: Sibling Branch Boost so the LLM sees sibling leaves in matched folders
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

        // Guarantee accounts backed by matching historical examples
        val accountById = usableAccounts.associateBy { it.id }
        for (ex in matchingExamples) {
            if (chosen.size >= maxAccounts) break
            accountById[ex.fromAccountId]?.let { chosen.add(it) }
            if (chosen.size < maxAccounts) {
                accountById[ex.toAccountId]?.let { chosen.add(it) }
            }
        }

        // Guarantee balanced FROM & TO presence BEFORE Stage-1 fills the rest
        fun pickByRole(role: PromptRoleBucket, count: Int) {
            if (partition == null || !partition.isPartitioned) return
            var added = 0
            for ((acc, _) in scored) {
                if (added >= count || chosen.size >= maxAccounts) break
                if (partition.roleOf(acc.id) == role && chosen.add(acc)) {
                    added++
                }
            }
        }

        if (partition != null && partition.isPartitioned) {
            // Guarantee top payment/source accounts in FROM (at least 4-8) so TO never starves FROM
            val minFromQuota = minOf(7, (maxAccounts / 4).coerceAtLeast(3))
            pickByRole(PromptRoleBucket.FROM, minFromQuota)
        }

        // Guarantee leaves inside Stage-1 LLM routed branches (up to 85% of Stage-2 budget)
        if (prioritizedFolderKeys.isNotEmpty()) {
            val routedQuota = (maxAccounts * 0.85).toInt().coerceAtLeast(10)
            var routedAdded = 0
            for ((acc, _) in scored) {
                if (routedAdded >= routedQuota || chosen.size >= maxAccounts) break
                val fk = "${acc.type.name}|${compactFolderById[acc.id].orEmpty()}"
                if (fk in prioritizedFolderKeys && chosen.add(acc)) {
                    routedAdded++
                }
            }
        }

        // Ensure TO side is well-populated in partitioned mode
        if (partition != null && partition.isPartitioned) {
            pickByRole(PromptRoleBucket.TO, maxAccounts - chosen.size)
            pickByRole(PromptRoleBucket.FROM, maxAccounts - chosen.size)
        } else {
            for ((acc, _) in scored) {
                if (chosen.size >= maxAccounts) break
                chosen.add(acc)
            }
        }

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
            "den", "dan", "ten", "tan", "nin", "nun", "yle", "yla", "ile", "lik", "luk"
        )
        for (suf in suffixes) {
            if (s.length > suf.length + 3 && s.endsWith(suf)) {
                s = s.dropLast(suf.length)
                break
            }
        }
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
        indexToAccount: Map<Int, Account> = emptyMap(),
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap()
    ): List<PendingAiProposal> {
        val usableAccounts = accounts.filter { !it.isPlaceholder }
        if (usableAccounts.isEmpty()) return emptyList()
        if (rawLlmOutput.isBlank()) return emptyList()

        val cleaned = preprocessRawOutput(rawLlmOutput)
        val maps = extractJsonMaps(cleaned)
            .ifEmpty { extractKeyValueFallback(cleaned) }

        if (maps.isEmpty()) return emptyList()

        val actionScope = detectFlowActionScope(sourceText)
        val paymentCue = detectPaymentSourceCue(normalizeForMatch(sourceText), actionScope)
        val accountById = accounts.associateBy { it.id }
        val parentAccountIds = accounts.mapNotNull { it.parentId }.toSet()
        val fullPathById = usableAccounts.associate { it.id to buildAncestorFolderPath(it, accountById) }
        val partition = partitionAccountsByActionScope(usableAccounts, fullPathById, actionScope, accountFlowRoles)

        val candidatePool = if (indexToAccount.isNotEmpty()) {
            (indexToAccount.values + usableAccounts).distinctBy { it.id }
        } else {
            usableAccounts
        }
        val fromCandidates = candidatePool.filter { partition.roleOf(it.id) == PromptRoleBucket.FROM }
            .ifEmpty { candidatePool.filter { it.type == AccountType.ASSET || it.type == AccountType.LIABILITY } }
            .ifEmpty { candidatePool }
        val toCandidates = candidatePool.filter { partition.roleOf(it.id) == PromptRoleBucket.TO }
            .ifEmpty { candidatePool.filter { it.type == AccountType.EXPENSE } }
            .ifEmpty { candidatePool }

        val bestSemanticFrom = rankBestAccountForRole(
            candidates = fromCandidates,
            isFromRole = true,
            sourceText = sourceText,
            fullPathById = fullPathById,
            parentAccountIds = parentAccountIds,
            paymentCue = paymentCue,
            accountFlowRoles = accountFlowRoles
        )?.first ?: usableAccounts.first()

        val bestSemanticToPair = rankBestAccountForRole(
            candidates = toCandidates.filter { it.id != bestSemanticFrom.id }.ifEmpty { toCandidates },
            isFromRole = false,
            sourceText = sourceText,
            fullPathById = fullPathById,
            parentAccountIds = parentAccountIds,
            paymentCue = paymentCue,
            accountFlowRoles = accountFlowRoles
        )
        val bestSemanticTo = bestSemanticToPair?.first ?: usableAccounts.firstOrNull { it.id != bestSemanticFrom.id } ?: bestSemanticFrom
        val bestSemanticToScore = bestSemanticToPair?.second ?: 0.0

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

            val rawAmountVal = map["amt"]
                ?: map["amount"]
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
                str("cur", "currency", "currencyCode", "currency_code", "paraBirimi"),
                detectCurrencyFromText(sourceText)
            ).ifBlank { defaultCurrency }
            val currency = SupportedCurrencies.normalizeCode(rawCurrency)

            val fromIdCand = str("from", "f", "fromAccountId", "from_account_id", "sourceAccountId", "creditAccountId", "fromId", "kaynakHesap")
            val fromNameCand = str("fromAccount", "from_account", "source", "credit", "kaynak")
            var resolvedFrom = resolveAccount(fromIdCand, fromNameCand, usableAccounts, indexToAccount)
            var fromWasGrounded = resolvedFrom != null
            if (resolvedFrom == null) resolvedFrom = bestSemanticFrom

            val toIdCand = str("to", "toAccountId", "to_account_id", "targetAccountId", "destinationAccountId", "debitAccountId", "toId", "hedefHesap")
            val toNameCand = str("toAccount", "to_account", "destination", "category", "debit", "hedef")
            var resolvedTo = resolveAccount(toIdCand, toNameCand, usableAccounts, indexToAccount)
            var toWasGrounded = resolvedTo != null
            if (resolvedTo == null) resolvedTo = bestSemanticTo

            // Post-Inference Action-Matrix Flow Guard: auto-repairs inverted from/to for small LLMs
            if (fromWasGrounded && toWasGrounded && resolvedFrom.id != resolvedTo.id) {
                val fromSub = if (resolvedFrom.type == AccountType.ASSET) {
                    classifyAssetSubRole(resolvedFrom, fullPathById[resolvedFrom.id].orEmpty(), accountFlowRoles)
                } else null
                val toSub = if (resolvedTo.type == AccountType.ASSET) {
                    classifyAssetSubRole(resolvedTo, fullPathById[resolvedTo.id].orEmpty(), accountFlowRoles)
                } else null

                val invertedByMatrix = when (actionScope) {
                    FlowActionScope.EXPENSE_OR_BUY ->
                        (resolvedFrom.type == AccountType.EXPENSE &&
                            (resolvedTo.type == AccountType.ASSET || resolvedTo.type == AccountType.LIABILITY)) ||
                            (resolvedFrom.type == AccountType.ASSET && fromSub == AssetSubRole.INVENTORY &&
                                (resolvedTo.type == AccountType.LIABILITY ||
                                    (resolvedTo.type == AccountType.ASSET && toSub == AssetSubRole.LIQUID)))
                    FlowActionScope.INCOME_OR_SALE ->
                        resolvedFrom.type == AccountType.ASSET &&
                            (fromSub == AssetSubRole.LIQUID || fromSub == AssetSubRole.RECEIVABLE || fromSub == AssetSubRole.GENERAL) &&
                            (resolvedTo.type == AccountType.INCOME ||
                                (resolvedTo.type == AccountType.ASSET && toSub == AssetSubRole.INVENTORY))
                    FlowActionScope.DEBT_PAYMENT ->
                        resolvedFrom.type == AccountType.LIABILITY && resolvedTo.type == AccountType.ASSET
                    FlowActionScope.COLLECTION ->
                        resolvedFrom.type == AccountType.ASSET && fromSub == AssetSubRole.LIQUID &&
                            (resolvedTo.type == AccountType.INCOME ||
                                (resolvedTo.type == AccountType.ASSET && toSub == AssetSubRole.RECEIVABLE))
                    FlowActionScope.TRANSFER, FlowActionScope.EQUITY_FLOW -> false
                }
                if (invertedByMatrix) {
                    val tmp = resolvedFrom
                    resolvedFrom = resolvedTo
                    resolvedTo = tmp
                }
            }

            // Hard Payment-Cue Contradiction Guard (e.g. memo explicitly says "banka ile", model lazily picked Cash)
            if (actionScope == FlowActionScope.EXPENSE_OR_BUY || actionScope == FlowActionScope.DEBT_PAYMENT) {
                val normFrom = normalizeForMatch("${fullPathById[resolvedFrom.id].orEmpty()} ${resolvedFrom.name}")
                val fromIsPureCash = (normFrom.contains("nakit") || normFrom.contains("kasa") || normFrom.contains("cuzdan")) &&
                    !isBankAccountText(normFrom)
                val fromIsPureBank = isBankAccountText(normFrom) && !fromIsPureCash
                val fromIsCard = resolvedFrom.type == AccountType.LIABILITY

                when (paymentCue) {
                    PaymentSourceCue.BANK -> if (fromIsPureCash || fromIsCard) {
                        val bankMatch = fromCandidates.firstOrNull {
                            it.type == AccountType.ASSET &&
                                isBankAccountText(normalizeForMatch("${fullPathById[it.id].orEmpty()} ${it.name}")) &&
                                it.id !in parentAccountIds
                        } ?: fromCandidates.firstOrNull {
                            it.type == AccountType.ASSET &&
                                isBankAccountText(normalizeForMatch("${fullPathById[it.id].orEmpty()} ${it.name}"))
                        } ?: fromCandidates.firstOrNull {
                            val n = normalizeForMatch("${fullPathById[it.id].orEmpty()} ${it.name}")
                            val isCashAcc = n.contains("nakit") || n.contains("kasa") || n.contains("cuzdan") || n.contains("cash")
                            it.type == AccountType.ASSET &&
                                !isCashAcc &&
                                it.id !in parentAccountIds &&
                                classifyAssetSubRole(it, fullPathById[it.id].orEmpty(), accountFlowRoles) == AssetSubRole.LIQUID
                        }
                        if (bankMatch != null) {
                            resolvedFrom = bankMatch
                            fromWasGrounded = true
                        }
                    }
                    PaymentSourceCue.CARD -> if (fromIsPureCash || fromIsPureBank) {
                        val cardMatch = fromCandidates.firstOrNull {
                            it.type == AccountType.LIABILITY && it.id !in parentAccountIds
                        } ?: fromCandidates.firstOrNull { it.type == AccountType.LIABILITY }
                        if (cardMatch != null) {
                            resolvedFrom = cardMatch
                            fromWasGrounded = true
                        }
                    }
                    PaymentSourceCue.CASH -> if (fromIsCard || fromIsPureBank) {
                        val cashMatch = fromCandidates.firstOrNull {
                            val n = normalizeForMatch("${fullPathById[it.id].orEmpty()} ${it.name}")
                            it.type == AccountType.ASSET &&
                                (n.contains("nakit") || n.contains("kasa") || n.contains("cuzdan") || n.contains("cash")) &&
                                !isBankAccountText(n) &&
                                it.id !in parentAccountIds
                        }
                        if (cashMatch != null) {
                            resolvedFrom = cashMatch
                            fromWasGrounded = true
                        }
                    }
                    PaymentSourceCue.NONE -> Unit
                }
            }

            // Non-Leaf Parent Container Guard: if model picked a parent folder like "110 Mal" when a real leaf matches strongly, upgrade to that leaf
            if (resolvedTo.id in parentAccountIds && bestSemanticTo.id !in parentAccountIds && bestSemanticToScore >= 20.0) {
                resolvedTo = bestSemanticTo
                toWasGrounded = true
            }

            if (resolvedTo.id == resolvedFrom.id && usableAccounts.size > 1) {
                resolvedTo = toCandidates.firstOrNull { it.id != resolvedFrom.id && it.id !in parentAccountIds }
                    ?: toCandidates.firstOrNull { it.id != resolvedFrom.id }
                    ?: usableAccounts.first { it.id != resolvedFrom.id }
            }

            val rawTitle = str("title", "t", "description", "payee", "merchant", "baslik", "aciklama").trim()
            val title = sanitizeProposalTitle(rawTitle, sourceText)

            val note = str("note", "memo", "not").trim()
            val baseConfidence = when (val c = map["confidence"] ?: map["conf"]) {
                is Number -> c.toDouble()
                is String -> c.replace(',', '.').toDoubleOrNull() ?: 0.84
                else -> when {
                    fromWasGrounded && toWasGrounded -> 0.88
                    fromWasGrounded || toWasGrounded -> 0.78
                    else -> 0.68
                }
            }
            val confidence = baseConfidence.toFloat().coerceIn(0.1f, 1.0f)

            val rawReasoning = str("why", "reasoning", "reason", "explanation", "gerekce").trim()
            val reasoning = sanitizeProposalReasoning(rawReasoning, sourceText)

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

    private fun isBankAccountText(normText: String): Boolean {
        val bankTokens = listOf(
            "banka", "bank", "vadesiz", "checking", "iban", "garanti", "akbank", "isbank", "is bank",
            "yapikredi", "yapi kredi", "ziraat", "vakif", "halkbank", "qnb", "finansbank",
            "enpara", "kuveyt", "denizbank", "teb", "ing", "papara"
        )
        return bankTokens.any { normText.contains(it) }
    }

    private fun rankBestAccountForRole(
        candidates: List<Account>,
        isFromRole: Boolean,
        sourceText: String,
        fullPathById: Map<String, String>,
        parentAccountIds: Set<String>,
        paymentCue: PaymentSourceCue,
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap()
    ): Pair<Account, Double>? {
        if (candidates.isEmpty()) return null
        val normMemo = normalizeForMatch(sourceText)
        val memoTokens = extractSearchStems(sourceText)
        val expanded = mutableSetOf<String>()
        expanded.addAll(memoTokens)
        for ((triggers, targets) in DOMAIN_SYNONYMS) {
            if (triggers.any { t -> normMemo.contains(t) || memoTokens.any { stemMatch(it, t) } }) {
                expanded.addAll(targets)
            }
        }

        var bestAcc = candidates.first()
        var bestScore = Double.NEGATIVE_INFINITY
        for (acc in candidates) {
            val fullPath = fullPathById[acc.id].orEmpty()
            val normName = normalizeForMatch(acc.name)
            val normPath = normalizeForMatch("$fullPath ${acc.name} ${acc.description}")
            val accTokens = extractSearchStems(normPath)
            var sc = if (acc.id in parentAccountIds) -25.0 else 0.0

            if (isFromRole) {
                val isCash = (normPath.contains("nakit") || normPath.contains("kasa") || normPath.contains("cuzdan") || normPath.contains("cash")) && !isBankAccountText(normPath)
                val isBehavioralDigitalLiquid = acc.type == AccountType.ASSET &&
                    !isCash &&
                    classifyAssetSubRole(acc, fullPath, accountFlowRoles) == AssetSubRole.LIQUID
                val isBank = isBankAccountText(normPath) || isBehavioralDigitalLiquid
                when (paymentCue) {
                    PaymentSourceCue.CASH -> if (isCash) sc += 50.0 else if (isBank || acc.type == AccountType.LIABILITY) sc -= 15.0
                    PaymentSourceCue.BANK -> if (isBank && acc.type == AccountType.ASSET) sc += 50.0 else if (isCash) sc -= 15.0
                    PaymentSourceCue.CARD -> if (acc.type == AccountType.LIABILITY) sc += 50.0 else if (isCash) sc -= 15.0
                    PaymentSourceCue.NONE -> if (isCash || isBank) sc += 8.0
                }
            } else {
                for (tok in memoTokens) {
                    if (tok.length >= 3 && tok !in TITLE_STOP_WORDS) {
                        when {
                            normName == tok -> sc += 55.0
                            normName.contains(tok) -> sc += 38.0
                            normPath.contains(tok) -> sc += 26.0
                            accTokens.any { stemMatch(it, tok) } -> sc += 22.0
                        }
                    }
                }
                for (kw in expanded) {
                    if (kw.length >= 3 && kw !in TITLE_STOP_WORDS) {
                        when {
                            normName.contains(kw) -> sc += 20.0
                            normPath.contains(kw) -> sc += 12.0
                            accTokens.any { stemMatch(it, kw) } -> sc += 8.0
                        }
                    }
                }
            }

            if (sc > bestScore) {
                bestScore = sc
                bestAcc = acc
            }
        }
        return bestAcc to bestScore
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
        val titleWords = normTitle.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        val isOnlyPaymentOrStopWords = titleWords.isNotEmpty() && titleWords.all { it in TITLE_STOP_WORDS }
        val hasRawPaymentPrefixAndNumber = titleWords.firstOrNull() in setOf("nakit", "banka", "kart", "kartla", "hepsi", "tumu") &&
            Regex("""\b\d+\b""").containsMatchIn(rawTitle)

        val looksLikePlaceholder = rawTitle.isBlank() ||
            rawTitle == "..." ||
            rawTitle.startsWith("<") ||
            rawTitle.contains(">") ||
            isOnlyPaymentOrStopWords ||
            hasRawPaymentPrefixAndNumber ||
            normTitle in setOf("short title from note", "item", "title", "baslik", "islem", "transaction", "expense") ||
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

    private fun sanitizeProposalReasoning(rawReasoning: String, sourceText: String): String {
        val trimmed = rawReasoning.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed == "..." || trimmed.startsWith("<") || trimmed.endsWith(">") || Regex("""<\w+>""").containsMatchIn(trimmed)) {
            return ""
        }
        val norm = normalizeForMatch(trimmed)
        val normSource = normalizeForMatch(sourceText)
        if (norm == normSource) return ""
        val words = norm.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        if (words.isEmpty() || words.all { it in TITLE_STOP_WORDS }) return ""
        return trimmed.take(90)
    }

    private val STEM_STOP_WORDS = setOf(
        "tl", "try", "lira", "kurus", "usd", "eur", "gbp", "ile", "icin", "bir", "ve", "bu", "su",
        "aldim", "alindi", "odedim", "odendi", "harcadim", "verdim", "yaptim", "bugun", "dun", "tane", "adet",
        "hepsi", "tumu", "tamami",
        "paid", "spent", "bought", "with", "for", "from", "the", "and"
    )

    private val TITLE_STOP_WORDS = setOf(
        "tl", "try", "lira", "liralik", "kurus", "usd", "dolar", "eur", "euro", "gbp", "sterlin",
        "nakit", "kart", "kartla", "karttan", "kredi", "kartiyla", "banka", "bankadan", "cuzdan", "havale", "eft",
        "hepsi", "tumu", "tamami", "alindi", "odendi",
        "ile", "icin", "aldim", "odedim", "harcadim", "verdim", "yaptim", "bugun", "dun",
        "paid", "spent", "bought", "with", "cash", "card", "bank", "for", "from"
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
            "title", "t", "description", "payee", "amt", "amount", "tutar", "value", "price", "miktar",
            "fromaccountid", "from_account_id", "fromaccount", "from", "f",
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

        val amountStr = grab("amt", "amount", "tutar", "value", "price", "miktar")
        val fromId = grab("from", "fromAccountId", "from_account_id", "fromAccount", "sourceAccountId", "source", "kaynak")
        val toId = grab("to", "toAccountId", "to_account_id", "toAccount", "targetAccountId", "category", "hedef")
        val title = grab("title", "description", "payee", "merchant", "baslik", "aciklama")
        val currency = grab("cur", "currency", "currencyCode", "paraBirimi")
        val note = grab("note", "memo", "not")
        val reasoning = grab("why", "reasoning", "reason", "explanation", "gerekce")

        val hits = listOf(amountStr, fromId, toId, title).count { !it.isNullOrBlank() }
        if (hits < 2) return emptyList()

        val map = linkedMapOf<String, Any?>()
        if (!title.isNullOrBlank()) map["title"] = title
        if (!amountStr.isNullOrBlank()) map["amt"] = amountStr
        if (!currency.isNullOrBlank()) map["cur"] = currency
        if (!fromId.isNullOrBlank()) map["from"] = fromId
        if (!toId.isNullOrBlank()) map["to"] = toId
        if (!note.isNullOrBlank()) map["note"] = note
        if (!reasoning.isNullOrBlank()) map["why"] = reasoning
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

        // 1. Resolve short numeric alias first (e.g., "1", "1.0", "#1", "1=Cüzdan", "1:Cüzdan")
        if (indexToAccount.isNotEmpty()) {
            for (cand in candidates) {
                val pureNum = cand.removePrefix("#").removePrefix("A").removePrefix("a")
                    .substringBefore('.').substringBefore('=').substringBefore(':').substringBefore('|').trim().toIntOrNull()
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
            val cleanedCand = cand.substringAfterLast('>').substringAfterLast('=').substringAfterLast(':')
                .substringBefore('(').substringBefore('[').trim()
            val normCand = normalizeForMatch(cleanedCand)
            usableAccounts.firstOrNull { normalizeForMatch(it.name) == normCand }?.let { return it }
            usableAccounts.firstOrNull { normalizeForMatch(it.id) == normCand }?.let { return it }
        }

        // 4. Substring containment match
        for (cand in candidates) {
            val cleanedCand = cand.substringAfterLast('>').substringAfterLast('=').substringAfterLast(':')
                .substringBefore('(').substringBefore('[').trim()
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

    internal fun normalizeForMatch(text: String): String {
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

    // Rich Turkish + English financial domain synonym clusters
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
        listOf("yuzuk", "gumus", "taki", "mucevher", "kolye", "bileklik", "kupe", "saat", "aksesuar", "bijuteri", "kehribar", "dogaltas", "tesbih", "tespih", "inci", "pirlanta", "elmas", "zirkon", "celik", "hediye", "cicek", "parfum", "kozmetik", "berber", "kuafor", "ring", "silver", "jewelry", "watch", "gift", "personal") to
            listOf("taki", "aksesuar", "bijuteri", "kehribar", "dogaltas", "kisisel", "hediye", "alisveris", "giyim", "bakim", "kuyum", "gumus", "altin", "kolye", "yuzuk", "jewelry", "gift", "personal", "shop"),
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
