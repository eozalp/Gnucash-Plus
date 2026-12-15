package com.example.data.importexport

import android.database.sqlite.SQLiteDatabase
import com.example.data.local.AccountEntity
import com.example.data.local.HistoricalRateEntity
import com.example.data.local.SplitEntity
import com.example.data.local.TransactionEntity
import com.example.model.AccountType
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackInputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory
import kotlin.math.abs
import kotlin.math.roundToLong

enum class ImportMode {
    REPLACE_LEDGER,
    MERGE_LEDGER
}

data class ImportProgressUpdate(
    val phase: ImportPhase,
    val progress: Float,
    val accountsCount: Int = 0,
    val transactionsCount: Int = 0,
    val splitsCount: Int = 0
)

enum class ImportPhase {
    READING,
    PARSING,
    SAVING
}

data class ParsedGnuCashBook(
    val formatLabel: String,
    val accounts: List<AccountEntity>,
    val transactions: List<TransactionEntity>,
    val splits: List<SplitEntity>,
    val detectedCurrencies: Set<String>,
    val historicalRates: List<HistoricalRateEntity> = emptyList(),
    val wasGzip: Boolean = false,
    val sourceSha256: String? = null,
    val sourceBytes: Long = 0L,
    val sourceBookGuid: String? = null,
    val sourceRootAccountGuid: String? = null
)

data class GnuCashImportSummary(
    val formatLabel: String,
    val accountsImported: Int,
    val transactionsImported: Int,
    val splitsImported: Int,
    val currencies: List<String>,
    val durationMs: Long = 0L,
    val droppedSplitsCount: Int = 0
)

/**
 * High-throughput streaming GnuCash importer supporting:
 * 1. Standard GnuCash XML files (.gnucash, .gnca, .xml) — both GZIP-compressed and plain UTF-8 XML
 * 2. QIF files (.qif) exported by GnuCash Desktop / Android
 * 3. CSV ledger files (.csv) exported by GnuCash Pocket or GnuCash Desktop
 *
 * Optimizations:
 * - Zero double-buffering: detects GZIP magic directly via PushbackInputStream and streams into SAX/Reader
 * - Fast zero-allocation ISO-8601 date parser (~50x faster than allocating SimpleDateFormat per transaction)
 * - Real-time progress callbacks throttled cleanly so the UI displays live item counts & progress %
 */
object GnuCashImporter {

    private fun readFullyUpTo(stream: InputStream, buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val n = stream.read(buf, total, buf.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    fun parseStream(
        inputStream: InputStream,
        fileName: String? = null,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        totalBytesHint: Long = -1L,
        cacheDir: File? = null,
        onProgress: ((ImportProgressUpdate) -> Unit)? = null
    ): ParsedGnuCashBook {
        onProgress?.invoke(ImportProgressUpdate(ImportPhase.READING, 0.02f))

        val md = MessageDigest.getInstance("SHA-256")
        val digestRaw = DigestInputStream(BufferedInputStream(inputStream, 64 * 1024), md)
        val countingRaw = CountingInputStream(digestRaw)
        val gzipProbe = PushbackInputStream(countingRaw, 4)
        val magic = ByteArray(2)
        val magicRead = readFullyUpTo(gzipProbe, magic)
        if (magicRead <= 0) {
            throw IllegalArgumentException("Selected file is empty.")
        }
        gzipProbe.unread(magic, 0, magicRead)

        val isGzip = magicRead == 2 && magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte()
        val decodedStream: InputStream = if (isGzip) {
            BufferedInputStream(GZIPInputStream(gzipProbe, 64 * 1024), 64 * 1024)
        } else {
            gzipProbe
        }

        val headerProbe = PushbackInputStream(decodedStream, 512)
        val previewBuf = ByteArray(512)
        val previewRead = readFullyUpTo(headerProbe, previewBuf)
        if (previewRead <= 0) {
            throw IllegalArgumentException("Selected file is empty.")
        }
        headerProbe.unread(previewBuf, 0, previewRead)

        fun finishWithFingerprint(book: ParsedGnuCashBook): ParsedGnuCashBook {
            // Drain any remaining trailing bytes (e.g. GZIP trailer or whitespace after </gnc-v2>)
            // so the single-pass SHA-256 matches the exact raw file bytes.
            runCatching {
                val drainBuf = ByteArray(8192)
                while (countingRaw.read(drainBuf) > 0) { /* drain */ }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            return book.copy(sourceSha256 = hex, sourceBytes = countingRaw.bytesRead)
        }

        val rawAsciiHeader = String(previewBuf, 0, previewRead.coerceAtMost(32), Charsets.ISO_8859_1)
        if (rawAsciiHeader.startsWith("SQLite format 3")) {
            if (cacheDir == null) {
                throw IllegalArgumentException(
                    "GnuCash SQLite file detected. Save as XML in GnuCash Desktop (File -> Save As -> XML) or open on device."
                )
            }
            val tmpFile = File.createTempFile("gnucash_import_", ".sqlite", cacheDir)
            try {
                FileOutputStream(tmpFile).use { out ->
                    headerProbe.copyTo(out, bufferSize = 64 * 1024)
                }
                return finishWithFingerprint(
                    parseGnuCashSqlite(tmpFile, defaultCurrency, onProgress).copy(wasGzip = false)
                )
            } finally {
                runCatching { tmpFile.delete() }
            }
        }

        val preview = String(previewBuf, 0, previewRead, Charsets.UTF_8)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val lowerName = (fileName ?: "").lowercase(Locale.US)
        val firstLine = preview.lineSequence().firstOrNull()?.trim().orEmpty()
        val looksLikeCsv = !firstLine.startsWith("{") && !firstLine.startsWith("[") &&
            (firstLine.contains(",") || firstLine.contains(";"))

        fun computeReadProgress(): Float {
            return if (totalBytesHint > 0L) {
                (countingRaw.bytesRead.toFloat() / totalBytesHint.toFloat()).coerceIn(0.05f, 0.98f)
            } else {
                -1f
            }
        }

        val parsed = when {
            preview.startsWith("<?xml") || preview.contains("<gnc-v2") || preview.contains("<gnc:book") ||
                lowerName.endsWith(".gnucash") || lowerName.endsWith(".gnca") || lowerName.endsWith(".xml") -> {
                // Advance past any UTF-8 BOM or stray preamble before the first '<' so SAX never fails in prolog
                val xmlStartIdx = indexOfXmlStart(previewBuf, previewRead)
                if (xmlStartIdx > 0) {
                    var toSkip = xmlStartIdx
                    val discard = ByteArray(xmlStartIdx)
                    while (toSkip > 0) {
                        val n = headerProbe.read(discard, 0, toSkip)
                        if (n <= 0) break
                        toSkip -= n
                    }
                }
                parseGnuCashXml(headerProbe, defaultCurrency, ::computeReadProgress, onProgress)
                    .copy(wasGzip = isGzip)
            }
            preview.startsWith("!Type:") || preview.startsWith("!Account") || lowerName.endsWith(".qif") -> {
                parseQifStream(headerProbe, defaultCurrency, ::computeReadProgress, onProgress)
            }
            lowerName.endsWith(".csv") || looksLikeCsv -> {
                parseCsvStream(headerProbe, defaultCurrency, ::computeReadProgress, onProgress)
            }
            else -> {
                throw IllegalArgumentException(
                    "Unsupported file format. Please select a GnuCash (.gnucash / .xml), .qif, or .csv file."
                )
            }
        }
        return finishWithFingerprint(parsed)
    }

    internal fun parseGnuCashXml(
        xmlStream: InputStream,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        readProgressProvider: (() -> Float)? = null,
        onProgress: ((ImportProgressUpdate) -> Unit)? = null
    ): ParsedGnuCashBook {
        val accounts = ArrayList<AccountEntity>(128)
        val transactions = ArrayList<TransactionEntity>(512)
        val splits = ArrayList<SplitEntity>(1024)
        val rawPrices = ArrayList<RawPriceEntry>(64)
        val rootAccountIds = HashSet<String>(8)
        var parsedBookGuid: String? = null
        var parsedRootAccountGuid: String? = null
        val dateParser = FastDateParser()
        val isoDateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val saxParser = factory.newSAXParser()

        var lastProgressEmitMs = 0L
        fun maybeEmitProgress(force: Boolean = false) {
            if (onProgress == null) return
            val now = System.currentTimeMillis()
            if (!force && now - lastProgressEmitMs < 80L) return
            lastProgressEmitMs = now
            val rawRatio = readProgressProvider?.invoke() ?: -1f
            val mapped = if (rawRatio >= 0f) {
                0.08f + rawRatio * 0.64f
            } else {
                // Smooth asymptotic progress if file size was unknown
                0.10f + (1f - 1f / (1f + (accounts.size + transactions.size) / 300f)) * 0.60f
            }
            onProgress(
                ImportProgressUpdate(
                    phase = ImportPhase.PARSING,
                    progress = mapped.coerceIn(0.08f, 0.72f),
                    accountsCount = accounts.size,
                    transactionsCount = transactions.size,
                    splitsCount = splits.size
                )
            )
        }

        val handler = object : DefaultHandler() {
            private val textBuf = StringBuilder(64)

            // Sections to ignore so scheduled-transaction templates never pollute live ledger
            private var templateDepth = 0
            private var schedXactionDepth = 0

            // Nested <slot> depth tracker so <split:slots> or nested frame slots never overwrite real fields
            private var slotDepth = 0
            private val slotKeyStack = ArrayDeque<String>()

            private var inAccount = false
            private var accId = ""
            private var accName = ""
            private var accRawType = "ASSET"
            private var accCode = ""
            private var accParentId: String? = null
            private var accCurrency = defaultCurrency
            private var accCommoditySpace = "CURRENCY"
            private var accCommodityScu = 100
            private var accDesc = ""
            private var accPlaceholder = false
            private var accHidden = false
            private var accFavorite = false
            private var accColor: String? = null
            private var inAccCommodity = false

            private var inTransaction = false
            private var txnId = ""
            private var txnTitle = ""
            private var txnNum = ""
            private var txnNote = ""
            private var txnCurrency = defaultCurrency
            private var txnTimestamp = System.currentTimeMillis()
            private var txnDateEntered = 0L
            private var inTxnCurrency = false
            private var inDatePosted = false
            private var inDateEntered = false
            private val currentTxnSplits = ArrayList<SplitEntity>(4)

            private var inSplit = false
            private var splitId = ""
            private var splitMemo = ""
            private var splitAction = ""
            private var splitReconciled = "n"
            private var splitAccountId = ""
            private var splitValueStr = ""
            private var splitQuantityStr = ""

            private var inPrice = false
            private var inPriceCommodity = false
            private var inPriceCurrency = false
            private var inPriceTime = false
            private var priceCommodity = ""
            private var priceCurrency = ""
            private var priceDateKey = ""
            private var priceValueStr = ""
            private var priceSource = "GNUCASH"

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                textBuf.setLength(0)
                val raw = if (!qName.isNullOrEmpty()) qName else (localName ?: "")
                val tag = localTag(raw)

                if (raw.equals("gnc:template-transactions", ignoreCase = true) || tag == "template-transactions") {
                    templateDepth++
                    return
                }
                if (raw.equals("gnc:schedxaction", ignoreCase = true) || tag == "schedxaction") {
                    schedXactionDepth++
                    return
                }
                if (templateDepth > 0 || schedXactionDepth > 0) return

                when {
                    raw.equals("gnc:account", ignoreCase = true) -> {
                        inAccount = true
                        accId = ""
                        accName = ""
                        accRawType = "ASSET"
                        accCode = ""
                        accParentId = null
                        accCurrency = defaultCurrency
                        accCommoditySpace = "CURRENCY"
                        accCommodityScu = 100
                        accDesc = ""
                        accPlaceholder = false
                        accHidden = false
                        accFavorite = false
                        accColor = null
                        inAccCommodity = false
                        slotDepth = 0
                        slotKeyStack.clear()
                    }
                    raw.equals("gnc:transaction", ignoreCase = true) -> {
                        inTransaction = true
                        txnId = ""
                        txnTitle = ""
                        txnNum = ""
                        txnNote = ""
                        txnCurrency = defaultCurrency
                        txnTimestamp = System.currentTimeMillis()
                        txnDateEntered = 0L
                        inTxnCurrency = false
                        inDatePosted = false
                        inDateEntered = false
                        inSplit = false
                        slotDepth = 0
                        slotKeyStack.clear()
                        currentTxnSplits.clear()
                    }
                    !inAccount && !inTransaction && (raw.equals("price", ignoreCase = true) || raw.equals("gnc:price", ignoreCase = true)) -> {
                        inPrice = true
                        inPriceCommodity = false
                        inPriceCurrency = false
                        inPriceTime = false
                        priceCommodity = ""
                        priceCurrency = ""
                        priceDateKey = ""
                        priceValueStr = ""
                        priceSource = "GNUCASH"
                    }
                    (inAccount || inTransaction || inSplit) && tag == "slot" -> {
                        slotDepth++
                        slotKeyStack.addLast("")
                    }
                    slotDepth > 0 -> Unit
                    inPrice && (raw.equals("price:commodity", ignoreCase = true) || tag == "commodity") -> inPriceCommodity = true
                    inPrice && (raw.equals("price:currency", ignoreCase = true) || tag == "currency") -> inPriceCurrency = true
                    inPrice && (raw.equals("price:time", ignoreCase = true) || tag == "time") -> inPriceTime = true
                    inAccount && (raw.equals("act:commodity", ignoreCase = true) || tag == "commodity") -> inAccCommodity = true
                    inTransaction && !inSplit && (raw.equals("trn:currency", ignoreCase = true) || tag == "currency") -> inTxnCurrency = true
                    inTransaction && !inSplit && (raw.equals("trn:date-posted", ignoreCase = true) || tag == "date-posted") -> inDatePosted = true
                    inTransaction && !inSplit && (raw.equals("trn:date-entered", ignoreCase = true) || tag == "date-entered") -> inDateEntered = true
                    inTransaction && (raw.equals("trn:split", ignoreCase = true) || tag == "split") -> {
                        inSplit = true
                        splitId = ""
                        splitMemo = ""
                        splitAction = ""
                        splitReconciled = "n"
                        splitAccountId = ""
                        splitValueStr = ""
                        splitQuantityStr = ""
                    }
                }
            }

            override fun characters(ch: CharArray?, start: Int, length: Int) {
                if (templateDepth > 0 || schedXactionDepth > 0) return
                if (ch != null && length > 0) {
                    textBuf.append(ch, start, length)
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val raw = if (!qName.isNullOrEmpty()) qName else (localName ?: "")
                val tag = localTag(raw)

                if (raw.equals("gnc:template-transactions", ignoreCase = true) || tag == "template-transactions") {
                    if (templateDepth > 0) templateDepth--
                    textBuf.setLength(0)
                    return
                }
                if (raw.equals("gnc:schedxaction", ignoreCase = true) || tag == "schedxaction") {
                    if (schedXactionDepth > 0) schedXactionDepth--
                    textBuf.setLength(0)
                    return
                }
                if (templateDepth > 0 || schedXactionDepth > 0) {
                    textBuf.setLength(0)
                    return
                }

                val text = textBuf.toString().trim()

                when {
                    raw.equals("book:id", ignoreCase = true) -> {
                        if (parsedBookGuid.isNullOrBlank() && text.isNotBlank()) {
                            parsedBookGuid = text
                        }
                    }
                    raw.equals("gnc:account", ignoreCase = true) -> {
                        val finalId = accId.ifBlank { UUID.randomUUID().toString() }
                        val isTemplateCommodity = accCommoditySpace.equals("template", ignoreCase = true)
                        val isRoot = accRawType == "ROOT" || accName.equals("Root Account", ignoreCase = true)
                        if (isRoot) {
                            rootAccountIds.add(finalId)
                            if (parsedRootAccountGuid.isNullOrBlank() && accId.isNotBlank()) {
                                parsedRootAccountGuid = accId
                            }
                        } else if (accName.isNotBlank() && !isTemplateCommodity) {
                            val mappedType = mapGnuCashAccountType(accRawType)
                            val isTrading = accRawType.equals("TRADING", ignoreCase = true)
                            val normalizedSpace = normalizeCommoditySpace(accCommoditySpace)
                            accounts.add(
                                AccountEntity(
                                    id = finalId,
                                    name = accName,
                                    type = mappedType,
                                    parentId = accParentId,
                                    currency = accCurrency,
                                    colorHex = accColor,
                                    description = accDesc,
                                    isPlaceholder = accPlaceholder,
                                    isHidden = accHidden || isTrading,
                                    gnuCashType = accRawType,
                                    accountCode = accCode,
                                    commoditySpace = normalizedSpace,
                                    commodityScu = accCommodityScu,
                                    isFavorite = accFavorite
                                )
                            )
                            if (accounts.size % 25 == 0) maybeEmitProgress()
                        }
                        inAccount = false
                        inAccCommodity = false
                        slotDepth = 0
                        slotKeyStack.clear()
                    }
                    raw.equals("gnc:transaction", ignoreCase = true) -> {
                        if (currentTxnSplits.isNotEmpty()) {
                            val finalId = txnId.ifBlank { UUID.randomUUID().toString() }
                            transactions.add(
                                TransactionEntity(
                                    id = finalId,
                                    title = txnTitle,
                                    timestamp = txnTimestamp,
                                    note = txnNote,
                                    transactionNumber = txnNum,
                                    currencyCode = txnCurrency,
                                    dateEntered = if (txnDateEntered > 0L) txnDateEntered else txnTimestamp
                                )
                            )
                            for (sp in currentTxnSplits) {
                                splits.add(if (sp.transactionId == finalId) sp else sp.copy(transactionId = finalId))
                            }
                            if (transactions.size % 50 == 0) maybeEmitProgress()
                        }
                        inTransaction = false
                        inTxnCurrency = false
                        inDatePosted = false
                        inDateEntered = false
                        inSplit = false
                        slotDepth = 0
                        slotKeyStack.clear()
                    }
                    slotDepth > 0 -> {
                        when {
                            tag == "slot" -> {
                                slotDepth--
                                if (slotKeyStack.isNotEmpty()) slotKeyStack.removeLast()
                            }
                            raw.equals("slot:key", ignoreCase = true) || tag == "key" -> {
                                if (slotKeyStack.isNotEmpty()) {
                                    slotKeyStack[slotKeyStack.lastIndex] = text.lowercase(Locale.US)
                                }
                            }
                            raw.equals("gdate", ignoreCase = true) -> {
                                // Honor GnuCash Desktop's timezone-independent <slot:key>date-posted</slot:key><gdate>
                                // while preserving exact time-of-day when <ts:date> is already on the same calendar day.
                                if (inTransaction && !inSplit && slotDepth == 1 && slotKeyStack.lastOrNull() == "date-posted" && text.length >= 10) {
                                    val y = text.substring(0, 4).toIntOrNull()
                                    val m = text.substring(5, 7).toIntOrNull()
                                    val d = text.substring(8, 10).toIntOrNull()
                                    if (y != null && m != null && d != null && m in 1..12 && d in 1..31) {
                                        val existingCal = Calendar.getInstance().apply { timeInMillis = txnTimestamp }
                                        val sameCalendarDay = existingCal.get(Calendar.YEAR) == y &&
                                            existingCal.get(Calendar.MONTH) == (m - 1) &&
                                            existingCal.get(Calendar.DAY_OF_MONTH) == d
                                        if (!sameCalendarDay) {
                                            val cal = Calendar.getInstance().apply {
                                                clear()
                                                set(y, m - 1, d, 12, 0, 0)
                                            }
                                            txnTimestamp = cal.timeInMillis
                                        }
                                    }
                                }
                            }
                            raw.equals("slot:value", ignoreCase = true) || tag == "value" -> {
                                // Only apply top-level slots (ignore nested frame slots)
                                if (slotDepth == 1 && slotKeyStack.isNotEmpty()) {
                                    val activeKey = slotKeyStack.last()
                                    when {
                                        inAccount && !inSplit -> when (activeKey) {
                                            "placeholder" -> accPlaceholder = text.equals("true", ignoreCase = true)
                                            "hidden" -> accHidden = text.equals("true", ignoreCase = true)
                                            "favorite" -> accFavorite = text.equals("true", ignoreCase = true)
                                            "color" -> parseGnuCashColorHex(text)?.let { accColor = it }
                                            "notes" -> if (accDesc.isBlank() && text.isNotBlank()) accDesc = text
                                        }
                                        inTransaction && !inSplit -> when (activeKey) {
                                            "notes" -> txnNote = text
                                        }
                                    }
                                }
                            }
                        }
                    }
                    inSplit -> {
                        when {
                            raw.equals("split:id", ignoreCase = true) || tag == "id" -> if (splitId.isBlank()) splitId = text
                            raw.equals("split:memo", ignoreCase = true) || tag == "memo" -> splitMemo = text
                            raw.equals("split:action", ignoreCase = true) || tag == "action" -> splitAction = text
                            raw.equals("split:reconciled-state", ignoreCase = true) || tag == "reconciled-state" -> splitReconciled = sanitizeReconciledState(text)
                            raw.equals("split:value", ignoreCase = true) || tag == "value" -> splitValueStr = text
                            raw.equals("split:quantity", ignoreCase = true) || tag == "quantity" -> splitQuantityStr = text
                            raw.equals("split:account", ignoreCase = true) || tag == "account" -> splitAccountId = text
                            raw.equals("trn:split", ignoreCase = true) || tag == "split" -> {
                                if (splitAccountId.isNotBlank()) {
                                    val effectiveValueStr = splitValueStr.ifBlank { splitQuantityStr }
                                    val effectiveQtyStr = splitQuantityStr.ifBlank { splitValueStr }
                                    val signedValueMicros = parseGnuCashFractionToMicros(effectiveValueStr)
                                    val signedQtyMicros = parseGnuCashFractionToMicros(effectiveQtyStr)
                                    val signedValueCents = parseGnuCashFractionToCents(effectiveValueStr)
                                    val signedQtyCents = parseGnuCashFractionToCents(effectiveQtyStr)
                                    val signReference = if (signedValueMicros != 0L) signedValueMicros else signedQtyMicros
                                    currentTxnSplits.add(
                                        SplitEntity(
                                            id = splitId.ifBlank { UUID.randomUUID().toString() },
                                            transactionId = txnId.ifBlank { "pending" },
                                            accountId = splitAccountId,
                                            amountCents = abs(signedQtyCents),
                                            type = if (signReference < 0L) SplitType.CREDIT else SplitType.DEBIT,
                                            currencyCode = txnCurrency,
                                            memo = splitMemo,
                                            reconciledState = splitReconciled,
                                            valueCents = abs(signedValueCents),
                                            action = splitAction,
                                            amountMicros = abs(signedQtyMicros),
                                            valueMicros = abs(signedValueMicros)
                                        )
                                    )
                                }
                                inSplit = false
                            }
                        }
                    }
                    inAccount -> {
                        when {
                            raw.equals("act:commodity", ignoreCase = true) || tag == "commodity" -> inAccCommodity = false
                            raw.equals("cmdty:space", ignoreCase = true) || (inAccCommodity && tag == "space") -> {
                                if (text.isNotBlank()) accCommoditySpace = text
                            }
                            raw.equals("cmdty:id", ignoreCase = true) || (inAccCommodity && tag == "id") -> {
                                if (text.isNotBlank()) accCurrency = normalizeImportedCurrency(text, defaultCurrency)
                            }
                            raw.equals("act:id", ignoreCase = true) || (!inAccCommodity && tag == "id") -> {
                                if (accId.isBlank()) accId = text
                            }
                            raw.equals("act:name", ignoreCase = true) || tag == "name" -> if (accName.isBlank()) accName = text
                            raw.equals("act:type", ignoreCase = true) || tag == "type" -> if (text.isNotBlank()) accRawType = text.uppercase(Locale.US)
                            raw.equals("act:code", ignoreCase = true) || tag == "code" -> accCode = text
                            raw.equals("act:commodity-scu", ignoreCase = true) || tag == "commodity-scu" -> {
                                text.toIntOrNull()?.takeIf { it > 0 }?.let { accCommodityScu = it }
                            }
                            raw.equals("act:parent", ignoreCase = true) || tag == "parent" -> if (text.isNotBlank()) accParentId = text
                            raw.equals("act:description", ignoreCase = true) || tag == "description" -> accDesc = text
                        }
                    }
                    inTransaction -> {
                        when {
                            raw.equals("trn:currency", ignoreCase = true) || tag == "currency" -> inTxnCurrency = false
                            raw.equals("trn:date-posted", ignoreCase = true) || tag == "date-posted" -> inDatePosted = false
                            raw.equals("trn:date-entered", ignoreCase = true) || tag == "date-entered" -> inDateEntered = false
                            raw.equals("cmdty:id", ignoreCase = true) || (inTxnCurrency && tag == "id") -> {
                                if (text.isNotBlank()) txnCurrency = normalizeImportedCurrency(text, defaultCurrency)
                            }
                            raw.equals("trn:id", ignoreCase = true) || (!inTxnCurrency && tag == "id") -> {
                                if (txnId.isBlank()) txnId = text
                            }
                            raw.equals("trn:num", ignoreCase = true) || tag == "num" -> txnNum = text
                            raw.equals("trn:description", ignoreCase = true) || tag == "description" -> txnTitle = text
                            raw.equals("ts:date", ignoreCase = true) || tag == "date" -> {
                                if (text.isNotBlank()) {
                                    if (inDatePosted) txnTimestamp = dateParser.parse(text)
                                    else if (inDateEntered) txnDateEntered = dateParser.parse(text)
                                }
                            }
                        }
                    }
                    inPrice -> {
                        when {
                            raw.equals("price:commodity", ignoreCase = true) || tag == "commodity" -> inPriceCommodity = false
                            raw.equals("price:currency", ignoreCase = true) || tag == "currency" -> inPriceCurrency = false
                            raw.equals("price:time", ignoreCase = true) || tag == "time" -> inPriceTime = false
                            raw.equals("cmdty:id", ignoreCase = true) || tag == "id" -> {
                                if (inPriceCommodity && text.isNotBlank()) {
                                    priceCommodity = normalizeImportedCurrency(text, "")
                                } else if (inPriceCurrency && text.isNotBlank()) {
                                    priceCurrency = normalizeImportedCurrency(text, "")
                                }
                            }
                            raw.equals("ts:date", ignoreCase = true) || tag == "date" -> if (inPriceTime && text.isNotBlank()) {
                                priceDateKey = if (text.length >= 10 && text[4] == '-' && text[7] == '-') {
                                    text.substring(0, 10)
                                } else {
                                    isoDateFormatter.format(java.util.Date(dateParser.parse(text)))
                                }
                            }
                            raw.equals("price:source", ignoreCase = true) || tag == "source" -> if (text.isNotBlank()) priceSource = text.take(24)
                            raw.equals("price:value", ignoreCase = true) || tag == "value" -> priceValueStr = text
                            raw.equals("price", ignoreCase = true) || raw.equals("gnc:price", ignoreCase = true) -> {
                                val numericRate = parseGnuCashFractionToDouble(priceValueStr)
                                if (numericRate > 0.0 && priceDateKey.length == 10 && priceCommodity.isNotBlank() && priceCurrency.isNotBlank()) {
                                    rawPrices.add(
                                        RawPriceEntry(
                                            dateKey = priceDateKey,
                                            commodity = priceCommodity,
                                            currency = priceCurrency,
                                            rate = numericRate
                                        )
                                    )
                                }
                                inPrice = false
                                inPriceCommodity = false
                                inPriceCurrency = false
                                inPriceTime = false
                            }
                        }
                    }
                }
                textBuf.setLength(0)
            }
        }

        saxParser.parse(xmlStream, handler)
        maybeEmitProgress(force = true)

        val normalizedAccounts = accounts.map { acc ->
            if (acc.parentId in rootAccountIds) acc.copy(parentId = null) else acc
        }.toMutableList()

        val accountMap = HashMap<String, AccountEntity>(normalizedAccounts.size * 2)
        for (a in normalizedAccounts) accountMap[a.id] = a

        val imbalanceByCurr = HashMap<String, AccountEntity>()
        val validSplits = ArrayList<SplitEntity>(splits.size)
        for (split in splits) {
            val acc = accountMap[split.accountId]
            if (acc != null) {
                validSplits.add(
                    if (acc.currency.isNotBlank() && acc.currency != split.currencyCode) {
                        split.copy(currencyCode = acc.currency)
                    } else {
                        split
                    }
                )
            } else if (split.accountId in rootAccountIds) {
                // Some legacy GnuCash files attach splits directly to the ROOT account.
                // Re-home them to a hidden Imbalance-<CUR> account (matching GnuCash Desktop/Pocket)
                // so double-entry balance is preserved instead of dropping one leg.
                val curr = split.currencyCode.ifBlank { defaultCurrency }.uppercase(Locale.US)
                val imbAcc = imbalanceByCurr.getOrPut(curr) {
                    normalizedAccounts.firstOrNull {
                        it.name.equals("Imbalance-$curr", ignoreCase = true) && it.parentId == null
                    } ?: AccountEntity(
                        id = "imbalance_${curr.lowercase(Locale.US)}",
                        name = "Imbalance-$curr",
                        type = AccountType.ASSET,
                        parentId = null,
                        currency = curr,
                        isHidden = true,
                        gnuCashType = "BANK",
                        commoditySpace = SupportedCurrencies.commoditySpaceFor(curr),
                        commodityScu = if (curr == "JPY" || curr == "KRW") 1 else 100
                    ).also { created ->
                        accountMap[created.id] = created
                        normalizedAccounts.add(created)
                    }
                }
                validSplits.add(split.copy(accountId = imbAcc.id, currencyCode = imbAcc.currency))
            }
        }

        val validTxnIds = HashSet<String>(validSplits.size)
        for (s in validSplits) validTxnIds.add(s.transactionId)
        val validTransactions = transactions.filter { it.id in validTxnIds }

        val historicalRates = resolveRawPricesToTry(rawPrices)

        val currencies = HashSet<String>()
        normalizedAccounts.forEach { currencies.add(it.currency) }
        validTransactions.forEach { currencies.add(it.currencyCode) }
        historicalRates.forEach { currencies.add(it.currencyCode) }

        return ParsedGnuCashBook(
            formatLabel = "GnuCash XML",
            accounts = normalizedAccounts,
            transactions = validTransactions,
            splits = validSplits,
            detectedCurrencies = currencies,
            historicalRates = historicalRates,
            sourceBookGuid = parsedBookGuid,
            sourceRootAccountGuid = parsedRootAccountGuid
        )
    }

    /**
     * Native GnuCash SQLite3 (.gnucash) importer using Android's built-in read-only SQLite engine.
     * Supports standard GnuCash Desktop 2.6–5.x SQLite schemas (commodities, accounts, slots,
     * transactions, splits, prices).
     */
    private fun parseGnuCashSqlite(
        sqliteFile: File,
        defaultCurrency: String,
        onProgress: ((ImportProgressUpdate) -> Unit)? = null
    ): ParsedGnuCashBook {
        val db = SQLiteDatabase.openDatabase(
            sqliteFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        )
        val dateParser = FastDateParser()
        try {
            onProgress?.invoke(ImportProgressUpdate(ImportPhase.PARSING, 0.15f))

            // 1. Commodities
            val commodities = HashMap<String, Pair<String, String>>() // guid -> (space, mnemonic)
            runCatching {
                db.rawQuery("SELECT guid, namespace, mnemonic FROM commodities", null).use { c ->
                    while (c.moveToNext()) {
                        val guid = c.getString(0) ?: continue
                        val space = normalizeCommoditySpace(c.getString(1) ?: "CURRENCY")
                        val mnemonic = normalizeImportedCurrency(c.getString(2) ?: defaultCurrency, defaultCurrency)
                        commodities[guid] = space to mnemonic
                    }
                }
            }

            // 2. Slots (color, favorite, notes, placeholder, hidden)
            val colorSlots = HashMap<String, String>()
            val favoriteGuids = HashSet<String>()
            val placeholderGuids = HashSet<String>()
            val hiddenGuids = HashSet<String>()
            val notesSlots = HashMap<String, String>()
            runCatching {
                db.rawQuery("SELECT obj_guid, name, string_val FROM slots WHERE string_val IS NOT NULL", null).use { c ->
                    while (c.moveToNext()) {
                        val objGuid = c.getString(0) ?: continue
                        val key = (c.getString(1) ?: "").lowercase(Locale.US)
                        val strVal = (c.getString(2) ?: "").trim()
                        when (key) {
                            "color" -> parseGnuCashColorHex(strVal)?.let { colorSlots[objGuid] = it }
                            "favorite" -> if (strVal.equals("true", ignoreCase = true)) favoriteGuids.add(objGuid)
                            "placeholder" -> if (strVal.equals("true", ignoreCase = true)) placeholderGuids.add(objGuid)
                            "hidden" -> if (strVal.equals("true", ignoreCase = true)) hiddenGuids.add(objGuid)
                            "notes" -> if (strVal.isNotBlank()) notesSlots[objGuid] = strVal
                        }
                    }
                }
            }

            // 3. Accounts
            val accounts = ArrayList<AccountEntity>(128)
            val rootAccountIds = HashSet<String>(8)
            db.rawQuery(
                "SELECT guid, name, account_type, commodity_guid, commodity_scu, parent_guid, code, description, hidden, placeholder FROM accounts",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val guid = c.getString(0) ?: continue
                    val name = (c.getString(1) ?: "").trim()
                    val rawType = (c.getString(2) ?: "ASSET").uppercase(Locale.US)
                    val cmdtyGuid = c.getString(3)
                    val scu = if (!c.isNull(4)) c.getInt(4).coerceAtLeast(1) else 100
                    val parentGuid = c.getString(5)?.takeIf { it.isNotBlank() }
                    val code = c.getString(6) ?: ""
                    val desc = (c.getString(7) ?: "").ifBlank { notesSlots[guid].orEmpty() }
                    val isHidden = (!c.isNull(8) && c.getInt(8) != 0) || guid in hiddenGuids
                    val isPlaceholder = (!c.isNull(9) && c.getInt(9) != 0) || guid in placeholderGuids

                    val (space, currency) = commodities[cmdtyGuid] ?: ("CURRENCY" to defaultCurrency)
                    val isTemplate = space.equals("template", ignoreCase = true)
                    val isRoot = rawType == "ROOT" || name.equals("Root Account", ignoreCase = true)
                    if (isRoot) {
                        rootAccountIds.add(guid)
                    } else if (name.isNotBlank() && !isTemplate) {
                        val mappedType = mapGnuCashAccountType(rawType)
                        val isTrading = rawType == "TRADING"
                        accounts.add(
                            AccountEntity(
                                id = guid,
                                name = name,
                                type = mappedType,
                                parentId = parentGuid,
                                currency = currency,
                                colorHex = colorSlots[guid],
                                description = desc,
                                isPlaceholder = isPlaceholder,
                                isHidden = isHidden || isTrading,
                                gnuCashType = rawType,
                                accountCode = code,
                                commoditySpace = space,
                                commodityScu = scu,
                                isFavorite = guid in favoriteGuids
                            )
                        )
                    }
                }
            }

            val normalizedAccounts = accounts.map { acc ->
                if (acc.parentId in rootAccountIds) acc.copy(parentId = null) else acc
            }
            val accountMap = normalizedAccounts.associateBy { it.id }

            onProgress?.invoke(ImportProgressUpdate(ImportPhase.PARSING, 0.40f, accountsCount = normalizedAccounts.size))

            // 4. Transactions
            val transactions = ArrayList<TransactionEntity>(512)
            val txnCurrencies = HashMap<String, String>()
            db.rawQuery(
                "SELECT guid, currency_guid, num, post_date, enter_date, description FROM transactions",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val guid = c.getString(0) ?: continue
                    val currGuid = c.getString(1)
                    val num = c.getString(2) ?: ""
                    val postDateStr = c.getString(3) ?: ""
                    val enterDateStr = c.getString(4) ?: ""
                    val desc = c.getString(5) ?: ""
                    val curr = commodities[currGuid]?.second ?: defaultCurrency
                    val postedMs = parseSqliteGnuCashDate(postDateStr, dateParser)
                    val enteredMs = parseSqliteGnuCashDate(enterDateStr, dateParser)
                    txnCurrencies[guid] = curr
                    transactions.add(
                        TransactionEntity(
                            id = guid,
                            title = desc,
                            timestamp = postedMs,
                            note = notesSlots[guid].orEmpty(),
                            transactionNumber = num,
                            currencyCode = curr,
                            dateEntered = if (enteredMs > 0L) enteredMs else postedMs
                        )
                    )
                }
            }

            // 5. Splits
            val validSplits = ArrayList<SplitEntity>(1024)
            val validTxnIds = HashSet<String>(transactions.size)
            db.rawQuery(
                "SELECT guid, tx_guid, account_guid, memo, action, reconcile_state, value_num, value_denom, quantity_num, quantity_denom FROM splits",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val guid = c.getString(0) ?: continue
                    val txGuid = c.getString(1) ?: continue
                    val accGuid = c.getString(2) ?: continue
                    val acc = accountMap[accGuid] ?: continue
                    val memo = c.getString(3) ?: ""
                    val action = c.getString(4) ?: ""
                    val rec = sanitizeReconciledState(c.getString(5) ?: "n")
                    val valNum = c.getLong(6)
                    val valDen = c.getLong(7).takeIf { it != 0L } ?: 100L
                    val qtyNum = c.getLong(8)
                    val qtyDen = c.getLong(9).takeIf { it != 0L } ?: 100L

                    val signedValueMicros = scaleFractionToMicros(valNum, valDen)
                    val signedQtyMicros = scaleFractionToMicros(qtyNum, qtyDen)
                    val signedValueCents = scaleFractionToCents(valNum, valDen)
                    val signedQtyCents = scaleFractionToCents(qtyNum, qtyDen)
                    val signRef = if (signedValueMicros != 0L) signedValueMicros else signedQtyMicros
                    validTxnIds.add(txGuid)
                    validSplits.add(
                        SplitEntity(
                            id = guid,
                            transactionId = txGuid,
                            accountId = accGuid,
                            amountCents = abs(signedQtyCents),
                            type = if (signRef < 0L) SplitType.CREDIT else SplitType.DEBIT,
                            currencyCode = acc.currency.ifBlank { txnCurrencies[txGuid] ?: defaultCurrency },
                            memo = memo,
                            reconciledState = rec,
                            valueCents = abs(signedValueCents),
                            action = action,
                            amountMicros = abs(signedQtyMicros),
                            valueMicros = abs(signedValueMicros)
                        )
                    )
                }
            }

            // 6. Historical prices (2-pass resolution including cross-currency pairs like EUR/USD)
            val rawPrices = ArrayList<RawPriceEntry>(64)
            runCatching {
                db.rawQuery(
                    "SELECT commodity_guid, currency_guid, date, value_num, value_denom FROM prices",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        val cmdty = commodities[c.getString(0)]?.second ?: continue
                        val curr = commodities[c.getString(1)]?.second ?: continue
                        val rawDate = (c.getString(2) ?: "").trim()
                        val dateKey = when {
                            rawDate.length >= 10 && rawDate[4] == '-' && rawDate[7] == '-' -> rawDate.substring(0, 10)
                            rawDate.length >= 8 && rawDate.substring(0, 8).all { it.isDigit() } ->
                                "${rawDate.substring(0, 4)}-${rawDate.substring(4, 6)}-${rawDate.substring(6, 8)}"
                            else -> continue
                        }
                        val num = c.getLong(3).toDouble()
                        val den = c.getLong(4).toDouble()
                        if (den == 0.0) continue
                        val rate = abs(num / den)
                        if (rate <= 0.0) continue
                        rawPrices.add(
                            RawPriceEntry(
                                dateKey = dateKey,
                                commodity = cmdty,
                                currency = curr,
                                rate = rate
                            )
                        )
                    }
                }
            }
            val historicalRates = resolveRawPricesToTry(rawPrices)

            val validTransactions = transactions.filter { it.id in validTxnIds }
            val currencies = HashSet<String>()
            normalizedAccounts.forEach { currencies.add(it.currency) }
            validTransactions.forEach { currencies.add(it.currencyCode) }
            historicalRates.forEach { currencies.add(it.currencyCode) }

            onProgress?.invoke(
                ImportProgressUpdate(
                    phase = ImportPhase.PARSING,
                    progress = 0.70f,
                    accountsCount = normalizedAccounts.size,
                    transactionsCount = validTransactions.size,
                    splitsCount = validSplits.size
                )
            )

            return ParsedGnuCashBook(
                formatLabel = "GnuCash SQLite",
                accounts = normalizedAccounts,
                transactions = validTransactions,
                splits = validSplits,
                detectedCurrencies = currencies,
                historicalRates = historicalRates,
                wasGzip = false
            )
        } finally {
            db.close()
        }
    }

    private fun parseSqliteGnuCashDate(raw: String, dateParser: FastDateParser): Long {
        val s = raw.trim()
        if (s.isEmpty()) return System.currentTimeMillis()
        // GnuCash SQLite stores dates as "YYYYMMDDHHMMSS" or "YYYY-MM-DD HH:MM:SS" (UTC)
        if (s.length >= 14 && s.substring(0, 14).all { it.isDigit() }) {
            val formatted = "${s.substring(0, 4)}-${s.substring(4, 6)}-${s.substring(6, 8)} " +
                "${s.substring(8, 10)}:${s.substring(10, 12)}:${s.substring(12, 14)} +0000"
            return dateParser.parse(formatted)
        }
        if (s.length == 19 && s[4] == '-' && s[7] == '-' && s[10] == ' ' && s[13] == ':' && s[16] == ':') {
            return dateParser.parse("$s +0000")
        }
        return dateParser.parse(s)
    }

    private fun scaleFractionToCents(num: Long, den: Long): Long {
        if (den == 0L) return 0L
        if (den == 100L) return num
        if (den == 1L) return num * 100L
        return ((num.toDouble() / den.toDouble()) * 100.0).roundToLong()
    }

    internal fun scaleFractionToMicros(num: Long, den: Long): Long {
        if (den == 0L) return 0L
        if (den == 1_000_000L) return num
        if (den == 100L) return num * 10_000L
        if (den == 1L) return num * 1_000_000L
        return ((num.toDouble() / den.toDouble()) * 1_000_000.0).roundToLong()
    }

    private fun normalizeCommoditySpace(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.equals("ISO4217", ignoreCase = true) || trimmed.equals("CURRENCY", ignoreCase = true)) {
            return "CURRENCY"
        }
        return trimmed
    }

    private fun sanitizeReconciledState(raw: String): String {
        val code = raw.trim().lowercase(Locale.US)
        return if (code in setOf("n", "c", "y", "f", "v")) code else "n"
    }

    private data class RawPriceEntry(
        val dateKey: String,
        val commodity: String,
        val currency: String,
        val rate: Double
    )

    /**
     * Resolves GnuCash `pricedb` entries to TRY base rates in two passes:
     * 1. Direct `X/TRY` and `TRY/X` pairs.
     * 2. Cross-currency pairs (e.g. `EUR/USD`, `XAU/USD`) triangulated via same-day or latest
     *    resolved rates (falling back to known ISO reference rates in [SupportedCurrencies]).
     */
    private fun resolveRawPricesToTry(rawPrices: List<RawPriceEntry>): List<HistoricalRateEntity> {
        if (rawPrices.isEmpty()) return emptyList()
        val sorted = rawPrices.sortedBy { it.dateKey }
        val byDate = LinkedHashMap<String, MutableMap<String, Double>>()
        val latest = HashMap<String, Double>()

        fun record(dateKey: String, code: String, rateToTry: Double) {
            if (code == "TRY" || !rateToTry.isFinite() || rateToTry <= 0.0) return
            byDate.getOrPut(dateKey) { LinkedHashMap() }[code] = rateToTry
            latest[code] = rateToTry
        }

        // Pass 1: Direct TRY quotes
        for (p in sorted) {
            when {
                p.currency == "TRY" && p.commodity != "TRY" -> record(p.dateKey, p.commodity, p.rate)
                p.commodity == "TRY" && p.currency != "TRY" -> record(p.dateKey, p.currency, 1.0 / p.rate)
            }
        }

        // Pass 2: Cross-currency triangulation
        fun lookupQuoteToTry(dateKey: String, code: String): Double? {
            if (code == "TRY") return 1.0
            return byDate[dateKey]?.get(code)
                ?: latest[code]
                ?: SupportedCurrencies.ALL.firstOrNull { it.code == code }?.defaultRateToTry
        }

        for (p in sorted) {
            if (p.commodity == "TRY" || p.currency == "TRY" || p.commodity == p.currency) continue
            val dayMap = byDate[p.dateKey]
            if (dayMap?.containsKey(p.commodity) != true) {
                val quoteToTry = lookupQuoteToTry(p.dateKey, p.currency)
                if (quoteToTry != null && quoteToTry > 0.0) {
                    record(p.dateKey, p.commodity, p.rate * quoteToTry)
                }
            } else if (dayMap.containsKey(p.currency) != true) {
                val baseToTry = lookupQuoteToTry(p.dateKey, p.commodity)
                if (baseToTry != null && baseToTry > 0.0 && p.rate > 0.0) {
                    record(p.dateKey, p.currency, baseToTry / p.rate)
                }
            }
        }

        val out = ArrayList<HistoricalRateEntity>(rawPrices.size)
        for ((dateKey, map) in byDate) {
            for ((code, rateToTry) in map) {
                out.add(HistoricalRateEntity(dateKey = dateKey, currencyCode = code, rateToTry = rateToTry))
            }
        }
        return out
    }

    private fun parseGnuCashFractionToDouble(raw: String): Double {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 0.0
        val slash = trimmed.indexOf('/')
        return if (slash > 0) {
            val num = trimmed.substring(0, slash).trim().toDoubleOrNull() ?: return 0.0
            val den = trimmed.substring(slash + 1).trim().toDoubleOrNull() ?: return 0.0
            if (den == 0.0) 0.0 else abs(num / den)
        } else {
            abs(trimmed.replace(",", ".").toDoubleOrNull() ?: 0.0)
        }
    }

    internal fun parseQifStream(
        inputStream: InputStream,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        readProgressProvider: (() -> Float)? = null,
        onProgress: ((ImportProgressUpdate) -> Unit)? = null
    ): ParsedGnuCashBook {
        val accountsByName = linkedMapOf<String, AccountEntity>()
        val transactions = ArrayList<TransactionEntity>(256)
        val splits = ArrayList<SplitEntity>(512)
        val dateParser = FastDateParser()

        fun getOrCreateAccount(name: String, type: AccountType = AccountType.EXPENSE): AccountEntity {
            val clean = name.trim().removePrefix("[").removeSuffix("]").ifBlank { "Uncategorized" }
            return accountsByName.getOrPut(clean) {
                AccountEntity(
                    id = "qif_${UUID.nameUUIDFromBytes(clean.lowercase(Locale.US).toByteArray())}",
                    name = clean,
                    type = type,
                    parentId = null,
                    currency = defaultCurrency,
                    colorHex = defaultColorForType(type)
                )
            }
        }

        var currentSection = "Bank"
        var currentAccountName = "Imported Bank"
        var inAccountHeader = false
        var accNameBuf = ""
        var accTypeBuf = "Bank"
        var accDescBuf = ""

        var dateMs = System.currentTimeMillis()
        var payee = ""
        var memo = ""
        var number = ""
        var totalSignedCents = 0L
        var category = ""
        var reconciled = "n"
        val qifSplitEntries = mutableListOf<Triple<String, String, Long>>()
        var currentSplitCat = ""
        var currentSplitMemo = ""
        var lastEmit = 0L

        fun emitProgress(force: Boolean = false) {
            if (onProgress == null) return
            val now = System.currentTimeMillis()
            if (!force && now - lastEmit < 80L) return
            lastEmit = now
            val ratio = readProgressProvider?.invoke() ?: -1f
            val prog = if (ratio >= 0f) 0.08f + ratio * 0.64f else 0.45f
            onProgress(
                ImportProgressUpdate(
                    phase = ImportPhase.PARSING,
                    progress = prog.coerceIn(0.08f, 0.72f),
                    accountsCount = accountsByName.size,
                    transactionsCount = transactions.size,
                    splitsCount = splits.size
                )
            )
        }

        fun flushTransaction() {
            if (payee.isBlank() && totalSignedCents == 0L && qifSplitEntries.isEmpty()) return
            val txnId = UUID.randomUUID().toString()
            val primaryAcc = getOrCreateAccount(currentAccountName, mapQifSectionType(currentSection))

            if (qifSplitEntries.isNotEmpty()) {
                val netSplitSigned = qifSplitEntries.sumOf { it.third }
                val isQuickenPrimaryPerspective = netSplitSigned != 0L &&
                    totalSignedCents != 0L &&
                    netSplitSigned == totalSignedCents

                for ((sCat, sMemo, sSigned) in qifSplitEntries) {
                    val splitType = if (isQuickenPrimaryPerspective) {
                        if (sSigned < 0L) SplitType.DEBIT else SplitType.CREDIT
                    } else {
                        if (sSigned < 0L) SplitType.CREDIT else SplitType.DEBIT
                    }
                    val inferredAccType = if (splitType == SplitType.DEBIT) {
                        AccountType.EXPENSE
                    } else if (isQuickenPrimaryPerspective) {
                        AccountType.INCOME
                    } else {
                        AccountType.ASSET
                    }
                    val splitAcc = getOrCreateAccount(sCat, inferredAccType)
                    splits.add(
                        SplitEntity(
                            id = UUID.randomUUID().toString(),
                            transactionId = txnId,
                            accountId = splitAcc.id,
                            amountCents = abs(sSigned),
                            type = splitType,
                            currencyCode = defaultCurrency,
                            memo = sMemo,
                            reconciledState = reconciled
                        )
                    )
                }
                if (netSplitSigned != 0L) {
                    val primarySplitType = if (isQuickenPrimaryPerspective) {
                        if (netSplitSigned < 0L) SplitType.CREDIT else SplitType.DEBIT
                    } else {
                        if (netSplitSigned < 0L) SplitType.DEBIT else SplitType.CREDIT
                    }
                    splits.add(
                        SplitEntity(
                            id = UUID.randomUUID().toString(),
                            transactionId = txnId,
                            accountId = primaryAcc.id,
                            amountCents = abs(netSplitSigned),
                            type = primarySplitType,
                            currencyCode = defaultCurrency,
                            memo = memo,
                            reconciledState = reconciled
                        )
                    )
                }
            } else {
                val absAmount = abs(totalSignedCents)
                val isExpense = totalSignedCents < 0L
                val counterType = if (isExpense) AccountType.EXPENSE else AccountType.INCOME
                val counterAcc = getOrCreateAccount(category.ifBlank { if (isExpense) "Expenses" else "Income" }, counterType)

                if (isExpense) {
                    splits.add(SplitEntity(UUID.randomUUID().toString(), txnId, counterAcc.id, absAmount, SplitType.DEBIT, defaultCurrency, memo, reconciled))
                    splits.add(SplitEntity(UUID.randomUUID().toString(), txnId, primaryAcc.id, absAmount, SplitType.CREDIT, defaultCurrency, memo, reconciled))
                } else {
                    splits.add(SplitEntity(UUID.randomUUID().toString(), txnId, primaryAcc.id, absAmount, SplitType.DEBIT, defaultCurrency, memo, reconciled))
                    splits.add(SplitEntity(UUID.randomUUID().toString(), txnId, counterAcc.id, absAmount, SplitType.CREDIT, defaultCurrency, memo, reconciled))
                }
            }

            transactions.add(
                TransactionEntity(
                    id = txnId,
                    title = payee.ifBlank { category.ifBlank { "QIF Transaction" } },
                    timestamp = dateMs,
                    note = memo,
                    transactionNumber = number,
                    currencyCode = defaultCurrency
                )
            )
            if (transactions.size % 50 == 0) emitProgress()
            dateMs = System.currentTimeMillis()
            payee = ""
            memo = ""
            number = ""
            totalSignedCents = 0L
            category = ""
            reconciled = "n"
            qifSplitEntries.clear()
            currentSplitCat = ""
            currentSplitMemo = ""
        }

        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 64 * 1024).use { reader ->
            var rawLine = reader.readLine()
            while (rawLine != null) {
                val line = rawLine.trim()
                if (line.isNotEmpty()) {
                    when {
                        line.equals("!Account", ignoreCase = true) -> {
                            inAccountHeader = true
                            accNameBuf = ""
                            accTypeBuf = "Bank"
                            accDescBuf = ""
                        }
                        line.startsWith("!Type:", ignoreCase = true) -> {
                            inAccountHeader = false
                            currentSection = line.substringAfter(":").trim()
                        }
                        line == "^" -> {
                            if (inAccountHeader) {
                                if (accNameBuf.isNotBlank()) {
                                    currentAccountName = accNameBuf
                                    val accType = mapQifSectionType(accTypeBuf)
                                    accountsByName[accNameBuf] = AccountEntity(
                                        id = "qif_${UUID.nameUUIDFromBytes(accNameBuf.lowercase(Locale.US).toByteArray())}",
                                        name = accNameBuf,
                                        type = accType,
                                        parentId = null,
                                        currency = defaultCurrency,
                                        colorHex = defaultColorForType(accType),
                                        description = accDescBuf
                                    )
                                }
                                inAccountHeader = false
                            } else {
                                flushTransaction()
                            }
                        }
                        inAccountHeader -> {
                            when (line[0]) {
                                'N' -> accNameBuf = line.drop(1).trim()
                                'T' -> accTypeBuf = line.drop(1).trim()
                                'D' -> accDescBuf = line.drop(1).trim()
                            }
                        }
                        else -> {
                            when (line[0]) {
                                'D' -> dateMs = dateParser.parse(line.drop(1).trim())
                                'P' -> payee = line.drop(1).trim()
                                'M' -> memo = line.drop(1).trim()
                                'N' -> number = line.drop(1).trim()
                                'T', 'U' -> totalSignedCents = parseDecimalToSignedCents(line.drop(1).trim())
                                'L' -> category = line.drop(1).trim()
                                'C' -> reconciled = when (line.drop(1).trim().lowercase(Locale.US)) {
                                    "x", "r" -> "y"
                                    "*", "c" -> "c"
                                    else -> "n"
                                }
                                'S' -> {
                                    currentSplitCat = line.drop(1).trim().substringBefore(" [").trim()
                                    currentSplitMemo = ""
                                }
                                'E' -> currentSplitMemo = line.drop(1).trim()
                                '$' -> {
                                    val amt = parseDecimalToSignedCents(line.drop(1).trim())
                                    if (currentSplitCat.isNotBlank()) {
                                        qifSplitEntries.add(Triple(currentSplitCat, currentSplitMemo, amt))
                                    }
                                }
                            }
                        }
                    }
                }
                rawLine = reader.readLine()
            }
        }
        flushTransaction()
        emitProgress(force = true)

        return ParsedGnuCashBook(
            formatLabel = "QIF",
            accounts = accountsByName.values.toList(),
            transactions = transactions,
            splits = splits,
            detectedCurrencies = setOf(defaultCurrency)
        )
    }

    internal fun parseCsvStream(
        inputStream: InputStream,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        readProgressProvider: (() -> Float)? = null,
        onProgress: ((ImportProgressUpdate) -> Unit)? = null
    ): ParsedGnuCashBook {
        val accountsByName = linkedMapOf<String, AccountEntity>()
        val txnsById = linkedMapOf<String, TransactionEntity>()
        val splits = ArrayList<SplitEntity>(512)
        val dateParser = FastDateParser()
        var lastEmit = 0L

        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 64 * 1024).use { reader ->
            val headerLine = generateSequence { reader.readLine() }
                .map { it.trim().trimStart('\uFEFF') }
                .firstOrNull { it.isNotEmpty() }
                ?: throw IllegalArgumentException("CSV file has no transaction rows.")

            val delimiter = if (headerLine.count { it == ';' } > headerLine.count { it == ',' }) ';' else ','
            val headers = splitCsvLine(headerLine, delimiter).map { it.lowercase(Locale.US).trim() }
            val dateIdx = headers.indexOfFirst { it.contains("date") || it.contains("tarih") }.coerceAtLeast(0)
            val txnIdIdx = headers.indexOfFirst { it.contains("transaction id") || it == "id" }
            val numIdx = headers.indexOfFirst { it.contains("number") || it == "num" }
            val descIdx = headers.indexOfFirst { it.contains("description") || it.contains("title") || it.contains("açıklama") }
            val accIdx = headers.indexOfFirst { it.contains("account") || it.contains("hesap") }
            val splitTypeIdx = headers.indexOfFirst { it.contains("split type") || it == "type" }
            val currencyIdx = headers.indexOfFirst { it.contains("currency") || it.contains("commodity") || it.contains("para") }
            val valueIdx = headers.indexOfFirst { it == "value" || it.contains("değer") }
            val amountIdx = headers.indexOfFirst { it.contains("amount") || it.contains("tutar") }.let { if (it >= 0) it else valueIdx }
            val memoIdx = headers.indexOfFirst { it.contains("memo") || it.contains("note") || it.contains("not") }
            val recIdx = headers.indexOfFirst { it.contains("reconcil") }

            var rowIndex = 0
            var rawLine = reader.readLine()
            while (rawLine != null) {
                val line = rawLine.trim()
                if (line.isNotEmpty()) {
                    rowIndex++
                    val cols = splitCsvLine(line, delimiter)
                    fun col(idx: Int): String = if (idx in cols.indices) cols[idx].trim() else ""

                    val dateStr = col(dateIdx)
                    val accName = col(accIdx).ifBlank { "Imported Account" }
                    val curr = normalizeImportedCurrency(col(currencyIdx), defaultCurrency)
                    val signedCents = parseDecimalToSignedCents(col(amountIdx))
                    val signedMicros = parseDecimalToSignedMicros(col(amountIdx))
                    val signedValCents = if (valueIdx >= 0 && col(valueIdx).isNotBlank()) parseDecimalToSignedCents(col(valueIdx)) else signedCents
                    val signedValMicros = if (valueIdx >= 0 && col(valueIdx).isNotBlank()) parseDecimalToSignedMicros(col(valueIdx)) else signedMicros
                    val rawSplitType = col(splitTypeIdx).uppercase(Locale.US)
                    val splitType = when {
                        rawSplitType.contains("CREDIT") -> SplitType.CREDIT
                        rawSplitType.contains("DEBIT") -> SplitType.DEBIT
                        signedCents < 0L || signedMicros < 0L -> SplitType.CREDIT
                        else -> SplitType.DEBIT
                    }

                    val accKey = "$accName|$curr"
                    val account = accountsByName.getOrPut(accKey) {
                        val guessedType = guessAccountTypeFromName(accName)
                        AccountEntity(
                            id = "csv_${UUID.nameUUIDFromBytes(accKey.lowercase(Locale.US).toByteArray())}",
                            name = accName,
                            type = guessedType,
                            parentId = null,
                            currency = curr,
                            colorHex = defaultColorForType(guessedType)
                        )
                    }

                    val txnId = col(txnIdIdx).ifBlank { "csv_txn_${dateStr}_${col(descIdx)}_$rowIndex" }
                    if (txnId !in txnsById) {
                        txnsById[txnId] = TransactionEntity(
                            id = txnId,
                            title = col(descIdx).ifBlank { "CSV Transaction" },
                            timestamp = dateParser.parse(dateStr),
                            note = col(memoIdx),
                            transactionNumber = col(numIdx),
                            currencyCode = curr
                        )
                    }

                    splits.add(
                        SplitEntity(
                            id = UUID.randomUUID().toString(),
                            transactionId = txnId,
                            accountId = account.id,
                            amountCents = abs(signedCents),
                            type = splitType,
                            currencyCode = curr,
                            memo = col(memoIdx),
                            reconciledState = col(recIdx).ifBlank { "n" },
                            valueCents = abs(signedValCents),
                            amountMicros = abs(signedMicros),
                            valueMicros = abs(signedValMicros)
                        )
                    )

                    if (rowIndex % 100 == 0 && onProgress != null) {
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 80L) {
                            lastEmit = now
                            val ratio = readProgressProvider?.invoke() ?: -1f
                            val prog = if (ratio >= 0f) 0.08f + ratio * 0.64f else 0.45f
                            onProgress(
                                ImportProgressUpdate(
                                    phase = ImportPhase.PARSING,
                                    progress = prog.coerceIn(0.08f, 0.72f),
                                    accountsCount = accountsByName.size,
                                    transactionsCount = txnsById.size,
                                    splitsCount = splits.size
                                )
                            )
                        }
                    }
                }
                rawLine = reader.readLine()
            }
        }

        if (splits.isEmpty()) {
            throw IllegalArgumentException("CSV file has no transaction rows.")
        }

        val currencies = accountsByName.values.map { it.currency }.toSet()
        return ParsedGnuCashBook(
            formatLabel = "CSV",
            accounts = accountsByName.values.toList(),
            transactions = txnsById.values.toList(),
            splits = splits,
            detectedCurrencies = currencies
        )
    }

    internal fun parseGnuCashFractionToCents(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 0L
        val slash = trimmed.indexOf('/')
        if (slash > 0) {
            val num = trimmed.substring(0, slash).trim().toLongOrNull() ?: return 0L
            val den = trimmed.substring(slash + 1).trim().toLongOrNull() ?: 100L
            if (den == 0L) return 0L
            if (den == 100L) return num
            if (den == 1L) return num * 100L
            return ((num.toDouble() / den.toDouble()) * 100.0).roundToLong()
        }
        return parseDecimalToSignedCents(trimmed)
    }

    internal fun parseGnuCashFractionToMicros(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 0L
        val slash = trimmed.indexOf('/')
        if (slash > 0) {
            val num = trimmed.substring(0, slash).trim().toLongOrNull() ?: return 0L
            val den = trimmed.substring(slash + 1).trim().toLongOrNull() ?: 100L
            return scaleFractionToMicros(num, den)
        }
        return parseDecimalToSignedMicros(trimmed)
    }

    internal fun parseDecimalToSignedCents(raw: String): Long {
        val d = parseCleanDecimalOrNull(raw) ?: return 0L
        return (d * 100.0).roundToLong()
    }

    internal fun parseDecimalToSignedMicros(raw: String): Long {
        val d = parseCleanDecimalOrNull(raw) ?: return 0L
        return (d * 1_000_000.0).roundToLong()
    }

    internal fun parseCleanDecimalOrNull(raw: String): Double? {
        val cleaned = raw
            .replace("₺", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace(" ", "")
            .trim()
        if (cleaned.isEmpty()) return null
        val normalized = if (cleaned.contains(',') && cleaned.contains('.')) {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(',', '.')
            } else {
                cleaned.replace(",", "")
            }
        } else if (cleaned.contains(',')) {
            val unsigned = cleaned.removePrefix("-").removePrefix("+")
            val parts = unsigned.split(',')
            val isUsThousands = parts.size >= 2 &&
                parts.first().length in 1..3 &&
                !parts.first().startsWith('0') &&
                parts.drop(1).all { it.length == 3 && it.all(Char::isDigit) } &&
                parts.first().all(Char::isDigit)
            if (isUsThousands) {
                cleaned.replace(",", "")
            } else {
                cleaned.replace(',', '.')
            }
        } else {
            cleaned
        }
        return normalized.toDoubleOrNull()
    }

    private fun splitCsvLine(line: String, delimiter: Char = ','): List<String> {
        val result = ArrayList<String>(12)
        val sb = StringBuilder(32)
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    sb.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (ch == delimiter && !inQuotes) {
                result.add(sb.toString())
                sb.setLength(0)
            } else {
                sb.append(ch)
            }
            i++
        }
        result.add(sb.toString())
        return result
    }

    private fun localTag(rawName: String?): String {
        if (rawName.isNullOrBlank()) return ""
        val colon = rawName.indexOf(':')
        val local = if (colon >= 0) rawName.substring(colon + 1) else rawName
        return local.lowercase(Locale.US)
    }

    private fun normalizeImportedCurrency(raw: String, fallback: String): String {
        val trimmed = raw.trim().uppercase(Locale.US)
        if (trimmed.isBlank() || trimmed.equals("TEMPLATE", ignoreCase = true)) return fallback
        val known = SupportedCurrencies.ALL.firstOrNull { it.code == trimmed }
        if (known != null) return known.code
        // Preserve standard ISO 4217 currencies (e.g. JPY, CAD, AUD) and custom GnuCash commodities/stocks (e.g. GRAM, AAPL, USDT)
        if (trimmed.length in 2..12 && trimmed.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
            return trimmed
        }
        return SupportedCurrencies.normalizeCode(trimmed)
    }

    private fun parseGnuCashColorHex(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("#") && (trimmed.length == 7 || trimmed.length == 9)) {
            return trimmed
        }
        val rgbMatch = Regex("""^rgb\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})\s*\)$""", RegexOption.IGNORE_CASE)
            .matchEntire(trimmed)
        if (rgbMatch != null) {
            val r = rgbMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val g = rgbMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val b = rgbMatch.groupValues[3].toIntOrNull()?.coerceIn(0, 255) ?: return null
            return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
        }
        return null
    }

    private fun indexOfXmlStart(buf: ByteArray, length: Int): Int {
        val needleXml = "<?xml".toByteArray(Charsets.US_ASCII)
        val needleGnc = "<gnc-v2".toByteArray(Charsets.US_ASCII)
        val idxXml = indexOfBytes(buf, length, needleXml)
        if (idxXml >= 0) return idxXml
        val idxGnc = indexOfBytes(buf, length, needleGnc)
        if (idxGnc >= 0) return idxGnc
        return -1
    }

    private fun indexOfBytes(haystack: ByteArray, haystackLen: Int, needle: ByteArray): Int {
        if (needle.isEmpty() || haystackLen < needle.size) return -1
        outer@ for (i in 0..(haystackLen - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun mapGnuCashAccountType(raw: String): AccountType = when (raw.uppercase(Locale.US)) {
        "ASSET", "BANK", "CASH", "STOCK", "MUTUAL", "CURRENCY", "RECEIVABLE" -> AccountType.ASSET
        "LIABILITY", "CREDIT", "PAYABLE" -> AccountType.LIABILITY
        "INCOME" -> AccountType.INCOME
        "EXPENSE" -> AccountType.EXPENSE
        "EQUITY", "TRADING" -> AccountType.EQUITY
        else -> AccountType.ASSET
    }

    private fun mapQifSectionType(section: String): AccountType = when (section.lowercase(Locale.US)) {
        "ccard", "oth l", "liability" -> AccountType.LIABILITY
        "income" -> AccountType.INCOME
        "expense" -> AccountType.EXPENSE
        else -> AccountType.ASSET
    }

    private fun guessAccountTypeFromName(name: String): AccountType {
        val lower = name.lowercase(Locale.US)
        return when {
            lower.contains("card") || lower.contains("kart") || lower.contains("borç") || lower.contains("loan") -> AccountType.LIABILITY
            lower.contains("salary") || lower.contains("maaş") || lower.contains("gelir") || lower.contains("income") -> AccountType.INCOME
            lower.contains("equity") || lower.contains("özkaynak") || lower.contains("opening") -> AccountType.EQUITY
            lower.contains("cash") || lower.contains("bank") || lower.contains("cüzdan") || lower.contains("nakit") || lower.contains("vadesiz") -> AccountType.ASSET
            else -> AccountType.EXPENSE
        }
    }

    private fun defaultColorForType(type: AccountType): String = when (type) {
        AccountType.ASSET -> "#00897B"
        AccountType.LIABILITY -> "#E65100"
        AccountType.INCOME -> "#2E7D32"
        AccountType.EXPENSE -> "#C62828"
        AccountType.EQUITY -> "#6A1B9A"
    }

    /** Tracks compressed input bytes read without double-buffering the whole file in RAM. */
    private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
        @Volatile
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val b = super.read()
            if (b >= 0) bytesRead++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) bytesRead += n
            return n
        }
    }

    /**
     * Zero-allocation fast ISO-8601 date parser (`yyyy-MM-dd` / `yyyy-MM-dd HH:mm:ss ...`)
     * with cached fallback formatters for legacy QIF/CSV date formats.
     * ~50x faster than instantiating SimpleDateFormat per transaction.
     */
    private class FastDateParser {
        private val cal = GregorianCalendar()
        private val utcCal = GregorianCalendar(java.util.TimeZone.getTimeZone("UTC"))
        private val fallbackFormats: List<SimpleDateFormat> by lazy {
            listOf(
                "yyyy-MM-dd HH:mm:ss Z",
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd",
                "MM/dd/yyyy",
                "dd/MM/yyyy",
                "MM/dd''yy",
                "dd.MM.yyyy"
            ).map { pattern ->
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            }
        }

        fun parse(raw: String): Long {
            val s = raw.trim()
            if (s.length >= 10 && s[4] == '-' && s[7] == '-') {
                val y = parseDigits(s, 0, 4)
                val m = parseDigits(s, 5, 2)
                val d = parseDigits(s, 8, 2)
                if (y in 1900..2200 && m in 1..12 && d in 1..31) {
                    var hh = 12
                    var mm = 0
                    var ss = 0
                    var tzOffsetMinutes: Int? = null
                    if (s.length >= 19 && (s[10] == ' ' || s[10] == 'T') && s[13] == ':' && s[16] == ':') {
                        val hParsed = parseDigits(s, 11, 2)
                        val mParsed = parseDigits(s, 14, 2)
                        val sParsed = parseDigits(s, 17, 2)
                        if (hParsed in 0..23 && mParsed in 0..59 && sParsed in 0..59) {
                            hh = hParsed
                            mm = mParsed
                            ss = sParsed
                            // Parse optional GnuCash timezone offset: " +0300", " -0500", "+03:00", or "Z"
                            var idx = 19
                            while (idx < s.length && s[idx] == ' ') idx++
                            if (idx < s.length) {
                                when (val ch = s[idx]) {
                                    'Z', 'z' -> tzOffsetMinutes = 0
                                    '+', '-' -> {
                                        val sign = if (ch == '-') -1 else 1
                                        val rest = s.substring(idx + 1).replace(":", "")
                                        if (rest.length >= 4) {
                                            val offH = parseDigits(rest, 0, 2)
                                            val offM = parseDigits(rest, 2, 2)
                                            if (offH in 0..23 && offM in 0..59) {
                                                tzOffsetMinutes = sign * (offH * 60 + offM)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (tzOffsetMinutes != null) {
                        utcCal.clear()
                        utcCal.set(y, m - 1, d, hh, mm, ss)
                        return utcCal.timeInMillis - tzOffsetMinutes * 60_000L
                    }
                    cal.clear()
                    cal.set(y, m - 1, d, hh, mm, ss)
                    return cal.timeInMillis
                }
            }

            for (sdf in fallbackFormats) {
                try {
                    val parsed = sdf.parse(s)
                    if (parsed != null) return parsed.time
                } catch (_: Exception) {
                }
            }
            return System.currentTimeMillis()
        }

        private fun parseDigits(s: String, start: Int, count: Int): Int {
            var acc = 0
            for (i in start until start + count) {
                val d = s[i] - '0'
                if (d !in 0..9) return -1
                acc = acc * 10 + d
            }
            return acc
        }
    }
}
