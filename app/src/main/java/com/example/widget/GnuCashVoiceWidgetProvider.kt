package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.BookManager
import com.example.data.local.LedgerBook
import com.example.model.VoiceMemoStatus
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Multi-book-aware Android Home Screen Widget for GnuCash Pocket Plus.
 *
 * Features:
 * - Per-widget ledger pinning & 1-tap live book switcher (`⇄`) directly on the home screen
 *   (users can even place multiple widgets pinned to different books, e.g. Shop vs Personal).
 * - Live book metadata strip: currency, sync status (`✓ Synced` / `● Unsynced` / `Local`),
 *   and pending Smart Input proposals count read from that specific book's SQLite database.
 * - 1-tap book-targeted actions: `+ New Transaction`, `⚡ Smart Entry`, `📊 Reports`, and Open Book.
 */
class GnuCashVoiceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_CYCLE_BOOK) {
            val widgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val appContext = context.applicationContext
                    val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    val bookManager = BookManager(prefs)
                    val books = bookManager.getBooks()
                    if (books.size >= 2) {
                        val currentId = prefs.getString(widgetBookKey(widgetId), null)
                            ?: bookManager.getActiveBook().id
                        val curIdx = books.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
                        val nextBook = books[(curIdx + 1) % books.size]
                        prefs.edit().putString(widgetBookKey(widgetId), nextBook.id).apply()
                    }
                    val manager = AppWidgetManager.getInstance(appContext)
                    updateWidgets(appContext, manager, intArrayOf(widgetId))
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        for (id in appWidgetIds) {
            editor.remove(widgetBookKey(id))
        }
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "gnucash_prefs"
        private const val KEY_WIDGET_BOOK_PREFIX = "widget_book_id_"

        const val EXTRA_WIDGET_ACTION = "com.example.widget.EXTRA_WIDGET_ACTION"
        const val EXTRA_WIDGET_BOOK_ID = "com.example.widget.EXTRA_WIDGET_BOOK_ID"

        const val ACTION_CYCLE_BOOK = "com.example.widget.ACTION_CYCLE_BOOK"
        const val ACTION_NEW_TXN = "new_transaction"
        const val ACTION_SMART_INPUT = "smart_input"
        const val ACTION_OPEN_REPORTS = "open_reports"
        const val ACTION_OPEN_BOOK = "open_book"

        // Legacy action names kept for backwards compatibility
        const val ACTION_VOICE_CAPTURE = "voice_capture"
        const val ACTION_WAKE_AI = "wake_ai"

        private fun widgetBookKey(widgetId: Int): String = "$KEY_WIDGET_BOOK_PREFIX$widgetId"

        fun requestUpdate(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, GnuCashVoiceWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    updateWidgets(appContext, manager, ids)
                }
            }
        }

        private suspend fun updateWidgets(
            appContext: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray
        ) {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lang = AppLanguage.fromCode(prefs.getString("app_language", AppLanguage.TURKISH.code))
            val bookManager = BookManager(prefs)
            val books = bookManager.getBooks()
            val activeBook = bookManager.getActiveBook()

            for (widgetId in widgetIds) {
                val pinnedId = prefs.getString(widgetBookKey(widgetId), null)
                val selectedBook = books.firstOrNull { it.id == pinnedId } ?: activeBook
                val bookIndex = books.indexOfFirst { it.id == selectedBook.id }.coerceAtLeast(0)

                val pendingCount = runCatching {
                    val dao = AppDatabase.getInstance(appContext, selectedBook.dbName).gnuCashDao()
                    val proposals = dao.getAllPendingProposals().size
                    val memos = dao.getVoiceMemosByStatus(VoiceMemoStatus.PENDING).size
                    proposals + memos
                }.getOrDefault(0)

                val views = buildRemoteViews(
                    context = appContext,
                    widgetId = widgetId,
                    lang = lang,
                    book = selectedBook,
                    bookIndex = bookIndex,
                    totalBooks = books.size,
                    pendingCount = pendingCount
                )
                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            widgetId: Int,
            lang: AppLanguage,
            book: LedgerBook,
            bookIndex: Int,
            totalBooks: Int,
            pendingCount: Int
        ): RemoteViews {
            val isTr = lang == AppLanguage.TURKISH
            val views = RemoteViews(context.packageName, R.layout.widget_voice_entry)

            // 1. Header: Book Name & Live Status Line
            views.setTextViewText(R.id.widget_book_name, book.name)

            val syncText = when {
                book.isLinkedToFile && book.hasUnsyncedChanges ->
                    if (isTr) "● Kaydedilmedi" else "● Unsynced"
                book.isLinkedToFile ->
                    if (isTr) "✓ Eşitli" else "✓ Synced"
                else ->
                    if (isTr) "Yerel" else "Local"
            }
            val pendingSuffix = if (pendingCount > 0) {
                if (isTr) " · $pendingCount bekliyor" else " · $pendingCount pending"
            } else ""
            views.setTextViewText(
                R.id.widget_status_line,
                "${book.ledgerCurrency} · $syncText$pendingSuffix"
            )

            // 2. Book Switcher Pill (only shown when 2+ books exist)
            if (totalBooks >= 2) {
                views.setViewVisibility(R.id.widget_switch_book_button, View.VISIBLE)
                views.setTextViewText(R.id.widget_book_index, "${bookIndex + 1}/$totalBooks")
                val cycleIntent = Intent(context, GnuCashVoiceWidgetProvider::class.java).apply {
                    action = ACTION_CYCLE_BOOK
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                }
                val cyclePi = PendingIntent.getBroadcast(
                    context,
                    widgetId * 10 + 1,
                    cycleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_switch_book_button, cyclePi)
            } else {
                views.setViewVisibility(R.id.widget_switch_book_button, View.GONE)
            }

            // 3. Action Labels
            views.setTextViewText(
                R.id.widget_new_txn_label,
                if (isTr) "Yeni İşlem" else "New Txn"
            )
            views.setTextViewText(
                R.id.widget_smart_entry_label,
                when {
                    pendingCount > 0 && isTr -> "Hızlı ($pendingCount)"
                    pendingCount > 0 -> "Smart ($pendingCount)"
                    isTr -> "Hızlı Giriş"
                    else -> "Smart Entry"
                }
            )

            // 4. PendingIntents bound to THIS widget's selected bookId
            fun activityPi(reqOffset: Int, widgetAction: String): PendingIntent {
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_WIDGET_ACTION, widgetAction)
                    putExtra(EXTRA_WIDGET_BOOK_ID, book.id)
                }
                return PendingIntent.getActivity(
                    context,
                    widgetId * 10 + reqOffset,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }

            views.setOnClickPendingIntent(R.id.widget_book_header, activityPi(2, ACTION_OPEN_BOOK))
            views.setOnClickPendingIntent(R.id.widget_root, activityPi(2, ACTION_OPEN_BOOK))
            views.setOnClickPendingIntent(R.id.widget_new_txn_button, activityPi(3, ACTION_NEW_TXN))
            views.setOnClickPendingIntent(R.id.widget_smart_entry_button, activityPi(4, ACTION_SMART_INPUT))
            views.setOnClickPendingIntent(R.id.widget_reports_button, activityPi(5, ACTION_OPEN_REPORTS))

            return views
        }
    }
}
