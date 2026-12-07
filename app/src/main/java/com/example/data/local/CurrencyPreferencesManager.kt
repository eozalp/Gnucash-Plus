package com.example.data.local

import android.content.SharedPreferences
import com.example.model.CurrencyInfo
import com.example.model.SupportedCurrencies
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists user-created custom currencies alongside independent View Currency and Input Currency
 * preferences without altering Room schemas or breaking GnuCash file compatibility.
 */
class CurrencyPreferencesManager(private val prefs: SharedPreferences) {

    companion object {
        private const val KEY_CUSTOM_CURRENCIES = "custom_currencies_json_v1"
        private const val KEY_VIEW_CURRENCY = "view_currency_v1"
        private const val KEY_INPUT_CURRENCY = "input_currency_v1"
        private const val KEY_LEGACY_BASE_CURRENCY = "base_currency"
    }

    fun loadCustomCurrencies(): List<CurrencyInfo> {
        val raw = prefs.getString(KEY_CUSTOM_CURRENCIES, null)
        if (raw.isNullOrBlank()) {
            SupportedCurrencies.setCustomCurrencies(emptyList())
            return emptyList()
        }
        val list = mutableListOf<CurrencyInfo>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val code = SupportedCurrencies.sanitizeCode(obj.optString("code"))
                val symbol = obj.optString("symbol").ifBlank { "$code " }
                val nameTr = obj.optString("nameTr").ifBlank { code }
                val nameEn = obj.optString("nameEn").ifBlank { nameTr }
                val rateToTry = obj.optDouble("defaultRateToTry", 1.0).takeIf { it.isFinite() && it > 0.0 } ?: 1.0
                if (code.isNotBlank() && SupportedCurrencies.BUILT_IN.none { it.code == code }) {
                    list.add(
                        CurrencyInfo(
                            code = code,
                            symbol = symbol,
                            nameTr = nameTr,
                            nameEn = nameEn,
                            defaultRateToTry = rateToTry,
                            isCustom = true,
                            commoditySpace = SupportedCurrencies.commoditySpaceFor(code)
                        )
                    )
                }
            }
        }
        SupportedCurrencies.setCustomCurrencies(list)
        return SupportedCurrencies.getCustomCurrencies()
    }

    fun saveCustomCurrencies(list: List<CurrencyInfo>): List<CurrencyInfo> {
        SupportedCurrencies.setCustomCurrencies(list)
        val clean = SupportedCurrencies.getCustomCurrencies()
        val arr = JSONArray()
        for (c in clean) {
            arr.put(
                JSONObject().apply {
                    put("code", c.code)
                    put("symbol", c.symbol)
                    put("nameTr", c.nameTr)
                    put("nameEn", c.nameEn)
                    put("defaultRateToTry", c.defaultRateToTry)
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM_CURRENCIES, arr.toString()).apply()
        return clean
    }

    fun addOrUpdateCustomCurrency(
        code: String,
        symbol: String,
        name: String,
        rateToTry: Double
    ): Pair<CurrencyInfo, List<CurrencyInfo>> {
        val cleanCode = SupportedCurrencies.sanitizeCode(code)
        require(cleanCode.length in 2..10) { "Currency code must be 2-10 letters/digits." }
        require(SupportedCurrencies.BUILT_IN.none { it.code == cleanCode }) {
            "Currency $cleanCode already exists as a built-in currency."
        }
        val cleanSymbol = symbol.trim().ifBlank { "$cleanCode " }.let { s ->
            // Add trailing space for multi-char text symbols like "BTC " or "gr "
            if (s.length > 1 && s.all { it.isLetterOrDigit() }) "$s " else s
        }
        val cleanName = name.trim().ifBlank { cleanCode }
        val safeRate = if (rateToTry.isFinite() && rateToTry > 0.0) rateToTry else 1.0

        val created = CurrencyInfo(
            code = cleanCode,
            symbol = cleanSymbol,
            nameTr = cleanName,
            nameEn = cleanName,
            defaultRateToTry = safeRate,
            isCustom = true,
            commoditySpace = SupportedCurrencies.commoditySpaceFor(cleanCode)
        )
        val updatedList = loadCustomCurrencies().filterNot { it.code == cleanCode } + created
        val persisted = saveCustomCurrencies(updatedList)
        return created to persisted
    }

    fun deleteCustomCurrency(code: String): List<CurrencyInfo> {
        val cleanCode = SupportedCurrencies.sanitizeCode(code)
        val updated = loadCustomCurrencies().filterNot { it.code == cleanCode }
        return saveCustomCurrencies(updated)
    }

    fun getViewCurrency(fallback: String): String {
        val stored = prefs.getString(KEY_VIEW_CURRENCY, null)
            ?: prefs.getString(KEY_LEGACY_BASE_CURRENCY, null)
            ?: fallback
        return resolveRegisteredOrFallback(stored, fallback)
    }

    fun setViewCurrency(code: String): String {
        val clean = SupportedCurrencies.normalizeCode(code)
        prefs.edit()
            .putString(KEY_VIEW_CURRENCY, clean)
            .putString(KEY_LEGACY_BASE_CURRENCY, clean)
            .apply()
        return clean
    }

    fun getInputCurrency(fallback: String): String {
        val stored = prefs.getString(KEY_INPUT_CURRENCY, null) ?: fallback
        return resolveRegisteredOrFallback(stored, fallback)
    }

    fun setInputCurrency(code: String): String {
        val clean = SupportedCurrencies.normalizeCode(code)
        prefs.edit().putString(KEY_INPUT_CURRENCY, clean).apply()
        return clean
    }

    private fun resolveRegisteredOrFallback(raw: String, fallback: String): String {
        val clean = raw.trim().uppercase()
        return if (SupportedCurrencies.ALL.any { it.code.equals(clean, ignoreCase = true) }) {
            clean
        } else {
            SupportedCurrencies.normalizeCode(fallback)
        }
    }
}
