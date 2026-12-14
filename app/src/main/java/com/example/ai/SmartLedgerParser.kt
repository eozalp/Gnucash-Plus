package com.example.ai

import com.example.data.local.MerchantRuleEntity
import com.example.data.repository.HistoricalLedgerExample
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.PendingAiProposal
import com.example.model.SupportedCurrencies
import com.example.ui.i18n.AppLanguage
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToLong

enum class FlowActionScope {
    EXPENSE_OR_BUY,
    INCOME_OR_SALE,
    DEBT_PAYMENT,
    COLLECTION,
    TRANSFER,
    EQUITY_FLOW
}

enum class ParseInputStyle {
    SHORTHAND_SYNTAX,
    NATURAL_SPEECH
}

data class BudgetRemainderInfo(
    val budgetCents: Long,
    val allocatedCents: Long,
    val remainingCents: Long,
    val currencyCode: String,
    val sourceLabel: String = ""
)

data class SmartParseResult(
    val proposals: List<PendingAiProposal>,
    val style: ParseInputStyle,
    val mathEvaluations: List<InlineMathEvaluation> = emptyList(),
    val resolvedDate: ResolvedDateSigil? = null,
    val budgetRemainder: BudgetRemainderInfo? = null,
    val errorTr: String? = null,
    val errorEn: String? = null
) {
    val isSuccess: Boolean get() = proposals.isNotEmpty()
    fun errorMessage(language: AppLanguage): String? =
        if (language == AppLanguage.TURKISH) errorTr else errorEn
}

data class SmartSyntaxExample(
    val syntax: String,
    val descTr: String,
    val descEn: String
)

/**
 * Deterministic, 0ms, 0 MB RAM Bilingual Ledger Parser (Turkish & English).
 *
 * Supports BOTH:
 * 1. **Concise Shorthand Syntax** (100% unambiguous, works with arbitrarily deep nested accounts):
 *    - Flow arrows:      `nakit -> yemek 450`  |  `cash -> groceries 85$`  |  `yemek <- kart 450`
 *    - Nested paths:     `banka -> 110 mal>yüzük 700`  |  `card -> travel>flights 420 eur`
 *    - Source tag (`@`): `@nakit 700 yüzük + 800 kolye, @banka 600 yemek`
 *    - Target tag (`#`): `450 migros @kart #market`  |  `5000 maaş #banka`
 *    - Memo note (`//`): `450 migros @kart // haftalık mutfak`
 *    - Intent prefix:    `+5000 maaş @banka` (income) | `transfer 5000 banka -> nakit`
 * 2. **Natural Everyday Speech (TR & EN)** with zero domain hardcoding:
 *    - Single items:     `500 lira ekmek`, `Starbucks 185 TL`, `paid 45$ uber by card`
 *    - Multi-item lists: `hepsi nakit ile alındı. 3000 gümüş yüzük 4000 kolye 400 bijuteri`
 *    - Mixed sources:    `nakit ile 500 un 300 şeker ve banka ile 1200 elektrik faturası`
 *                        `cash 40 groceries 15 coffee and by card 80 fuel`
 *    - Split payments:   `5000 TL yüzük, 3000 nakit 2000 kartla`
 *                        `1000 market yarısı kart kalanı nakit`
 *                        `1000 dinner 300 cash rest card`
 *    - Universal Chart-of-Accounts grounding via behavioral ledger roles (`accountFlowRoles`),
 *      12-level nested path matching, Learned Merchant Memory, historical payee signatures,
 *      Turkish/English stemming, and typo-tolerant fuzzy matching.
 */
object SmartLedgerParser {

    const val AUTO_RECORD_CONFIDENCE_THRESHOLD = 0.90f

    val SYNTAX_EXAMPLES_TR: List<SmartSyntaxExample> = listOf(
        SmartSyntaxExample(
            syntax = "450 #market",
            descTr = "En hızlı giriş: tutar #hedef (varsayılan kaynak)",
            descEn = "Fastest entry: amount #target (default source)"
        ),
        SmartSyntaxExample(
            syntax = "@banka -> 850 #diğer + 440 #elektrik",
            descTr = "1 kaynaktan çoklu hedef (val #hedef)",
            descEn = "1 source to multiple targets (val #target)"
        ),
        SmartSyntaxExample(
            syntax = "2000 @banka -> 850 #diğer + ? #giysi",
            descTr = "Bütçe + (?) otomatik kalan hesaplama",
            descEn = "Budget + (?) automatic remainder calculation"
        ),
        SmartSyntaxExample(
            syntax = "@banka -> 850 #diğer + 440 #elektrik : @kart -> 8400 #giysi",
            descTr = "(:) ile aynı satırda çoklu kaynak bloğu",
            descEn = "Multiple source blocks on one line with (:)"
        ),
        SmartSyntaxExample(
            syntax = "3000 @nakit + ? @kart -> 5000 #giysi",
            descTr = "Çoklu kaynak + otomatik kalan (?) (N ➔ 1)",
            descEn = "Multi-source split + auto remainder (?) (N ➔ 1)"
        ),
        SmartSyntaxExample(
            syntax = "@banka -> 3x1250 #\"110 Mal>Yüzük\" ^dün / Toptan // Fiş #42",
            descTr = "Alt hesap (>), çarpma, tarih (^), açıklama (/), not (//)",
            descEn = "Sub-account (>), inline math, date (^), description (/), note (//)"
        ),
        SmartSyntaxExample(
            syntax = "+50000 #maaş -> @banka ^bugün / Aralık Maaşı",
            descTr = "Gelir girişi (+), tarih (^) ve özel açıklama (/)",
            descEn = "Income entry (+), date (^) and custom description (/)"
        )
    )

    val SYNTAX_EXAMPLES_EN: List<SmartSyntaxExample> = listOf(
        SmartSyntaxExample(
            syntax = "85$ #groceries / Weekly run // Trader Joe's",
            descTr = "Tek işlem: tutar #hedef / açıklama // not",
            descEn = "Fastest entry: amount #target / description // note"
        ),
        SmartSyntaxExample(
            syntax = "@cash -> 40 #groceries + 15 #coffee",
            descTr = "1 kaynaktan çoklu hedef (1 ➔ N)",
            descEn = "1 source to multiple targets (val #target)"
        ),
        SmartSyntaxExample(
            syntax = "2000 @bank -> 1200 #rent + ? #utilities",
            descTr = "Bütçe dağıtımı: kalan (?) otomatik",
            descEn = "Budget split: remaining (?) auto-calculated"
        ),
        SmartSyntaxExample(
            syntax = "@bank -> 45 #utilities : @card -> 120 #clothes + 35 #coffee",
            descTr = "(:) ile çoklu kaynak bloğu",
            descEn = "Multiple source blocks separated with (:)"
        ),
        SmartSyntaxExample(
            syntax = "300 @cash + ? @card -> 1000 #dinner",
            descTr = "Çoklu kaynak + otomatik kalan (?)",
            descEn = "Multi-source split + auto remainder (?) (N ➔ 1)"
        ),
        SmartSyntaxExample(
            syntax = "@card -> 2x210 eur #\"travel>flights\" ^yesterday / Berlin // Window",
            descTr = "Alt hesap (>), çarpma, tarih (^), açıklama (/), not (//)",
            descEn = "Sub-account (>), inline math, date (^), description (/), note (//)"
        ),
        SmartSyntaxExample(
            syntax = "+3500 #salary -> @checking ^today / December Pay",
            descTr = "Gelir girişi (+), tarih (^) ve açıklama (/)",
            descEn = "Income entry (+), date (^) and custom description (/)"
        )
    )

    fun examplesFor(language: AppLanguage): List<SmartSyntaxExample> =
        if (language == AppLanguage.TURKISH) SYNTAX_EXAMPLES_TR else SYNTAX_EXAMPLES_EN

    private enum class AssetSubRole { LIQUID, INVENTORY, RECEIVABLE, GENERAL }
    private enum class PaymentSourceCue { NONE, CASH, CARD, BANK }
    private enum class RoleBucket { FROM, TO, SHARED }

    private data class ScopePartition(
        val scope: FlowActionScope,
        val isPartitioned: Boolean,
        val roleById: Map<String, RoleBucket>,
        val assetRoleById: Map<String, AssetSubRole>
    ) {
        fun roleOf(id: String): RoleBucket = roleById[id] ?: RoleBucket.SHARED
    }

    private data class MonetaryToken(
        val range: IntRange,
        val raw: String,
        val value: Double
    )

    private data class ParsedClause(
        val rawClause: String,
        val amountCents: Long,
        val currencyCode: String,
        val explicitFromHint: String? = null,
        val explicitToHint: String? = null,
        val explicitScope: FlowActionScope? = null,
        val note: String = "",
        val titleHint: String? = null,
        val explicitDescription: String? = null,
        val isShorthand: Boolean = false,
        val explicitTimestampMs: Long? = null
    )

    private data class AccountIndexEntry(
        val account: Account,
        val fullPath: String,
        val compactPath: String,
        val normName: String,
        val normPath: String,
        val pathTokens: List<String>,
        val isParentContainer: Boolean,
        val historicalPayees: List<String>
    )

    // Regexes
    private val DATE_TOKEN_REGEX = Regex("""\b\d{1,2}[./-]\d{1,2}[./-]\d{2,4}\b""")
    private val MONEY_NUMBER_REGEX = Regex("""(?<![\p{L}\p{N}])\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,6})?(?!(?:[.,]\d|\d))|(?<![\p{L}\p{N}])\d+(?:[.,]\d{1,6})?(?!(?:[.,]\d|\d))""")
    private val NON_MONEY_UNIT_AFTER_REGEX = Regex(
        """^\s*(?:adet|tane|kisi|kişi|parca|parça|gun|gün|ay|yil|yıl|taksit|saat|dakika|yas|yaş|kat|no|numara|pcs|items|days|months)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE
    )
    private val CURRENCY_CONNECTOR_ONLY_REGEX = Regex(
        """^[\s,;:\-+&]*(?:tl|try|lira|liralik|liralık|kurus|kuruş|usd|dolar|eur|euro|gbp|sterlin|altin|altın|gram|₺|\$|€|£|ve|ile|and)?[\s,;:\-+&]*$""",
        RegexOption.IGNORE_CASE
    )
    private val SHARED_PAYMENT_CUE_REGEX = Regex(
        """\b(?:hepsi|tumu|tümü|tamami|tamamı|nakit|kart|kartla|karttan|kredi|banka|cuzdan|cüzdan|havale|eft|cash|card|bank|all|paid)\b|@[\wçğıöşüÇĞİÖŞÜ\-">]+""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_PAYMENT_SWITCH_REGEX = Regex(
        """(?:\s+|,\s*|\.\s+)((?:hepsi\s+|t[üu]m[üu]\s+)?(?:@(?:"[^"]+"|[^\s,;+]+)|kredi\s+kart[ıi](?:yla|\s+ile)?|kartla|karttan|kart\s+ile|banka(?:dan|\s+ile)?|nakit(?:\s+ile)?|elden|havale(?:\s+ile)?|eft(?:\s+ile)?|c[üu]zdan(?:dan|\s+ile)?|with\s+cash|with\s+card|by\s+bank|by\s+card|cash|bank|card))\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val AT_TAG_REGEX = Regex("""@(?:"([^"]+)"|([^\s,;+/:]+))""")
    private val HASH_TAG_REGEX = Regex("""#(?:"([^"]+)"|([^\s,;+/:]+))""")
    private val FORWARD_ARROW_REGEX = Regex("""\s*(?:->|=>|➔)\s*""")
    private val REVERSE_ARROW_REGEX = Regex("""\s*(?:<-|<=|←)\s*""")
    private val TRAILING_CONJ_REGEX = Regex("""(?:\s+(?:ve|ile|and|plus|ayr[ıi]ca)|\s*\+)\s*$""", RegexOption.IGNORE_CASE)
    private val LEADING_CONJ_REGEX = Regex("""^(?:(?:ve|and)\s+|\+\s*)""", RegexOption.IGNORE_CASE)

    // Main entry point
    fun parse(
        memoId: String,
        text: String,
        accounts: List<Account>,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        language: AppLanguage = AppLanguage.TURKISH,
        merchantRules: List<MerchantRuleEntity> = emptyList(),
        accountUsageCounts: Map<String, Int> = emptyMap(),
        historicalExamples: List<HistoricalLedgerExample> = emptyList(),
        accountKeywords: Map<String, List<String>> = emptyMap(),
        accountFlowRoles: Map<String, Pair<Int, Int>> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): SmartParseResult {
        val raw = text.trim()
        if (raw.isBlank()) {
            return SmartParseResult(
                proposals = emptyList(),
                style = ParseInputStyle.NATURAL_SPEECH,
                errorTr = "Boş giriş — tutar ve açıklama yazın veya söyleyin.",
                errorEn = "Empty input — type or speak an amount and description."
            )
        }

        val usableAccounts = accounts.filter { !it.isPlaceholder && !it.isHidden }
            .ifEmpty { accounts.filter { !it.isPlaceholder } }
        if (usableAccounts.isEmpty()) {
            return SmartParseResult(
                proposals = emptyList(),
                style = ParseInputStyle.NATURAL_SPEECH,
                errorTr = "Hesap planında işlem yapılabilecek hesap bulunamadı.",
                errorEn = "No eligible accounts found in Chart of Accounts."
            )
        }

        // Pre-index the Chart of Accounts once (up to 12 levels deep!)
        val accountById = accounts.associateBy { it.id }
        val parentIds = accounts.mapNotNull { it.parentId }.toSet()
        val index = usableAccounts.map { acc ->
            val fullPath = buildAncestorFolderPath(acc, accountById)
            val compactPath = buildCompactFolderPath(acc, accountById)
            val normName = normalizeText(acc.name)
            val normPath = normalizeText("$fullPath ${acc.name} ${acc.description}")
            AccountIndexEntry(
                account = acc,
                fullPath = fullPath,
                compactPath = compactPath,
                normName = normName,
                normPath = normPath,
                pathTokens = extractSearchStems(normPath),
                isParentContainer = acc.id in parentIds,
                historicalPayees = accountKeywords[acc.id].orEmpty()
            )
        }
        val indexById = index.associateBy { it.account.id }

        // Split into independent flow blocks on `\n`, `;`, or `:` (source-block separator outside quotes/times)
        val majorBlocks = splitMajorFlowBlocks(raw)
        val allMathEvaluations = mutableListOf<InlineMathEvaluation>()
        var primaryResolvedDate: ResolvedDateSigil? = null
        var activeResolvedDate: ResolvedDateSigil? = null
        val clausesWithTimestamps = mutableListOf<Pair<ParsedClause, Long>>()
        var lastBlockBudgetRemainder: BudgetRemainderInfo? = null

        var inheritedSource: String? = null
        for ((blockText, isExplicitSourceBoundary) in majorBlocks) {
            if (isExplicitSourceBoundary) {
                // `:` starts an independent transaction block — never bleed previous block's `@source` or `^date`
                inheritedSource = null
                activeResolvedDate = null
            }

            // Detect per-leg `/` descriptions, `//` notes, or `^date` sigils inside `+`-delimited blocks
            // (e.g. `@banka -> 450 #market / haftalık + 2*60 #kahve / arkadaş` or `800 yemek ^bugun + 200 yol ^dun`)
            val firstNoteIdx = findNoteDoubleSlashIndex(blockText)
            val hasPerLegNote = firstNoteIdx >= 0 && hasTopLevelSplitPlusAfter(blockText, firstNoteIdx + 2)
            val blockBeforeTrailingNote = if (firstNoteIdx >= 0 && !hasPerLegNote) {
                blockText.substring(0, firstNoteIdx).trim()
            } else {
                blockText
            }
            val blockTrailingNote = if (firstNoteIdx >= 0 && !hasPerLegNote) {
                blockText.substring(firstNoteIdx + 2).trim()
            } else {
                ""
            }
            val firstSlashIdx = findDescriptionSlashIndex(blockBeforeTrailingNote)
            val hasPerLegSlash = firstSlashIdx >= 0 && hasTopLevelSplitPlusAfter(blockBeforeTrailingNote, firstSlashIdx + 1)
            val hasPerLegDate = blockBeforeTrailingNote.contains('^') && hasTopLevelSplitPlusAfter(blockBeforeTrailingNote, 0)

            val sub: List<ParsedClause>
            val lineBodyForBudget: String
            if (hasPerLegNote || hasPerLegSlash || hasPerLegDate) {
                val (perLegClauses, cleanRebuiltBody, perLegDate) = parseBlockWithPerLegSuffixes(
                    blockBody = blockBeforeTrailingNote,
                    defaultCurrency = defaultCurrency,
                    sharedTrailingNote = blockTrailingNote,
                    inheritedSourceHint = inheritedSource,
                    nowMs = nowMs,
                    mathOut = allMathEvaluations
                )
                if (perLegDate != null) {
                    if (primaryResolvedDate == null) primaryResolvedDate = perLegDate
                    activeResolvedDate = perLegDate
                }
                sub = perLegClauses
                lineBodyForBudget = cleanRebuiltBody
            } else {
                val (blockBodyForDate, blockDesc, _) = extractDescriptionAndNote(blockBeforeTrailingNote)
                val (lineNoDate, lineDate) = SmartDateParser.extractDateSigil(blockBodyForDate, nowMs)
                if (lineDate != null) {
                    if (primaryResolvedDate == null) primaryResolvedDate = lineDate
                    activeResolvedDate = lineDate
                }
                val lineMath = InlineMathEvaluator.preprocessInlineMath(lineNoDate)
                allMathEvaluations.addAll(lineMath.evaluations)
                val lineBody = lineMath.resolvedText
                val lineTags = AT_TAG_REGEX.findAll(lineBody).map { matchTagValue(it) }.toList()
                if (lineTags.isNotEmpty() && majorBlocks.size >= 2 && !isExplicitSourceBoundary) {
                    inheritedSource = lineTags.first()
                }
                sub = splitSingleLineIntoClauses(lineBody, defaultCurrency, blockTrailingNote, inheritedSource)
                    .map { cl ->
                        if (!blockDesc.isNullOrBlank()) cl.copy(explicitDescription = blockDesc) else cl
                    }
                lineBodyForBudget = lineBody
            }
            val lineTs = activeResolvedDate?.timestampMs ?: nowMs
            sub.forEach { cl -> clausesWithTimestamps.add(cl to (cl.explicitTimestampMs ?: lineTs)) }

            lastBlockBudgetRemainder = computeBudgetRemainderForBlock(lineBodyForBudget, sub, defaultCurrency)
        }

        if (clausesWithTimestamps.isEmpty()) {
            return SmartParseResult(
                proposals = emptyList(),
                style = if (looksLikeShorthand(raw)) ParseInputStyle.SHORTHAND_SYNTAX else ParseInputStyle.NATURAL_SPEECH,
                mathEvaluations = allMathEvaluations,
                resolvedDate = primaryResolvedDate,
                errorTr = "Geçerli bir tutar algılanamadı. Örnek: '@banka -> 450 #market / Öğle // Fiş'",
                errorEn = "No valid amount detected. Example: '@bank -> 85 #groceries / Lunch // Receipt'"
            )
        }

        val anyShorthand = clausesWithTimestamps.any { it.first.isShorthand } || looksLikeShorthand(raw)

        val proposals = clausesWithTimestamps.map { (clause, clauseTs) ->
            resolveClauseToProposal(
                memoId = memoId,
                originalInput = raw,
                clause = clause,
                index = index,
                indexById = indexById,
                defaultCurrency = defaultCurrency,
                language = language,
                merchantRules = merchantRules,
                usageCounts = accountUsageCounts,
                historicalExamples = historicalExamples,
                accountFlowRoles = accountFlowRoles,
                nowMs = clauseTs
            )
        }

        return SmartParseResult(
            proposals = proposals,
            style = if (anyShorthand) ParseInputStyle.SHORTHAND_SYNTAX else ParseInputStyle.NATURAL_SPEECH,
            mathEvaluations = allMathEvaluations,
            resolvedDate = primaryResolvedDate,
            budgetRemainder = lastBlockBudgetRemainder
        )
    }

    /**
     * Extracts a clean normalized merchant/item keyword from a confirmed transaction title
     * to teach Learned Merchant Memory.
     */
    fun extractMerchantKeyword(title: String): String {
        val norm = normalizeText(title)
        val tokens = norm.split(Regex("""\s+"""))
            .map { it.trim('\'', '"', '.', ',', '-', ':', ';') }
            .filter { it.length >= 3 && it !in STOP_WORDS && !it.all { ch -> ch.isDigit() } }
        return tokens.take(2).joinToString(" ").trim()
    }

    // -------------------------------------------------------------------------
    // 1. Clause Splitting (Shorthand + Multi-item + Split-Payment + Spoken)
    // -------------------------------------------------------------------------

    private val PURE_MATH_DIVISOR_TOKEN = Regex("""^(?:\(+)?\d+(?:[.,]\d+)?%?(?:\)+)?(?:[+\-−*×÷]\d+(?:[.,]\d+)?%?)*$""")

    /**
     * Finds the first `//` note marker outside quotes and URLs (`http://`, `https://`).
     */
    fun findNoteDoubleSlashIndex(text: String): Int {
        var inQuotes = false
        var i = 0
        while (i < text.length - 1) {
            val ch = text[i]
            if (ch == '"') {
                inQuotes = !inQuotes
            } else if (!inQuotes && ch == '/' && text[i + 1] == '/') {
                if (i > 0 && text[i - 1] == ':') {
                    i += 2
                    continue
                }
                return i
            }
            i++
        }
        return -1
    }

    /**
     * Finds the first single `/` description marker outside quotes, `//`, dates (`15/03`),
     * tight division (`100/2`), and spaced numeric division (`100 / 2`).
     */
    fun findDescriptionSlashIndex(text: String, endExclusive: Int = text.length): Int {
        val limit = endExclusive.coerceIn(0, text.length)
        var inQuotes = false
        var i = 0
        while (i < limit) {
            val ch = text[i]
            if (ch == '"') {
                inQuotes = !inQuotes
            } else if (!inQuotes && ch == '/') {
                if (i + 1 < limit && text[i + 1] == '/') {
                    // Hit `//` note marker — stop scanning for description
                    return -1
                }
                val precededByBoundary = i == 0 || text[i - 1].isWhitespace()
                if (precededByBoundary) {
                    // Guard spaced numeric division like `100 / 2` or `(500+100) / 3`
                    var prevIdx = i - 1
                    while (prevIdx >= 0 && text[prevIdx].isWhitespace()) prevIdx--
                    val prevChar = if (prevIdx >= 0) text[prevIdx] else null
                    val prevLooksNumeric = prevChar != null && (prevChar.isDigit() || prevChar == ')' || prevChar == '%')
                    if (prevLooksNumeric) {
                        val after = text.substring(i + 1, limit).trimStart()
                        val nextTok = after.takeWhile { !it.isWhitespace() }
                        if (nextTok.isNotEmpty() && PURE_MATH_DIVISOR_TOKEN.matches(nextTok)) {
                            i++
                            continue
                        }
                    }
                    return i
                }
            }
            i++
        }
        return -1
    }

    /**
     * Returns the index where either `/ description` or `// note` begins, or `-1` if neither exists.
     */
    fun findFirstSuffixIndex(text: String): Int {
        val noteIdx = findNoteDoubleSlashIndex(text)
        val limit = if (noteIdx >= 0) noteIdx else text.length
        val descIdx = findDescriptionSlashIndex(text, limit)
        return when {
            descIdx >= 0 -> descIdx
            noteIdx >= 0 -> noteIdx
            else -> -1
        }
    }

    /**
     * Splits an entry into `(body, explicitDescription, explicitNote)`.
     * `/` starts the Description (Açıklama / transaction title), `//` starts the Note (Not / memo).
     */
    fun extractDescriptionAndNote(text: String): Triple<String, String?, String> {
        val noteIdx = findNoteDoubleSlashIndex(text)
        val beforeNote = if (noteIdx >= 0) text.substring(0, noteIdx) else text
        val note = if (noteIdx >= 0) text.substring(noteIdx + 2).trim() else ""
        val descIdx = findDescriptionSlashIndex(beforeNote)
        return if (descIdx >= 0) {
            val body = beforeNote.substring(0, descIdx).trim()
            val desc = beforeNote.substring(descIdx + 1).trim().takeIf { it.isNotBlank() }
            Triple(body, desc, note)
        } else {
            Triple(beforeNote.trim(), null, note)
        }
    }

    private val LEADING_BUDGET_COLON_ONLY_REGEX =
        Regex("""^\s*\d+(?:[.,]\d+)?\s*(?:₺|\$|€|£|tl|try|usd|eur|gbp)?\s*$""", RegexOption.IGNORE_CASE)

    /**
     * Splits input into independent flow blocks on `\n`, `;`, and top-level `:` (the source-block separator).
     * Returns pairs of `(blockText, isColonSourceBoundary)`.
     * Preserves quotes, clock times (`14:30`), URLs (`https://`), leading total prefixes (`5000: ...`),
     * and prose colons inside `// notes` unless followed by a new `@source` or amount block.
     */
    internal fun splitMajorFlowBlocks(raw: String): List<Pair<String, Boolean>> {
        val out = mutableListOf<Pair<String, Boolean>>()
        val cur = StringBuilder()
        var inQuotes = false
        var inDoubleSlashNote = false
        var startedByColon = false
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '"') {
                inQuotes = !inQuotes
                cur.append(ch)
                i++
                continue
            }
            if (!inQuotes && ch == '/' && i + 1 < raw.length && raw[i + 1] == '/') {
                if (i == 0 || raw[i - 1] != ':') {
                    inDoubleSlashNote = true
                }
                cur.append("//")
                i += 2
                continue
            }
            if (!inQuotes && (ch == '\n' || ch == ';')) {
                val seg = cur.toString().trim()
                if (seg.isNotBlank()) out.add(seg to startedByColon)
                cur.clear()
                inDoubleSlashNote = false
                startedByColon = false
                i++
                continue
            }
            if (!inQuotes && ch == ':') {
                val prevChar = if (i > 0) raw[i - 1] else null
                val nextChar = if (i + 1 < raw.length) raw[i + 1] else null
                val isTime = prevChar != null && prevChar.isDigit() && nextChar != null && nextChar.isDigit()
                val isUrl = i + 2 < raw.length && raw[i + 1] == '/' && raw[i + 2] == '/'
                val curStr = cur.toString()
                val isLeadingBudgetPrefix = LEADING_BUDGET_COLON_ONLY_REGEX.matches(curStr)
                val afterColonTrimmed = raw.substring(i + 1).trimStart()
                val isNewBlockInsideNote = inDoubleSlashNote &&
                    (prevChar?.isWhitespace() == true) &&
                    (afterColonTrimmed.startsWith("@") || afterColonTrimmed.firstOrNull()?.isDigit() == true)

                if (!isTime && !isUrl && !isLeadingBudgetPrefix && (!inDoubleSlashNote || isNewBlockInsideNote)) {
                    val seg = curStr.trim()
                    if (seg.isNotBlank()) out.add(seg to startedByColon)
                    cur.clear()
                    inDoubleSlashNote = false
                    startedByColon = true
                    i++
                    continue
                }
            }
            cur.append(ch)
            i++
        }
        val tail = cur.toString().trim()
        if (tail.isNotBlank()) out.add(tail to startedByColon)
        return out
    }

    /**
     * Returns true if [text] contains a top-level split `+` (outside quotes & parens and not tight `100+200` math)
     * at or after [fromIndex].
     */
    private fun hasTopLevelSplitPlusAfter(text: String, fromIndex: Int): Boolean {
        var inQuotes = false
        var parenDepth = 0
        for (i in text.indices) {
            val ch = text[i]
            if (ch == '"') {
                inQuotes = !inQuotes
                continue
            }
            if (inQuotes) continue
            if (ch == '(') {
                parenDepth++
                continue
            }
            if (ch == ')') {
                if (parenDepth > 0) parenDepth--
                continue
            }
            if (i >= fromIndex && parenDepth == 0 && ch == '+') {
                val prev = text.getOrNull(i - 1)
                val next = text.getOrNull(i + 1)
                val isTightMath = prev != null && next != null &&
                    (prev.isDigit() || prev == ')' || prev == '%') &&
                    (next.isDigit() || next == '(')
                if (!isTightMath) return true
            }
        }
        return false
    }

    /**
     * Splits a block on top-level split `+` separators while preserving quotes, parentheses, and tight `100+200` math.
     */
    private fun splitTopLevelPlusLegs(text: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var parenDepth = 0
        for (i in text.indices) {
            val ch = text[i]
            if (ch == '"') {
                inQuotes = !inQuotes
                cur.append(ch)
                continue
            }
            if (!inQuotes) {
                if (ch == '(') parenDepth++
                else if (ch == ')' && parenDepth > 0) parenDepth--
                else if (parenDepth == 0 && ch == '+') {
                    val prev = text.getOrNull(i - 1)
                    val next = text.getOrNull(i + 1)
                    val isTightMath = prev != null && next != null &&
                        (prev.isDigit() || prev == ')' || prev == '%') &&
                        (next.isDigit() || next == '(')
                    if (!isTightMath) {
                        val seg = cur.toString().trim()
                        if (seg.isNotBlank()) out.add(seg)
                        cur.clear()
                        continue
                    }
                }
            }
            cur.append(ch)
        }
        val tail = cur.toString().trim()
        if (tail.isNotBlank()) out.add(tail)
        return out
    }

    /**
     * Extracts per-leg `/ description`, `// note`, `^date`, and inline math inside `+`-separated blocks such as
     * `@banka -> 450 #market / haftalık // fiş1 + 2*60 #kahve / arkadaşla // fiş2` before delegating the clean body.
     */
    private fun parseBlockWithPerLegSuffixes(
        blockBody: String,
        defaultCurrency: String,
        sharedTrailingNote: String,
        inheritedSourceHint: String?,
        nowMs: Long,
        mathOut: MutableList<InlineMathEvaluation>
    ): Triple<List<ParsedClause>, String, ResolvedDateSigil?> {
        val rawParts = splitTopLevelPlusLegs(blockBody)
        var resolvedDate: ResolvedDateSigil? = null
        if (rawParts.size < 2) {
            val (clean, desc, legNote) = extractDescriptionAndNote(blockBody)
            val (noDate, dSigil) = SmartDateParser.extractDateSigil(clean, nowMs)
            if (dSigil != null) resolvedDate = dSigil
            val mathRes = InlineMathEvaluator.preprocessInlineMath(noDate)
            mathOut.addAll(mathRes.evaluations)
            val effNote = legNote.ifBlank { sharedTrailingNote }
            val clauses = splitSingleLineIntoClauses(mathRes.resolvedText, defaultCurrency, effNote, inheritedSourceHint)
                .map { if (!desc.isNullOrBlank()) it.copy(explicitDescription = desc) else it }
            return Triple(clauses, mathRes.resolvedText, resolvedDate)
        }

        val cleanedParts = mutableListOf<String>()
        val partDescs = mutableListOf<String?>()
        val partNotes = mutableListOf<String>()
        val partDates = mutableListOf<ResolvedDateSigil?>()
        for (part in rawParts) {
            val (clean, desc, legNote) = extractDescriptionAndNote(part)
            val (noDate, dSigil) = SmartDateParser.extractDateSigil(clean, nowMs)
            if (dSigil != null && resolvedDate == null) resolvedDate = dSigil
            val mathRes = InlineMathEvaluator.preprocessInlineMath(noDate)
            mathOut.addAll(mathRes.evaluations)
            cleanedParts.add(mathRes.resolvedText)
            partDescs.add(desc)
            partNotes.add(legNote.ifBlank { sharedTrailingNote })
            partDates.add(dSigil)
        }
        val rebuilt = cleanedParts.joinToString(" + ")
        val clauses = splitSingleLineIntoClauses(rebuilt, defaultCurrency, sharedTrailingNote, inheritedSourceHint)
        val mapped = if (clauses.size == partDescs.size) {
            clauses.mapIndexed { idx, cl ->
                val d = partDescs[idx]
                val n = partNotes[idx]
                val legTs = partDates[idx]?.timestampMs
                cl.copy(
                    explicitDescription = if (!d.isNullOrBlank()) d else cl.explicitDescription,
                    note = n.ifBlank { cl.note },
                    explicitTimestampMs = legTs ?: cl.explicitTimestampMs
                )
            }
        } else {
            clauses
        }
        return Triple(mapped, rebuilt, resolvedDate)
    }

    /**
     * When a flow block declares a source budget on the left of `->` (e.g. `2000 @banka -> 850 #gider + 440 #elektrik`)
     * without a `?` remainder leg yet, returns [BudgetRemainderInfo] so Live Preview can show a 1-tap `+ ?` chip.
     */
    private fun computeBudgetRemainderForBlock(
        lineBody: String,
        clauses: List<ParsedClause>,
        defaultCurrency: String
    ): BudgetRemainderInfo? {
        if (clauses.isEmpty() || hasRemainderQuestion(lineBody)) return null
        val fwd = findArrowOutsideQuotes(lineBody, FORWARD_ARROW_REGEX) ?: return null
        // Only for single-arrow 1 -> N budget blocks
        if (findAllArrowsOutsideQuotes(lineBody).size != 1) return null
        val left = lineBody.substring(0, fwd.range.first).trim()
        val right = lineBody.substring(fwd.range.last + 1).trim()
        val leftToks = findMonetaryTokens(left)
        val rightToks = findMonetaryTokens(right)
        if (leftToks.size != 1 || rightToks.isEmpty()) return null
        val budgetCents = (leftToks.first().value * 100.0).roundToLong()
        if (budgetCents <= 0L) return null
        val allocatedCents = clauses.sumOf { it.amountCents }
        val remainingCents = budgetCents - allocatedCents
        if (remainingCents == 0L) return null
        val sourceLabel = cleanAccountSigilHint(stripAmountsAndCurrency(left))
        return BudgetRemainderInfo(
            budgetCents = budgetCents,
            allocatedCents = allocatedCents,
            remainingCents = remainingCents,
            currencyCode = clauses.firstOrNull()?.currencyCode ?: detectCurrency(lineBody, defaultCurrency),
            sourceLabel = sourceLabel
        )
    }

    private fun looksLikeShorthand(raw: String): Boolean =
        FORWARD_ARROW_REGEX.containsMatchIn(raw) ||
            REVERSE_ARROW_REGEX.containsMatchIn(raw) ||
            AT_TAG_REGEX.containsMatchIn(raw) ||
            HASH_TAG_REGEX.containsMatchIn(raw) ||
            findNoteDoubleSlashIndex(raw) >= 0 ||
            findDescriptionSlashIndex(raw) >= 0 ||
            raw.contains(" : ") ||
            raw.contains("^") ||
            raw.contains("?") ||
            raw.trimStart().startsWith("+")

    private fun splitSingleLineIntoClauses(
        line: String,
        defaultCurrency: String,
        note: String,
        inheritedSourceHint: String?
    ): List<ParsedClause> {
        // Check directional arrow shorthand first:
        // Supports single flows (`1 -> 1`, `1 -> N`, `N -> 1` with `?`), multi-arrow chains
        // (`@Banka -> Gider 850 + Elektrik 440 + @"Ziraat" -> Giysi 8400`),
        // and mid-stream `@source` switches (`@Banka -> Gider 850 + @Kart Giysi 8400`).
        parseArrowOrFlowChain(line, defaultCurrency, note, inheritedSourceHint)?.let { return it }

        // Check natural split-payment ratios/remainders:
        // e.g. "1000 market yarısı kart kalanı nakit" / "1000 dinner 300 cash rest card"
        parseSplitPaymentByRatioOrRemainder(line, defaultCurrency, note)?.let { return it }

        // Check explicit `+` / `,` separated groups (supports `@nakit 700 yüzük + 800 kolye, @banka 600 yemek`)
        val tokens = findMonetaryTokens(line)
        if (tokens.isEmpty()) {
            // Try spoken word numbers (e.g. "beş yüz lira ekmek", "two hundred dollars rent")
            val spokenCents = parseSpokenAmountCents(normalizeText(line)) ?: return emptyList()
            val cur = detectCurrency(line, defaultCurrency)
            return listOf(buildParsedClause(line, spokenCents, cur, note, inheritedSourceHint))
        }

        if (tokens.size == 1) {
            val tok = tokens.first()
            val cur = detectCurrency(line, defaultCurrency)
            val cents = (tok.value * 100.0).roundToLong()
            if (cents <= 0L) return emptyList()
            return listOf(buildParsedClause(line, cents, cur, note, inheritedSourceHint))
        }

        // Total + Split Breakdown: "5000 TL yüzük aldım, 3000 nakit 2000 kartla"
        if (tokens.size >= 3) {
            val firstVal = tokens.first().value
            val restSum = tokens.drop(1).sumOf { it.value }
            if (abs(firstVal - restSum) < 0.05) {
                val legTokens = tokens.drop(1)
                val sharedItem = line.substring(0, legTokens.first().range.first)
                    .replace(tokens.first().raw, " ")
                    .replace(Regex("""\s+"""), " ")
                    .trim(',', '.', ':', ';', '-', ' ')
                val subStrings = buildClausesFromAmountStarts(line, legTokens, sharedPreamble = "")
                val cur = detectCurrency(line, defaultCurrency)
                return subStrings.mapIndexed { idx, legStr ->
                    val cents = (legTokens[idx].value * 100.0).roundToLong()
                    val combined = if (sharedItem.isNotBlank()) "$sharedItem ($legStr)" else legStr
                    buildParsedClause(
                        rawClause = combined,
                        amountCents = cents,
                        currencyCode = detectCurrency(legStr, cur),
                        note = note,
                        inheritedSourceHint = inheritedSourceHint,
                        titleOverride = cleanTitleCandidate(sharedItem).takeIf { it.isNotBlank() }
                    )
                }
            }
            val lastVal = tokens.last().value
            val initSum = tokens.dropLast(1).sumOf { it.value }
            if (abs(lastVal - initSum) < 0.05) {
                val legTokens = tokens.dropLast(1)
                val trailingContext = line.substring(legTokens.last().range.last + 1)
                    .replace(tokens.last().raw, " ")
                    .trim(',', '.', ':', ';', '-', ' ')
                val subStrings = buildClausesFromAmountStarts(line, legTokens, sharedSuffix = "")
                val cur = detectCurrency(line, defaultCurrency)
                return subStrings.mapIndexed { idx, legStr ->
                    val cents = (legTokens[idx].value * 100.0).roundToLong()
                    val combined = if (trailingContext.isNotBlank()) "$trailingContext ($legStr)" else legStr
                    buildParsedClause(
                        rawClause = combined,
                        amountCents = cents,
                        currencyCode = detectCurrency(legStr, cur),
                        note = note,
                        inheritedSourceHint = inheritedSourceHint,
                        titleOverride = cleanTitleCandidate(trailingContext).takeIf { it.isNotBlank() }
                    )
                }
            }
        }

        // Comma or `+` delimited groups (quote-aware; supports BOTH 1 item per separator AND multiple items per group!)
        val punctParts = splitRespectingQuotes(line, setOf(',', '+'))
        if (punctParts.size >= 2) {
            val partTokens = punctParts.map { findMonetaryTokens(it) }
            if (partTokens.count { it.isNotEmpty() } >= 2) {
                val leadingPreambleParts = mutableListOf<String>()
                val trailingSuffixParts = mutableListOf<String>()
                var seenMoney = false
                punctParts.forEachIndexed { idx, part ->
                    if (partTokens[idx].isEmpty()) {
                        if (!seenMoney) leadingPreambleParts.add(part) else trailingSuffixParts.add(part)
                    } else {
                        seenMoney = true
                    }
                }
                var activePreamble = leadingPreambleParts.joinToString(". ").trim()
                var activeAtSource: String? = inheritedSourceHint
                val results = mutableListOf<ParsedClause>()
                val globalCur = detectCurrency(line, defaultCurrency)

                punctParts.forEachIndexed { idx, part ->
                    val pToks = partTokens[idx]
                    if (pToks.isEmpty()) return@forEachIndexed

                    // Check if part starts with arrow shorthand and carry its source forward
                    parseArrowShorthand(part, globalCur, note)?.let { arrowClauses ->
                        results.addAll(arrowClauses)
                        arrowClauses.lastOrNull()?.explicitFromHint?.let { activeAtSource = it }
                        return@forEachIndexed
                    }

                    val atInPart = findAtTagOutsideQuotes(part)?.let { matchTagValue(it) }
                    if (atInPart != null) {
                        activeAtSource = atInPart
                    }

                    val partPre = part.substring(0, pToks.first().range.first).trim(',', ';', '-', ':', ' ')
                    val partHasOwnCue = SHARED_PAYMENT_CUE_REGEX.containsMatchIn(partPre)
                    if (partHasOwnCue) {
                        activePreamble = partPre
                    }

                    if (pToks.size == 1) {
                        val effectivePre = if (partHasOwnCue || atInPart != null) "" else activePreamble
                        val clauseText = if (effectivePre.isNotBlank() && !SHARED_PAYMENT_CUE_REGEX.containsMatchIn(part)) {
                            "$effectivePre: $part"
                        } else {
                            part
                        }
                        val cents = (pToks.first().value * 100.0).roundToLong()
                        results.add(
                            buildParsedClause(
                                rawClause = clauseText,
                                amountCents = cents,
                                currencyCode = detectCurrency(part, globalCur),
                                note = note,
                                inheritedSourceHint = activeAtSource
                            )
                        )
                    } else {
                        val subStrings = splitUnpunctuatedStream(
                            text = part,
                            tokens = pToks,
                            inheritedPreamble = if (partHasOwnCue) "" else activePreamble
                        )
                        subStrings.forEachIndexed { sIdx, subStr ->
                            val cents = (pToks[sIdx].value * 100.0).roundToLong()
                            val subAt = AT_TAG_REGEX.find(subStr)?.let { matchTagValue(it) }
                            if (subAt != null) activeAtSource = subAt
                            results.add(
                                buildParsedClause(
                                    rawClause = subStr,
                                    amountCents = cents,
                                    currencyCode = detectCurrency(subStr, globalCur),
                                    note = note,
                                    inheritedSourceHint = activeAtSource
                                )
                            )
                        }
                    }
                }

                val sharedSuffix = trailingSuffixParts.joinToString(". ").trim()
                if (results.isNotEmpty()) {
                    return if (sharedSuffix.isNotBlank()) {
                        results.map { cl ->
                            if (SHARED_PAYMENT_CUE_REGEX.containsMatchIn(cl.rawClause) || cl.explicitFromHint != null) {
                                cl
                            } else {
                                cl.copy(rawClause = "${cl.rawClause} ($sharedSuffix)")
                            }
                        }
                    } else {
                        results
                    }
                }
            }
        }

        // Unpunctuated natural spoken stream (handles mid-stream `@source` & "ve banka ile" / "and by card" switches!)
        val subStrings = splitUnpunctuatedStream(line, tokens, inheritedPreamble = "")
        val globalCur = detectCurrency(line, defaultCurrency)
        var runningAtSource = inheritedSourceHint
        return subStrings.mapIndexedNotNull { idx, subStr ->
            val tok = tokens.getOrNull(idx) ?: return@mapIndexedNotNull null
            val cents = (tok.value * 100.0).roundToLong()
            if (cents <= 0L) return@mapIndexedNotNull null
            val foundAt = AT_TAG_REGEX.find(subStr)?.let { matchTagValue(it) }
            if (foundAt != null) runningAtSource = foundAt
            buildParsedClause(
                rawClause = subStr,
                amountCents = cents,
                currencyCode = detectCurrency(subStr, globalCur),
                note = note,
                inheritedSourceHint = runningAtSource
            )
        }
    }

    /**
     * Dispatches between single-flow arrow shorthand (`1 -> 1`, `1 -> N`, `N -> 1` with `?`)
     * and multi-flow chains where multiple arrows or mid-stream `@source` switches appear on one line:
     * e.g. `@"#Banka" -> Diğer Gider 850 + Cüzdan 550 + Elektrik 440 + @"Ziraat Bankası Kart" -> Giysi 8400`
     * or `Diğer Gider 850 + @"Ziraat Bankası Kart" -> Giysi 8400`
     * or `@"#Banka" -> Diğer Gider 850 + @"Ziraat Bankası Kart" Giysi 8400 + Ayakkabı 1200`.
     */
    private fun parseArrowOrFlowChain(
        line: String,
        defaultCurrency: String,
        note: String,
        inheritedSourceHint: String?
    ): List<ParsedClause>? {
        val allArrows = findAllArrowsOutsideQuotes(line)
        if (allArrows.isEmpty()) return null

        val shouldUseChain = if (allArrows.size >= 2) {
            true
        } else {
            val single = allArrows.first()
            val left = line.substring(0, single.range.first).trim()
            val right = line.substring(single.range.last + 1).trim()
            val isForward = FORWARD_ARROW_REGEX.matches(single.value)
            val leftParts = splitRespectingQuotes(left, setOf(',', '+'))
            val rightParts = splitRespectingQuotes(right, setOf(',', '+'))

            // If left side has `+`/`,` parts, only treat as single `N -> 1` when EVERY left part
            // carries an amount or `?` remainder (e.g. `3000 nakit + ? kart -> 5000 yüzük`).
            // Otherwise (e.g. `Elektrik 440 + @"Ziraat" -> Giysi 8400`), earlier parts are separate transactions!
            val leftHasUnrelatedPreceding = isForward && leftParts.size >= 2 && (
                rightParts.size >= 2 ||
                    leftParts.any { p -> findMonetaryTokens(p).isEmpty() && !hasRemainderQuestion(p) }
                )

            // If right side of `->` has a leg with its own `@source` switch, handle via chain walker!
            val rightHasSourceSwitch = isForward && rightParts.size >= 2 &&
                rightParts.drop(1).any { p -> findAtTagOutsideQuotes(p) != null }

            // Similarly for reverse arrow `<-` if left side has unrelated preceding legs
            val revLeftHasUnrelated = !isForward && leftParts.size >= 2 &&
                leftParts.any { p -> findAtTagOutsideQuotes(p) != null }

            leftHasUnrelatedPreceding || rightHasSourceSwitch || revLeftHasUnrelated
        }

        return if (shouldUseChain) {
            parseMultiFlowArrowChain(line, defaultCurrency, note, inheritedSourceHint)
        } else {
            parseArrowShorthand(line, defaultCurrency, note)
        }
    }

    /**
     * Parses chained `+`/`,` segments that mix multiple `->`/`<-` arrows, inherited sources,
     * mid-stream `@source` switches, and optional `N -> 1` or `1 -> N` `?` remainders.
     */
    private fun parseMultiFlowArrowChain(
        line: String,
        defaultCurrency: String,
        note: String,
        inheritedSourceHint: String?
    ): List<ParsedClause>? {
        val parts = splitRespectingQuotes(line, setOf(',', '+'))
        if (parts.isEmpty()) return null

        val globalCur = detectCurrency(line, defaultCurrency)
        val results = mutableListOf<ParsedClause>()
        var activeFromHint: String? = inheritedSourceHint
        var activeBudgetCents: Long? = null
        var budgetSpentCents = 0L
        var i = 0

        fun emitSinglePart(part: String) {
            val partCur = detectCurrency(part, globalCur)

            // 1. Part with its own `->` or `<-` arrow
            if (findAllArrowsOutsideQuotes(part).isNotEmpty()) {
                val arrowClauses = parseArrowShorthand(part, partCur, note)
                if (!arrowClauses.isNullOrEmpty()) {
                    results.addAll(arrowClauses)
                    val lastFrom = arrowClauses.lastOrNull()?.explicitFromHint
                    if (!lastFrom.isNullOrBlank()) activeFromHint = lastFrom
                    // Track optional 1 -> N budget when left of `->` carries a total larger than first leg
                    val fwd = findArrowOutsideQuotes(part, FORWARD_ARROW_REGEX)
                    if (fwd != null) {
                        val leftAmt = findMonetaryTokens(part.substring(0, fwd.range.first)).firstOrNull()?.value
                        val spent = arrowClauses.sumOf { it.amountCents }
                        val budgetCents = leftAmt?.let { (it * 100.0).roundToLong() }
                        if (budgetCents != null && budgetCents > spent) {
                            activeBudgetCents = budgetCents
                            budgetSpentCents = spent
                        } else {
                            activeBudgetCents = null
                            budgetSpentCents = 0L
                        }
                    } else {
                        activeBudgetCents = null
                        budgetSpentCents = 0L
                    }
                    return
                }
            }

            // 2. Part with a mid-stream `@source` switch (without repeating `->`)
            val atMatch = findAtTagOutsideQuotes(part)
            if (atMatch != null) {
                val newSource = matchTagValue(atMatch)
                if (newSource.isNotBlank()) {
                    activeFromHint = newSource
                    activeBudgetCents = null
                    budgetSpentCents = 0L
                }
                val withoutAt = (part.substring(0, atMatch.range.first) + " " + part.substring(atMatch.range.last + 1))
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                if (withoutAt.isBlank()) return
                val toks = findMonetaryTokens(withoutAt)
                if (toks.size == 1) {
                    val tok = toks.first()
                    val cents = (tok.value * 100.0).roundToLong()
                    if (cents > 0L) {
                        val toHint = cleanAccountSigilHint(stripSingleMonetaryTokenAndCurrency(withoutAt, tok.raw))
                        results.add(
                            ParsedClause(
                                rawClause = "${activeFromHint.orEmpty()} -> $toHint",
                                amountCents = cents,
                                currencyCode = partCur,
                                explicitFromHint = activeFromHint?.ifBlank { null },
                                explicitToHint = toHint.ifBlank { null },
                                note = note,
                                titleHint = cleanTitleCandidate(toHint.substringAfterLast('>')).ifBlank { null },
                                isShorthand = true
                            )
                        )
                    }
                    return
                } else if (toks.size >= 2) {
                    val subStrings = splitUnpunctuatedStream(withoutAt, toks)
                    subStrings.forEachIndexed { idx, subStr ->
                        val tok = toks[idx]
                        val cents = (tok.value * 100.0).roundToLong()
                        if (cents > 0L) {
                            val toHint = cleanAccountSigilHint(stripSingleMonetaryTokenAndCurrency(subStr, tok.raw))
                            results.add(
                                ParsedClause(
                                    rawClause = "${activeFromHint.orEmpty()} -> $toHint",
                                    amountCents = cents,
                                    currencyCode = detectCurrency(subStr, partCur),
                                    explicitFromHint = activeFromHint?.ifBlank { null },
                                    explicitToHint = toHint.ifBlank { null },
                                    note = note,
                                    titleHint = cleanTitleCandidate(toHint.substringAfterLast('>')).ifBlank { null },
                                    isShorthand = true
                                )
                            )
                        }
                    }
                    return
                }
                val spoken = parseSpokenAmountCents(normalizeText(withoutAt))
                if (spoken != null && spoken > 0L) {
                    results.add(buildParsedClause(withoutAt, spoken, partCur, note, activeFromHint))
                }
                return
            }

            // 3. Remainder `?` leg continuing an active `1 -> N` budget
            val toks = findMonetaryTokens(part)
            if (toks.isEmpty() && hasRemainderQuestion(part) && activeBudgetCents != null) {
                val remaining = activeBudgetCents!! - budgetSpentCents
                if (remaining > 0L) {
                    val toHint = cleanAccountSigilHint(part.replace("?", " "))
                    results.add(
                        ParsedClause(
                            rawClause = "${activeFromHint.orEmpty()} -> $toHint",
                            amountCents = remaining,
                            currencyCode = partCur,
                            explicitFromHint = activeFromHint?.ifBlank { null },
                            explicitToHint = toHint.ifBlank { null },
                            note = note,
                            titleHint = cleanTitleCandidate(toHint.substringAfterLast('>')).ifBlank { null },
                            isShorthand = true
                        )
                    )
                    budgetSpentCents += remaining
                    return
                }
            }

            // 4. Standard continuation leg (inherits `activeFromHint` if any)
            if (toks.size == 1) {
                val tok = toks.first()
                val cents = (tok.value * 100.0).roundToLong()
                if (cents <= 0L) return
                if (!activeFromHint.isNullOrBlank()) {
                    val toHint = cleanAccountSigilHint(stripSingleMonetaryTokenAndCurrency(part, tok.raw))
                    results.add(
                        ParsedClause(
                            rawClause = "$activeFromHint -> $toHint",
                            amountCents = cents,
                            currencyCode = partCur,
                            explicitFromHint = activeFromHint,
                            explicitToHint = toHint.ifBlank { null },
                            note = note,
                            titleHint = cleanTitleCandidate(toHint.substringAfterLast('>')).ifBlank { null },
                            isShorthand = true
                        )
                    )
                    budgetSpentCents += cents
                } else {
                    results.add(buildParsedClause(part, cents, partCur, note, inheritedSourceHint = null))
                }
            } else if (toks.size >= 2) {
                val subStrings = splitUnpunctuatedStream(part, toks)
                subStrings.forEachIndexed { idx, subStr ->
                    val tok = toks[idx]
                    val cents = (tok.value * 100.0).roundToLong()
                    if (cents > 0L) {
                        if (!activeFromHint.isNullOrBlank()) {
                            val toHint = cleanAccountSigilHint(stripSingleMonetaryTokenAndCurrency(subStr, tok.raw))
                            results.add(
                                ParsedClause(
                                    rawClause = "$activeFromHint -> $toHint",
                                    amountCents = cents,
                                    currencyCode = detectCurrency(subStr, partCur),
                                    explicitFromHint = activeFromHint,
                                    explicitToHint = toHint.ifBlank { null },
                                    note = note,
                                    titleHint = cleanTitleCandidate(toHint.substringAfterLast('>')).ifBlank { null },
                                    isShorthand = true
                                )
                            )
                            budgetSpentCents += cents
                        } else {
                            results.add(buildParsedClause(subStr, cents, detectCurrency(subStr, partCur), note, null))
                        }
                    }
                }
            } else {
                val spoken = parseSpokenAmountCents(normalizeText(part))
                if (spoken != null && spoken > 0L) {
                    results.add(buildParsedClause(part, spoken, partCur, note, activeFromHint))
                }
            }
        }

        while (i < parts.size) {
            val part = parts[i]
            // Check if a run of numeric/`?` non-arrow parts immediately feeds into an `N -> 1` arrow segment
            if (activeFromHint == null &&
                findAllArrowsOutsideQuotes(part).isEmpty() &&
                findAtTagOutsideQuotes(part) == null &&
                (findMonetaryTokens(part).size == 1 || hasRemainderQuestion(part))
            ) {
                var j = i + 1
                var foundNTo1Arrow = false
                while (j < parts.size) {
                    val cand = parts[j]
                    val fwd = findArrowOutsideQuotes(cand, FORWARD_ARROW_REGEX)
                    if (fwd != null) {
                        val candLeft = cand.substring(0, fwd.range.first).trim()
                        val candLeftHasAmtOrQ = findMonetaryTokens(candLeft).size == 1 || hasRemainderQuestion(candLeft)
                        if (candLeftHasAmtOrQ) {
                            foundNTo1Arrow = true
                        }
                        break
                    }
                    if (findAllArrowsOutsideQuotes(cand).isNotEmpty() ||
                        findAtTagOutsideQuotes(cand) != null ||
                        (findMonetaryTokens(cand).size != 1 && !hasRemainderQuestion(cand))
                    ) {
                        break
                    }
                    j++
                }
                if (foundNTo1Arrow) {
                    val groupStr = parts.subList(i, j + 1).joinToString(" + ")
                    val grouped = parseArrowShorthand(groupStr, globalCur, note)
                    if (!grouped.isNullOrEmpty()) {
                        results.addAll(grouped)
                        i = j + 1
                        continue
                    }
                }
            }

            emitSinglePart(part)
            i++
        }

        return results.takeIf { it.isNotEmpty() }
    }

    /**
     * Parses fully symmetric directional shorthand syntax:
     * - 1 ➔ 1: `@nakit -> #yemek 450` | `nakit -> yemek 450` | `yemek <- kart 450`
     * - 1 ➔ N (multi-target split): `@nakit -> 700 yüzük + 800 kolye`
     * - 1 ➔ N with `?` remainder: `@nakit 5000 -> 1800 kira + ? market` | `5000: nakit -> 1800 kira + ? market`
     * - N ➔ 1 (multi-source split payment): `3000 nakit + 2000 kart -> yüzük` | `yüzük <- 3000 nakit + 2000 kart`
     * - N ➔ 1 with `?` remainder: `3000 nakit + ? kart -> 5000 yüzük` | `5000: 3000 nakit + ? kart -> yüzük`
     * - Explicit transfer: `transfer 5000 banka -> nakit`
     * Strips `@`, `#`, and surrounding quotes consistently so sigils compose freely with arrows.
     */
    private fun parseArrowShorthand(
        line: String,
        defaultCurrency: String,
        note: String
    ): List<ParsedClause>? {
        val isForward = FORWARD_ARROW_REGEX.containsMatchIn(line)
        val isReverse = !isForward && REVERSE_ARROW_REGEX.containsMatchIn(line)
        if (!isForward && !isReverse) return null

        // Optional leading total prefix: `5000: 3000 nakit + ? kart -> yüzük`
        var workingLine = line.trim()
        var leadingTotalCents: Long? = null
        val budgetMatch = Regex("""^(\d+(?:[.,]\d+)?[kKmM]?)\s*(?:₺|\$|€|£|tl|try|usd|eur|gbp)?\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)
            .matchEntire(workingLine)
        if (budgetMatch != null) {
            val v = findMonetaryTokens(budgetMatch.groupValues[1]).firstOrNull()?.value
            if (v != null && v > 0.0) {
                leadingTotalCents = (v * 100.0).roundToLong()
                workingLine = budgetMatch.groupValues[2].trim()
            }
        }

        val forwardMatch = findArrowOutsideQuotes(workingLine, FORWARD_ARROW_REGEX)
        val reverseMatch = if (forwardMatch == null) findArrowOutsideQuotes(workingLine, REVERSE_ARROW_REGEX) else null
        val isForwardActual = forwardMatch != null
        val match = forwardMatch ?: reverseMatch ?: return null
        val left = workingLine.substring(0, match.range.first).trim()
        val right = workingLine.substring(match.range.last + 1).trim()
        if (left.isBlank() || right.isBlank()) return null

        val rawFromSide = if (isForwardActual) left else right
        val rawToSide = if (isForwardActual) right else left

        // Strip trailing incomplete `+ #target` or `+` legs (mid-typing resilience for Live Preview!)
        val fromSideRaw = dropIncompleteTrailingSplitLegs(rawFromSide)
        val toSideRaw = dropIncompleteTrailingSplitLegs(rawToSide)

        val globalCur = detectCurrency(line, defaultCurrency)
        val fromTokens = findMonetaryTokens(fromSideRaw)
        val toTokens = findMonetaryTokens(toSideRaw)
        val fromHasQuestion = hasRemainderQuestion(fromSideRaw)
        val toHasQuestion = hasRemainderQuestion(toSideRaw)

        val isExplicitTransfer = Regex("""^(?:transfer|virman|aktar)\b""", RegexOption.IGNORE_CASE).containsMatchIn(workingLine)
        val cleanFromHint = cleanAccountSigilHint(
            stripAmountsAndCurrency(fromSideRaw)
                .replace(Regex("""^(?:transfer|virman|aktar)\s*""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""^[+\-]\s*"""), "")
        )
        val cleanToHint = cleanAccountSigilHint(stripAmountsAndCurrency(toSideRaw))

        // CASE 1: 1 ➔ N (multi-target split, optionally with `?` auto-remainder)
        val isOneToMany = (toTokens.size >= 2 || (toTokens.size >= 1 && toHasQuestion)) && fromTokens.size <= 1 && !fromHasQuestion
        if (isOneToMany) {
            val totalHint = leadingTotalCents ?: fromTokens.firstOrNull()?.let { (it.value * 100.0).roundToLong() }
            val resolvedLegs = resolveDelimitedSplitLegs(toSideRaw, totalHint, globalCur)
            if (resolvedLegs != null && resolvedLegs.size >= 2) {
                return resolvedLegs.map { (rawPart, cents, partCur) ->
                    val toHint = cleanAccountSigilHint(rawPart)
                    ParsedClause(
                        rawClause = "$cleanFromHint -> $toHint",
                        amountCents = cents,
                        currencyCode = partCur,
                        explicitFromHint = cleanFromHint.ifBlank { null },
                        explicitToHint = toHint.ifBlank { null },
                        explicitScope = if (isExplicitTransfer) FlowActionScope.TRANSFER else null,
                        note = note,
                        titleHint = cleanTitleCandidate(toHint.substringAfterLast('>')).ifBlank { null },
                        isShorthand = true
                    )
                }
            }
            if (toTokens.size >= 2) {
                val subClauses = splitUnpunctuatedStream(toSideRaw, toTokens)
                return subClauses.mapIndexed { idx, part ->
                    val tok = toTokens[idx]
                    val cents = (tok.value * 100.0).roundToLong()
                    val toHint = cleanAccountSigilHint(stripSingleMonetaryTokenAndCurrency(part, tok.raw))
                    ParsedClause(
                        rawClause = "$cleanFromHint -> $toHint",
                        amountCents = cents,
                        currencyCode = detectCurrency(part, globalCur),
                        explicitFromHint = cleanFromHint.ifBlank { null },
                        explicitToHint = toHint.ifBlank { null },
                        explicitScope = if (isExplicitTransfer) FlowActionScope.TRANSFER else null,
                        note = note,
                        titleHint = cleanTitleCandidate(toHint.substringAfterLast('>')).ifBlank { null },
                        isShorthand = true
                    )
                }
            }
        }

        // CASE 2: N ➔ 1 (multi-source split payment, optionally with `?` auto-remainder)
        val isManyToOne = (fromTokens.size >= 2 || (fromTokens.size >= 1 && fromHasQuestion)) && toTokens.size <= 1 && !toHasQuestion
        if (isManyToOne) {
            val totalHint = leadingTotalCents ?: toTokens.firstOrNull()?.let { (it.value * 100.0).roundToLong() }
            val resolvedLegs = resolveDelimitedSplitLegs(fromSideRaw, totalHint, globalCur)
            if (resolvedLegs != null && resolvedLegs.size >= 2) {
                val sharedTitle = cleanTitleCandidate(cleanToHint.substringAfterLast('>')).ifBlank { null }
                return resolvedLegs.map { (rawPart, cents, partCur) ->
                    val fromHint = cleanAccountSigilHint(rawPart)
                    ParsedClause(
                        rawClause = "$fromHint -> $cleanToHint",
                        amountCents = cents,
                        currencyCode = partCur,
                        explicitFromHint = fromHint.ifBlank { null },
                        explicitToHint = cleanToHint.ifBlank { null },
                        explicitScope = if (isExplicitTransfer) FlowActionScope.TRANSFER else null,
                        note = note,
                        titleHint = sharedTitle,
                        isShorthand = true
                    )
                }
            }
            if (fromTokens.size >= 2) {
                val subClauses = splitUnpunctuatedStream(fromSideRaw, fromTokens)
                val sharedTitle = cleanTitleCandidate(cleanToHint.substringAfterLast('>')).ifBlank { null }
                return subClauses.mapIndexed { idx, part ->
                    val tok = fromTokens[idx]
                    val cents = (tok.value * 100.0).roundToLong()
                    val fromHint = cleanAccountSigilHint(stripSingleMonetaryTokenAndCurrency(part, tok.raw))
                    ParsedClause(
                        rawClause = "$fromHint -> $cleanToHint",
                        amountCents = cents,
                        currencyCode = detectCurrency(part, globalCur),
                        explicitFromHint = fromHint.ifBlank { null },
                        explicitToHint = cleanToHint.ifBlank { null },
                        explicitScope = if (isExplicitTransfer) FlowActionScope.TRANSFER else null,
                        note = note,
                        titleHint = sharedTitle,
                        isShorthand = true
                    )
                }
            }
        }

        // CASE 3: 1 ➔ 1 (single flow, e.g. `@nakit -> #yemek 450`, `5000 banka -> nakit`, or `@"# 121 Nakit##" 850 -> Yemek 89 +`)
        val allTokens = findMonetaryTokens(workingLine)
        val chosenToken = when {
            toTokens.size == 1 && fromTokens.size == 1 -> toTokens.first()
            toTokens.isNotEmpty() && fromTokens.isEmpty() -> toTokens.first()
            fromTokens.isNotEmpty() && toTokens.isEmpty() -> fromTokens.first()
            else -> allTokens.firstOrNull()
        }
        val amountCents = leadingTotalCents
            ?: chosenToken?.let { (it.value * 100.0).roundToLong() }
            ?: parseSpokenAmountCents(normalizeText(workingLine))
            ?: return null
        if (amountCents <= 0L) return null

        val titleSource = cleanToHint.substringAfterLast('>').ifBlank { cleanFromHint.substringAfterLast('>') }
        return listOf(
            ParsedClause(
                rawClause = workingLine,
                amountCents = amountCents,
                currencyCode = globalCur,
                explicitFromHint = cleanFromHint.ifBlank { null },
                explicitToHint = cleanToHint.ifBlank { null },
                explicitScope = if (isExplicitTransfer) FlowActionScope.TRANSFER else null,
                note = note,
                titleHint = cleanTitleCandidate(titleSource).ifBlank { null },
                isShorthand = true
            )
        )
    }

    private fun dropIncompleteTrailingSplitLegs(side: String): String {
        val parts = splitRespectingQuotes(side, setOf(',', '+'))
        if (parts.size < 2) return side
        val kept = parts.toMutableList()
        while (kept.size > 1) {
            val last = kept.last()
            if (findMonetaryTokens(last).isEmpty() && !hasRemainderQuestion(last)) {
                kept.removeAt(kept.lastIndex)
            } else {
                break
            }
        }
        return if (kept.size == parts.size) side else kept.joinToString(" + ")
    }

    private fun hasRemainderQuestion(text: String): Boolean =
        Regex("""(?:^|[\s+,;])\?(?=$|[\s+#@,;:₺$€£])""").containsMatchIn(text)

    private fun cleanAccountSigilHint(raw: String): String {
        var s = raw.trim(':', '-', ' ', '?', '+', ',')
        // Unwrap `@"..."` or `#"..."` or `@word` / `#word`
        val tagMatch = Regex("""^[@#](?:"([^"]+)"|(.+))$""").matchEntire(s)
        if (tagMatch != null) {
            s = (tagMatch.groupValues[1].ifBlank { tagMatch.groupValues[2] }).trim()
            return s.trim('"', '\'')
        }
        return s.trim('"', '\'', ':', '-', ' ', '+', ',')
    }

    /**
     * Splits a `,` or `+` delimited side (respecting quotes) and computes `?` auto-remainder
     * when [totalCentsHint] is known. Returns Triple(cleanLabel, cents, currencyCode).
     */
    private fun resolveDelimitedSplitLegs(
        rawSide: String,
        totalCentsHint: Long?,
        defaultCurrency: String
    ): List<Triple<String, Long, String>>? {
        val parts = splitRespectingQuotes(rawSide, setOf(',', '+'))
        if (parts.size < 2) return null

        data class RawLeg(val label: String, val cents: Long?, val isRemainder: Boolean, val cur: String)
        val legs = parts.map { part ->
            val toks = findMonetaryTokens(part)
            val isRem = toks.isEmpty() && part.contains('?')
            val cur = detectCurrency(part, defaultCurrency)
            if (isRem) {
                val lbl = part.replace("?", " ").replace(Regex("""\s+"""), " ").trim()
                RawLeg(lbl, null, true, cur)
            } else if (toks.size == 1) {
                val tok = toks.first()
                val cents = (tok.value * 100.0).roundToLong()
                val lbl = stripSingleMonetaryTokenAndCurrency(part, tok.raw).trim()
                RawLeg(lbl, cents, false, cur)
            } else {
                return null
            }
        }

        val remainderCount = legs.count { it.isRemainder }
        if (remainderCount > 1) return null
        if (remainderCount == 1) {
            val total = totalCentsHint ?: return null
            val knownSum = legs.sumOf { it.cents ?: 0L }
            val remaining = total - knownSum
            if (remaining <= 0L) {
                // Over-budgeted: gracefully emit the known positive legs so Live Preview can show the over-budget warning!
                return legs.mapNotNull { leg ->
                    val c = leg.cents ?: return@mapNotNull null
                    if (c > 0L) Triple(leg.label, c, leg.cur) else null
                }.takeIf { it.isNotEmpty() }
            }
            return legs.map { leg ->
                Triple(leg.label, leg.cents ?: remaining, leg.cur)
            }
        }

        return legs.mapNotNull { leg ->
            val c = leg.cents ?: return@mapNotNull null
            if (c <= 0L) return@mapNotNull null
            Triple(leg.label, c, leg.cur)
        }.takeIf { it.size == legs.size }
    }

    private fun splitRespectingQuotes(input: String, delimiters: Set<Char>): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (i in input.indices) {
            val ch = input[i]
            val isDecimalComma = ch == ',' &&
                i > 0 && i + 1 < input.length &&
                input[i - 1].isDigit() && input[i + 1].isDigit()
            when {
                ch == '"' -> {
                    inQuotes = !inQuotes
                    cur.append(ch)
                }
                !inQuotes && ch in delimiters && !isDecimalComma -> {
                    val s = cur.toString().trim()
                    if (s.isNotBlank()) out.add(s)
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        val tail = cur.toString().trim()
        if (tail.isNotBlank()) out.add(tail)
        return out
    }

    /**
     * Handles everyday split-payment phrasing in Turkish & English:
     * - "1000 TL market yarısı kart kalanı nakit" -> 500 kart + 500 nakit
     * - "1000 market half card rest cash" -> 500 card + 500 cash
     * - "1000 yemek 300 nakit kalanı kart" -> 300 nakit + 700 kart
     * - "1000 dinner 300 cash rest card" -> 300 cash + 700 card
     */
    private fun parseSplitPaymentByRatioOrRemainder(
        line: String,
        defaultCurrency: String,
        note: String
    ): List<ParsedClause>? {
        val norm = normalizeText(line)
        val hasHalf = Regex("""\b(yarisi|half)\b""").containsMatchIn(norm)
        val hasRest = Regex("""\b(kalani|geri kalani|rest|remainder|remaining)\b""").containsMatchIn(norm)
        if (!hasHalf && !hasRest) return null

        val tokens = findMonetaryTokens(line)
        if (tokens.isEmpty()) return null
        val cur = detectCurrency(line, defaultCurrency)

        val halfWordRegex = Regex("""(?<![\p{L}\p{N}])(yar[ıi]s[ıi]|half)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
        val restWordRegex = Regex("""(?<![\p{L}\p{N}])(kalan[ıi]|geri\s+kalan[ıi]|rest|remainder|remaining)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)

        // Case 1: Half / Yarısı ("1000 market yarısı kart kalanı nakit")
        if (hasHalf && tokens.size == 1) {
            val totalCents = (tokens.first().value * 100.0).roundToLong()
            val half1 = totalCents / 2L
            val half2 = totalCents - half1
            if (half1 <= 0L) return null

            val splitIdx = halfWordRegex.find(line)?.range?.first ?: return null
            val itemPart = line.substring(0, splitIdx).replace(tokens.first().raw, " ").trim(',', '.', '-', ' ')
            val sourcesPart = line.substring(splitIdx)
            val restMatch = restWordRegex.find(sourcesPart)
            if (restMatch != null) {
                val src1 = sourcesPart.substring(0, restMatch.range.first)
                    .replace(halfWordRegex, "")
                    .trim(',', '.', '-', ' ')
                val src2 = sourcesPart.substring(restMatch.range.last + 1).trim(',', '.', '-', ' ')
                if (src1.isNotBlank() && src2.isNotBlank()) {
                    val cleanItem = cleanTitleCandidate(itemPart).ifBlank { itemPart }
                    return listOf(
                        buildParsedClause("$src1: $cleanItem", half1, cur, note, null, cleanItem.ifBlank { null }),
                        buildParsedClause("$src2: $cleanItem", half2, cur, note, null, cleanItem.ifBlank { null })
                    )
                }
            }
        }

        // Case 2: Total + partial + rest ("1000 yemek 300 nakit kalanı kart")
        if (hasRest && tokens.size == 2 && tokens[0].value > tokens[1].value) {
            val totalCents = (tokens[0].value * 100.0).roundToLong()
            val leg1Cents = (tokens[1].value * 100.0).roundToLong()
            val leg2Cents = totalCents - leg1Cents
            if (leg1Cents <= 0L || leg2Cents <= 0L) return null

            val itemPart = line.substring(0, tokens[1].range.first)
                .replace(tokens[0].raw, " ")
                .trim(',', '.', '-', ' ')
            val afterLeg1 = line.substring(tokens[1].range.last + 1)
            val restMatch = restWordRegex.find(afterLeg1)
                ?: return null
            val src1 = afterLeg1.substring(0, restMatch.range.first).trim(',', '.', '-', ' ')
            val src2 = afterLeg1.substring(restMatch.range.last + 1).trim(',', '.', '-', ' ')
            if (src1.isNotBlank() && src2.isNotBlank()) {
                val cleanItem = cleanTitleCandidate(itemPart).ifBlank { itemPart }
                return listOf(
                    buildParsedClause("$src1: $cleanItem", leg1Cents, cur, note, null, cleanItem.ifBlank { null }),
                    buildParsedClause("$src2: $cleanItem", leg2Cents, cur, note, null, cleanItem.ifBlank { null })
                )
            }
        }

        return null
    }

    private fun buildParsedClause(
        rawClause: String,
        amountCents: Long,
        currencyCode: String,
        note: String,
        inheritedSourceHint: String?,
        titleOverride: String? = null
    ): ParsedClause {
        val trimmed = rawClause.trim()
        val quotedRanges = findQuotedRanges(trimmed)
        val atMatch = AT_TAG_REGEX.findAll(trimmed).firstOrNull { m ->
            quotedRanges.none { qr -> m.range.first > qr.first && m.range.first < qr.last }
        }
        val hashMatch = HASH_TAG_REGEX.findAll(trimmed).firstOrNull { m ->
            quotedRanges.none { qr -> m.range.first > qr.first && m.range.first < qr.last }
        }
        val explicitFrom = atMatch?.let { matchTagValue(it) } ?: inheritedSourceHint
        val explicitTo = hashMatch?.let { matchTagValue(it) }
        val isShorthand = atMatch != null || hashMatch != null || trimmed.startsWith("+") || trimmed.startsWith("-")

        val explicitScope = when {
            trimmed.startsWith("+") -> FlowActionScope.INCOME_OR_SALE
            trimmed.startsWith("-") -> FlowActionScope.EXPENSE_OR_BUY
            else -> null
        }

        // Remove only top-level `@tag` and `#tag` matches (never `#` inside `@"..."`!)
        val rangesToRemove = listOfNotNull(atMatch?.range, hashMatch?.range)
            .sortedByDescending { it.first }
        val strippedSb = StringBuilder(trimmed)
        for (r in rangesToRemove) {
            if (r.first >= 0 && r.last < strippedSb.length) {
                strippedSb.replace(r.first, r.last + 1, " ")
            }
        }
        val cleanText = strippedSb.toString()
            .replace(Regex("""^[+\-]\s*"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        return ParsedClause(
            rawClause = cleanText.ifBlank { trimmed },
            amountCents = amountCents,
            currencyCode = currencyCode,
            explicitFromHint = explicitFrom,
            explicitToHint = explicitTo,
            explicitScope = explicitScope,
            note = note,
            titleHint = titleOverride,
            isShorthand = isShorthand
        )
    }

    private fun matchTagValue(m: MatchResult): String =
        (m.groupValues[1].ifBlank { m.groupValues[2] }).trim()

    private fun splitUnpunctuatedStream(
        text: String,
        tokens: List<MonetaryToken>,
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
                val seg = LEADING_CONJ_REGEX.replace(text.substring(cursor, endIdx).trim(',', '.', ';', '-', ' '), "").trim()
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
            val ownPreamble = text.substring(0, tokens.first().range.first).trim(',', ';', '-', ':', ' ')
            val effectivePre = ownPreamble.ifBlank { inheritedPreamble }
            buildClausesFromAmountStarts(text, tokens, sharedPreamble = effectivePre)
        }
    }

    private fun buildClausesFromAmountStarts(
        fullText: String,
        tokens: List<MonetaryToken>,
        sharedPreamble: String = "",
        sharedSuffix: String = ""
    ): List<String> {
        if (tokens.isEmpty()) return emptyList()
        val rawSlices = tokens.mapIndexed { idx, tok ->
            val start = tok.range.first
            val end = if (idx + 1 < tokens.size) tokens[idx + 1].range.first else fullText.length
            fullText.substring(start, end).trim(',', ';', '-', ' ')
        }.toMutableList()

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

        var currentPreamble = sharedPreamble.trim()
        val finalClauses = ArrayList<String>(rawSlices.size)
        for (i in rawSlices.indices) {
            var slice = LEADING_CONJ_REGEX.replace(rawSlices[i], "").trim(',', ';', '-', ' ')
            var nextPreambleSwitch: String? = null
            if (i < rawSlices.lastIndex) {
                val switchMatch = TRAILING_PAYMENT_SWITCH_REGEX.find(slice)
                if (switchMatch != null) {
                    val beforeSwitch = TRAILING_CONJ_REGEX
                        .replace(slice.substring(0, switchMatch.range.first).trim(',', '.', ';', '-', ' '), "")
                        .trim(',', '.', ';', '-', ' ')
                    if (beforeSwitch.isNotBlank()) {
                        nextPreambleSwitch = switchMatch.groupValues[1].trim(',', '.', ';', '-', ' ')
                        slice = beforeSwitch
                    }
                } else {
                    slice = TRAILING_CONJ_REGEX.replace(slice, "").trim(',', ';', '-', ' ')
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

    // -------------------------------------------------------------------------
    // 2. Account Resolution & Scoring (Nested Paths + Memory + Behavioral Roles)
    // -------------------------------------------------------------------------

    private fun resolveClauseToProposal(
        memoId: String,
        originalInput: String,
        clause: ParsedClause,
        index: List<AccountIndexEntry>,
        indexById: Map<String, AccountIndexEntry>,
        defaultCurrency: String,
        language: AppLanguage,
        merchantRules: List<MerchantRuleEntity>,
        usageCounts: Map<String, Int>,
        historicalExamples: List<HistoricalLedgerExample>,
        accountFlowRoles: Map<String, Pair<Int, Int>>,
        nowMs: Long
    ): PendingAiProposal {
        val clauseText = clause.rawClause
        val normClause = normalizeText(clauseText)
        val scope = clause.explicitScope ?: detectFlowActionScope(clauseText)
        val partition = partitionAccountsByScope(index, scope, accountFlowRoles)
        val paymentCue = detectPaymentSourceCue(normClause, scope)

        val fromPool = index.filter { partition.roleOf(it.account.id) == RoleBucket.FROM }
            .ifEmpty { index.filter { it.account.type == AccountType.ASSET || it.account.type == AccountType.LIABILITY } }
            .ifEmpty { index }
        val toPool = index.filter { partition.roleOf(it.account.id) == RoleBucket.TO }
            .ifEmpty { index.filter { it.account.type == AccountType.EXPENSE } }
            .ifEmpty { index }

        // Check Learned Merchant Memory & Historical Ledger Examples (skip overriding explicit shorthand hints)
        val matchedRule = if (clause.explicitFromHint == null && clause.explicitToHint == null) {
            findBestMerchantRule(normClause, merchantRules, indexById)
        } else null
        val matchedHistory = if (matchedRule == null && clause.explicitFromHint == null && historicalExamples.isNotEmpty()) {
            val clauseStems = extractSearchStems(clauseText)
            historicalExamples
                .mapNotNull { ex ->
                    val ov = countStemOverlap(clauseStems, extractSearchStems(ex.title))
                    if (ov > 0) ex to ov else null
                }
                .maxByOrNull { it.second }
                ?.first
        } else null

        // Resolve FROM account
        var fromConfidenceBoost = 0f
        val fromEntry: AccountIndexEntry = when {
            !clause.explicitFromHint.isNullOrBlank() -> {
                fromConfidenceBoost = 0.14f
                matchExplicitAccountHint(
                    hint = clause.explicitFromHint,
                    preferredPool = fromPool,
                    fallbackPool = index,
                    currency = clause.currencyCode,
                    usageCounts = usageCounts,
                    accountFlowRoles = accountFlowRoles
                ) ?: fromPool.first()
            }
            matchedRule != null && scope == FlowActionScope.EXPENSE_OR_BUY -> {
                val explicitPay = if (paymentCue != PaymentSourceCue.NONE) {
                    rankFromAccount(fromPool, normClause, clause.currencyCode, paymentCue, usageCounts, partition.assetRoleById)
                } else null
                fromConfidenceBoost = 0.12f
                explicitPay ?: indexById[matchedRule.fromAccountId] ?: fromPool.first()
            }
            paymentCue == PaymentSourceCue.NONE && matchedHistory != null &&
                fromPool.any { it.account.id == matchedHistory.fromAccountId } -> {
                fromConfidenceBoost = 0.08f
                indexById[matchedHistory.fromAccountId] ?: fromPool.first()
            }
            else -> {
                val ranked = rankFromAccount(fromPool, normClause, clause.currencyCode, paymentCue, usageCounts, partition.assetRoleById)
                if (paymentCue != PaymentSourceCue.NONE) fromConfidenceBoost = 0.08f
                ranked ?: fromPool.first()
            }
        }

        // Resolve TO account
        val toPoolFiltered = toPool.filter { it.account.id != fromEntry.account.id }.ifEmpty { toPool }
        var toScore = 0.0
        var matchedByMemory = false
        var hadExplicitSelfFlow = false
        var hadUnmatchedExplicitTo = false
        val toEntry: AccountIndexEntry = when {
            !clause.explicitToHint.isNullOrBlank() -> {
                val unfilteredMatch = matchExplicitAccountHint(
                    hint = clause.explicitToHint,
                    preferredPool = toPool,
                    fallbackPool = index,
                    currency = clause.currencyCode,
                    usageCounts = usageCounts,
                    accountFlowRoles = accountFlowRoles
                )
                when {
                    unfilteredMatch == null -> {
                        hadUnmatchedExplicitTo = true
                        toScore = 20.0
                        toPoolFiltered.first()
                    }
                    unfilteredMatch.account.id == fromEntry.account.id -> {
                        hadExplicitSelfFlow = true
                        toScore = 20.0
                        toPoolFiltered.first()
                    }
                    else -> {
                        toScore = 95.0
                        unfilteredMatch
                    }
                }
            }
            matchedRule != null && matchedRule.toAccountId != fromEntry.account.id -> {
                matchedByMemory = true
                toScore = 92.0
                indexById[matchedRule.toAccountId] ?: toPoolFiltered.first()
            }
            else -> {
                val rankedTo = rankToAccount(
                    candidates = toPoolFiltered,
                    clauseText = clauseText,
                    currency = clause.currencyCode,
                    usageCounts = usageCounts,
                    historicalExamples = historicalExamples,
                    scope = scope,
                    paymentCue = paymentCue,
                    assetRoleById = partition.assetRoleById
                )
                toScore = rankedTo.second
                rankedTo.first
            }
        }

        // Ensure FROM != TO (if user accidentally picked identical source & target or an unknown #target, drop confidence so it never auto-records)
        val hadSelfFlowCollision = hadExplicitSelfFlow || toEntry.account.id == fromEntry.account.id
        val finalTo = if (toEntry.account.id == fromEntry.account.id && index.size > 1) {
            index.firstOrNull { it.account.id != fromEntry.account.id && !it.isParentContainer }
                ?: index.first { it.account.id != fromEntry.account.id }
        } else {
            toEntry
        }

        val confidence = when {
            hadSelfFlowCollision -> 0.50f
            hadUnmatchedExplicitTo -> 0.52f
            clause.explicitFromHint != null && clause.explicitToHint != null -> 0.98f
            matchedByMemory -> (0.92f + ((matchedRule?.hitCount ?: 1).coerceAtMost(5) * 0.012f)).coerceAtMost(0.99f)
            clause.explicitFromHint != null && toScore >= 36.0 -> 0.93f
            toScore >= 60.0 -> (0.86f + fromConfidenceBoost).coerceAtMost(0.96f)
            toScore >= 36.0 -> (0.78f + fromConfidenceBoost).coerceAtMost(0.92f)
            toScore >= 18.0 -> (0.70f + fromConfidenceBoost).coerceAtMost(0.84f)
            else -> 0.62f
        }

        // Leave Description & Note strictly empty unless the user explicitly provided `/` or `//`.
        val finalTitle = clause.explicitDescription?.trim().orEmpty()

        val reason = buildReasoningTag(
            language = language,
            isShorthand = clause.isShorthand,
            matchedByMemory = matchedByMemory,
            memoryHits = matchedRule?.hitCount ?: 0,
            fromName = fromEntry.account.name,
            toName = finalTo.account.name,
            toPath = finalTo.compactPath
        )

        return PendingAiProposal(
            id = UUID.randomUUID().toString(),
            sourceMemoId = memoId,
            sourceText = originalInput,
            title = finalTitle,
            fromAccountId = fromEntry.account.id,
            toAccountId = finalTo.account.id,
            amountCents = clause.amountCents,
            currencyCode = SupportedCurrencies.normalizeCode(clause.currencyCode.ifBlank { defaultCurrency }),
            note = clause.note,
            confidence = confidence,
            reasoning = reason,
            createdAt = nowMs,
            isSelected = true
        )
    }

    private fun buildReasoningTag(
        language: AppLanguage,
        isShorthand: Boolean,
        matchedByMemory: Boolean,
        memoryHits: Int,
        fromName: String,
        toName: String,
        toPath: String
    ): String {
        val pathBadge = if (toPath.isNotBlank()) " ($toPath)" else ""
        return when {
            isShorthand && language == AppLanguage.TURKISH -> "⚡ Sözdizimi · $fromName ➔ $toName$pathBadge"
            isShorthand -> "⚡ Syntax · $fromName ➔ $toName$pathBadge"
            matchedByMemory && language == AppLanguage.TURKISH -> "⚡ Öğrenilen Hafıza (${memoryHits}x) · $fromName ➔ $toName"
            matchedByMemory -> "⚡ Learned Memory (${memoryHits}x) · $fromName ➔ $toName"
            language == AppLanguage.TURKISH -> "⚡ Akıllı Eşleşme · $fromName ➔ $toName$pathBadge"
            else -> "⚡ Smart Match · $fromName ➔ $toName$pathBadge"
        }
    }

    /**
     * Resolves an explicit shorthand hint such as `nakit`, `revolut`, `110 mal>yüzük`, `travel>flights`
     * against arbitrarily nested accounts with exact, segment, stem, and fuzzy scoring.
     */
    private fun matchExplicitAccountHint(
        hint: String,
        preferredPool: List<AccountIndexEntry>,
        fallbackPool: List<AccountIndexEntry>,
        currency: String,
        usageCounts: Map<String, Int>,
        accountFlowRoles: Map<String, Pair<Int, Int>>
    ): AccountIndexEntry? {
        val cleanHint = hint.trim().replace('-', ' ').replace('_', ' ')
        if (cleanHint.isBlank()) return null

        val normHint = normalizeText(cleanHint)
        val hasPathSep = cleanHint.contains('>') || cleanHint.contains(':') || cleanHint.contains('/')
        val pathSegments = cleanHint.split('>', ':', '/').map { normalizeText(it) }.filter { it.isNotBlank() }
        val hintStems = extractSearchStems(normHint)

        fun scorePool(pool: List<AccountIndexEntry>): Pair<AccountIndexEntry?, Double> {
            var best: AccountIndexEntry? = null
            var bestScore = Double.NEGATIVE_INFINITY
            for (entry in pool) {
                var sc = if (entry.isParentContainer) -30.0 else 0.0

                // Exact leaf name match
                if (entry.normName == normHint) sc += 120.0
                else if (entry.normName.contains(normHint) && normHint.length >= 2) sc += 75.0
                else if (normHint.contains(entry.normName) && entry.normName.length >= 3) sc += 60.0

                // Nested path segment matching (`mal>yüzük` matches `110 Mal>Gümüş Ürünler>Erkek Yüzük`)
                if (hasPathSep && pathSegments.isNotEmpty()) {
                    var segHits = 0
                    for (seg in pathSegments) {
                        if (entry.normPath.contains(seg)) {
                            segHits++
                            sc += 42.0
                        } else if (entry.pathTokens.any { stemMatch(it, seg) || fuzzyClose(it, seg) }) {
                            segHits++
                            sc += 28.0
                        }
                    }
                    // Extra boost if the LAST segment matches the actual leaf name!
                    val lastSeg = pathSegments.last()
                    if (entry.normName.contains(lastSeg) || entry.normName.split(' ').any { stemMatch(it, lastSeg) }) {
                        sc += 45.0
                    }
                    if (segHits == pathSegments.size) sc += 30.0
                }

                // Token & stem & fuzzy typo matches
                for (tok in hintStems) {
                    when {
                        entry.normName == tok -> sc += 52.0
                        entry.normName.contains(tok) -> sc += 38.0
                        entry.normPath.contains(tok) -> sc += 26.0
                        entry.pathTokens.any { stemMatch(it, tok) } -> sc += 22.0
                        entry.pathTokens.any { fuzzyClose(it, tok) } -> sc += 15.0
                    }
                }

                // Payment cue fallback for `@nakit`, `@banka`, `@kart`, `@cash`, `@card`
                val cue = detectPaymentSourceCue(normHint, FlowActionScope.EXPENSE_OR_BUY)
                if (cue != PaymentSourceCue.NONE) {
                    val isCash = isPureCashText(entry.normPath)
                    val isBank = isBankAccountText(entry.normPath) ||
                        (entry.account.type == AccountType.ASSET && !isCash && isBehavioralLiquid(entry.account.id, accountFlowRoles))
                    when (cue) {
                        PaymentSourceCue.CASH -> if (isCash && entry.account.type == AccountType.ASSET) sc += 55.0
                        PaymentSourceCue.BANK -> if (isBank && entry.account.type == AccountType.ASSET) sc += 55.0
                        PaymentSourceCue.CARD -> if (entry.account.type == AccountType.LIABILITY) sc += 55.0
                        PaymentSourceCue.NONE -> Unit
                    }
                }

                // Domain synonyms (e.g. `#yemek` -> `Restoran & Kafe`)
                for ((triggers, targets) in DOMAIN_SYNONYMS) {
                    if (triggers.any { t -> normHint.contains(t) || hintStems.any { stemMatch(it, t) } }) {
                        if (targets.any { tgt -> entry.normPath.contains(tgt) }) {
                            sc += 24.0
                        }
                    }
                }

                if (sc > 0.0) {
                    if (entry.account.currency.equals(currency, true)) sc += 6.0
                    sc += ln((usageCounts[entry.account.id] ?: 0).toDouble() + 1.0) * 2.5
                }

                if (sc > bestScore) {
                    bestScore = sc
                    best = entry
                }
            }
            return best to bestScore
        }

        val (prefBest, prefScore) = scorePool(preferredPool)
        if (prefBest != null && prefScore >= 20.0) return prefBest
        val (fallBest, fallScore) = scorePool(fallbackPool)
        return if (fallBest != null && fallScore > prefScore) fallBest else prefBest
    }

    private fun rankFromAccount(
        candidates: List<AccountIndexEntry>,
        normClause: String,
        currency: String,
        paymentCue: PaymentSourceCue,
        usageCounts: Map<String, Int>,
        assetRoleById: Map<String, AssetSubRole>
    ): AccountIndexEntry? {
        if (candidates.isEmpty()) return null
        val stems = extractSearchStems(normClause)
        var best = candidates.first()
        var bestScore = Double.NEGATIVE_INFINITY

        for (entry in candidates) {
            var sc = if (entry.isParentContainer) -30.0 else 0.0

            // Direct mention of a specific account name (e.g. "Revolut", "Garanti", "Akbank", "Maaş")
            if (entry.normName.length >= 3 && normClause.contains(entry.normName)) {
                sc += 75.0
            } else {
                for (tok in stems) {
                    if (tok.length >= 3 && tok !in STOP_WORDS) {
                        when {
                            entry.normName == tok -> sc += 55.0
                            entry.normName.contains(tok) -> sc += 38.0
                            entry.pathTokens.any { stemMatch(it, tok) } -> sc += 20.0
                        }
                    }
                }
            }

            // Payment instrument cues (Cash vs Card vs Bank/Behavioral Liquid)
            val isCash = isPureCashText(entry.normPath)
            val isBehavioralDigitalLiquid = entry.account.type == AccountType.ASSET &&
                !isCash &&
                assetRoleById[entry.account.id] == AssetSubRole.LIQUID
            val isBank = isBankAccountText(entry.normPath) || isBehavioralDigitalLiquid

            when (paymentCue) {
                PaymentSourceCue.CASH -> when {
                    entry.account.type == AccountType.ASSET && isCash -> sc += 55.0
                    entry.account.type == AccountType.LIABILITY || isBank -> sc -= 18.0
                }
                PaymentSourceCue.BANK -> when {
                    entry.account.type == AccountType.ASSET && isBank -> sc += 55.0
                    isCash -> sc -= 18.0
                }
                PaymentSourceCue.CARD -> when {
                    entry.account.type == AccountType.LIABILITY -> sc += 55.0
                    isCash -> sc -= 18.0
                }
                PaymentSourceCue.NONE -> {
                    if (isCash || isBank) sc += 8.0
                }
            }

            if (entry.account.currency.equals(currency, true)) sc += 7.0
            sc += ln((usageCounts[entry.account.id] ?: 0).toDouble() + 1.0) * 3.0

            if (sc > bestScore) {
                bestScore = sc
                best = entry
            }
        }
        return best
    }

    private fun rankToAccount(
        candidates: List<AccountIndexEntry>,
        clauseText: String,
        currency: String,
        usageCounts: Map<String, Int>,
        historicalExamples: List<HistoricalLedgerExample>,
        scope: FlowActionScope,
        paymentCue: PaymentSourceCue,
        assetRoleById: Map<String, AssetSubRole>
    ): Pair<AccountIndexEntry, Double> {
        val normClause = normalizeText(clauseText)
        val stems = extractSearchStems(clauseText)

        val expanded = mutableSetOf<String>()
        expanded.addAll(stems)
        for ((triggers, targets) in DOMAIN_SYNONYMS) {
            if (triggers.any { t -> normClause.contains(t) || stems.any { stemMatch(it, t) } }) {
                expanded.addAll(targets)
            }
        }

        // Historical ledger examples boost
        val histBoost = HashMap<String, Double>()
        for (ex in historicalExamples) {
            val exStems = extractSearchStems(ex.title)
            val overlap = countStemOverlap(stems, exStems)
            if (overlap > 0) {
                val boost = overlap * 35.0
                histBoost[ex.toAccountId] = maxOf(histBoost[ex.toAccountId] ?: 0.0, boost)
            }
        }

        var best = candidates.first()
        var bestScore = Double.NEGATIVE_INFINITY

        for (entry in candidates) {
            var sc = (histBoost[entry.account.id] ?: 0.0) + (if (entry.isParentContainer) -30.0 else 0.0)

            // Exact full leaf name match inside utterance
            if (entry.normName.length >= 3 && normClause.contains(entry.normName)) {
                sc += 68.0
            }

            // Direct stem + fuzzy typo + per-account historical payee match
            for (tok in stems) {
                if (tok.length >= 3 && tok !in STOP_WORDS) {
                    when {
                        entry.normName == tok -> sc += 56.0
                        entry.normName.contains(tok) -> sc += 40.0
                        entry.normPath.contains(tok) -> sc += 26.0
                        entry.pathTokens.any { stemMatch(it, tok) } -> sc += 22.0
                        entry.pathTokens.any { fuzzyClose(it, tok) } -> sc += 14.0
                    }
                    if (entry.historicalPayees.any { payee -> stemMatch(payee, tok) }) {
                        sc += 44.0
                    }
                }
            }

            // Bilingual semantic synonym match
            for (kw in expanded) {
                if (kw.length >= 3 && kw !in STOP_WORDS) {
                    when {
                        entry.normName.contains(kw) -> sc += 22.0
                        entry.normPath.contains(kw) -> sc += 13.0
                        entry.pathTokens.any { stemMatch(it, kw) } -> sc += 9.0
                    }
                }
            }

            // For INCOME_OR_SALE / COLLECTION, payment cue specifies the destination TO account (e.g. "maaş bankaya yattı")
            if (scope == FlowActionScope.INCOME_OR_SALE || scope == FlowActionScope.COLLECTION) {
                val isCash = isPureCashText(entry.normPath)
                val isBank = isBankAccountText(entry.normPath) ||
                    (entry.account.type == AccountType.ASSET && !isCash && assetRoleById[entry.account.id] == AssetSubRole.LIQUID)
                when (paymentCue) {
                    PaymentSourceCue.CASH -> if (isCash) sc += 45.0
                    PaymentSourceCue.BANK -> if (isBank) sc += 45.0
                    else -> Unit
                }
            }

            if (sc > 0.0) {
                if (entry.account.currency.equals(currency, true)) sc += 5.0
                sc += ln((usageCounts[entry.account.id] ?: 0).toDouble() + 1.0) * 2.5
            }

            if (sc > bestScore) {
                bestScore = sc
                best = entry
            }
        }
        return best to bestScore
    }

    // -------------------------------------------------------------------------
    // 3. Universal Action-Type Matrix & Behavioral Asset Sub-Roles
    // -------------------------------------------------------------------------

    fun detectFlowActionScope(text: String): FlowActionScope {
        val norm = normalizeText(text)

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
                normMemo.contains("with card") || Regex("""\b(kart|card)\b""").containsMatchIn(normMemo) -> PaymentSourceCue.CARD
            normMemo.contains("nakit") || normMemo.contains("elden") || normMemo.contains("kasa") ||
                normMemo.contains("pesin") || normMemo.contains("cash") -> PaymentSourceCue.CASH
            normMemo.contains("banka") || normMemo.contains("havale") || normMemo.contains("eft") ||
                normMemo.contains("iban") || normMemo.contains("hesaptan") || normMemo.contains("bank") ||
                normMemo.contains("wire") -> PaymentSourceCue.BANK
            else -> PaymentSourceCue.NONE
        }
    }

    private fun partitionAccountsByScope(
        index: List<AccountIndexEntry>,
        scope: FlowActionScope,
        accountFlowRoles: Map<String, Pair<Int, Int>>
    ): ScopePartition {
        val assetRoleById = index
            .filter { it.account.type == AccountType.ASSET }
            .associate { it.account.id to classifyAssetSubRole(it.account, it.fullPath, accountFlowRoles) }

        if (scope == FlowActionScope.TRANSFER || scope == FlowActionScope.EQUITY_FLOW) {
            val allowed = index.filter { entry ->
                when (scope) {
                    FlowActionScope.TRANSFER -> entry.account.type == AccountType.ASSET || entry.account.type == AccountType.LIABILITY
                    FlowActionScope.EQUITY_FLOW -> entry.account.type == AccountType.EQUITY || entry.account.type == AccountType.ASSET
                    else -> true
                }
            }.ifEmpty { index }
            return ScopePartition(
                scope = scope,
                isPartitioned = false,
                roleById = allowed.associate { it.account.id to RoleBucket.SHARED },
                assetRoleById = assetRoleById
            )
        }

        val fromList = mutableListOf<Account>()
        val toList = mutableListOf<Account>()
        val generalAssets = mutableListOf<Account>()

        for (entry in index) {
            val acc = entry.account
            val sub = assetRoleById[acc.id]
            when (scope) {
                FlowActionScope.EXPENSE_OR_BUY -> when {
                    acc.type == AccountType.LIABILITY -> fromList.add(acc)
                    acc.type == AccountType.ASSET && sub == AssetSubRole.LIQUID -> fromList.add(acc)
                    acc.type == AccountType.EXPENSE -> toList.add(acc)
                    acc.type == AccountType.ASSET && sub == AssetSubRole.INVENTORY -> toList.add(acc)
                    acc.type == AccountType.ASSET && sub == AssetSubRole.GENERAL -> generalAssets.add(acc)
                }
                FlowActionScope.INCOME_OR_SALE -> when {
                    acc.type == AccountType.INCOME -> fromList.add(acc)
                    acc.type == AccountType.ASSET && sub == AssetSubRole.INVENTORY -> fromList.add(acc)
                    acc.type == AccountType.ASSET && (sub == AssetSubRole.LIQUID || sub == AssetSubRole.RECEIVABLE) -> toList.add(acc)
                    acc.type == AccountType.ASSET && sub == AssetSubRole.GENERAL -> generalAssets.add(acc)
                }
                FlowActionScope.DEBT_PAYMENT -> when {
                    acc.type == AccountType.ASSET && (sub == AssetSubRole.LIQUID || sub == AssetSubRole.GENERAL) -> fromList.add(acc)
                    acc.type == AccountType.LIABILITY -> toList.add(acc)
                }
                FlowActionScope.COLLECTION -> when {
                    (acc.type == AccountType.ASSET && sub == AssetSubRole.RECEIVABLE) || acc.type == AccountType.INCOME -> fromList.add(acc)
                    acc.type == AccountType.ASSET && (sub == AssetSubRole.LIQUID || sub == AssetSubRole.GENERAL) -> toList.add(acc)
                }
                else -> Unit
            }
        }

        if (generalAssets.isNotEmpty()) {
            when (scope) {
                FlowActionScope.EXPENSE_OR_BUY -> {
                    if (fromList.isNotEmpty()) toList.addAll(generalAssets) else fromList.addAll(generalAssets)
                }
                FlowActionScope.INCOME_OR_SALE -> {
                    if (fromList.isEmpty() && toList.isNotEmpty()) fromList.addAll(generalAssets) else toList.addAll(generalAssets)
                }
                else -> Unit
            }
        }

        if (fromList.isEmpty() || toList.isEmpty()) {
            return ScopePartition(
                scope = scope,
                isPartitioned = false,
                roleById = index.associate { it.account.id to RoleBucket.SHARED },
                assetRoleById = assetRoleById
            )
        }

        val roles = HashMap<String, RoleBucket>(fromList.size + toList.size)
        fromList.forEach { roles.putIfAbsent(it.id, RoleBucket.FROM) }
        toList.forEach { roles.putIfAbsent(it.id, RoleBucket.TO) }
        return ScopePartition(scope, true, roles, assetRoleById)
    }

    private fun isBehavioralLiquid(accountId: String, accountFlowRoles: Map<String, Pair<Int, Int>>): Boolean {
        val role = accountFlowRoles[accountId] ?: return false
        return role.first >= 2 && role.first >= role.second
    }

    private fun classifyAssetSubRole(
        acc: Account,
        fullPath: String,
        accountFlowRoles: Map<String, Pair<Int, Int>>
    ): AssetSubRole {
        val pathParts = fullPath.split('>').map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
        if (pathParts.isNotEmpty()) {
            val topStripped = normalizeText(pathParts.first())
                .replace(Regex("""^\d+\s*[-.:]?\s*"""), "")
                .trim()
            if (topStripped in REDUNDANT_TOP_TYPE_FOLDERS) {
                pathParts.removeAt(0)
            }
        }
        val cleanPath = pathParts.joinToString(" ")
        val norm = normalizeText("$cleanPath ${acc.name} ${acc.description}")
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

        val flowRole = accountFlowRoles[acc.id]
        if (flowRole != null) {
            val (outflowCount, inflowCount) = flowRole
            if (inflowCount >= 2 && inflowCount > outflowCount * 1.5) return AssetSubRole.INVENTORY
            if (outflowCount >= 2 && outflowCount >= inflowCount) return AssetSubRole.LIQUID
        }
        return AssetSubRole.GENERAL
    }

    // -------------------------------------------------------------------------
    // 4. Tree Path Utilities (Up to 12 Levels Deep!)
    // -------------------------------------------------------------------------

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
            if (clean.isNotBlank() && normalizeText(clean) !in GENERIC_ROOT_NAMES) {
                parts.add(clean)
            }
            currParentId = parent.parentId
            depth++
        }
        return parts.asReversed().joinToString(">")
    }

    internal fun buildCompactFolderPath(
        account: Account,
        accountById: Map<String, Account>
    ): String {
        val parts = buildAncestorFolderPath(account, accountById)
            .split('>')
            .filter { it.isNotBlank() }
            .toMutableList()
        if (parts.isNotEmpty()) {
            val topStripped = normalizeText(parts.first())
                .replace(Regex("""^\d+\s*[-.:]?\s*"""), "")
                .trim()
            if (topStripped in REDUNDANT_TOP_TYPE_FOLDERS) {
                parts.removeAt(0)
            }
        }
        return parts.joinToString(">")
    }

    // -------------------------------------------------------------------------
    // 5. Monetary, Currency, Title & Fuzzy Helpers
    // -------------------------------------------------------------------------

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
        if (openIdx >= 0) {
            ranges.add(openIdx until text.length)
        }
        return ranges
    }

    private val ANY_ARROW_REGEX = Regex("""\s*(?:->|=>|➔|<-|<=|←)\s*""")

    private fun findArrowOutsideQuotes(text: String, regex: Regex): MatchResult? {
        val quoted = findQuotedRanges(text)
        return regex.findAll(text).firstOrNull { m ->
            quoted.none { qr -> m.range.first <= qr.last && m.range.last >= qr.first }
        }
    }

    private fun findAllArrowsOutsideQuotes(text: String): List<MatchResult> {
        val quoted = findQuotedRanges(text)
        return ANY_ARROW_REGEX.findAll(text).filter { m ->
            quoted.none { qr -> m.range.first <= qr.last && m.range.last >= qr.first }
        }.toList()
    }

    private fun findAtTagOutsideQuotes(text: String): MatchResult? {
        val quoted = findQuotedRanges(text)
        return AT_TAG_REGEX.findAll(text).firstOrNull { m ->
            quoted.none { qr -> m.range.first > qr.first && m.range.first < qr.last }
        }
    }

    private val UNQUOTED_ACCOUNT_CODE_BEFORE_PATH_REGEX = Regex("""^\s*[^,+\n;0-9>"#@:]{1,25}(?<![\-=])>""")
    private val TOKEN_SEGMENT_BOUNDARY_REGEX = Regex("""(?:\+|,|;|\n|:|->|=>|➔|<-|<=|←)""")

    private fun findMonetaryTokens(text: String): List<MonetaryToken> {
        val dateRanges = DATE_TOKEN_REGEX.findAll(text).map { it.range }.toList()
        val quotedRanges = findQuotedRanges(text)

        val boundaryOffsets = TOKEN_SEGMENT_BOUNDARY_REGEX.findAll(text)
            .filter { m -> quotedRanges.none { qr -> m.range.first <= qr.last && m.range.last >= qr.first } }
            .map { it.range.first }
            .toList()
        fun segmentOf(pos: Int): Int {
            var seg = 0
            for (b in boundaryOffsets) {
                if (b < pos) seg++ else break
            }
            return seg
        }

        data class Candidate(val token: MonetaryToken, val segIdx: Int, val looksLikeUnquotedAccountCode: Boolean)

        val candidates = mutableListOf<Candidate>()
        for (m in MONEY_NUMBER_REGEX.findAll(text)) {
            if (quotedRanges.any { qr -> m.range.first >= qr.first && m.range.last <= qr.last }) continue
            if (dateRanges.any { dr -> m.range.first >= dr.first && m.range.last <= dr.last }) continue
            val startIdx = m.range.first
            if (startIdx > 0 && text[startIdx - 1].isLetter()) continue // Skip e.g. "A101", "5W30"
            val endAfter = (m.range.last + 1).coerceAtMost(text.length)
            if (endAfter < text.length && text[endAfter].isLetter() &&
                !text.substring(endAfter).matches(Regex("""^(?:tl|try|usd|eur|gbp|xau|chf|jpy|k|m)\b.*""", RegexOption.IGNORE_CASE))
            ) {
                continue // Skip e.g. "5W30", "110Mal"
            }
            val after = text.substring(endAfter)
            if (NON_MONEY_UNIT_AFTER_REGEX.containsMatchIn(after)) continue
            val baseValue = parseFlexibleAmount(m.value)
            if (baseValue != null && baseValue > 0.0) {
                // Support shorthand magnitude suffixes immediately attached to numbers (`5k`, `2.5k`, `1m`)
                val scaleMatch = Regex("""^([kKmM])(?![\p{L}\p{N}])""").find(after)
                val (scaledValue, effectiveRange, effectiveRaw) = if (scaleMatch != null) {
                    val mult = if (scaleMatch.groupValues[1].equals("k", ignoreCase = true)) 1_000.0 else 1_000_000.0
                    Triple(baseValue * mult, m.range.first..(m.range.last + 1), m.value + scaleMatch.groupValues[1])
                } else {
                    Triple(baseValue, m.range, m.value)
                }
                // Only flag as a possible numeric account-code prefix (e.g. `110 mal>yüzük 700`)
                // when followed by an unquoted path segment (never `"..."`, `#...`, `@...`, or `:`)
                // and only drop it if another non-code monetary token exists in the same segment.
                val afterToken = text.substring((effectiveRange.last + 1).coerceAtMost(text.length))
                val looksLikeCode = scaleMatch == null && UNQUOTED_ACCOUNT_CODE_BEFORE_PATH_REGEX.containsMatchIn(afterToken)
                candidates.add(Candidate(MonetaryToken(effectiveRange, effectiveRaw, scaledValue), segmentOf(startIdx), looksLikeCode))
            }
        }

        val segmentsWithRealAmount = candidates
            .filter { !it.looksLikeUnquotedAccountCode }
            .map { it.segIdx }
            .toSet()

        return candidates
            .filter { !it.looksLikeUnquotedAccountCode || it.segIdx !in segmentsWithRealAmount }
            .map { it.token }
    }

    private fun parseFlexibleAmount(token: String): Double? {
        val hasDot = token.contains('.')
        val hasComma = token.contains(',')
        val normalized = when {
            hasDot && hasComma -> {
                if (token.lastIndexOf(',') > token.lastIndexOf('.')) {
                    token.replace(".", "").replace(',', '.')
                } else {
                    token.replace(",", "")
                }
            }
            hasComma -> {
                val before = token.substringBeforeLast(',')
                val after = token.substringAfterLast(',')
                // Thousands group never starts with '0' (so "0,500" is 0.5, not 500)
                if (after.length == 3 && before.isNotEmpty() && !before.startsWith('0') && before.all { it.isDigit() }) {
                    token.replace(",", "")
                } else {
                    token.replace(',', '.')
                }
            }
            hasDot -> {
                val before = token.substringBeforeLast('.')
                val after = token.substringAfterLast('.')
                if (after.length == 3 && before.isNotEmpty() && !before.startsWith('0') && before.all { it.isDigit() }) {
                    token.replace(".", "")
                } else {
                    token
                }
            }
            else -> token
        }
        return normalized.toDoubleOrNull()
    }

    private fun parseSpokenAmountCents(norm: String): Long? {
        val units = mapOf(
            "bir" to 1L, "iki" to 2L, "uc" to 3L, "dort" to 4L, "bes" to 5L,
            "alti" to 6L, "yedi" to 7L, "sekiz" to 8L, "dokuz" to 9L,
            "on" to 10L, "yirmi" to 20L, "otuz" to 30L, "kirk" to 40L, "elli" to 50L,
            "altmis" to 60L, "yetmis" to 70L, "seksen" to 80L, "doksan" to 90L,
            "one" to 1L, "two" to 2L, "three" to 3L, "four" to 4L, "five" to 5L,
            "six" to 6L, "seven" to 7L, "eight" to 8L, "nine" to 9L,
            "ten" to 10L, "twenty" to 20L, "thirty" to 30L, "forty" to 40L, "fifty" to 50L,
            "sixty" to 60L, "seventy" to 70L, "eighty" to 80L, "ninety" to 90L
        )
        val tokens = norm.split(Regex("""\s+"""))
        var total = 0L
        var current = 0L
        var found = false
        for (t in tokens) {
            when {
                t == "yuz" || t == "hundred" -> {
                    current = (if (current == 0L) 1L else current) * 100L
                    found = true
                }
                t == "bin" || t == "thousand" -> {
                    total += (if (current == 0L) 1L else current) * 1000L
                    current = 0L
                    found = true
                }
                t in units -> {
                    current += units[t]!!
                    found = true
                }
            }
        }
        val finalVal = total + current
        return if (found && finalVal > 0L) finalVal * 100L else null
    }

    private fun detectCurrency(raw: String, defaultCurrency: String): String {
        // Check explicit currency markers OUTSIDE quoted account names and @/# account tags so
        // `850 tl #"Euro Hesabı (EUR)"`, `@Kasa$ 250 yemek`, or `@"Nakit $" 100` never let a
        // currency symbol/word inside an account name hijack the transaction currency.
        val quoted = findQuotedRanges(raw)
        val withoutQuotes = if (quoted.isEmpty()) raw else {
            val sb = StringBuilder(raw.length)
            var cursor = 0
            for (qr in quoted) {
                if (qr.first > cursor) sb.append(raw.substring(cursor, qr.first))
                sb.append(' ')
                cursor = qr.last + 1
            }
            if (cursor < raw.length) sb.append(raw.substring(cursor))
            sb.toString()
        }
        val sanitized = withoutQuotes.replace(Regex("""[@#][^\s,;+]+"""), " ")
        for ((regex, code) in CURRENCY_PATTERNS) {
            if (regex.containsMatchIn(sanitized)) return code
        }
        return SupportedCurrencies.normalizeCode(defaultCurrency)
    }

    private fun transformOutsideQuotes(text: String, transform: (String) -> String): String {
        val quoted = findQuotedRanges(text)
        if (quoted.isEmpty()) return transform(text)
        val sb = StringBuilder(text.length)
        var cursor = 0
        for (qr in quoted) {
            if (qr.first > cursor) {
                sb.append(transform(text.substring(cursor, qr.first)))
            }
            sb.append(text.substring(qr.first, qr.last + 1))
            cursor = qr.last + 1
        }
        if (cursor < text.length) {
            sb.append(transform(text.substring(cursor)))
        }
        return sb.toString()
    }

    private fun stripAmountsAndCurrency(text: String): String {
        val cleaned = transformOutsideQuotes(text) { seg ->
            seg
                .replace(Regex("""(?<![\p{L}\p{N}])\d+(?:[.,]\d+)?[kKmM](?![\p{L}\p{N}])"""), " ")
                .replace(MONEY_NUMBER_REGEX, " ")
                .replace(Regex("""(?<![\p{L}])[₺$€£](?![\p{L}])"""), " ")
                .replace(Regex("""(?<![\p{L}\p{N}])(?:tl|try|lira\w*|usd|dolar\w*|eur|euro\w*|gbp|sterlin\w*|xau|chf|jpy)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE), " ")
        }
        return cleaned.replace(Regex("""\s+"""), " ").trim()
    }

    private fun stripSingleMonetaryTokenAndCurrency(text: String, rawToken: String): String {
        val quoted = findQuotedRanges(text)
        var matchIdx = -1
        var searchFrom = text.length
        while (searchFrom >= 0) {
            val idx = text.lastIndexOf(rawToken, searchFrom)
            if (idx < 0) break
            val range = idx until (idx + rawToken.length)
            if (quoted.none { qr -> range.first >= qr.first && range.last <= qr.last }) {
                matchIdx = idx
                break
            }
            searchFrom = idx - 1
        }
        val withoutTok = if (matchIdx >= 0) {
            text.substring(0, matchIdx) + " " + text.substring(matchIdx + rawToken.length)
        } else {
            text
        }
        val cleaned = transformOutsideQuotes(withoutTok) { seg ->
            seg
                .replace(Regex("""(?<![\p{L}])[₺$€£](?![\p{L}])"""), " ")
                .replace(Regex("""(?<![\p{L}\p{N}])(?:tl|try|lira\w*|usd|dolar\w*|eur|euro\w*|gbp|sterlin\w*|xau|chf|jpy)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE), " ")
        }
        return cleaned.replace(Regex("""\s+"""), " ").trim()
    }

    private fun cleanTitleCandidate(raw: String): String {
        val withoutSyntax = raw
            .replace(ANY_ARROW_REGEX, " ")
            .replace(">", " ")
        return stripAmountsAndCurrency(withoutSyntax)
            .split(Regex("""\s+"""))
            .map { it.trim(',', '.', ';', ':', '-', '!', '?', '(', ')', '"', '\'') }
            .filter { tok ->
                if (tok.startsWith("@") || tok.startsWith("#")) return@filter false
                val n = normalizeText(tok)
                n.isNotBlank() && n !in STOP_WORDS
            }
            .take(5)
            .joinToString(" ")
            .trim()
    }

    private fun buildCleanTitle(raw: String, language: AppLanguage): String {
        val cleaned = cleanTitleCandidate(raw)
        return if (cleaned.isNotBlank()) {
            cleaned.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(language.locale) else ch.toString()
            }
        } else {
            ""
        }
    }

    private fun findBestMerchantRule(
        normClause: String,
        rules: List<MerchantRuleEntity>,
        indexById: Map<String, AccountIndexEntry>
    ): MerchantRuleEntity? {
        var best: MerchantRuleEntity? = null
        var bestScore = 0
        for (rule in rules) {
            if (rule.fromAccountId !in indexById || rule.toAccountId !in indexById) continue
            val kw = rule.normalizedKeyword
            if (kw.length < 3) continue
            val matched = normClause.contains(kw) ||
                (kw.contains(' ') && kw.split(' ').all { part -> part.length >= 3 && normClause.contains(part) })
            if (matched) {
                val score = kw.length * 10 + rule.hitCount
                if (score > bestScore) {
                    bestScore = score
                    best = rule
                }
            }
        }
        return best
    }

    private fun isPureCashText(normPath: String): Boolean =
        (normPath.contains("nakit") || normPath.contains("kasa") || normPath.contains("cuzdan") || normPath.contains("cash") || normPath.contains("wallet")) &&
            !isBankAccountText(normPath)

    private fun isBankAccountText(normText: String): Boolean {
        val bankTokens = listOf(
            "banka", "bank", "vadesiz", "checking", "savings", "iban", "wire",
            "garanti", "akbank", "isbank", "is bank", "yapikredi", "yapi kredi",
            "ziraat", "vakif", "halkbank", "qnb", "finansbank", "enpara", "kuveyt",
            "denizbank", "teb", "ing", "papara"
        )
        return bankTokens.any { normText.contains(it) }
    }

    private fun extractSearchStems(text: String): List<String> =
        normalizeText(text)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .distinct()

    private fun stemMatch(a: String, b: String): Boolean {
        if (a == b) return true
        if (min(a.length, b.length) < 4) return false
        val rA = turkishRoot(a)
        val rB = turkishRoot(b)
        if (rA == rB) return true
        val prefixLen = min(5, min(rA.length, rB.length))
        return prefixLen >= 4 && (rA.startsWith(rB.take(prefixLen)) || rB.startsWith(rA.take(prefixLen)))
    }

    private fun turkishRoot(token: String): String {
        var s = token
        val suffixes = listOf(
            "lerden", "lardan", "lerine", "larina", "inden", "indan", "unden", "undan",
            "iyle", "iyla", "uyle", "uyla", "leri", "lari", "ler", "lar",
            "den", "dan", "ten", "tan", "nin", "nun", "yle", "yla", "ile", "lik", "luk", "ing", "ies", "es", "s"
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

    /**
     * Lightweight Damerau-Levenshtein distance <= 1 for speech-to-text typos (words >= 5 chars).
     */
    private fun fuzzyClose(a: String, b: String): Boolean {
        if (a.length < 5 || b.length < 5) return false
        if (abs(a.length - b.length) > 1) return false
        if (a[0] != b[0]) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++; j++
            } else {
                edits++
                if (edits > 1) return false
                when {
                    a.length > b.length -> i++
                    b.length > a.length -> j++
                    i + 1 < a.length && j + 1 < b.length && a[i] == b[j + 1] && a[i + 1] == b[j] -> {
                        i += 2; j += 2 // adjacent transposition
                    }
                    else -> { i++; j++ }
                }
            }
        }
        if (i < a.length || j < b.length) edits++
        return edits <= 1
    }

    private fun countStemOverlap(stemsA: List<String>, stemsB: List<String>): Int {
        var count = 0
        for (a in stemsA) {
            if (stemsB.any { b -> stemMatch(a, b) }) count++
        }
        return count
    }

    internal fun normalizeText(input: String): String {
        return input
            .lowercase(Locale.forLanguageTag("tr-TR"))
            .replace('ı', 'i')
            .replace('İ', 'i')
            .replace('ş', 's')
            .replace('ğ', 'g')
            .replace('ü', 'u')
            .replace('ö', 'o')
            .replace('ç', 'c')
            .replace(Regex("""['’]"""), " ")
            .trim()
    }

    // -------------------------------------------------------------------------
    // 6. Universal Bilingual Dictionaries (Zero Sector-Specific Hardcoding)
    // -------------------------------------------------------------------------

    private val GENERIC_ROOT_NAMES = setOf("root", "root account", "kok", "kok hesap")
    private val REDUNDANT_TOP_TYPE_FOLDERS = setOf(
        "varliklar", "assets", "asset", "borclar", "liabilities", "liability",
        "gelirler", "income", "giderler", "expenses", "expense", "ozkaynak", "ozkaynaklar", "equity"
    )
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

    private val CURRENCY_PATTERNS: List<Pair<Regex, String>> = listOf(
        Regex("""((?<![\p{L}])\$(?![\p{L}])|\busd\b|\bdolar\w*)""", RegexOption.IGNORE_CASE) to "USD",
        Regex("""((?<![\p{L}])€(?![\p{L}])|\beur\b|\beuro\w*|\bavro\w*)""", RegexOption.IGNORE_CASE) to "EUR",
        Regex("""((?<![\p{L}])£(?![\p{L}])|\bgbp\b|\bsterlin\w*|\bpound\w*)""", RegexOption.IGNORE_CASE) to "GBP",
        Regex("""(\bxau\b|gram\s*alt[ıi]n|çeyrek|ceyrek)""", RegexOption.IGNORE_CASE) to "XAU",
        Regex("""(\bchf\b|\bfrank\w*)""", RegexOption.IGNORE_CASE) to "CHF",
        Regex("""(\bjpy\b|\byen\w*)""", RegexOption.IGNORE_CASE) to "JPY",
        Regex("""((?<![\p{L}])₺(?![\p{L}])|\btl\b|\btry\b|türk\s*liras[ıi]|turk\s*liras[ıi]|\blira\w*)""", RegexOption.IGNORE_CASE) to "TRY"
    )

    private val STOP_WORDS = setOf(
        "tl", "try", "lira", "liralik", "kurus", "usd", "dolar", "eur", "euro", "gbp", "sterlin",
        "nakit", "kart", "kartla", "karttan", "kredi", "kartiyla", "banka", "bankadan", "cuzdan",
        "hesaptan", "elden", "havale", "eft", "hepsi", "tumu", "tamami", "aldim", "alindi",
        "odedim", "odendi", "harcadim", "verdim", "yaptim", "geldi", "yatti", "icin", "ile",
        "ve", "dan", "den", "tan", "ten", "bugun", "dun", "yarisi", "kalani",
        "paid", "spent", "bought", "for", "at", "from", "with", "using", "by", "cash", "card",
        "bank", "credit", "debit", "the", "and", "all", "half", "rest", "remainder", "my", "to"
    )

    private val DOMAIN_SYNONYMS: List<Pair<List<String>, List<String>>> = listOf(
        listOf("ekmek", "firin", "migros", "bim", "a101", "sok", "carrefour", "market", "bakkal", "manav", "kasap", "sut", "yumurta", "pazar", "grocery", "groceries", "supermarket", "bread", "milk") to
            listOf("market", "gida", "mutfak", "grocer", "food", "supermarket"),
        listOf("kahve", "starbucks", "kafe", "cafe", "restoran", "lokanta", "yemek", "kebap", "pizza", "burger", "doner", "cay", "simit", "ogle", "aksam", "coffee", "restaurant", "dinner", "lunch", "dining") to
            listOf("restoran", "yemek", "kafe", "dining", "food", "restaurant", "coffee", "disari"),
        listOf("taksi", "uber", "benzin", "mazot", "akaryakit", "opet", "shell", "bp", "petrol", "otopark", "metro", "otobus", "dolmus", "vapur", "bilet", "ucak", "thy", "pegasus", "taxi", "fuel", "gas", "parking", "transit", "flight") to
            listOf("ulasim", "yakit", "arac", "transport", "travel", "auto", "car", "fuel", "flight"),
        listOf("elektrik", "su", "dogalgaz", "internet", "telefon", "turkcell", "vodafone", "fatura", "aidat", "utility", "utilities", "bill", "electric", "water") to
            listOf("fatura", "elektrik", "dogalgaz", "internet", "telefon", "aidat", "utilit", "bill"),
        listOf("kira", "ev", "konut", "emlak", "mobilya", "esya", "dekorasyon", "tadilat", "rent", "housing", "mortgage", "furniture") to
            listOf("kira", "konut", "ev", "mobilya", "rent", "hous", "home"),
        listOf("eczane", "ilac", "doktor", "hastane", "dis", "muayene", "saglik", "gozluk", "vitamin", "pharmacy", "doctor", "hospital", "health", "medical") to
            listOf("saglik", "eczane", "hastane", "health", "medical", "pharmacy"),
        listOf("kiyafet", "ayakkabi", "giyim", "pantolon", "tisort", "gomlek", "mont", "elbise", "magaza", "zara", "lcw", "trendyol", "hepsiburada", "amazon", "clothes", "shoes", "shopping") to
            listOf("giyim", "alisveris", "kisisel", "cloth", "shop", "apparel"),
        listOf("bilgisayar", "laptop", "tablet", "kulaklik", "elektronik", "teknoloji", "sarj", "apple", "samsung", "electronics", "tech", "software", "cloud") to
            listOf("elektronik", "teknoloji", "cihaz", "bilgisayar", "tech", "electron", "software"),
        listOf("kitap", "kurs", "egitim", "okul", "universite", "kirtasiye", "udemy", "defter", "book", "education", "school", "course") to
            listOf("egitim", "kitap", "okul", "kurs", "kirtasiye", "education", "book"),
        listOf("netflix", "spotify", "youtube", "icloud", "abonelik", "uyelik", "oyun", "sinema", "tiyatro", "konser", "eglence", "tatil", "otel", "subscription", "entertainment", "hotel", "movie") to
            listOf("abonelik", "eglence", "hobi", "tatil", "seyahat", "dijital", "subscription", "entertain", "travel", "hobby"),
        listOf("vergi", "mtv", "noter", "sigorta", "sgk", "belediye", "ceza", "tax", "insurance", "fine") to
            listOf("vergi", "sigorta", "resmi", "harclar", "tax", "insurance"),
        listOf("kedi", "kopek", "mama", "veteriner", "pet", "evcil") to
            listOf("evcil", "hayvan", "pet", "veteriner"),
        listOf("spor", "salon", "fitness", "gym", "havuz", "bisiklet", "kamp") to
            listOf("spor", "hobi", "saglik", "sport", "fitness", "hobby"),
        listOf("maas", "ucret", "prim", "ikramiye", "gelir", "serbest", "danismanlik", "temettu", "faiz", "salary", "payroll", "income", "freelance") to
            listOf("maas", "gelir", "salary", "income", "freelance")
    )
}
