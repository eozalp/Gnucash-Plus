package com.example.data.importexport

import android.content.Context
import android.util.Base64
import android.util.Base64OutputStream
import com.example.data.repository.ExportFormat
import com.example.data.repository.GnuCashExportSummary
import com.example.data.repository.GnuCashRepository
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Generates a single self-contained Interactive HTML Ledger report by streaming the full
 * gzipped GnuCash XML (Base64-chunked) and current FX metadata into [TEMPLATE_ASSET].
 *
 * Recipients open the `.html` directly on any phone or desktop browser (100% offline) to
 * explore all periods, charts, accounts, transactions, and even download the raw GnuCash XML.
 */
object InteractiveHtmlReportExporter {

    private const val TEMPLATE_ASSET = "interactive_report_template.html"
    private const val PLACEHOLDER = "<!--__EMBEDDED_LEDGER_PLACEHOLDER__-->"

    /**
     * Streams the full Interactive HTML report into [outputFile] using a temp GZIP stage and
     * chunked Base64 streaming so huge ledgers never hold 5–6x copies in RAM.
     */
    suspend fun stageHtmlReportToFile(
        context: Context,
        repository: GnuCashRepository,
        bookId: String = "alvetak-ledger-book-v2",
        bookGuidOverride: String? = null,
        rootGuidOverride: String? = null,
        bookName: String,
        baseCurrency: String,
        ratesToTry: Map<String, Double>,
        outputFile: File
    ): GnuCashExportSummary {
        val template = context.assets.open(TEMPLATE_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val tmpGz = File(context.cacheDir, "html_embed_${UUID.randomUUID().toString().take(8)}.gnucash.gz")
        try {
            val exportSummary = FileOutputStream(tmpGz).use { fos ->
                repository.exportToStream(
                    format = ExportFormat.GNUCASH_GZIP,
                    outputStream = fos,
                    sinceTimestampMs = null,
                    bookId = bookId,
                    bookGuidOverride = bookGuidOverride,
                    rootGuidOverride = rootGuidOverride
                )
            }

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

            val splitIdx = template.indexOf(PLACEHOLDER).let { idx ->
                if (idx >= 0) idx else template.lastIndexOf("</body>")
            }
            val prefix: String
            val suffix: String
            if (splitIdx >= 0 && template.startsWith(PLACEHOLDER, splitIdx)) {
                prefix = template.substring(0, splitIdx)
                suffix = template.substring(splitIdx + PLACEHOLDER.length)
            } else if (splitIdx >= 0) {
                prefix = template.substring(0, splitIdx)
                suffix = "\n" + template.substring(splitIdx)
            } else {
                prefix = template
                suffix = ""
            }

            BufferedOutputStream(FileOutputStream(outputFile), 64 * 1024).use { out ->
                out.write(prefix.toByteArray(Charsets.UTF_8))
                out.write("<script type=\"application/json\" id=\"embeddedMeta\">".toByteArray(Charsets.UTF_8))
                out.write(metaJson.toByteArray(Charsets.UTF_8))
                out.write("</script>\n<script type=\"text/plain\" id=\"embeddedXmlGz\">".toByteArray(Charsets.UTF_8))

                // Stream Base64 in 16 KB chunks directly into the HTML file without closing `out`
                val nonClosingOut = object : java.io.FilterOutputStream(out) {
                    override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
                    override fun close() { /* keep outer stream open */ }
                }
                Base64OutputStream(nonClosingOut, Base64.NO_WRAP).use { b64Out ->
                    BufferedInputStream(FileInputStream(tmpGz), 64 * 1024).use { gzIn ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = gzIn.read(buf)
                            if (n <= 0) break
                            b64Out.write(buf, 0, n)
                        }
                    }
                }

                out.write("</script>".toByteArray(Charsets.UTF_8))
                out.write(suffix.toByteArray(Charsets.UTF_8))
                out.flush()
            }

            return exportSummary.copy(
                format = ExportFormat.INTERACTIVE_HTML,
                bytesWritten = outputFile.length()
            )
        } finally {
            runCatching { tmpGz.delete() }
        }
    }

    suspend fun exportToOutputStream(
        context: Context,
        repository: GnuCashRepository,
        bookId: String = "alvetak-ledger-book-v2",
        bookName: String,
        baseCurrency: String,
        ratesToTry: Map<String, Double>,
        outputStream: OutputStream
    ): GnuCashExportSummary {
        val staged = File(context.cacheDir, "html_stream_${UUID.randomUUID().toString().take(8)}.html")
        try {
            val summary = stageHtmlReportToFile(
                context = context,
                repository = repository,
                bookId = bookId,
                bookName = bookName,
                baseCurrency = baseCurrency,
                ratesToTry = ratesToTry,
                outputFile = staged
            )
            BufferedInputStream(FileInputStream(staged), 64 * 1024).use { input ->
                input.copyTo(outputStream, bufferSize = 64 * 1024)
            }
            outputStream.flush()
            return summary
        } finally {
            runCatching { staged.delete() }
        }
    }

    suspend fun createShareableHtmlFile(
        context: Context,
        repository: GnuCashRepository,
        bookId: String = "alvetak-ledger-book-v2",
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
        stageHtmlReportToFile(
            context = context,
            repository = repository,
            bookId = bookId,
            bookName = bookName,
            baseCurrency = baseCurrency,
            ratesToTry = ratesToTry,
            outputFile = outFile
        )
        return outFile
    }
}
