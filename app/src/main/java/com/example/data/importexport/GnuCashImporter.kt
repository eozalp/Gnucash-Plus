package com.example.data.importexport

import com.example.data.local.AccountEntity
import com.example.data.local.SplitEntity
import com.example.data.local.TransactionEntity
import com.example.model.AccountType
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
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

data class ParsedGnuCashBook(
    val formatLabel: String,
    val accounts: List<AccountEntity>,
    val transactions: List<TransactionEntity>,
    val splits: List<SplitEntity>,
    val detectedCurrencies: Set<String>
)

data class GnuCashImportSummary(
    val formatLabel: String,
    val accountsImported: Int,
    val transactionsImported: Int,
    val splitsImported: Int,
    val currencies: List<String>
)

/**
 * Pure Kotlin / standard SAX importer supporting:
 * 1. Standard GnuCash XML files (.gnucash, .gnca, .xml) — both GZIP-compressed and plain UTF-8 XML
 * 2. QIF files (.qif) exported by GnuCash Desktop / Android
 * 3. CSV ledger files (.csv) exported by GnuCash Pocket or GnuCash Desktop
 */
object GnuCashImporter {

    fun parseStream(
        inputStream: InputStream,
        fileName: String? = null,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): ParsedGnuCashBook {
        val rawBytes = inputStream.readBytes()
        if (rawBytes.isEmpty()) {
            throw IllegalArgumentException("Selected file is empty.")
        }

        // Auto-detect GZIP magic header (0x1F 0x8B) used by GnuCash .gnucash files
        val contentBytes = if (rawBytes.size >= 2 &&
            rawBytes[0] == 0x1f.toByte() &&
            rawBytes[1] == 0x8b.toByte()
        ) {
            GZIPInputStream(ByteArrayInputStream(rawBytes)).use { it.readBytes() }
        } else {
            rawBytes
        }

        val preview = contentBytes.take(512).toByteArray().toString(Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val lowerName = (fileName ?: "").lowercase(Locale.US)

        return when {
            preview.startsWith("<?xml") || preview.contains("<gnc-v2") || preview.contains("<gnc:book") ||
                lowerName.endsWith(".gnucash") || lowerName.endsWith(".gnca") || lowerName.endsWith(".xml") -> {
                parseGnuCashXml(ByteArrayInputStream(contentBytes), defaultCurrency)
            }
            preview.startsWith("!Type:") || preview.startsWith("!Account") || lowerName.endsWith(".qif") -> {
                parseQif(contentBytes.toString(Charsets.UTF_8), defaultCurrency)
            }
            lowerName.endsWith(".csv") || preview.lineSequence().firstOrNull()?.contains(",") == true -> {
                parseCsv(contentBytes.toString(Charsets.UTF_8), defaultCurrency)
            }
            else -> {
                throw IllegalArgumentException("Unsupported file format. Please select a GnuCash (.gnucash / .xml), .qif, or .csv file.")
            }
        }
    }

    internal fun parseGnuCashXml(
        xmlStream: InputStream,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): ParsedGnuCashBook {
        val accounts = mutableListOf<AccountEntity>()
        val transactions = mutableListOf<TransactionEntity>()
        val splits = mutableListOf<SplitEntity>()
        val rootAccountIds = mutableSetOf<String>()

        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            // Disable external entities for XML security (XXE prevention)
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val saxParser = factory.newSAXParser()

        val handler = object : DefaultHandler() {
            private val textBuf = StringBuilder()

            // Account parsing state
            private var inAccount = false
            private var accId = ""
            private var accName = ""
            private var accRawType = "ASSET"
            private var accParentId: String? = null
            private var accCurrency = defaultCurrency
            private var accDesc = ""
            private var accPlaceholder = false
            private var accColor = "#00897B"
            private var inCommodity = false

            // Transaction parsing state
            private var inTransaction = false
            private var txnId = ""
            private var txnTitle = ""
            private var txnNum = ""
            private var txnNote = ""
            private var txnCurrency = defaultCurrency
            private var txnTimestamp = System.currentTimeMillis()
            private var inTxnCurrency = false
            private var inDatePosted = false
            private val currentTxnSplits = mutableListOf<SplitEntity>()

            // Split parsing state
            private var inSplit = false
            private var splitId = ""
            private var splitMemo = ""
            private var splitReconciled = "n"
            private var splitAccountId = ""
            private var splitValueStr = ""
            private var splitQuantityStr = ""

            // Slots state (shared by Account & Transaction)
            private var inSlot = false
            private var slotKey = ""

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                textBuf.clear()
                val raw = qName ?: localName ?: ""
                val tag = localTag(raw)

                when {
                    raw.equals("gnc:account", ignoreCase = true) -> {
                        inAccount = true
                        accId = ""
                        accName = ""
                        accRawType = "ASSET"
                        accParentId = null
                        accCurrency = defaultCurrency
                        accDesc = ""
                        accPlaceholder = false
                        accColor = "#00897B"
                        inCommodity = false
                    }
                    raw.equals("gnc:transaction", ignoreCase = true) -> {
                        inTransaction = true
                        txnId = ""
                        txnTitle = ""
                        txnNum = ""
                        txnNote = ""
                        txnCurrency = defaultCurrency
                        txnTimestamp = System.currentTimeMillis()
                        inTxnCurrency = false
                        inDatePosted = false
                        currentTxnSplits.clear()
                    }
                    inAccount && tag == "commodity" -> inCommodity = true
                    inTransaction && tag == "currency" -> inTxnCurrency = true
                    inTransaction && tag == "date-posted" -> inDatePosted = true
                    inTransaction && tag == "split" -> {
                        inSplit = true
                        splitId = ""
                        splitMemo = ""
                        splitReconciled = "n"
                        splitAccountId = ""
                        splitValueStr = ""
                        splitQuantityStr = ""
                    }
                    (inAccount || inTransaction) && tag == "slot" -> {
                        inSlot = true
                        slotKey = ""
                    }
                }
            }

            override fun characters(ch: CharArray?, start: Int, length: Int) {
                if (ch != null && length > 0) {
                    textBuf.append(ch, start, length)
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val raw = qName ?: localName ?: ""
                val tag = localTag(raw)
                val text = textBuf.toString().trim()

                when {
                    raw.equals("gnc:account", ignoreCase = true) -> {
                        val finalId = accId.ifBlank { UUID.randomUUID().toString() }
                        val isRoot = accRawType == "ROOT" || accName.equals("Root Account", ignoreCase = true)
                        if (isRoot) {
                            rootAccountIds.add(finalId)
                        } else if (accName.isNotBlank()) {
                            val mappedType = mapGnuCashAccountType(accRawType)
                            val resolvedColor = if (accColor == "#00897B") defaultColorForType(mappedType) else accColor
                            accounts.add(
                                AccountEntity(
                                    id = finalId,
                                    name = accName,
                                    type = mappedType,
                                    parentId = accParentId,
                                    currency = accCurrency,
                                    colorHex = resolvedColor,
                                    description = accDesc,
                                    isPlaceholder = accPlaceholder,
                                    isHidden = false
                                )
                            )
                        }
                        inAccount = false
                        inCommodity = false
                        inSlot = false
                    }
                    raw.equals("gnc:transaction", ignoreCase = true) -> {
                        if (currentTxnSplits.isNotEmpty()) {
                            val finalId = txnId.ifBlank { UUID.randomUUID().toString() }
                            transactions.add(
                                TransactionEntity(
                                    id = finalId,
                                    title = txnTitle.ifBlank { "Imported Transaction" },
                                    timestamp = txnTimestamp,
                                    note = txnNote,
                                    transactionNumber = txnNum,
                                    currencyCode = txnCurrency
                                )
                            )
                            splits.addAll(currentTxnSplits.map { it.copy(transactionId = finalId) })
                        }
                        inTransaction = false
                        inTxnCurrency = false
                        inDatePosted = false
                        inSplit = false
                        inSlot = false
                    }
                    inSplit -> {
                        when (tag) {
                            "id" -> if (splitId.isBlank()) splitId = text
                            "memo" -> splitMemo = text
                            "reconciled-state" -> splitReconciled = text.ifBlank { "n" }
                            "value" -> splitValueStr = text
                            "quantity" -> splitQuantityStr = text
                            "account" -> splitAccountId = text
                            "split" -> {
                                if (splitAccountId.isNotBlank()) {
                                    val signedCents = parseGnuCashFractionToCents(splitQuantityStr.ifBlank { splitValueStr })
                                    currentTxnSplits.add(
                                        SplitEntity(
                                            id = splitId.ifBlank { UUID.randomUUID().toString() },
                                            transactionId = txnId.ifBlank { "pending" },
                                            accountId = splitAccountId,
                                            amountCents = abs(signedCents),
                                            type = if (signedCents < 0L) SplitType.CREDIT else SplitType.DEBIT,
                                            currencyCode = txnCurrency,
                                            memo = splitMemo,
                                            reconciledState = splitReconciled
                                        )
                                    )
                                }
                                inSplit = false
                            }
                        }
                    }
                    inAccount -> {
                        when (tag) {
                            "commodity" -> inCommodity = false
                            "slot" -> {
                                inSlot = false
                                slotKey = ""
                            }
                            "id" -> {
                                if (inCommodity) {
                                    if (text.isNotBlank()) accCurrency = normalizeImportedCurrency(text, defaultCurrency)
                                } else if (accId.isBlank()) {
                                    accId = text
                                }
                            }
                            "name" -> if (accName.isBlank()) accName = text
                            "type" -> if (text.isNotBlank()) accRawType = text.uppercase(Locale.US)
                            "parent" -> if (text.isNotBlank()) accParentId = text
                            "description" -> accDesc = text
                            "key" -> if (inSlot) slotKey = text.lowercase(Locale.US)
                            "value" -> if (inSlot) {
                                when (slotKey) {
                                    "placeholder" -> accPlaceholder = text.equals("true", ignoreCase = true)
                                    "color" -> if (text.startsWith("#") && (text.length == 7 || text.length == 9)) {
                                        accColor = text
                                    }
                                }
                            }
                        }
                    }
                    inTransaction -> {
                        when (tag) {
                            "currency" -> inTxnCurrency = false
                            "date-posted" -> inDatePosted = false
                            "slot" -> {
                                inSlot = false
                                slotKey = ""
                            }
                            "id" -> {
                                if (inTxnCurrency) {
                                    if (text.isNotBlank()) txnCurrency = normalizeImportedCurrency(text, defaultCurrency)
                                } else if (txnId.isBlank()) {
                                    txnId = text
                                }
                            }
                            "num" -> txnNum = text
                            "description" -> txnTitle = text
                            "date" -> if (inDatePosted && text.isNotBlank()) txnTimestamp = parseGnuCashDate(text)
                            "key" -> if (inSlot) slotKey = text.lowercase(Locale.US)
                            "value" -> if (inSlot && slotKey == "notes") txnNote = text
                        }
                    }
                }
                textBuf.clear()
            }
        }

        saxParser.parse(BufferedInputStream(xmlStream), handler)

        // Detach accounts whose parent was the hidden GnuCash ROOT container
        val normalizedAccounts = accounts.map { acc ->
            if (acc.parentId in rootAccountIds) acc.copy(parentId = null) else acc
        }

        val accountMap = normalizedAccounts.associateBy { it.id }

        // Ensure every split uses its account's native currency when available
        val validSplits = splits
            .filter { it.accountId in accountMap }
            .map { split ->
                val accCurr = accountMap[split.accountId]?.currency
                if (!accCurr.isNullOrBlank()) split.copy(currencyCode = accCurr) else split
            }

        val currencies = buildSet {
            normalizedAccounts.forEach { add(it.currency) }
            transactions.forEach { add(it.currencyCode) }
        }

        return ParsedGnuCashBook(
            formatLabel = "GnuCash XML",
            accounts = normalizedAccounts,
            transactions = transactions,
            splits = validSplits,
            detectedCurrencies = currencies
        )
    }

    internal fun parseQif(
        content: String,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): ParsedGnuCashBook {
        val accountsByName = linkedMapOf<String, AccountEntity>()
        val transactions = mutableListOf<TransactionEntity>()
        val splits = mutableListOf<SplitEntity>()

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
        val qifSplitEntries = mutableListOf<Triple<String, String, Long>>() // category, memo, signedCents
        var currentSplitCat = ""
        var currentSplitMemo = ""

        fun flushTransaction() {
            if (payee.isBlank() && totalSignedCents == 0L && qifSplitEntries.isEmpty()) return
            val txnId = UUID.randomUUID().toString()
            val primaryAcc = getOrCreateAccount(currentAccountName, mapQifSectionType(currentSection))

            if (qifSplitEntries.isNotEmpty()) {
                for ((sCat, sMemo, sSigned) in qifSplitEntries) {
                    val splitAcc = getOrCreateAccount(sCat, if (sSigned >= 0) AccountType.EXPENSE else AccountType.ASSET)
                    splits.add(
                        SplitEntity(
                            id = UUID.randomUUID().toString(),
                            transactionId = txnId,
                            accountId = splitAcc.id,
                            amountCents = abs(sSigned),
                            type = if (sSigned < 0L) SplitType.CREDIT else SplitType.DEBIT,
                            currencyCode = defaultCurrency,
                            memo = sMemo,
                            reconciledState = reconciled
                        )
                    )
                }
                // If only 1 split entry, balance against primary account
                if (qifSplitEntries.size == 1) {
                    val only = qifSplitEntries.first()
                    splits.add(
                        SplitEntity(
                            id = UUID.randomUUID().toString(),
                            transactionId = txnId,
                            accountId = primaryAcc.id,
                            amountCents = abs(only.third),
                            type = if (only.third < 0L) SplitType.DEBIT else SplitType.CREDIT,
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

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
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
                        'D' -> dateMs = parseGnuCashDate(line.drop(1).trim())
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
        flushTransaction()

        return ParsedGnuCashBook(
            formatLabel = "QIF",
            accounts = accountsByName.values.toList(),
            transactions = transactions,
            splits = splits,
            detectedCurrencies = setOf(defaultCurrency)
        )
    }

    internal fun parseCsv(
        content: String,
        defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE
    ): ParsedGnuCashBook {
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size < 2) {
            throw IllegalArgumentException("CSV file has no transaction rows.")
        }

        val headers = splitCsvLine(lines.first()).map { it.lowercase(Locale.US).trim() }
        val dateIdx = headers.indexOfFirst { it.contains("date") || it.contains("tarih") }.coerceAtLeast(0)
        val txnIdIdx = headers.indexOfFirst { it.contains("transaction id") || it == "id" }
        val numIdx = headers.indexOfFirst { it.contains("number") || it == "num" }
        val descIdx = headers.indexOfFirst { it.contains("description") || it.contains("title") || it.contains("açıklama") }
        val accIdx = headers.indexOfFirst { it.contains("account") || it.contains("hesap") }
        val splitTypeIdx = headers.indexOfFirst { it.contains("split type") || it == "type" }
        val currencyIdx = headers.indexOfFirst { it.contains("currency") || it.contains("commodity") || it.contains("para") }
        val amountIdx = headers.indexOfFirst { it.contains("amount") || it.contains("value") || it.contains("tutar") }
        val memoIdx = headers.indexOfFirst { it.contains("memo") || it.contains("note") || it.contains("not") }
        val recIdx = headers.indexOfFirst { it.contains("reconcil") }

        val accountsByName = linkedMapOf<String, AccountEntity>()
        val txnsById = linkedMapOf<String, TransactionEntity>()
        val splits = mutableListOf<SplitEntity>()

        for (i in 1 until lines.size) {
            val cols = splitCsvLine(lines[i])
            fun col(idx: Int): String = if (idx in cols.indices) cols[idx].trim() else ""

            val dateStr = col(dateIdx)
            val accName = col(accIdx).ifBlank { "Imported Account" }
            val curr = normalizeImportedCurrency(col(currencyIdx), defaultCurrency)
            val signedCents = parseDecimalToSignedCents(col(amountIdx))
            val rawSplitType = col(splitTypeIdx).uppercase(Locale.US)
            val splitType = when {
                rawSplitType.contains("CREDIT") -> SplitType.CREDIT
                rawSplitType.contains("DEBIT") -> SplitType.DEBIT
                signedCents < 0L -> SplitType.CREDIT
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

            val txnId = col(txnIdIdx).ifBlank { "csv_txn_${dateStr}_${col(descIdx)}_$i" }
            if (txnId !in txnsById) {
                txnsById[txnId] = TransactionEntity(
                    id = txnId,
                    title = col(descIdx).ifBlank { "CSV Transaction" },
                    timestamp = parseGnuCashDate(dateStr),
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
                    reconciledState = col(recIdx).ifBlank { "n" }
                )
            )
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
        if ('/' in trimmed) {
            val parts = trimmed.split('/')
            val num = parts.getOrNull(0)?.trim()?.toLongOrNull() ?: return 0L
            val den = parts.getOrNull(1)?.trim()?.toLongOrNull() ?: 100L
            if (den == 0L) return 0L
            return ((num.toDouble() / den.toDouble()) * 100.0).roundToLong()
        }
        return parseDecimalToSignedCents(trimmed)
    }

    internal fun parseDecimalToSignedCents(raw: String): Long {
        val cleaned = raw
            .replace("₺", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace(" ", "")
            .trim()
        if (cleaned.isEmpty()) return 0L
        val normalized = if (cleaned.contains(',') && cleaned.contains('.')) {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(',', '.')
            } else {
                cleaned.replace(",", "")
            }
        } else if (cleaned.contains(',')) {
            cleaned.replace(',', '.')
        } else {
            cleaned
        }
        val d = normalized.toDoubleOrNull() ?: return 0L
        return (d * 100.0).roundToLong()
    }

    private fun parseGnuCashDate(raw: String): Long {
        val trimmed = raw.trim()
        val formats = listOf(
            "yyyy-MM-dd HH:mm:ss Z",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd",
            "MM/dd/yyyy",
            "dd/MM/yyyy",
            "MM/dd''yy",
            "dd.MM.yyyy"
        )
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = sdf.parse(trimmed)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return System.currentTimeMillis()
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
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
            } else if (ch == ',' && !inQuotes) {
                result.add(sb.toString())
                sb.clear()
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
        return rawName.substringAfter(':').lowercase(Locale.US)
    }

    private fun normalizeImportedCurrency(raw: String, fallback: String): String {
        val trimmed = raw.trim().uppercase(Locale.US)
        if (trimmed.isBlank()) return fallback
        // Preserve 3-letter ISO currency codes directly if present, or normalize known aliases
        val known = SupportedCurrencies.ALL.firstOrNull { it.code == trimmed }
        if (known != null) return known.code
        if (trimmed.length == 3 && trimmed.all { it.isLetter() }) return trimmed
        return SupportedCurrencies.normalizeCode(trimmed)
    }

    private fun mapGnuCashAccountType(raw: String): AccountType = when (raw.uppercase(Locale.US)) {
        "ASSET", "BANK", "CASH", "STOCK", "MUTUAL", "RECEIVABLE", "TRADING" -> AccountType.ASSET
        "LIABILITY", "CREDIT", "PAYABLE" -> AccountType.LIABILITY
        "INCOME" -> AccountType.INCOME
        "EXPENSE" -> AccountType.EXPENSE
        "EQUITY" -> AccountType.EQUITY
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
}
