package com.example.mcp

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.data.local.AppDatabase
import com.example.data.local.BookManager
import com.example.data.git.LedgerGitStore
import com.example.data.repository.AccountDeleteResult
import com.example.data.repository.GnuCashRepository
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.ScheduledTransaction
import com.example.model.TransactionWithSplits
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking

/**
 * Process-wide singleton hosting the Embedded MCP Server so it survives Activity / ViewModel
 * teardown while [McpForegroundService] keeps the process alive in the background.
 *
 * When [com.example.ui.viewmodel.GnuCashViewModel] is active it attaches its in-memory reactive
 * [McpLedgerBridge] for instant reads and UI sync. If Android destroys the Activity or restarts
 * the service in the background, [HeadlessRoomLedgerBridge] seamlessly serves live Room data.
 */
class McpServiceController private constructor(
    private val appContext: Context
) {
    private val securityPrefs = appContext.getSharedPreferences(SECURITY_PREFS_NAME, Context.MODE_PRIVATE)
    private val appPrefs = appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)

    val store: McpStore = McpStore(securityPrefs)

    private val headlessBridge: McpLedgerBridge = HeadlessRoomLedgerBridge(appContext, appPrefs, securityPrefs)
    private val delegatingBridge = DelegatingMcpLedgerBridge(fallback = headlessBridge)

    val toolEngine: McpToolEngine = McpToolEngine(store, delegatingBridge)
    val server: EmbeddedMcpHttpServer = EmbeddedMcpHttpServer(store, toolEngine)

    val config: StateFlow<McpServerConfig> get() = store.config
    val runtimeState: StateFlow<McpServerRuntimeState> get() = server.runtimeState
    val pendingActions: StateFlow<List<McpPendingAction>> get() = store.pendingActions
    val auditLog: StateFlow<List<McpAuditEntry>> get() = store.auditLog

    fun attachBridge(bridge: McpLedgerBridge) {
        delegatingBridge.attach(bridge)
    }

    fun detachBridge(bridge: McpLedgerBridge) {
        delegatingBridge.detach(bridge)
    }

    /**
     * Starts the embedded HTTP server and elevates the app via [McpForegroundService]
     * so Android keeps the MCP endpoint awake with a persistent status notification.
     */
    fun startServer(context: Context = appContext): Result<McpServerRuntimeState> {
        val cfg = store.config.value
        val result = server.start(cfg)
        if (result.isSuccess) {
            startForegroundKeeper(context.applicationContext)
        } else {
            stopForegroundKeeper(context.applicationContext)
        }
        return result
    }

    /**
     * Stops the embedded HTTP server and tears down [McpForegroundService] + wake locks.
     */
    fun stopServer(context: Context = appContext, disableInConfig: Boolean = true) {
        if (disableInConfig && store.config.value.enabled) {
            store.updateConfig { it.copy(enabled = false) }
        }
        server.stop()
        server.updateBackgroundStatus(foregroundServiceActive = false, wakeLockHeld = false)
        stopForegroundKeeper(context.applicationContext)
    }

    /**
     * Ensures that if the user previously enabled the MCP server, both the socket and
     * the foreground keeper service are running.
     */
    fun ensureRunningIfEnabled(context: Context = appContext) {
        val cfg = store.config.value
        if (!cfg.enabled) return
        if (!server.runtimeState.value.isRunning) {
            startServer(context)
        } else if (!server.runtimeState.value.foregroundServiceActive) {
            startForegroundKeeper(context.applicationContext)
        }
    }

    fun restartIfRunning(context: Context = appContext) {
        val cfg = store.config.value
        if (cfg.enabled) {
            val result = server.start(cfg)
            if (result.isSuccess) {
                startForegroundKeeper(context.applicationContext)
            } else {
                stopForegroundKeeper(context.applicationContext)
            }
        } else {
            server.refreshLanIp()
        }
    }

    fun refreshBackgroundService(context: Context = appContext) {
        if (server.runtimeState.value.isRunning) {
            val intent = Intent(context.applicationContext, McpForegroundService::class.java).apply {
                action = McpForegroundService.ACTION_REFRESH
            }
            runCatching {
                context.applicationContext.startService(intent)
            }
        }
    }

    fun isTurkishLanguage(): Boolean {
        val code = appPrefs.getString("app_language", AppLanguage.TURKISH.code)
        return AppLanguage.fromCode(code) == AppLanguage.TURKISH
    }

    private fun startForegroundKeeper(context: Context) {
        val intent = Intent(context, McpForegroundService::class.java).apply {
            action = McpForegroundService.ACTION_START
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun stopForegroundKeeper(context: Context) {
        runCatching {
            context.stopService(Intent(context, McpForegroundService::class.java))
        }
    }

    private class DelegatingMcpLedgerBridge(
        private val fallback: McpLedgerBridge
    ) : McpLedgerBridge {
        @Volatile
        private var primary: McpLedgerBridge? = null

        fun attach(bridge: McpLedgerBridge) {
            primary = bridge
        }

        fun detach(bridge: McpLedgerBridge) {
            if (primary === bridge) {
                primary = null
            }
        }

        private fun active(): McpLedgerBridge = primary ?: fallback

        override fun getActiveBookName(): String = active().getActiveBookName()
        override fun getBaseCurrency(): String = active().getBaseCurrency()
        override fun getLedgerCurrency(): String = active().getLedgerCurrency()
        override fun isAppLocked(): Boolean = active().isAppLocked()
        override fun getAccounts(): List<Account> = active().getAccounts()
        override fun getAccountFullPathMap(): Map<String, String> = active().getAccountFullPathMap()
        override fun getTransactions(): List<TransactionWithSplits> = active().getTransactions()
        override fun getScheduledTransactions(): List<ScheduledTransaction> = active().getScheduledTransactions()
        override fun getRatesMap(): Map<String, Double> = active().getRatesMap()
        override fun getTotalAssetsCents(): Long = active().getTotalAssetsCents()
        override fun getTotalLiabilitiesCents(): Long = active().getTotalLiabilitiesCents()
        override fun getNetWorthCents(): Long = active().getNetWorthCents()

        override suspend fun createSimpleTransaction(
            title: String,
            timestampMs: Long,
            note: String,
            fromAccountId: String,
            toAccountId: String,
            amountCents: Long,
            currencyCode: String,
            transactionNumber: String
        ): String = active().createSimpleTransaction(
            title = title,
            timestampMs = timestampMs,
            note = note,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            amountCents = amountCents,
            currencyCode = currencyCode,
            transactionNumber = transactionNumber
        )

        override suspend fun updateTransaction(txn: TransactionWithSplits) = active().updateTransaction(txn)
        override suspend fun updateSplitReconciledState(splitId: String, state: String) =
            active().updateSplitReconciledState(splitId, state)
        override suspend fun deleteTransaction(transactionId: String): Boolean =
            active().deleteTransaction(transactionId)
        override suspend fun createAccount(account: Account): String = active().createAccount(account)
        override suspend fun deleteAccount(accountId: String): String = active().deleteAccount(accountId)
    }

    /**
     * Direct Room-backed fallback bridge used when the MCP Foreground Service is serving requests
     * without an active MainActivity / GnuCashViewModel instance in memory.
     */
    private class HeadlessRoomLedgerBridge(
        private val appContext: Context,
        private val appPrefs: android.content.SharedPreferences,
        private val securityPrefs: android.content.SharedPreferences
    ) : McpLedgerBridge {
        private val bookManager = BookManager(appPrefs)
        private val gitStore = LedgerGitStore(appContext.filesDir)

        private fun activeBook() = bookManager.getActiveBook()

        private fun openActiveRepo(): Pair<String, GnuCashRepository> {
            val book = activeBook()
            val db = AppDatabase.getInstance(appContext, book.dbName)
            val repo = GnuCashRepository(
                dao = db.gnuCashDao(),
                db = db,
                gitStore = gitStore,
                gitBookId = book.id
            )
            return book.id to repo
        }

        override fun getActiveBookName(): String = activeBook().name

        override fun getBaseCurrency(): String {
            val ledger = activeBook().ledgerCurrency
            return appPrefs.getString("base_currency", ledger)?.takeIf { it.isNotBlank() } ?: ledger
        }

        override fun getLedgerCurrency(): String = activeBook().ledgerCurrency

        override fun isAppLocked(): Boolean {
            // If a PIN is configured and the UI isn't open/unlocked, treat as locked for safety.
            return !securityPrefs.getString("app_pin_hash", null).isNullOrBlank()
        }

        override fun getAccounts(): List<Account> = runBlocking(Dispatchers.IO) {
            val (_, repo) = openActiveRepo()
            repo.observeAccountsBundle(flowOf(getBaseCurrency())).first().flat
        }

        override fun getAccountFullPathMap(): Map<String, String> {
            val accounts = getAccounts()
            val byId = accounts.associateBy { it.id }
            val result = HashMap<String, String>(accounts.size * 2)
            for (acc in accounts) {
                val chain = ArrayList<String>(4)
                var cur: Account? = acc
                var guard = 0
                while (cur != null && guard < 16) {
                    chain.add(cur.name)
                    cur = cur.parentId?.let { byId[it] }
                    guard++
                }
                chain.reverse()
                result[acc.id] = chain.joinToString(":")
            }
            return result
        }

        override fun getTransactions(): List<TransactionWithSplits> = runBlocking(Dispatchers.IO) {
            val (_, repo) = openActiveRepo()
            repo.transactionsFlow.first()
        }

        override fun getScheduledTransactions(): List<ScheduledTransaction> = runBlocking(Dispatchers.IO) {
            val (_, repo) = openActiveRepo()
            repo.scheduledTransactionsFlow.first()
        }

        override fun getRatesMap(): Map<String, Double> = runBlocking(Dispatchers.IO) {
            val (_, repo) = openActiveRepo()
            repo.getRatesMap()
        }

        override fun getTotalAssetsCents(): Long = runBlocking(Dispatchers.IO) {
            val (_, repo) = openActiveRepo()
            val tree = repo.observeAccountsBundle(flowOf(getBaseCurrency())).first().tree
            tree.filter { it.type == AccountType.ASSET && !it.isHidden }.sumOf { it.totalBalanceCents }
        }

        override fun getTotalLiabilitiesCents(): Long = runBlocking(Dispatchers.IO) {
            val (_, repo) = openActiveRepo()
            val tree = repo.observeAccountsBundle(flowOf(getBaseCurrency())).first().tree
            tree.filter { it.type == AccountType.LIABILITY && !it.isHidden }.sumOf { it.totalBalanceCents }
        }

        override fun getNetWorthCents(): Long = getTotalAssetsCents() - getTotalLiabilitiesCents()

        override suspend fun createSimpleTransaction(
            title: String,
            timestampMs: Long,
            note: String,
            fromAccountId: String,
            toAccountId: String,
            amountCents: Long,
            currencyCode: String,
            transactionNumber: String
        ): String {
            val (bookId, repo) = openActiveRepo()
            val id = GnuCashRepository.newGnuCashGuid()
            repo.saveSimpleTransfer(
                id = id,
                title = title,
                timestamp = timestampMs,
                note = note,
                fromAccountId = fromAccountId,
                toAccountId = toAccountId,
                amountCents = amountCents,
                currencyCode = currencyCode,
                transactionNumber = transactionNumber
            )
            bookManager.markBookDirty(bookId)
            return id
        }

        override suspend fun updateTransaction(txn: TransactionWithSplits) {
            val (bookId, repo) = openActiveRepo()
            repo.saveTransaction(txn)
            bookManager.markBookDirty(bookId)
        }

        override suspend fun updateSplitReconciledState(splitId: String, state: String) {
            val (bookId, repo) = openActiveRepo()
            repo.updateSplitReconciledState(splitId, state)
            bookManager.markBookDirty(bookId)
        }

        override suspend fun deleteTransaction(transactionId: String): Boolean {
            val (bookId, repo) = openActiveRepo()
            repo.deleteTransaction(transactionId)
            bookManager.markBookDirty(bookId)
            return true
        }

        override suspend fun createAccount(account: Account): String {
            val (bookId, repo) = openActiveRepo()
            val id = if (account.id.isBlank()) GnuCashRepository.newGnuCashGuid() else account.id
            repo.saveAccount(account.copy(id = id))
            bookManager.markBookDirty(bookId)
            return id
        }

        override suspend fun deleteAccount(accountId: String): String {
            val (bookId, repo) = openActiveRepo()
            return when (repo.deleteAccount(accountId)) {
                is AccountDeleteResult.Deleted -> {
                    bookManager.markBookDirty(bookId)
                    "deleted"
                }
                is AccountDeleteResult.BlockedHasChildren -> "blocked_has_children"
                AccountDeleteResult.NotFound -> "not_found"
            }
        }
    }

    companion object {
        private const val SECURITY_PREFS_NAME = "alvetak_security_prefs"
        private const val APP_PREFS_NAME = "gnucash_prefs"

        @Volatile
        private var instance: McpServiceController? = null

        fun getInstance(context: Context): McpServiceController {
            return instance ?: synchronized(this) {
                instance ?: McpServiceController(context.applicationContext).also {
                    instance = it
                }
            }
        }

        /**
         * Returns true when the system is already exempting this app from Doze / battery optimization.
         */
        fun isIgnoringBatteryOptimizations(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
            return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
        }
    }
}
