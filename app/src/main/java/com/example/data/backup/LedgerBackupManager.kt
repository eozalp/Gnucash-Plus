package com.example.data.backup

import com.example.data.local.AccountEntity
import com.example.data.local.SplitEntity
import com.example.data.local.TransactionEntity
import com.example.data.repository.ExportFormat
import com.example.data.repository.ExportProgressUpdate
import com.example.data.repository.GnuCashExportSummary
import com.example.data.repository.GnuCashRepository
import com.example.model.SplitType
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory

enum class BackupTrigger(val code: String) {
    MANUAL("manual"),
    DAILY_AUTO("daily"),
    PRE_IMPORT("preimport"),
    PRE_DRIVE_SAVE("predrive"),
    PRE_RESET("prereset"),
    PRE_DELETE_BOOK("predelete"),
    EXTERNAL_DRIVE_COPY("drivecopy");

    companion object {
        fun fromCode(code: String): BackupTrigger =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: MANUAL
    }
}

data class BackupSnapshot(
    val file: File,
    val bookId: String,
    val timestampMs: Long,
    val trigger: BackupTrigger,
    val accountsCount: Int,
    val transactionsCount: Int,
    val sizeBytes: Long,
    val sha256Short: String
) {
    val fileName: String get() = file.name
}

data class LedgerIntegrityReport(
    val accountCount: Int,
    val transactionCount: Int,
    val splitCount: Int,
    val unbalancedTransactionCount: Int,
    val orphanedSplitCount: Int,
    val checkedAtMs: Long = System.currentTimeMillis()
) {
    val isHealthy: Boolean
        get() = accountCount > 0 && unbalancedTransactionCount == 0 && orphanedSplitCount == 0
}

data class VerifiedFileResult(
    val sha256: String,
    val sizeBytes: Long,
    val verifiedAccounts: Int,
    val verifiedTransactions: Int
)

data class StagedExportResult(
    val stagedFile: File,
    val summary: GnuCashExportSummary,
    val verification: VerifiedFileResult
)

/**
 * Crash-safe backup, atomic verified export, integrity inspection, and conflict detection engine.
 *
 * Design guarantees:
 * 1. Atomic Write-Then-Verify: Exports are always written to a temporary staging file first,
 *    decompressed & SAX-validated (including GZIP CRC32 + ISIZE trailer and XML well-formedness),
 *    and only copied to the destination SAF/Drive URI after verification passes.
 * 2. Rolling Local Snapshots: Verified GZIP `.gnucash` backups are saved automatically before
 *    risky actions (import/replace, Drive overwrite, ledger reset, book deletion) and daily,
 *    retaining up to [MAX_SNAPSHOTS_PER_BOOK] snapshots per book.
 * 3. External Modification Detection: SHA-256 digests detect when a linked Google Drive file
 *    was modified outside this app so newer desktop edits are never silently overwritten.
 */
object LedgerBackupManager {

    const val MAX_SNAPSHOTS_PER_BOOK = 20
    private const val DAILY_BACKUP_INTERVAL_MS = 24L * 60L * 60L * 1000L
    private const val BACKUP_ROOT_DIR = "ledger_backups"

    // Filename pattern: <ts>_<trigger>_<acc>a_<txn>t_<sha8>.gnucash
    private val SNAPSHOT_NAME_REGEX = Regex(
        """^(\d+)_([a-z]+)_(\d+)a_(\d+)t_([0-9a-f]{8})\.gnucash$""",
        RegexOption.IGNORE_CASE
    )

    fun backupRootDir(filesDir: File): File = File(filesDir, BACKUP_ROOT_DIR)

    fun bookBackupDir(filesDir: File, bookId: String): File {
        val safeBook = bookId.replace(Regex("""[^a-zA-Z0-9_-]"""), "_").ifBlank { "default" }
        return File(backupRootDir(filesDir), safeBook)
    }

    /**
     * Writes an export to a temporary staging file, validates its GZIP trailer + XML schema
     * structure + non-empty account integrity, and returns the verified staging file + SHA-256.
     * Caller MUST delete [StagedExportResult.stagedFile] in a `finally` block after copying.
     */
    suspend fun stageAndVerifyExport(
        repository: GnuCashRepository,
        cacheDir: File,
        format: ExportFormat,
        sinceTimestampMs: Long? = null,
        bookId: String,
        bookGuidOverride: String? = null,
        rootGuidOverride: String? = null,
        requireNonEmptyAccounts: Boolean = false,
        onProgress: ((ExportProgressUpdate) -> Unit)? = null
    ): StagedExportResult {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val tempFile = File(cacheDir, "alvetak_export_stage_${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            val summary = FileOutputStream(tempFile).use { fos ->
                repository.exportToStream(
                    format = format,
                    outputStream = fos,
                    sinceTimestampMs = sinceTimestampMs,
                    bookId = bookId,
                    bookGuidOverride = bookGuidOverride,
                    rootGuidOverride = rootGuidOverride,
                    onProgress = onProgress
                )
            }
            if (requireNonEmptyAccounts && format.isGnuCashXml && summary.accountsExported <= 0) {
                throw IllegalStateException(
                    "Export safety guard aborted: ledger has 0 accounts. Refusing to overwrite destination file."
                )
            }
            val verification = verifyExportFile(
                file = tempFile,
                format = format,
                requireAtLeastOneAccount = requireNonEmptyAccounts
            )
            if (format.isGnuCashXml) {
                if (verification.verifiedAccounts != summary.accountsExported ||
                    verification.verifiedTransactions != summary.transactionsExported
                ) {
                    throw IllegalStateException(
                        "Export verification count mismatch: expected ${summary.accountsExported} accounts / ${summary.transactionsExported} txns, " +
                            "verified ${verification.verifiedAccounts} accounts / ${verification.verifiedTransactions} txns."
                    )
                }
            }
            return StagedExportResult(
                stagedFile = tempFile,
                summary = summary.copy(bytesWritten = verification.sizeBytes),
                verification = verification
            )
        } catch (e: Throwable) {
            runCatching { tempFile.delete() }
            throw e
        }
    }

    /**
     * Copies a verified staged file cleanly to a destination OutputStream (SAF / Drive / local).
     */
    fun copyFileToStream(source: File, destination: OutputStream) {
        val buf = ByteArray(64 * 1024)
        BufferedInputStream(FileInputStream(source), 64 * 1024).use { input ->
            val bufferedOut = BufferedOutputStream(destination, 64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                bufferedOut.write(buf, 0, read)
            }
            bufferedOut.flush()
        }
    }

    /**
     * Verifies a staged or backed-up file before trusting it:
     * - Non-empty bytes
     * - If GZIP: checks `0x1F 0x8B` header & reads completely through GZIPInputStream (CRC32 + ISIZE)
     * - If GnuCash XML: validates well-formedness & namespaces via SAXParserFactory and checks
     *   root `<gnc-v2>`, `<gnc:book>`, and exact single `<act:type>ROOT</act:type>`
     * - Returns SHA-256 hex digest and verified entity counts.
     */
    fun verifyExportFile(
        file: File,
        format: ExportFormat,
        requireAtLeastOneAccount: Boolean = false
    ): VerifiedFileResult {
        if (!file.exists() || file.length() <= 0L) {
            throw IllegalStateException("Export verification failed: generated file is empty.")
        }

        val (sha256, sizeBytes) = FileInputStream(file).use { computeStreamSha256(it) }
        if (sizeBytes <= 0L) {
            throw IllegalStateException("Export verification failed: 0 bytes read.")
        }

        if (format.isGzip) {
            val magic = ByteArray(2)
            val n = FileInputStream(file).use { it.read(magic) }
            if (n != 2 || magic[0] != 0x1f.toByte() || magic[1] != 0x8b.toByte()) {
                throw IllegalStateException("Export verification failed: invalid GZIP header.")
            }
        }

        var accountCount = 0
        var transactionCount = 0

        if (format.isGnuCashXml) {
            var sawGncRoot = false
            var sawBook = false
            var rootAccountCount = 0
            var inAccountType = false
            val textBuf = StringBuilder(16)

            val factory = SAXParserFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            val saxParser = factory.newSAXParser()

            val handler = object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                    val raw = qName ?: localName ?: ""
                    when {
                        raw.equals("gnc-v2", ignoreCase = true) -> sawGncRoot = true
                        raw.equals("gnc:book", ignoreCase = true) -> sawBook = true
                        raw.equals("gnc:account", ignoreCase = true) -> accountCount++
                        raw.equals("gnc:transaction", ignoreCase = true) -> transactionCount++
                        raw.equals("act:type", ignoreCase = true) -> {
                            inAccountType = true
                            textBuf.setLength(0)
                        }
                    }
                }

                override fun characters(ch: CharArray?, start: Int, length: Int) {
                    if (inAccountType && ch != null && length > 0) {
                        textBuf.append(ch, start, length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String?) {
                    val raw = qName ?: localName ?: ""
                    if (raw.equals("act:type", ignoreCase = true)) {
                        if (textBuf.toString().trim().equals("ROOT", ignoreCase = true)) {
                            rootAccountCount++
                        }
                        inAccountType = false
                    }
                }
            }

            FileInputStream(file).use { rawIn ->
                val buffered = BufferedInputStream(rawIn, 64 * 1024)
                val xmlStream: InputStream = if (format.isGzip) {
                    GZIPInputStream(buffered, 64 * 1024)
                } else {
                    buffered
                }
                xmlStream.use { stream ->
                    // Prevent SAXParser from closing the underlying stream before we drain to EOF
                    // so GZIPInputStream is guaranteed to verify the CRC32 & ISIZE trailer.
                    val nonClosing = object : java.io.FilterInputStream(stream) {
                        override fun close() {
                            // Closed by outer xmlStream.use
                        }
                    }
                    saxParser.parse(nonClosing, handler)
                    if (format.isGzip) {
                        val drain = ByteArray(1024)
                        while (stream.read(drain) > 0) { /* drain to EOF for CRC32 + ISIZE check */ }
                    }
                }
            }

            if (!sawGncRoot || !sawBook) {
                throw IllegalStateException("Export verification failed: missing <gnc-v2> or <gnc:book>.")
            }
            if (rootAccountCount != 1) {
                throw IllegalStateException("Export verification failed: expected 1 ROOT account, found $rootAccountCount.")
            }
            val nonRootAccounts = (accountCount - rootAccountCount).coerceAtLeast(0)
            if (requireAtLeastOneAccount && nonRootAccounts <= 0) {
                throw IllegalStateException("Export verification failed: book contains 0 accounts.")
            }
            return VerifiedFileResult(
                sha256 = sha256,
                sizeBytes = sizeBytes,
                verifiedAccounts = nonRootAccounts,
                verifiedTransactions = transactionCount
            )
        }

        if (format == ExportFormat.CSV) {
            var headerOk = false
            var rowCount = 0
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { raw ->
                    val trimmed = raw.trim()
                    if (trimmed.isNotEmpty()) {
                        if (!headerOk) {
                            headerOk = trimmed.contains(",") || trimmed.contains(";")
                        } else {
                            rowCount++
                        }
                    }
                }
            }
            if (!headerOk) {
                throw IllegalStateException("Export verification failed: invalid CSV header.")
            }
            return VerifiedFileResult(
                sha256 = sha256,
                sizeBytes = sizeBytes,
                verifiedAccounts = 0,
                verifiedTransactions = rowCount
            )
        }

        if (format == ExportFormat.QIF) {
            var headerOk = false
            var recordCount = 0
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { raw ->
                    val trimmed = raw.trim()
                    if (!headerOk && trimmed.isNotEmpty()) {
                        headerOk = trimmed.startsWith("!Type:") || trimmed.startsWith("!Account")
                    }
                    if (trimmed == "^") recordCount++
                }
            }
            if (!headerOk) {
                throw IllegalStateException("Export verification failed: invalid QIF header.")
            }
            return VerifiedFileResult(
                sha256 = sha256,
                sizeBytes = sizeBytes,
                verifiedAccounts = 0,
                verifiedTransactions = recordCount
            )
        }

        return VerifiedFileResult(
            sha256 = sha256,
            sizeBytes = sizeBytes,
            verifiedAccounts = 0,
            verifiedTransactions = 0
        )
    }

    /**
     * Atomically creates a verified GZIP `.gnucash` local snapshot for [bookId] and prunes old snapshots.
     */
    suspend fun createSnapshot(
        repository: GnuCashRepository,
        filesDir: File,
        cacheDir: File,
        bookId: String,
        trigger: BackupTrigger
    ): BackupSnapshot? {
        val dir = bookBackupDir(filesDir, bookId)
        if (!dir.exists()) dir.mkdirs()

        val staged = stageAndVerifyExport(
            repository = repository,
            cacheDir = cacheDir,
            format = ExportFormat.GNUCASH_GZIP,
            sinceTimestampMs = null,
            bookId = bookId,
            requireNonEmptyAccounts = false
        )
        try {
            // Skip automatic snapshots if the book is completely empty
            if (trigger != BackupTrigger.MANUAL && staged.verification.verifiedAccounts == 0 && staged.verification.verifiedTransactions == 0) {
                return null
            }

            val ts = System.currentTimeMillis()
            val sha8 = staged.verification.sha256.take(8)
            val finalName = "${ts}_${trigger.code}_${staged.verification.verifiedAccounts}a_${staged.verification.verifiedTransactions}t_${sha8}.gnucash"
            val tempDest = File(dir, "$finalName.tmp")
            val finalFile = File(dir, finalName)

            FileOutputStream(tempDest).use { out ->
                copyFileToStream(staged.stagedFile, out)
            }
            if (!tempDest.renameTo(finalFile)) {
                tempDest.copyTo(finalFile, overwrite = true)
                tempDest.delete()
            }

            pruneSnapshots(filesDir, bookId)

            return BackupSnapshot(
                file = finalFile,
                bookId = bookId,
                timestampMs = ts,
                trigger = trigger,
                accountsCount = staged.verification.verifiedAccounts,
                transactionsCount = staged.verification.verifiedTransactions,
                sizeBytes = finalFile.length(),
                sha256Short = sha8
            )
        } finally {
            runCatching { staged.stagedFile.delete() }
        }
    }

    /**
     * Saves a raw safety copy of an external file (e.g., Google Drive's version) before overwriting
     * during conflict resolution so external desktop edits are never permanently lost.
     */
    fun saveExternalSafetyCopy(
        filesDir: File,
        bookId: String,
        inputStream: InputStream
    ): BackupSnapshot? {
        val dir = bookBackupDir(filesDir, bookId)
        if (!dir.exists()) dir.mkdirs()
        val tempFile = File(dir, "ext_copy_${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            FileOutputStream(tempFile).use { fos ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = inputStream.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                    fos.write(buf, 0, n)
                    totalBytes += n
                }
                fos.flush()
            }
            if (totalBytes <= 0L) {
                tempFile.delete()
                return null
            }
            val sha8 = bytesToHex(digest.digest()).take(8)
            val ts = System.currentTimeMillis()
            val finalFile = File(dir, "${ts}_${BackupTrigger.EXTERNAL_DRIVE_COPY.code}_0a_0t_${sha8}.gnucash")
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            pruneSnapshots(filesDir, bookId)
            return BackupSnapshot(
                file = finalFile,
                bookId = bookId,
                timestampMs = ts,
                trigger = BackupTrigger.EXTERNAL_DRIVE_COPY,
                accountsCount = 0,
                transactionsCount = 0,
                sizeBytes = totalBytes,
                sha256Short = sha8
            )
        } catch (_: Throwable) {
            runCatching { tempFile.delete() }
            return null
        }
    }

    fun listSnapshots(filesDir: File, bookId: String): List<BackupSnapshot> {
        val dir = bookBackupDir(filesDir, bookId)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".gnucash") } ?: return emptyList()
        return files.mapNotNull { file ->
            val match = SNAPSHOT_NAME_REGEX.matchEntire(file.name)
            if (match != null) {
                BackupSnapshot(
                    file = file,
                    bookId = bookId,
                    timestampMs = match.groupValues[1].toLongOrNull() ?: file.lastModified(),
                    trigger = BackupTrigger.fromCode(match.groupValues[2]),
                    accountsCount = match.groupValues[3].toIntOrNull() ?: 0,
                    transactionsCount = match.groupValues[4].toIntOrNull() ?: 0,
                    sizeBytes = file.length(),
                    sha256Short = match.groupValues[5].lowercase(Locale.US)
                )
            } else {
                BackupSnapshot(
                    file = file,
                    bookId = bookId,
                    timestampMs = file.lastModified(),
                    trigger = BackupTrigger.MANUAL,
                    accountsCount = 0,
                    transactionsCount = 0,
                    sizeBytes = file.length(),
                    sha256Short = ""
                )
            }
        }.sortedByDescending { it.timestampMs }
    }

    fun deleteSnapshot(snapshot: BackupSnapshot): Boolean = runCatching { snapshot.file.delete() }.getOrDefault(false)

    fun shouldCreateDailySnapshot(
        filesDir: File,
        bookId: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val latest = listSnapshots(filesDir, bookId).firstOrNull() ?: return true
        return (nowMs - latest.timestampMs) >= DAILY_BACKUP_INTERVAL_MS
    }

    fun pruneSnapshots(filesDir: File, bookId: String, maxToKeep: Int = MAX_SNAPSHOTS_PER_BOOK) {
        val all = listSnapshots(filesDir, bookId)
        if (all.size <= maxToKeep) return
        // Prefer pruning automatic snapshots first while keeping manual snapshots longest
        val overflow = all.size - maxToKeep
        val candidates = all.drop(maxToKeep / 2)
            .sortedWith(compareBy<BackupSnapshot> { it.trigger == BackupTrigger.MANUAL }.thenBy { it.timestampMs })
        candidates.take(overflow).forEach { snap ->
            runCatching { snap.file.delete() }
        }
    }

    fun computeStreamSha256(inputStream: InputStream): Pair<String, Long> {
        val digest = MessageDigest.getInstance("SHA-256")
        val dis = DigestInputStream(BufferedInputStream(inputStream, 64 * 1024), digest)
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = dis.read(buf)
            if (n <= 0) break
            total += n
        }
        return bytesToHex(digest.digest()) to total
    }

    fun computeLedgerIntegrity(
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>,
        splits: List<SplitEntity>
    ): LedgerIntegrityReport {
        val accountIds = accounts.map { it.id }.toHashSet()
        val splitsByTxn = splits.groupBy { it.transactionId }
        var orphaned = 0
        for (sp in splits) {
            if (sp.accountId !in accountIds) orphaned++
        }
        var unbalanced = 0
        for (txn in transactions) {
            val txnSplits = splitsByTxn[txn.id] ?: emptyList()
            if (txnSplits.size < 2) {
                unbalanced++
                continue
            }
            var debitSum = 0L
            var creditSum = 0L
            var debitAmtSum = 0L
            var creditAmtSum = 0L
            var hasMultiCurrency = false
            val firstCurr = txnSplits.first().currencyCode
            for (sp in txnSplits) {
                if (!sp.currencyCode.equals(firstCurr, ignoreCase = true)) hasMultiCurrency = true
                val effVal = sp.effectiveValueMicros
                val effAmt = sp.effectiveAmountMicros
                if (sp.type == SplitType.DEBIT) {
                    debitSum += effVal
                    debitAmtSum += effAmt
                } else {
                    creditSum += effVal
                    creditAmtSum += effAmt
                }
            }
            val balanced = (debitSum == creditSum && (debitSum > 0L || (debitAmtSum == 0L && creditAmtSum == 0L))) ||
                (!hasMultiCurrency && debitAmtSum == creditAmtSum && debitAmtSum > 0L)
            if (!balanced) {
                unbalanced++
            }
        }
        return LedgerIntegrityReport(
            accountCount = accounts.size,
            transactionCount = transactions.size,
            splitCount = splits.size,
            unbalancedTransactionCount = unbalanced,
            orphanedSplitCount = orphaned
        )
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }
}
