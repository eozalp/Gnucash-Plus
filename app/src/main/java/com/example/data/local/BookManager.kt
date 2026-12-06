package com.example.data.local

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class LedgerBook(
    val id: String,
    val name: String,
    val dbName: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Lightweight multi-book registry matching GnuCash Android's book switcher in the navigation drawer.
 * Each book maps to its own isolated Room SQLite database file, while preserving the existing
 * default database (`gnucash_pocket.db`) seamlessly on upgrade.
 */
class BookManager(private val prefs: SharedPreferences) {

    companion object {
        private const val KEY_BOOKS_JSON = "ledger_books_json_v1"
        private const val KEY_ACTIVE_BOOK_ID = "active_ledger_book_id_v1"
        const val DEFAULT_BOOK_ID = "default_book"
    }

    fun getBooks(defaultName: String = "Alvetak Ledger"): List<LedgerBook> {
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
                    if (id.isNotBlank() && name.isNotBlank() && dbName.isNotBlank()) {
                        list.add(LedgerBook(id, name, dbName, createdAt))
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

    fun getActiveBook(defaultName: String = "Alvetak Ledger"): LedgerBook {
        val books = getBooks(defaultName)
        val activeId = prefs.getString(KEY_ACTIVE_BOOK_ID, DEFAULT_BOOK_ID)
        return books.firstOrNull { it.id == activeId } ?: books.first()
    }

    fun setActiveBookId(bookId: String) {
        prefs.edit().putString(KEY_ACTIVE_BOOK_ID, bookId).apply()
    }

    fun createBook(name: String): LedgerBook {
        val books = getBooks().toMutableList()
        val id = UUID.randomUUID().toString().replace("-", "").take(12)
        val cleanName = name.trim().ifBlank { "Book ${books.size + 1}" }
        val newBook = LedgerBook(
            id = id,
            name = cleanName,
            dbName = "alvetak_book_$id.db",
            createdAt = System.currentTimeMillis()
        )
        books.add(newBook)
        saveBooks(books)
        return newBook
    }

    fun renameBook(bookId: String, newName: String): List<LedgerBook> {
        val clean = newName.trim()
        if (clean.isEmpty()) return getBooks()
        val updated = getBooks().map { if (it.id == bookId) it.copy(name = clean) else it }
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
                }
            )
        }
        prefs.edit().putString(KEY_BOOKS_JSON, arr.toString()).apply()
    }
}
