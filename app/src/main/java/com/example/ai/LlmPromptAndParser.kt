package com.example.ai

import com.example.model.Account
import com.example.model.AccountType
import com.example.model.PendingAiProposal
import com.example.model.SupportedCurrencies
import com.example.ui.i18n.AppLanguage
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToLong

object LlmPromptAndParser {

    fun buildPrompt(
        memoText: String,
        accounts: List<Account>,
        language: AppLanguage,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): String {
        val usableAccounts = accounts.filter { !it.isPlaceholder }
        val chartLines = usableAccounts.joinToString("\n") { acc ->
            val descPart = if (acc.description.isNotBlank()) " (${acc.description})" else ""
            "- id=\"${acc.id}\" | name=\"${acc.name}\" | type=${acc.type.name} | currency=${acc.currency}$descPart"
        }

        val langHint = if (language == AppLanguage.TURKISH) {
            "User speaks Turkish (Türkiye). Default currency is $defaultCurrency (TL/TRY). Respond with title and reasoning in Turkish."
        } else {
            "User speaks English. Default currency is $defaultCurrency. Respond with title and reasoning in English."
        }

        return """
You are an offline double-entry GnuCash accounting assistant.
$langHint

CHART OF ACCOUNTS (choose ONLY from these exact account IDs):
$chartLines

DOUBLE-ENTRY RULES:
- For an EXPENSE (spending money): fromAccountId = Asset or Liability account (Cash/Bank/Credit Card), toAccountId = Expense account.
- For INCOME (receiving money): fromAccountId = Income account, toAccountId = Asset account (Bank/Cash).
- For a TRANSFER (e.g. buying USD or paying credit card): fromAccountId = source account, toAccountId = destination account.
- Supported currency codes: TRY, USD, EUR, GBP, CHF, XAU.
- If the spoken note contains multiple separate transactions, return a JSON array of objects. Otherwise return a single JSON object.

Output ONLY valid JSON with no extra text:
{
  "title": "short payee or description",
  "amount": 450.50,
  "currency": "$defaultCurrency",
  "fromAccountId": "exact_account_id",
  "toAccountId": "exact_account_id",
  "note": "brief memo",
  "confidence": 0.92,
  "reasoning": "1-sentence explanation of why these accounts were chosen"
}

SPOKEN NOTE:
"$memoText"

JSON:
""".trimIndent()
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

        val cleaned = stripMarkdownFences(rawLlmOutput).trim()
        val jsonObjects = extractJsonObjects(cleaned)
        if (jsonObjects.isEmpty()) return emptyList()

        val defaultFrom = usableAccounts.firstOrNull { it.type == AccountType.ASSET }
            ?: usableAccounts.first()
        val defaultTo = usableAccounts.firstOrNull { it.type == AccountType.EXPENSE }
            ?: usableAccounts.firstOrNull { it.id != defaultFrom.id }
            ?: defaultFrom

        return jsonObjects.mapNotNull { obj ->
            val rawAmount = parseAmount(obj.opt("amount"))
            val amountCents = (rawAmount * 100.0).roundToLong().coerceAtLeast(0L)
            val currency = SupportedCurrencies.normalizeCode(
                obj.optString("currency").ifBlank { defaultCurrency }
            )

            val resolvedFrom = resolveAccount(
                obj.optString("fromAccountId").ifBlank { obj.optString("from_account_id") },
                obj.optString("fromAccount").ifBlank { obj.optString("from") },
                usableAccounts
            ) ?: defaultFrom

            var resolvedTo = resolveAccount(
                obj.optString("toAccountId").ifBlank { obj.optString("to_account_id") },
                obj.optString("toAccount").ifBlank { obj.optString("to") },
                usableAccounts
            ) ?: defaultTo

            if (resolvedTo.id == resolvedFrom.id && usableAccounts.size > 1) {
                resolvedTo = usableAccounts.first { it.id != resolvedFrom.id }
            }

            val title = obj.optString("title")
                .ifBlank { obj.optString("description") }
                .ifBlank { sourceText.take(40) }
                .trim()

            val note = obj.optString("note").ifBlank { obj.optString("memo") }.trim()
            val confidence = obj.optDouble("confidence", 0.80).toFloat().coerceIn(0.1f, 1.0f)
            val reasoning = obj.optString("reasoning").trim()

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
        return match?.groupValues?.getOrNull(1) ?: input
    }

    private fun extractJsonObjects(text: String): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        val firstArrayIdx = text.indexOf('[')
        val firstObjIdx = text.indexOf('{')

        // Try JSON array first if '[' precedes '{'
        if (firstArrayIdx >= 0 && (firstObjIdx < 0 || firstArrayIdx < firstObjIdx)) {
            val lastArrayIdx = text.lastIndexOf(']')
            if (lastArrayIdx > firstArrayIdx) {
                val slice = text.substring(firstArrayIdx, lastArrayIdx + 1)
                runCatching {
                    val arr = JSONArray(slice)
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { result.add(it) }
                    }
                }
                if (result.isNotEmpty()) return result
            }
        }

        // Try single JSON object
        if (firstObjIdx >= 0) {
            val lastObjIdx = text.lastIndexOf('}')
            if (lastObjIdx > firstObjIdx) {
                val slice = text.substring(firstObjIdx, lastObjIdx + 1)
                runCatching {
                    val obj = JSONObject(slice)
                    if (obj.has("transactions") && obj.optJSONArray("transactions") != null) {
                        val arr = obj.getJSONArray("transactions")
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.let { result.add(it) }
                        }
                    } else {
                        result.add(obj)
                    }
                }
            }
        }
        return result
    }

    private fun parseAmount(value: Any?): Double {
        return when (value) {
            is Number -> value.toDouble()
            is String -> {
                val normalized = value
                    .replace("₺", "")
                    .replace("$", "")
                    .replace("€", "")
                    .replace("£", "")
                    .replace("TL", "", ignoreCase = true)
                    .replace("TRY", "", ignoreCase = true)
                    .replace("USD", "", ignoreCase = true)
                    .replace("EUR", "", ignoreCase = true)
                    .trim()
                // Handle Turkish format like "1.250,50" vs US "1,250.50"
                val cleanNumber = if (normalized.contains(',') && normalized.contains('.')) {
                    if (normalized.lastIndexOf(',') > normalized.lastIndexOf('.')) {
                        normalized.replace(".", "").replace(',', '.')
                    } else {
                        normalized.replace(",", "")
                    }
                } else if (normalized.contains(',')) {
                    normalized.replace(',', '.')
                } else {
                    normalized
                }
                cleanNumber.toDoubleOrNull() ?: 0.0
            }
            else -> 0.0
        }
    }

    private fun resolveAccount(
        idCandidate: String,
        nameCandidate: String,
        usableAccounts: List<Account>
    ): Account? {
        if (idCandidate.isNotBlank()) {
            usableAccounts.firstOrNull { it.id.equals(idCandidate.trim(), ignoreCase = true) }?.let { return it }
            usableAccounts.firstOrNull { it.name.equals(idCandidate.trim(), ignoreCase = true) }?.let { return it }
        }
        if (nameCandidate.isNotBlank()) {
            val target = nameCandidate.trim()
            usableAccounts.firstOrNull { it.name.equals(target, ignoreCase = true) }?.let { return it }
            usableAccounts.firstOrNull {
                it.name.contains(target, ignoreCase = true) || target.contains(it.name, ignoreCase = true)
            }?.let { return it }
        }
        return null
    }
}
