package com.example.data.fx

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LiveFxFetchResult(
    val ratesToTry: Map<String, Double>,
    val dateKey: String,
    val sourceLabel: String
)

/**
 * Fetches live TRY exchange rates from the Central Bank of Türkiye (TCMB) XML feed
 * with automatic fallback to Frankfurter (ECB). Fails cleanly when offline so cached rates stay intact.
 */
object ExchangeRateService {

    private const val TCMB_TODAY_URL = "https://www.tcmb.gov.tr/kurlar/today.xml"
    private const val FRANKFURTER_URL = "https://api.frankfurter.app/latest?from=TRY&to=USD,EUR,GBP,CHF,JPY"

    private val TRACKED_CODES = setOf("USD", "EUR", "GBP", "CHF", "JPY")

    suspend fun fetchLiveRatesToTry(existingRates: Map<String, Double>): LiveFxFetchResult = withContext(Dispatchers.IO) {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        // 1. Primary: TCMB Official Daily Bulletin (XML)
        val tcmbResult = runCatching {
            val xml = httpGetText(TCMB_TODAY_URL, timeoutMs = 8000)
            val parsed = parseTcmbXml(xml)
            if (parsed.size >= 2) {
                val merged = existingRates.toMutableMap()
                merged["TRY"] = 1.0
                merged.putAll(parsed)
                LiveFxFetchResult(
                    ratesToTry = merged,
                    dateKey = todayKey,
                    sourceLabel = "TCMB"
                )
            } else {
                null
            }
        }.getOrNull()

        if (tcmbResult != null) return@withContext tcmbResult

        // 2. Fallback: Frankfurter (ECB) JSON
        val ecbResult = runCatching {
            val json = httpGetText(FRANKFURTER_URL, timeoutMs = 8000)
            val parsed = parseFrankfurterJson(json)
            if (parsed.size >= 2) {
                val merged = existingRates.toMutableMap()
                merged["TRY"] = 1.0
                merged.putAll(parsed)
                LiveFxFetchResult(
                    ratesToTry = merged,
                    dateKey = todayKey,
                    sourceLabel = "ECB (Frankfurter)"
                )
            } else {
                null
            }
        }.getOrNull()

        if (ecbResult != null) return@withContext ecbResult

        throw IllegalStateException("Could not reach TCMB or ECB rate servers. Check your internet connection.")
    }

    /**
     * Pure-Kotlin parser for TCMB XML (`<Currency CurrencyCode="USD">...<Unit>1</Unit>...<ForexSelling>35.25</ForexSelling>`).
     * Handles JPY where `<Unit>100</Unit>` so returned rate is always `1 UNIT = ? TRY`.
     */
    fun parseTcmbXml(xml: String): Map<String, Double> {
        val result = mutableMapOf<String, Double>()
        val currencyBlockRegex = Regex("""<Currency[^>]*CurrencyCode="([A-Z]{3})"[^>]*>(.*?)</Currency>""", RegexOption.DOT_MATCHES_ALL)
        val unitRegex = Regex("""<Unit>([^<]+)</Unit>""")
        val sellingRegex = Regex("""<ForexSelling>([^<]+)</ForexSelling>""")
        val buyingRegex = Regex("""<ForexBuying>([^<]+)</ForexBuying>""")

        for (match in currencyBlockRegex.findAll(xml)) {
            val code = match.groupValues[1].uppercase(Locale.US)
            if (code !in TRACKED_CODES) continue
            val body = match.groupValues[2]
            val unit = unitRegex.find(body)?.groupValues?.get(1)?.trim()?.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0
            val rawRate = sellingRegex.find(body)?.groupValues?.get(1)?.trim()?.toDoubleOrNull()
                ?: buyingRegex.find(body)?.groupValues?.get(1)?.trim()?.toDoubleOrNull()
                ?: continue
            if (rawRate > 0.0) {
                result[code] = rawRate / unit
            }
        }
        return result
    }

    /**
     * Pure-Kotlin parser for Frankfurter JSON (`{"rates":{"USD":0.0285,"EUR":0.0260}}`).
     * Inverts `1 TRY = X FOREIGN` into `1 FOREIGN = (1/X) TRY`.
     */
    fun parseFrankfurterJson(json: String): Map<String, Double> {
        val result = mutableMapOf<String, Double>()
        val ratesBlock = Regex(""""rates"\s*:\s*\{([^}]+)\}""").find(json)?.groupValues?.get(1) ?: return result
        val entryRegex = Regex(""""([A-Z]{3})"\s*:\s*([0-9.]+)""")
        for (m in entryRegex.findAll(ratesBlock)) {
            val code = m.groupValues[1].uppercase(Locale.US)
            if (code !in TRACKED_CODES) continue
            val perTry = m.groupValues[2].toDoubleOrNull() ?: continue
            if (perTry > 0.0) {
                result[code] = 1.0 / perTry
            }
        }
        return result
    }

    private fun httpGetText(urlStr: String, timeoutMs: Int): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "GnuCashPocket/3.3 Android")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code from $urlStr")
            }
            return BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
