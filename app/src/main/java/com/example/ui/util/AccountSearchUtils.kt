package com.example.ui.util

import com.example.model.Account
import java.util.Locale

/**
 * Shared Turkish-diacritic-insensitive, multi-token instant search utility
 * used across every account list and account picker in GnuCash Pocket.
 */
object AccountSearchUtils {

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
     * Returns true if every whitespace-separated word in [rawQuery] matches
     * the account's name, parent path, description, currency, or localized type label.
     */
    fun matchesAccount(
        account: Account,
        rawQuery: String,
        parentName: String = "",
        typeLabel: String = ""
    ): Boolean {
        val normQuery = normalize(rawQuery)
        if (normQuery.isBlank()) return true
        val tokens = normQuery.split(Regex("""\s+""")).filter { it.isNotBlank() }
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
        val normQuery = normalize(rawQuery)
        if (normQuery.isBlank()) return true
        val tokens = normQuery.split(Regex("""\s+""")).filter { it.isNotBlank() }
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
}
