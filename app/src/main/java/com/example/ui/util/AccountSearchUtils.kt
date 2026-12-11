package com.example.ui.util

import com.example.model.Account
import java.util.Locale

/**
 * Shared Turkish-diacritic-insensitive, multi-token instant search utility
 * used across every account list and account picker in GnuCash Pocket.
 */
object AccountSearchUtils {

    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun normalize(text: String): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                'İ', 'I', 'ı', 'i' -> sb.append('i')
                'Ş', 'ş' -> sb.append('s')
                'Ğ', 'ğ' -> sb.append('g')
                'Ü', 'ü' -> sb.append('u')
                'Ö', 'ö' -> sb.append('o')
                'Ç', 'ç' -> sb.append('c')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().trim()
    }

    /**
     * Normalizes and splits [rawQuery] once so callers filtering large lists avoid
     * re-normalizing and re-splitting on every single item.
     */
    fun tokenizeQuery(rawQuery: String): List<String> {
        val normQuery = normalize(rawQuery)
        if (normQuery.isBlank()) return emptyList()
        return normQuery.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
    }

    /**
     * Returns true if every whitespace-separated word in [rawQuery] matches
     * the account's name, parent path, description, currency, or localized type label.
     */
    fun matchesAccount(
        account: Account,
        rawQuery: String,
        parentName: String = "",
        typeLabel: String = ""
    ): Boolean {
        val tokens = tokenizeQuery(rawQuery)
        return matchesAccountTokens(account, tokens, parentName, typeLabel)
    }

    fun matchesAccountTokens(
        account: Account,
        tokens: List<String>,
        parentName: String = "",
        typeLabel: String = ""
    ): Boolean {
        if (tokens.isEmpty()) return true
        val haystack = normalize(
            "${account.name} $parentName ${account.description} ${account.currency} $typeLabel"
        )
        return tokens.all { tok -> haystack.contains(tok) }
    }

    /**
     * Generic text matcher for report rows (category names, mover account names, etc.).
     */
    fun matchesText(rawQuery: String, vararg fields: String): Boolean {
        val tokens = tokenizeQuery(rawQuery)
        return matchesTextTokens(tokens, *fields)
    }

    fun matchesTextTokens(tokens: List<String>, vararg fields: String): Boolean {
        if (tokens.isEmpty()) return true
        val haystack = normalize(fields.joinToString(" "))
        return tokens.all { tok -> haystack.contains(tok) }
    }

    /**
     * Builds a map of accountId -> immediate parent name for instant breadcrumb display & search.
     */
    fun buildParentNameMap(accounts: List<Account>): Map<String, String> {
        val byId = accounts.associateBy { it.id }
        val result = HashMap<String, String>(accounts.size)
        for (acc in accounts) {
            val parent = acc.parentId?.let { byId[it]?.name }
            if (!parent.isNullOrBlank()) {
                result[acc.id] = parent
            }
        }
        return result
    }

    /**
     * Builds GnuCash colon-delimited full path, e.g. "Varlık:#Nakit" or "Gider:Mutfak Ve Temizlik".
     */
    fun buildColonPath(accountId: String, byId: Map<String, Account>): String {
        val parts = ArrayList<String>(4)
        var current: Account? = byId[accountId]
        var guard = 0
        while (current != null && guard < 12) {
            parts.add(current.name)
            current = current.parentId?.let { byId[it] }
            guard++
        }
        parts.reverse()
        return parts.joinToString(":")
    }

    /**
     * Builds a map of accountId -> full GnuCash colon path (e.g. "Gider:Fatura").
     */
    fun buildFullPathMap(accounts: List<Account>): Map<String, String> {
        val byId = accounts.associateBy { it.id }
        val result = HashMap<String, String>(accounts.size)
        for (acc in accounts) {
            result[acc.id] = buildColonPath(acc.id, byId)
        }
        return result
    }
}

