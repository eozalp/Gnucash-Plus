package com.example.data.local

import android.content.SharedPreferences
import com.example.model.SupportedCurrencies
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class LinkedStorageKind {
    LOCAL_DEVICE,
    GOOGLE_DRIVE,
    NETWORK_MOUNT,
    CLOUD_PROVIDER,
    UNKNOWN
}

data class LedgerBook(
    val id: String,
    val name: String,
    val dbName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val ledgerCurrency: String = SupportedCurrencies.DEFAULT_CODE,
    val linkedFileUri: String? = null,
    val linkedFileName: String? = null,
    val linkedFileIsGzip: Boolean = true,
    val lastSyncedAt: Long = 0L,
    val hasUnsyncedChanges: Boolean = false,
    val linkedFileSha256: String? = null,
    val linkedFileSize: Long = -1L,
    val autoSyncEnabled: Boolean = true,
    val previousLinkedFileSha256s: List<String> = emptyList(),
    val sourceBookGuid: String? = null,
    val sourceRootAccountGuid: String? = null
) {
    val isLinkedToFile: Boolean
        get() = !linkedFileUri.isNullOrBlank()

    val storageKind: LinkedStorageKind
        get() = detectStorageKind(linkedFileUri)

    val isGoogleDriveFile: Boolean
        get() = storageKind == LinkedStorageKind.GOOGLE_DRIVE

    companion object {
        fun detectStorageKind(uriString: String?): LinkedStorageKind {
            val lower = uriString?.lowercase().orEmpty()
            if (lower.isBlank()) return LinkedStorageKind.UNKNOWN
            return when {
                lower.contains("google.android.apps.docs") -> LinkedStorageKind.GOOGLE_DRIVE
                lower.contains("externalstorage.documents") ||
                    lower.contains("downloads.documents") ||
                    lower.startsWith("file://") -> LinkedStorageKind.LOCAL_DEVICE
                lower.contains("cxinventor") ||
                    lower.contains("fileexplorer") ||
                    lower.contains("materialfiles") ||
                    lower.contains("smb") ||
                    lower.contains("cifs") ||
                    lower.contains("samba") ||
                    lower.contains("webdav") ||
                    lower.contains("sftp") ||
                    lower.contains("ftp") ||
                    lower.contains("rcx") ||
                    lower.contains("roundsync") ||
                    lower.contains("rclone") -> LinkedStorageKind.NETWORK_MOUNT
                lower.contains("nextcloud") ||
                    lower.contains("owncloud") ||
                    lower.contains("onedrive") ||
                    lower.contains("skydrive") ||
                    lower.contains("dropbox") ||
                    lower.contains("box.android") ||
                    lower.contains("pcloud") -> LinkedStorageKind.CLOUD_PROVIDER
                else -> LinkedStorageKind.NETWORK_MOUNT
            }
        }
    }
}

/**
 * Lightweight multi-book registry matching GnuCash Android's book switcher in the navigation drawer,
 * extended with persistent SAF / Google Drive file links so users can open, edit, reload, and
 * save GnuCash files directly back to Google Drive.
 */
class BookManager(private val prefs: SharedPreferences) {

    companion object {
        private const val KEY_BOOKS_JSON = "ledger_books_json_v1"
        private const val KEY_ACTIVE_BOOK_ID = "active_ledger_book_id_v1"
        const val DEFAULT_BOOK_ID = "default_book"
    }

    fun getBooks(defaultName: String = "GnuCash Pocket Plus"): List<LedgerBook> {
        val raw = prefs.getString(KEY_BOOKS_JSON, null)
        val list = mutableListOf<LedgerBook>()
        if (!raw.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    val dbName = obj.optString("dbName")
                    val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    val ledgerCurr = obj.optString("ledgerCurrency", SupportedCurrencies.DEFAULT_CODE)
                        .trim().uppercase().ifBlank { SupportedCurrencies.DEFAULT_CODE }
                    val linkedUri = obj.optString("linkedFileUri", "").takeIf { it.isNotBlank() }
                    val linkedName = obj.optString("linkedFileName", "").takeIf { it.isNotBlank() }
                    val linkedIsGzip = obj.optBoolean("linkedFileIsGzip", true)
                    val lastSyncedAt = obj.optLong("lastSyncedAt", 0L)
                    val hasUnsynced = obj.optBoolean("hasUnsyncedChanges", false)
                    val linkedSha256 = obj.optString("linkedFileSha256", "").takeIf { it.isNotBlank() }
                    val linkedSize = obj.optLong("linkedFileSize", -1L)
                    val autoSync = obj.optBoolean("autoSyncEnabled", true)
                    val prevShas = mutableListOf<String>()
                    val prevArr = obj.optJSONArray("previousLinkedFileSha256s")
                    if (prevArr != null) {
                        for (j in 0 until prevArr.length()) {
                            val s = prevArr.optString(j, "").trim()
                            if (s.isNotBlank()) prevShas.add(s)
                        }
                    }
                    val sourceBookGuid = obj.optString("sourceBookGuid", "").takeIf { it.isNotBlank() }
                    val sourceRootGuid = obj.optString("sourceRootAccountGuid", "").takeIf { it.isNotBlank() }
                    if (id.isNotBlank() && name.isNotBlank() && dbName.isNotBlank()) {
                        list.add(
                            LedgerBook(
                                id = id,
                                name = name,
                                dbName = dbName,
                                createdAt = createdAt,
                                ledgerCurrency = ledgerCurr,
                                linkedFileUri = linkedUri,
                                linkedFileName = linkedName,
                                linkedFileIsGzip = linkedIsGzip,
                                lastSyncedAt = lastSyncedAt,
                                hasUnsyncedChanges = hasUnsynced,
                                linkedFileSha256 = linkedSha256,
                                linkedFileSize = linkedSize,
                                autoSyncEnabled = autoSync,
                                previousLinkedFileSha256s = prevShas,
                                sourceBookGuid = sourceBookGuid,
                                sourceRootAccountGuid = sourceRootGuid
                            )
                        )
                    }
                }
            }
        }
        if (list.isEmpty()) {
            val defaultBook = LedgerBook(
                id = DEFAULT_BOOK_ID,
                name = defaultName,
                dbName = AppDatabase.DEFAULT_DB_NAME
            )
            list.add(defaultBook)
            saveBooks(list)
            setActiveBookId(defaultBook.id)
        }
        return list
    }

    fun getActiveBook(defaultName: String = "GnuCash Pocket Plus"): LedgerBook {
        val books = getBooks(defaultName)
        val activeId = prefs.getString(KEY_ACTIVE_BOOK_ID, DEFAULT_BOOK_ID)
        return books.firstOrNull { it.id == activeId } ?: books.first()
    }

    fun setActiveBookId(bookId: String) {
        prefs.edit().putString(KEY_ACTIVE_BOOK_ID, bookId).apply()
    }

    fun findBookByLinkedUri(uriString: String): LedgerBook? {
        return getBooks().firstOrNull { it.linkedFileUri == uriString }
    }

    fun createBook(
        name: String,
        ledgerCurrency: String = SupportedCurrencies.DEFAULT_CODE,
        linkedFileUri: String? = null,
        linkedFileName: String? = null,
        linkedFileIsGzip: Boolean = true,
        lastSyncedAt: Long = 0L,
        linkedFileSha256: String? = null,
        linkedFileSize: Long = -1L
    ): LedgerBook {
        val books = getBooks().toMutableList()
        val id = UUID.randomUUID().toString().replace("-", "").take(12)
        val cleanName = name.trim().ifBlank { "Book ${books.size + 1}" }
        val cleanLedgerCurr = ledgerCurrency.trim().uppercase().ifBlank { SupportedCurrencies.DEFAULT_CODE }
        val newBook = LedgerBook(
            id = id,
            name = cleanName,
            dbName = "alvetak_book_$id.db",
            createdAt = System.currentTimeMillis(),
            ledgerCurrency = cleanLedgerCurr,
            linkedFileUri = linkedFileUri,
            linkedFileName = linkedFileName,
            linkedFileIsGzip = linkedFileIsGzip,
            lastSyncedAt = lastSyncedAt,
            hasUnsyncedChanges = false,
            linkedFileSha256 = linkedFileSha256,
            linkedFileSize = linkedFileSize
        )
        books.add(newBook)
        saveBooks(books)
        return newBook
    }

    /**
     * Only invoked when importing/replacing a book from an external GnuCash file so the book's
     * locked ledger currency matches the imported GnuCash file's native currency.
     */
    fun syncBookLedgerCurrencyFromImport(bookId: String, detectedCurrency: String): List<LedgerBook> {
        val clean = detectedCurrency.trim().uppercase()
        if (clean.isBlank()) return getBooks()
        val updated = getBooks().map { if (it.id == bookId) it.copy(ledgerCurrency = clean) else it }
        saveBooks(updated)
        return updated
    }

    /**
     * Preserves the imported GnuCash XML's original `<book:id>` and `ROOT` `<act:id>` GUIDs so
     * re-exporting and opening the file in GnuCash Pocket / GnuCash Desktop updates the exact same
     * book instead of creating a duplicate book with a synthetic GUID.
     */
    fun updateBookGnuCashGuids(
        bookId: String,
        sourceBookGuid: String?,
        sourceRootAccountGuid: String?
    ): List<LedgerBook> {
        val cleanBook = sourceBookGuid?.trim()?.takeIf { it.isNotBlank() }
        val cleanRoot = sourceRootAccountGuid?.trim()?.takeIf { it.isNotBlank() }
        if (cleanBook == null && cleanRoot == null) return getBooks()
        val updated = getBooks().map { book ->
            if (book.id == bookId) {
                book.copy(
                    sourceBookGuid = cleanBook ?: book.sourceBookGuid,
                    sourceRootAccountGuid = cleanRoot ?: book.sourceRootAccountGuid
                )
            } else {
                book
            }
        }
        saveBooks(updated)
        return updated
    }

    fun renameBook(bookId: String, newName: String): List<LedgerBook> {
        val clean = newName.trim()
        if (clean.isEmpty()) return getBooks()
        val updated = getBooks().map { if (it.id == bookId) it.copy(name = clean) else it }
        saveBooks(updated)
        return updated
    }

    private fun appendPreviousShaHistory(
        existingHistory: List<String>,
        oldSha: String?,
        newSha: String?
    ): List<String> {
        val next = existingHistory.toMutableList()
        if (!oldSha.isNullOrBlank() && oldSha != newSha) {
            next.remove(oldSha)
            next.add(0, oldSha)
        }
        if (!newSha.isNullOrBlank()) {
            next.remove(newSha)
        }
        return next.distinct().take(5)
    }

    fun updateBookLink(
        bookId: String,
        uriString: String,
        fileName: String?,
        isGzip: Boolean,
        syncedAt: Long = System.currentTimeMillis(),
        sha256: String? = null,
        fileSize: Long = -1L
    ): List<LedgerBook> {
        val updated = getBooks().map {
            if (it.id == bookId) {
                val sameUri = it.linkedFileUri == uriString
                val nextSha = sha256 ?: it.linkedFileSha256
                val nextPrevShas = if (sameUri) {
                    appendPreviousShaHistory(it.previousLinkedFileSha256s, it.linkedFileSha256, nextSha)
                } else {
                    emptyList()
                }
                it.copy(
                    linkedFileUri = uriString,
                    linkedFileName = fileName ?: it.linkedFileName,
                    linkedFileIsGzip = isGzip,
                    lastSyncedAt = syncedAt,
                    hasUnsyncedChanges = false,
                    linkedFileSha256 = nextSha,
                    linkedFileSize = if (fileSize >= 0L) fileSize else it.linkedFileSize,
                    previousLinkedFileSha256s = nextPrevShas
                )
            } else {
                it
            }
        }
        saveBooks(updated)
        return updated
    }

    fun clearBookLink(bookId: String): List<LedgerBook> {
        val updated = getBooks().map {
            if (it.id == bookId) {
                it.copy(
                    linkedFileUri = null,
                    linkedFileName = null,
                    lastSyncedAt = 0L,
                    hasUnsyncedChanges = false,
                    linkedFileSha256 = null,
                    linkedFileSize = -1L,
                    previousLinkedFileSha256s = emptyList()
                )
            } else {
                it
            }
        }
        saveBooks(updated)
        return updated
    }

    fun markBookDirty(bookId: String): List<LedgerBook> {
        val books = getBooks()
        val target = books.firstOrNull { it.id == bookId } ?: return books
        if (!target.isLinkedToFile || target.hasUnsyncedChanges) return books
        val updated = books.map { if (it.id == bookId) it.copy(hasUnsyncedChanges = true) else it }
        saveBooks(updated)
        return updated
    }

    fun markBookSynced(
        bookId: String,
        syncedAt: Long = System.currentTimeMillis(),
        sha256: String? = null,
        fileSize: Long = -1L
    ): List<LedgerBook> {
        val updated = getBooks().map {
            if (it.id == bookId) {
                val nextSha = sha256 ?: it.linkedFileSha256
                val nextPrevShas = appendPreviousShaHistory(
                    it.previousLinkedFileSha256s,
                    it.linkedFileSha256,
                    nextSha
                )
                it.copy(
                    lastSyncedAt = syncedAt,
                    hasUnsyncedChanges = false,
                    linkedFileSha256 = nextSha,
                    linkedFileSize = if (fileSize >= 0L) fileSize else it.linkedFileSize,
                    previousLinkedFileSha256s = nextPrevShas
                )
            } else {
                it
            }
        }
        saveBooks(updated)
        return updated
    }

    fun setBookAutoSync(bookId: String, enabled: Boolean): List<LedgerBook> {
        val updated = getBooks().map {
            if (it.id == bookId) it.copy(autoSyncEnabled = enabled) else it
        }
        saveBooks(updated)
        return updated
    }

    fun deleteBook(bookId: String): Pair<List<LedgerBook>, LedgerBook?> {
        val books = getBooks()
        if (books.size <= 1) return books to null
        val removed = books.firstOrNull { it.id == bookId } ?: return books to null
        val remaining = books.filterNot { it.id == bookId }
        saveBooks(remaining)
        if (prefs.getString(KEY_ACTIVE_BOOK_ID, null) == bookId) {
            setActiveBookId(remaining.first().id)
        }
        return remaining to removed
    }

    private fun saveBooks(books: List<LedgerBook>) {
        val arr = JSONArray()
        for (b in books) {
            arr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("name", b.name)
                    put("dbName", b.dbName)
                    put("createdAt", b.createdAt)
                    put("ledgerCurrency", b.ledgerCurrency)
                    if (!b.linkedFileUri.isNullOrBlank()) put("linkedFileUri", b.linkedFileUri)
                    if (!b.linkedFileName.isNullOrBlank()) put("linkedFileName", b.linkedFileName)
                    put("linkedFileIsGzip", b.linkedFileIsGzip)
                    put("lastSyncedAt", b.lastSyncedAt)
                    put("hasUnsyncedChanges", b.hasUnsyncedChanges)
                    if (!b.linkedFileSha256.isNullOrBlank()) put("linkedFileSha256", b.linkedFileSha256)
                    if (b.linkedFileSize >= 0L) put("linkedFileSize", b.linkedFileSize)
                    put("autoSyncEnabled", b.autoSyncEnabled)
                    if (b.previousLinkedFileSha256s.isNotEmpty()) {
                        put("previousLinkedFileSha256s", JSONArray(b.previousLinkedFileSha256s))
                    }
                    if (!b.sourceBookGuid.isNullOrBlank()) put("sourceBookGuid", b.sourceBookGuid)
                    if (!b.sourceRootAccountGuid.isNullOrBlank()) put("sourceRootAccountGuid", b.sourceRootAccountGuid)
                }
            )
        }
        prefs.edit().putString(KEY_BOOKS_JSON, arr.toString()).apply()
    }
}
