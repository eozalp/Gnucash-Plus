package com.example.data.importexport

import android.content.Context
import android.util.Base64
import com.example.data.repository.ExportFormat
import com.example.data.repository.GnuCashRepository
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPOutputStream

/**
 * Generates a single self-contained Interactive HTML Ledger report by embedding the full
 * gzipped GnuCash XML and current FX metadata into [TEMPLATE_ASSET].
 *
 * Recipients open the `.html` directly on any phone or desktop browser (100% offline) to
 * explore all periods, charts, accounts, transactions, and even download the raw GnuCash XML.
 */
object InteractiveHtmlReportExporter {

    private const val TEMPLATE_ASSET = "interactive_report_template.html"
    private const val PLACEHOLDER = "<!--__EMBEDDED_LEDGER_PLACEHOLDER__-->"

    suspend fun buildHtmlReport(
        context: Context,
        repository: GnuCashRepository,
        bookName: String,
        baseCurrency: String,
        ratesToTry: Map<String, Double>
    ): String {
        val template = context.assets.open(TEMPLATE_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val xmlBytes = ByteArrayOutputStream().use { baos ->
            repository.exportToStream(
                outputStream = baos,
                format = ExportFormat.GNUCASH_XML,
                sinceTimestampMs = null
            )
            baos.toByteArray()
        }

        val gzBytes = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { gz -> gz.write(xmlBytes) }
            baos.toByteArray()
        }
        val gzBase64 = Base64.encodeToString(gzBytes, Base64.NO_WRAP)

        val ratesJson = JSONObject()
        ratesJson.put("TRY", 1.0)
        for ((code, rate) in ratesToTry) {
            if (rate.isFinite() && rate > 0.0) {
                ratesJson.put(code.uppercase(Locale.US), rate)
            }
        }
        val metaJson = JSONObject().apply {
            put("bookName", bookName.ifBlank { "GnuCash Pocket Plus" })
            put("baseCurrency", baseCurrency.ifBlank { "TRY" }.uppercase(Locale.US))
            put("ratesToTry", ratesJson)
            put("exportedAt", System.currentTimeMillis())
        }.toString().replace("</", "<\\/")

        val embeddedBlock = buildString(gzBase64.length + metaJson.length + 160) {
            append("<script type=\"application/json\" id=\"embeddedMeta\">")
            append(metaJson)
            append("</script>\n<script type=\"text/plain\" id=\"embeddedXmlGz\">")
            append(gzBase64)
            append("</script>")
        }

        return if (template.contains(PLACEHOLDER)) {
            template.replace(PLACEHOLDER, embeddedBlock)
        } else {
            template.replace("</body>", "$embeddedBlock\n</body>")
        }
    }

    suspend fun exportToOutputStream(
        context: Context,
        repository: GnuCashRepository,
        bookName: String,
        baseCurrency: String,
        ratesToTry: Map<String, Double>,
        outputStream: OutputStream
    ): Long {
        val htmlBytes = buildHtmlReport(context, repository, bookName, baseCurrency, ratesToTry)
            .toByteArray(Charsets.UTF_8)
        outputStream.write(htmlBytes)
        outputStream.flush()
        return htmlBytes.size.toLong()
    }

    suspend fun createShareableHtmlFile(
        context: Context,
        repository: GnuCashRepository,
        bookName: String,
        baseCurrency: String,
        ratesToTry: Map<String, Double>
    ): File {
        val dir = File(context.cacheDir, "shared_reports").apply { mkdirs() }
        // Clean old cached reports so cache stays lean
        dir.listFiles()?.forEach { old ->
            if (System.currentTimeMillis() - old.lastModified() > 24L * 3600L * 1000L) {
                runCatching { old.delete() }
            }
        }
        val safeBook = bookName
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "gnucash_plus" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(dir, "${safeBook}_rapor_${stamp}.html")
        val html = buildHtmlReport(context, repository, bookName, baseCurrency, ratesToTry)
        outFile.writeText(html, Charsets.UTF_8)
        return outFile
    }
}
