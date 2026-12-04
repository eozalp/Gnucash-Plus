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

enum class GiantWakePolicy {
    MANUAL_BATCH,
    AUTO_WAKE_ON_COMPLEX
}

enum class EscalationReason {
    MULTIPLE_AMOUNTS,
    SPLIT_OR_COMPOUND,
    NO_AMOUNT_DETECTED,
    LONG_NARRATIVE,
    AMBIGUOUS_CATEGORY,
    AMBIGUOUS_TRANSFER
}

sealed class HybridRouteDecision {
    data class InstantProposal(
        val proposal: PendingAiProposal,
        val matchedMemory: Boolean,
        val isHighConfidence: Boolean
    ) : HybridRouteDecision()

    data class EscalateToGiant(
        val reason: EscalationReason,
        val explanationTr: String,
        val explanationEn: String
    ) : HybridRouteDecision() {
        fun explanation(language: AppLanguage): String =
            if (language == AppLanguage.TURKISH) explanationTr else explanationEn
    }
}

/**
 * Two-Tier Hybrid Router ("Fast Brain vs. Giant LLM"):
 *
 * Tier 1 (Fast Brain, ~2ms, 0 MB RAM, 0 battery):
 *   - Parses clear single-transaction voice notes deterministically using
 *     Turkish/English amount + currency extraction, Learned Merchant Memory,
 *     and semantic Chart-of-Accounts scoring.
 *
 * Tier 2 (Giant Local LLM — woken ONLY when genuinely needed):
 *   - Triggered automatically when the utterance contains:
 *       1) Multiple amounts / multi-item list ("600 market, 50 taksi")
 *       2) Split-payment or compound logic ("yarısı kart kalanı nakit", "split")
 *       3) Missing / ambiguous amount
 *       4) Long narrative speech (> 16 words)
 *       5) Low-confidence account classification (< 0.78)
 */
object HybridVoiceRouter {

    const val INSTANT_CONFIDENCE_THRESHOLD = 0.78f
    const val AUTO_RECORD_CONFIDENCE_THRESHOLD = 0.90f

    private val COMPOUND_CUES = listOf(
        "yarısı", "yarisi", "kalanı", "kalani", "bir de", "ayrıca", "ayrica",
        "böl", "bol", "paylaş", "paylas", "split", "half", "remainder",
        "and also", "plus another", "taksit", "oranında", "oraninda"
    )

    private val INCOME_CUES = listOf(
        "maaş", "maas", "gelir", "prim", "ikramiye", "temettü", "temettu",
        "kazandım", "kazandim", "ödeme geldi", "odeme geldi", "hesaba yattı",
        "hesaba yatti", "yattı", "yatti", "satış", "satis", "iade geldi",
        "salary", "income", "bonus", "dividend", "received", "got paid", "refund"
    )

    private val TRANSFER_CUES = listOf(
        "transfer", "virman", "havale ettim", "aktardım", "aktardim",
        "çektim", "cektim", "yatırdım", "yatirdim", "bozdurdum", "aldım döviz",
        "moved to", "transferred", "withdrew", "deposited", "kart borcu", "ekstre"
    )

    private val PAYMENT_CARD_CUES = listOf(
        "kart", "kredi", "visa", "master", "troy", "pos", "credit", "card", "bonus", "axess", "world", "maximum"
    )
    private val PAYMENT_CASH_CUES = listOf(
        "nakit", "cüzdan", "cuzdan", "elden", "cash", "wallet", "bozuk"
    )
    private val PAYMENT_BANK_CUES = listOf(
        "banka", "vadesiz", "havale", "eft", "fast", "iban", "bank", "checking", "debit", "hesaptan"
    )

    private val CATEGORY_KEYWORD_GROUPS: List<Pair<List<String>, List<String>>> = listOf(
        listOf("ekmek", "fırın", "firin", "migros", "bim", "a101", "şok", "sok", "carrefour", "market", "bakkal", "manav", "kasap", "süt", "sut", "yumurta", "pazar", "grocery", "groceries", "supermarket", "bread", "milk")
            to listOf("market", "gıda", "gida", "mutfak", "grocer", "food", "supermarket"),
        listOf("kahve", "starbucks", "kafe", "cafe", "restoran", "lokanta", "yemek", "kebap", "pizza", "burger", "döner", "doner", "çay", "cay", "simit", "öğle", "ogle", "akşam", "aksam", "coffee", "restaurant", "dinner", "lunch", "dining")
            to listOf("restoran", "yemek", "kafe", "dining", "food", "restaurant", "coffee", "dışarı", "disari"),
        listOf("taksi", "uber", "benzin", "mazot", "akaryakıt", "akaryakit", "opet", "shell", "bp", "petrol", "otopark", "metro", "metrobüs", "otobüs", "otobus", "dolmuş", "dolmus", "vapur", "istanbulkart", "bilet", "uçak", "ucak", "thy", "pegasus", "taxi", "fuel", "gas", "parking", "transit", "bus")
            to listOf("ulaşım", "ulasim", "yakıt", "yakit", "araç", "arac", "transport", "travel", "auto", "car", "fuel"),
        listOf("kira", "aidat", "elektrik", "su", "doğalgaz", "dogalgaz", "internet", "turkcell", "vodafone", "türk telekom", "turk telekom", "fatura", "telefon", "rent", "electricity", "water", "utility", "utilities", "bill", "internet")
            to listOf("kira", "fatura", "ev", "konut", "rent", "utilit", "housing", "home", "bill"),
        listOf("eczane", "ilaç", "ilac", "hastane", "doktor", "diş", "dis", "muayene", "sağlık", "saglik", "pharmacy", "hospital", "doctor", "health", "medical")
            to listOf("sağlık", "saglik", "health", "medical", "eczane"),
        listOf("netflix", "spotify", "youtube", "sinema", "tiyatro", "konser", "oyun", "steam", "abonelik", "kitap", "eğlence", "eglence", "movie", "subscription", "entertainment", "book")
            to listOf("eğlence", "eglence", "abonelik", "entertainment", "subscription", "hobi", "hobby"),
        listOf("kıyafet", "kiyafet", "giyim", "ayakkabı", "ayakkabi", "zara", "lcw", "trendyol", "hepsiburada", "amazon", "alışveriş", "alisveris", "clothes", "shoes", "shopping")
            to listOf("giyim", "alışveriş", "alisveris", "shopping", "clothing", "kişisel", "kisisel"),
        listOf("maaş", "maas", "salary", "payroll")
            to listOf("maaş", "maas", "salary", "ücret", "ucret"),
        listOf("freelance", "danışmanlık", "danismanlik", "proje", "ek gelir", "prim", "bonus", "temettü", "temettu", "dividend")
            to listOf("ek gelir", "serbest", "freelance", "bonus", "yatırım", "yatirim", "gelir", "income")
    )

    private val CURRENCY_PATTERNS: List<Pair<Regex, String>> = listOf(
        Regex("""(\$|usd|dolar\w*)""", RegexOption.IGNORE_CASE) to "USD",
        Regex("""(€|eur|euro\w*|avro\w*)""", RegexOption.IGNORE_CASE) to "EUR",
        Regex("""(£|gbp|sterlin\w*|pound\w*)""", RegexOption.IGNORE_CASE) to "GBP",
        Regex("""(\bxau\b|alt[ıi]n\w*|gram\s*alt[ıi]n|çeyrek|ceyrek|gold)""", RegexOption.IGNORE_CASE) to "XAU",
        Regex("""(\bchf\b|frank\w*)""", RegexOption.IGNORE_CASE) to "CHF",
        Regex("""(\bjpy\b|yen\w*)""", RegexOption.IGNORE_CASE) to "JPY",
        Regex("""(₺|\btl\b|\btry\b|türk\s*liras[ıi]|turk\s*liras[ıi]|lira\w*)""", RegexOption.IGNORE_CASE) to "TRY"
    )

    private val NUMBER_TOKEN_REGEX = Regex("""\b\d{1,3}(?:[.,]\d{3})*(?:[.,]\d{1,2})?\b|\b\d+(?:[.,]\d{1,2})?\b""")

    private val STOP_WORDS = setOf(
        "tl", "try", "lira", "liralık", "liralik", "kuruş", "kurus", "usd", "dolar", "eur", "euro",
        "gbp", "sterlin", "altın", "altin", "gram", "nakit", "kart", "kartla", "karttan", "kredi",
        "kartıyla", "kartiyla", "banka", "bankadan", "cüzdan", "cuzdandan", "hesaptan", "elden",
        "aldım", "aldim", "ödedim", "odedim", "harcadım", "harcadim", "verdim", "yaptım", "yaptim",
        "geldi", "yattı", "yatti", "için", "icin", "ile", "dan", "den", "tan", "ten", "bugün", "bugun",
        "dün", "dun", "paid", "spent", "bought", "for", "at", "from", "with", "using", "cash", "card", "credit", "debit", "the", "a", "an", "my"
    )

    fun route(
        memoId: String,
        text: String,
        accounts: List<Account>,
        merchantRules: List<MerchantRuleEntity>,
        accountUsageCounts: Map<String, Int>,
        defaultCurrency: String,
        language: AppLanguage,
        nowMs: Long = System.currentTimeMillis()
    ): HybridRouteDecision {
        val trimmed = text.trim()
        val usableAccounts = accounts.filter { !it.isPlaceholder && !it.isHidden }
        if (usableAccounts.isEmpty()) {
            return HybridRouteDecision.EscalateToGiant(
                reason = EscalationReason.AMBIGUOUS_CATEGORY,
                explanationTr = "Uygun hesap bulunamadı — Yerel AI gerekli",
                explanationEn = "No eligible accounts — Local AI needed"
            )
        }

        val norm = normalizeText(trimmed)
        val words = norm.split(Regex("""\s+""")).filter { it.isNotBlank() }

        // Gate 1: Compound / split-payment cues -> ALWAYS wake the Giant
        if (COMPOUND_CUES.any { cue -> norm.contains(cue) }) {
            return HybridRouteDecision.EscalateToGiant(
                reason = EscalationReason.SPLIT_OR_COMPOUND,
                explanationTr = "Çoklu / bölünmüş ödeme tespit edildi — Yerel AI gerekli",
                explanationEn = "Split or multi-part transaction detected — Local AI needed"
            )
        }

        // Gate 2: Long conversational narrative (> 16 words) -> Giant handles nuance better
        if (words.size > 16) {
            return HybridRouteDecision.EscalateToGiant(
                reason = EscalationReason.LONG_NARRATIVE,
                explanationTr = "Uzun cümle (${words.size} kelime) — Yerel AI gerekli",
                explanationEn = "Long narrative (${words.size} words) — Local AI needed"
            )
        }

        // Gate 3: Extract numeric amounts (or spoken Turkish/English numbers)
        val extractedAmounts = extractAllAmountsCents(trimmed)
        if (extractedAmounts.size > 1) {
            return HybridRouteDecision.EscalateToGiant(
                reason = EscalationReason.MULTIPLE_AMOUNTS,
                explanationTr = "Birden fazla tutar (${extractedAmounts.size} adet) — Yerel AI gerekli",
                explanationEn = "Multiple amounts (${extractedAmounts.size}) — Local AI needed"
            )
        }
        val amountCents = extractedAmounts.firstOrNull()
            ?: parseSpokenAmountCents(norm)
            ?: return HybridRouteDecision.EscalateToGiant(
                reason = EscalationReason.NO_AMOUNT_DETECTED,
                explanationTr = "Net tutar algılanamadı — Yerel AI gerekli",
                explanationEn = "No clear amount detected — Local AI needed"
            )

        if (amountCents <= 0L) {
            return HybridRouteDecision.EscalateToGiant(
                reason = EscalationReason.NO_AMOUNT_DETECTED,
                explanationTr = "Geçerli tutar algılanamadı — Yerel AI gerekli",
                explanationEn = "Invalid amount — Local AI needed"
            )
        }

        val detectedCurrency = detectCurrency(trimmed, defaultCurrency)
        val isIncome = INCOME_CUES.any { norm.contains(it) }
        val isTransfer = !isIncome && TRANSFER_CUES.any { norm.contains(it) }

        // Gate 4: Ambiguous transfers -> only fast-handle if Merchant Memory knows it or both sides are crystal clear
        val accById = usableAccounts.associateBy { it.id }

        // Check Learned Merchant Memory FIRST!
        val matchedRule = findBestMerchantRule(norm, merchantRules, accById)
        val cleanedTitle = buildCleanTitle(trimmed, matchedRule?.displayTitle, language)

        if (matchedRule != null) {
            // Allow user to override payment source ("nakit" vs "kart") even when merchant is remembered
            val explicitSource = detectExplicitPaymentAccount(norm, usableAccounts, detectedCurrency, accountUsageCounts)
            val fromId = if (!isIncome && !isTransfer && explicitSource != null && explicitSource.id != matchedRule.toAccountId) {
                explicitSource.id
            } else {
                matchedRule.fromAccountId
            }
            val toId = matchedRule.toAccountId
            val conf = (0.91f + (matchedRule.hitCount.coerceAtMost(5) * 0.015f)).coerceAtMost(0.99f)
            val reason = if (language == AppLanguage.TURKISH) {
                "⚡ Hızlı Beyin · Öğrenilmiş hafıza (${matchedRule.hitCount}x)"
            } else {
                "⚡ Fast Brain · Learned merchant memory (${matchedRule.hitCount}x)"
            }
            return HybridRouteDecision.InstantProposal(
                proposal = PendingAiProposal(
                    id = UUID.randomUUID().toString(),
                    sourceMemoId = memoId,
                    sourceText = trimmed,
                    title = cleanedTitle,
                    fromAccountId = fromId,
                    toAccountId = toId,
                    amountCents = amountCents,
                    currencyCode = detectedCurrency,
                    note = "",
                    confidence = conf,
                    reasoning = reason,
                    createdAt = nowMs,
                    isSelected = true
                ),
                matchedMemory = true,
                isHighConfidence = conf >= AUTO_RECORD_CONFIDENCE_THRESHOLD
            )
        }

        if (isTransfer) {
            return HybridRouteDecision.EscalateToGiant(
                reason = EscalationReason.AMBIGUOUS_TRANSFER,
                explanationTr = "Hesaplar arası transfer — Yerel AI ile doğrulanmalı",
                explanationEn = "Account-to-account transfer — Local AI recommended"
            )
        }

        // Fast Semantic Account Scoring
        if (isIncome) {
            val incomeAccounts = usableAccounts.filter { it.type == AccountType.INCOME }
            val destAccounts = usableAccounts.filter { it.type == AccountType.ASSET }
            val (bestIncome, incScore) = scoreBestAccount(norm, words, incomeAccounts, detectedCurrency, accountUsageCounts)
            val destAcc = detectExplicitPaymentAccount(norm, destAccounts, detectedCurrency, accountUsageCounts)
                ?: pickDefaultFundingAccount(destAccounts, detectedCurrency, accountUsageCounts)

            val confidence = computeConfidence(incScore, explicitSourceMatched = true, hasStrongIntentCue = true)
            if (bestIncome != null && destAcc != null && confidence >= INSTANT_CONFIDENCE_THRESHOLD) {
                val reason = if (language == AppLanguage.TURKISH) {
                    "⚡ Hızlı Beyin · Gelir eşleşti (${bestIncome.name})"
                } else {
                    "⚡ Fast Brain · Income matched (${bestIncome.name})"
                }
                return HybridRouteDecision.InstantProposal(
                    proposal = PendingAiProposal(
                        id = UUID.randomUUID().toString(),
                        sourceMemoId = memoId,
                        sourceText = trimmed,
                        title = cleanedTitle.ifBlank { bestIncome.name },
                        fromAccountId = bestIncome.id,
                        toAccountId = destAcc.id,
                        amountCents = amountCents,
                        currencyCode = detectedCurrency,
                        note = "",
                        confidence = confidence,
                        reasoning = reason,
                        createdAt = nowMs,
                        isSelected = true
                    ),
                    matchedMemory = false,
                    isHighConfidence = confidence >= AUTO_RECORD_CONFIDENCE_THRESHOLD
                )
            }
        } else {
            // Standard Expense fast path
            val expenseAccounts = usableAccounts.filter { it.type == AccountType.EXPENSE }
            val fundingAccounts = usableAccounts.filter { it.type == AccountType.ASSET || it.type == AccountType.LIABILITY }
            val (bestExpense, expScore) = scoreBestAccount(norm, words, expenseAccounts, detectedCurrency, accountUsageCounts)
            val explicitSource = detectExplicitPaymentAccount(norm, fundingAccounts, detectedCurrency, accountUsageCounts)
            val chosenSource = explicitSource ?: pickDefaultFundingAccount(fundingAccounts, detectedCurrency, accountUsageCounts)

            val confidence = computeConfidence(expScore, explicitSourceMatched = explicitSource != null, hasStrongIntentCue = false)
            if (bestExpense != null && chosenSource != null && confidence >= INSTANT_CONFIDENCE_THRESHOLD) {
                val reason = if (language == AppLanguage.TURKISH) {
                    "⚡ Hızlı Beyin · ${bestExpense.name} ← ${chosenSource.name}"
                } else {
                    "⚡ Fast Brain · ${bestExpense.name} ← ${chosenSource.name}"
                }
                return HybridRouteDecision.InstantProposal(
                    proposal = PendingAiProposal(
                        id = UUID.randomUUID().toString(),
                        sourceMemoId = memoId,
                        sourceText = trimmed,
                        title = cleanedTitle.ifBlank { bestExpense.name },
                        fromAccountId = chosenSource.id,
                        toAccountId = bestExpense.id,
                        amountCents = amountCents,
                        currencyCode = detectedCurrency,
                        note = "",
                        confidence = confidence,
                        reasoning = reason,
                        createdAt = nowMs,
                        isSelected = true
                    ),
                    matchedMemory = false,
                    isHighConfidence = confidence >= AUTO_RECORD_CONFIDENCE_THRESHOLD
                )
            }
        }

        // Fallback: Fast Brain isn't confident enough -> wake Giant LLM!
        return HybridRouteDecision.EscalateToGiant(
            reason = EscalationReason.AMBIGUOUS_CATEGORY,
            explanationTr = "Kategori belirsiz — Yerel AI'nın karar vermesi bekleniyor",
            explanationEn = "Category uncertain — Waiting for Local AI Giant"
        )
    }

    /**
     * Extracts a clean normalized merchant/item keyword from a confirmed transaction title
     * to teach Fast Brain's Merchant Memory.
     */
    fun extractMerchantKeyword(title: String): String {
        val norm = normalizeText(title)
        val tokens = norm.split(Regex("""\s+"""))
            .map { it.trim('\'', '"', '.', ',', '-', ':', ';') }
            .filter { it.length >= 3 && it !in STOP_WORDS && !it.all { ch -> ch.isDigit() } }
        return tokens.take(2).joinToString(" ").trim()
    }

    private fun findBestMerchantRule(
        normUtterance: String,
        rules: List<MerchantRuleEntity>,
        accById: Map<String, Account>
    ): MerchantRuleEntity? {
        var best: MerchantRuleEntity? = null
        var bestScore = 0
        for (rule in rules) {
            if (rule.fromAccountId !in accById || rule.toAccountId !in accById) continue
            val kw = rule.normalizedKeyword
            if (kw.length < 3) continue
            val matched = normUtterance.contains(kw) ||
                (kw.contains(' ') && kw.split(' ').all { part -> part.length >= 3 && normUtterance.contains(part) })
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

    private fun scoreBestAccount(
        normUtterance: String,
        words: List<String>,
        candidates: List<Account>,
        currency: String,
        usageCounts: Map<String, Int>
    ): Pair<Account?, Int> {
        if (candidates.isEmpty()) return null to 0

        // Find semantic category targets triggered by utterance words
        val boostedCategoryTargets = mutableSetOf<String>()
        for ((triggers, targets) in CATEGORY_KEYWORD_GROUPS) {
            if (triggers.any { trig -> normUtterance.contains(trig) }) {
                boostedCategoryTargets.addAll(targets)
            }
        }

        var bestAcc: Account? = null
        var bestScore = 0

        for (acc in candidates) {
            val accNorm = normalizeText(acc.name)
            val descNorm = normalizeText(acc.description)
            var score = 0

            // Direct account name inclusion
            if (accNorm.length >= 3 && normUtterance.contains(accNorm)) {
                score += 60
            }

            // Token-level overlap between utterance & account name/description
            val accTokens = (accNorm + " " + descNorm)
                .split(Regex("""[\s/(),\-]+"""))
                .filter { it.length >= 3 && it !in STOP_WORDS }

            for (w in words) {
                if (w.length < 3 || w in STOP_WORDS) continue
                for (at in accTokens) {
                    if (w == at) score += 45
                    else if (w.startsWith(at) || at.startsWith(w)) score += 32
                }
            }

            // Semantic domain keyword group match
            for (target in boostedCategoryTargets) {
                if (accNorm.contains(target) || descNorm.contains(target)) {
                    score += 42
                }
            }

            if (score > 0) {
                if (acc.currency.equals(currency, ignoreCase = true)) score += 6
                score += (usageCounts[acc.id] ?: 0).coerceAtMost(20) / 3
                if (score > bestScore) {
                    bestScore = score
                    bestAcc = acc
                }
            }
        }

        return bestAcc to bestScore
    }

    private fun detectExplicitPaymentAccount(
        normUtterance: String,
        fundingAccounts: List<Account>,
        currency: String,
        usageCounts: Map<String, Int>
    ): Account? {
        if (fundingAccounts.isEmpty()) return null

        // 1. Direct account name match first (e.g. "Garanti", "İş Bankası", "Ziraat")
        val directMatch = fundingAccounts
            .filter { acc ->
                val accNorm = normalizeText(acc.name)
                accNorm.length >= 3 && (
                    normUtterance.contains(accNorm) ||
                        accNorm.split(Regex("""[\s()\-]+"""))
                            .any { tok -> tok.length >= 4 && tok !in STOP_WORDS && normUtterance.contains(tok) }
                    )
            }
            .maxByOrNull { (if (it.currency.equals(currency, true)) 100 else 0) + (usageCounts[it.id] ?: 0) }
        if (directMatch != null) return directMatch

        // 2. Credit card cues -> LIABILITY account
        if (PAYMENT_CARD_CUES.any { normUtterance.contains(it) }) {
            return fundingAccounts
                .filter { it.type == AccountType.LIABILITY || normalizeText(it.name).contains("kart") || normalizeText(it.name).contains("card") }
                .maxByOrNull { (if (it.currency.equals(currency, true)) 100 else 0) + (usageCounts[it.id] ?: 0) }
        }

        // 3. Cash / Wallet cues -> Cash ASSET account
        if (PAYMENT_CASH_CUES.any { normUtterance.contains(it) }) {
            return fundingAccounts
                .filter { acc ->
                    acc.type == AccountType.ASSET && (
                        normalizeText(acc.name).contains("nakit") ||
                            normalizeText(acc.name).contains("cuzdan") ||
                            normalizeText(acc.name).contains("cash") ||
                            normalizeText(acc.name).contains("wallet")
                        )
                }
                .maxByOrNull { (if (it.currency.equals(currency, true)) 100 else 0) + (usageCounts[it.id] ?: 0) }
        }

        // 4. Bank cues -> Bank ASSET account
        if (PAYMENT_BANK_CUES.any { normUtterance.contains(it) }) {
            return fundingAccounts
                .filter { acc ->
                    acc.type == AccountType.ASSET && (
                        normalizeText(acc.name).contains("bank") ||
                            normalizeText(acc.name).contains("vadesiz") ||
                            normalizeText(acc.name).contains("checking")
                        )
                }
                .maxByOrNull { (if (it.currency.equals(currency, true)) 100 else 0) + (usageCounts[it.id] ?: 0) }
        }

        return null
    }

    private fun pickDefaultFundingAccount(
        fundingAccounts: List<Account>,
        currency: String,
        usageCounts: Map<String, Int>
    ): Account? {
        return fundingAccounts
            .sortedWith(
                compareByDescending<Account> { it.currency.equals(currency, ignoreCase = true) }
                    .thenByDescending { it.type == AccountType.ASSET }
                    .thenByDescending { usageCounts[it.id] ?: 0 }
            )
            .firstOrNull()
    }

    private fun computeConfidence(
        categoryScore: Int,
        explicitSourceMatched: Boolean,
        hasStrongIntentCue: Boolean
    ): Float {
        if (categoryScore < 35) return 0.45f
        var conf = when {
            categoryScore >= 60 -> 0.86f
            categoryScore >= 42 -> 0.81f
            else -> 0.76f
        }
        if (explicitSourceMatched) conf += 0.06f
        if (hasStrongIntentCue) conf += 0.04f
        return conf.coerceIn(0f, 0.96f)
    }

    internal fun extractAllAmountsCents(raw: String): List<Long> {
        val cleaned = raw.replace("'", "").replace("’", "")
        val results = mutableListOf<Long>()
        for (match in NUMBER_TOKEN_REGEX.findAll(cleaned)) {
            val token = match.value
            // Skip tokens that look like a store name number (e.g. A101)
            val startIdx = match.range.first
            if (startIdx > 0 && cleaned[startIdx - 1].isLetter()) continue
            val cents = parseFlexibleAmountToCents(token)
            if (cents != null && cents > 0L) {
                results.add(cents)
            }
        }
        return results
    }

    private fun parseFlexibleAmountToCents(token: String): Long? {
        // Distinguish "1.250,50" (Turkish), "1,250.50" (US), "1.250" (thousands), "450,50" (decimal), "450.50" (decimal)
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
                val after = token.substringAfterLast(',')
                if (after.length == 3 && token.substringBeforeLast(',').all { it.isDigit() }) {
                    token.replace(",", "")
                } else {
                    token.replace(',', '.')
                }
            }
            hasDot -> {
                val after = token.substringAfterLast('.')
                if (after.length == 3 && token.substringBeforeLast('.').all { it.isDigit() }) {
                    token.replace(".", "")
                } else {
                    token
                }
            }
            else -> token
        }
        val value = normalized.toDoubleOrNull() ?: return null
        return (value * 100.0).roundToLong()
    }

    private fun parseSpokenAmountCents(norm: String): Long? {
        val units = mapOf(
            "bir" to 1L, "iki" to 2L, "üç" to 3L, "uc" to 3L, "dört" to 4L, "dort" to 4L,
            "beş" to 5L, "bes" to 5L, "altı" to 6L, "alti" to 6L, "yedi" to 7L,
            "sekiz" to 8L, "dokuz" to 9L,
            "on" to 10L, "yirmi" to 20L, "otuz" to 30L, "kırk" to 40L, "kirk" to 40L,
            "elli" to 50L, "altmış" to 60L, "altmis" to 60L, "yetmiş" to 70L, "yetmis" to 70L,
            "seksen" to 80L, "doksan" to 90L,
            "one" to 1L, "two" to 2L, "three" to 3L, "four" to 4L, "five" to 5L,
            "ten" to 10L, "twenty" to 20L, "thirty" to 30L, "forty" to 40L, "fifty" to 50L
        )
        val tokens = norm.split(Regex("""\s+"""))
        var total = 0L
        var current = 0L
        var found = false

        for (t in tokens) {
            when {
                t == "yüz" || t == "yuz" || t == "hundred" -> {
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
        for ((regex, code) in CURRENCY_PATTERNS) {
            if (regex.containsMatchIn(raw)) return code
        }
        return SupportedCurrencies.normalizeCode(defaultCurrency)
    }

    private fun buildCleanTitle(raw: String, rememberedTitle: String?, language: AppLanguage): String {
        if (!rememberedTitle.isNullOrBlank()) return rememberedTitle
        val stripped = raw
            .replace(NUMBER_TOKEN_REGEX, " ")
            .replace(Regex("""[₺$€£]"""), " ")
            .split(Regex("""\s+"""))
            .map { it.trim(',', '.', ';', ':', '-', '!', '?') }
            .filter { token ->
                val n = normalizeText(token)
                n.isNotBlank() && n !in STOP_WORDS
            }
            .take(4)
            .joinToString(" ")
            .trim()
        return if (stripped.isNotBlank()) {
            stripped.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(language.locale) else ch.toString()
            }
        } else {
            raw.take(32)
        }
    }

    private fun normalizeText(input: String): String {
        return input
            .lowercase(Locale("tr", "TR"))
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
}
