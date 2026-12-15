package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ui.util.AccountSearchUtils
import android.provider.OpenableColumns
import com.example.ai.AppDebugLog
import com.example.ai.SmartAutocompleteEngine
import com.example.ai.SmartAutocompleteResult
import com.example.ai.SmartLedgerParser
import com.example.ai.SmartParseResult
import com.example.data.backup.BackupSnapshot
import com.example.data.backup.BackupTrigger
import com.example.data.backup.LedgerBackupManager
import com.example.data.backup.LedgerIntegrityReport
import com.example.data.fx.ExchangeRateService
import com.example.data.git.CommitOrigin
import com.example.data.git.GitRepoStats
import com.example.data.git.LedgerCommit
import com.example.data.git.LedgerGitStore
import com.example.data.git.LedgerStateSnapshot
import com.example.data.git.LedgerThreeWayMerger
import com.example.data.git.MergeConflictStrategy
import com.example.data.git.ThreeWayConflict
import com.example.data.importexport.GnuCashImportSummary
import com.example.data.importexport.GnuCashImporter
import com.example.data.importexport.ImportMode
import com.example.data.importexport.ImportPhase
import com.example.data.importexport.InteractiveHtmlReportExporter
import com.example.data.importexport.ParsedGnuCashBook
import com.example.data.local.AppDatabase
import com.example.data.local.HistoricalRateEntity
import com.example.data.repository.ExportFormat
import com.example.data.repository.ExportPhase
import com.example.data.repository.ExportPreviewResult
import com.example.data.repository.GnuCashExportSummary
import com.example.data.repository.GnuCashRepository
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger
import com.example.ui.reports.HistoricalRateLookup
import com.example.ui.reports.ReportAnalytics
import com.example.ui.reports.ReportsDashboardState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.CurrencyInfo
import com.example.model.ExchangeRate
import com.example.model.PendingAiProposal
import com.example.model.ScheduledTransaction
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import com.example.model.TransactionWithSplits
import com.example.model.VoiceMemo
import com.example.model.VoiceMemoStatus
import com.example.ui.i18n.AppLanguage
import com.example.ui.util.CurrencyUtils
import com.example.widget.GnuCashVoiceWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

import com.example.data.local.BookManager
import com.example.data.local.CurrencyPreferencesManager
import com.example.data.local.LedgerBook
import com.example.data.local.LinkedStorageKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

enum class AppScreen {
    ACCOUNTS,
    VOICE_AI,
    LEDGER,
    SCHEDULED,
    REPORTS,
    SETTINGS,
    AI_DIAGNOSTICS,
    MCP_SERVER,
    ACCOUNT_REGISTER,
    TRANSACTION_EDITOR
}

@Immutable
data class TransactionEditorRequest(
    val contextAccountId: String? = null,
    val editingTransaction: TransactionWithSplits? = null,
    val openSplitEditorInitially: Boolean = false
)

@Immutable
data class AutoRecordedToast(
    val transactionId: String,
    val title: String,
    val amountCents: Long,
    val currencyCode: String,
    val fromAccountName: String,
    val toAccountName: String,
    val confidence: Float
)

enum class ReportPeriod {
    THIS_MONTH,
    LAST_MONTH,
    LAST_3_MONTHS,
    LAST_6_MONTHS,
    THIS_YEAR,
    LAST_12_MONTHS,
    ALL_TIME,
    CUSTOM
}

@Immutable
data class CategoryExpense(
    val accountName: String,
    val amountCents: Long,
    val percentage: Float,
    val colorHex: String
)

@Immutable
data class MonthlyBar(
    val monthName: String,
    val incomeCents: Long,
    val expenseCents: Long
)

@Immutable
sealed class LedgerImportState {
    data object Idle : LedgerImportState()
    data class Importing(
        val phase: ImportPhase = ImportPhase.READING,
        val progress: Float = 0.02f,
        val accountsCount: Int = 0,
        val transactionsCount: Int = 0,
        val splitsCount: Int = 0,
        val elapsedMs: Long = 0L
    ) : LedgerImportState()
    data class Success(val summary: GnuCashImportSummary) : LedgerImportState()
    data class Error(val message: String) : LedgerImportState()
}

@Immutable
sealed class LedgerExportState {
    data object Idle : LedgerExportState()
    data class Exporting(
        val format: ExportFormat,
        val phase: ExportPhase = ExportPhase.LOADING,
        val progress: Float = 0.05f,
        val itemsWritten: Int = 0,
        val totalItems: Int = 0,
        val elapsedMs: Long = 0L
    ) : LedgerExportState()
    data class Success(val summary: GnuCashExportSummary) : LedgerExportState()
    data class Error(val message: String, val needsSaveAs: Boolean = false) : LedgerExportState()
}

@Immutable
data class DriveSaveConflict(
    val bookId: String,
    val fileName: String,
    val expectedSha256Short: String,
    val remoteSha256Short: String,
    val remoteSizeBytes: Long,
    val localSizeBytes: Long,
    val threeWayConflicts: List<ThreeWayConflict> = emptyList()
)

@Immutable
data class ReloadGuardPrompt(
    val bookId: String,
    val fileName: String,
    val storageKind: LinkedStorageKind
)

enum class AppThemeMode(val code: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromCode(code: String?): AppThemeMode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: DARK
    }
}

@Immutable
data class QuickTxnTemplate(
    val title: String,
    val fromAccountId: String,
    val toAccountId: String,
    val currencyCode: String,
    val lastAmountCents: Long,
    val usageCount: Int
)

@Immutable
data class HomeFinancialPulse(
    val netWorthBaseCents: Long = 0L,
    val monthIncomeBaseCents: Long = 0L,
    val monthExpenseBaseCents: Long = 0L
)

/**
 * Background-computed account lookup indices shared across MainActivity and all screens
 * so navigation transitions never recompute maps/paths/depths on the Main thread.
 */
@Immutable
data class AccountLookups(
    val accountMap: Map<String, Account> = emptyMap(),
    val fullPathMap: Map<String, String> = emptyMap(),
    val parentNameMap: Map<String, String> = emptyMap(),
    val childCountMap: Map<String?, Int> = emptyMap(),
    val depthMap: Map<String, Int> = emptyMap(),
    val postableAccounts: List<Account> = emptyList(),
    val postableSortedByPath: List<Account> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class GnuCashViewModel(application: Application) : AndroidViewModel(application) {

    private val sharedPrefs = application.getSharedPreferences("gnucash_prefs", Context.MODE_PRIVATE)
    private val currencyPrefs = CurrencyPreferencesManager(sharedPrefs)
    private val bookManager = BookManager(sharedPrefs)
    private val gitStore = LedgerGitStore(application.filesDir)

    private val _customCurrencies = MutableStateFlow(currencyPrefs.loadCustomCurrencies())
    val customCurrencies: StateFlow<List<CurrencyInfo>> = _customCurrencies.asStateFlow()

    val allCurrencies: StateFlow<List<CurrencyInfo>> = _customCurrencies
        .map { SupportedCurrencies.BUILT_IN + it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SupportedCurrencies.ALL)

    private val _books = MutableStateFlow(bookManager.getBooks())
    val books: StateFlow<List<LedgerBook>> = _books.asStateFlow()

    private val _activeBook = MutableStateFlow(bookManager.getActiveBook())
    val activeBook: StateFlow<LedgerBook> = _activeBook.asStateFlow()

    // Immutable per-book default ledger currency (set once when the book is created or imported)
    val ledgerCurrency: StateFlow<String> = _activeBook
        .map { it.ledgerCurrency }
        .stateIn(viewModelScope, SharingStarted.Eagerly, _activeBook.value.ledgerCurrency)

    private fun openRepoForBook(book: LedgerBook): GnuCashRepository {
        val db = AppDatabase.getInstance(getApplication(), book.dbName)
        return GnuCashRepository(
            dao = db.gnuCashDao(),
            db = db,
            gitStore = gitStore,
            gitBookId = book.id
        )
    }

    private val _activeRepository = MutableStateFlow(openRepoForBook(_activeBook.value))
    private val repository: GnuCashRepository get() = _activeRepository.value
    private val driveSyncMutex = Mutex()

    @Volatile
    private var cachedGrounding: GnuCashRepository.LedgerGroundingBundle =
        GnuCashRepository.LedgerGroundingBundle(emptyList(), emptyMap(), emptyMap())

    @Volatile
    private var cachedUsageCounts: Map<String, Int> = emptyMap()

    private val _ledgerImportState = MutableStateFlow<LedgerImportState>(LedgerImportState.Idle)
    val ledgerImportState: StateFlow<LedgerImportState> = _ledgerImportState.asStateFlow()

    private val _ledgerExportState = MutableStateFlow<LedgerExportState>(LedgerExportState.Idle)
    val ledgerExportState: StateFlow<LedgerExportState> = _ledgerExportState.asStateFlow()

    private val _localBackups = MutableStateFlow<List<BackupSnapshot>>(emptyList())
    val localBackups: StateFlow<List<BackupSnapshot>> = _localBackups.asStateFlow()

    private val _integrityReport = MutableStateFlow<LedgerIntegrityReport?>(null)
    val integrityReport: StateFlow<LedgerIntegrityReport?> = _integrityReport.asStateFlow()

    private val _driveSaveConflict = MutableStateFlow<DriveSaveConflict?>(null)
    val driveSaveConflict: StateFlow<DriveSaveConflict?> = _driveSaveConflict.asStateFlow()

    private val _reloadGuardPrompt = MutableStateFlow<ReloadGuardPrompt?>(null)
    val reloadGuardPrompt: StateFlow<ReloadGuardPrompt?> = _reloadGuardPrompt.asStateFlow()

    private val _isAutoSyncing = MutableStateFlow(false)
    val isAutoSyncing: StateFlow<Boolean> = _isAutoSyncing.asStateFlow()

    private val _autoSyncError = MutableStateFlow<String?>(null)
    val autoSyncError: StateFlow<String?> = _autoSyncError.asStateFlow()

    private val _needsFilePermissionRelink = MutableStateFlow(false)
    val needsFilePermissionRelink: StateFlow<Boolean> = _needsFilePermissionRelink.asStateFlow()

    private val _fileSyncNotice = MutableStateFlow<String?>(null)
    val fileSyncNotice: StateFlow<String?> = _fileSyncNotice.asStateFlow()

    private var autoSyncJob: Job? = null
    private var lastForegroundCheckMs: Long = 0L
    private val activeExternalPickerCount = AtomicInteger(0)
    @Volatile
    private var externalPickerClosedAtMs: Long = 0L

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _gitCommits = MutableStateFlow<List<LedgerCommit>>(emptyList())
    val gitCommits: StateFlow<List<LedgerCommit>> = _gitCommits.asStateFlow()

    private val _gitStats = MutableStateFlow(GitRepoStats())
    val gitStats: StateFlow<GitRepoStats> = _gitStats.asStateFlow()

    // Theme, Privacy Mask & Biometric Preferences
    private val _themeMode = MutableStateFlow(
        AppThemeMode.fromCode(sharedPrefs.getString("app_theme_mode", AppThemeMode.DARK.code))
    )
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _hideBalances = MutableStateFlow(sharedPrefs.getBoolean("hide_balances", false))
    val hideBalances: StateFlow<Boolean> = _hideBalances.asStateFlow()

    private val _biometricEnabled = MutableStateFlow(sharedPrefs.getBoolean("biometric_enabled", true))
    val biometricEnabled: StateFlow<Boolean> = _biometricEnabled.asStateFlow()

    // Language (Main = Turkish / Türkiye)
    private val _language = MutableStateFlow(
        AppLanguage.fromCode(sharedPrefs.getString("app_language", AppLanguage.TURKISH.code))
    )
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    // Independent View Currency (converts & displays balances, registers, reports on read)
    private val _baseCurrency = MutableStateFlow(
        currencyPrefs.getViewCurrency(_activeBook.value.ledgerCurrency)
    )
    val baseCurrency: StateFlow<String> = _baseCurrency.asStateFlow()
    val viewCurrency: StateFlow<String> = _baseCurrency.asStateFlow()

    // Independent Input Currency (auto-converts user entered amounts into account native currency on save)
    private val _inputCurrency = MutableStateFlow(
        currencyPrefs.getInputCurrency(_activeBook.value.ledgerCurrency)
    )
    val inputCurrency: StateFlow<String> = _inputCurrency.asStateFlow()

    // Navigation (Defaults to GnuCash Accounts hierarchy screen)
    private val _currentScreen = MutableStateFlow(AppScreen.ACCOUNTS)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _accountsTabIndex = MutableStateFlow(1) // 0 = RECENT, 1 = ALL, 2 = FAVORITES
    val accountsTabIndex: StateFlow<Int> = _accountsTabIndex.asStateFlow()

    private val _selectedAccountId = MutableStateFlow<String?>(null)
    val selectedAccountId: StateFlow<String?> = _selectedAccountId.asStateFlow()

    private val _accountBackStack = MutableStateFlow<List<String>>(emptyList())

    private val _transactionEditorRequest = MutableStateFlow<TransactionEditorRequest?>(null)
    val transactionEditorRequest: StateFlow<TransactionEditorRequest?> = _transactionEditorRequest.asStateFlow()

    private var screenBeforeEditor: AppScreen = AppScreen.ACCOUNTS
    private var screenBeforeSmartInput: AppScreen = AppScreen.ACCOUNTS
    private var screenBeforeRegister: AppScreen = AppScreen.ACCOUNTS
    private var screenBeforeSecondary: AppScreen = AppScreen.ACCOUNTS

    // Passcode security (salted PBKDF2 hash persisted in backup-excluded security prefs; plaintext PIN never stored)
    private val securityPrefs = application.getSharedPreferences("alvetak_security_prefs", Context.MODE_PRIVATE)
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _hasPin = MutableStateFlow(false)
    val hasPin: StateFlow<Boolean> = _hasPin.asStateFlow()

    // Search & Filter
    private val _accountSearchQuery = MutableStateFlow("")
    val accountSearchQuery: StateFlow<String> = _accountSearchQuery.asStateFlow()

    private val _txnSearchQuery = MutableStateFlow("")
    val txnSearchQuery: StateFlow<String> = _txnSearchQuery.asStateFlow()

    private val _txnFilterAccount = MutableStateFlow<String?>(null)
    val txnFilterAccount: StateFlow<String?> = _txnFilterAccount.asStateFlow()

    // Report Filters (driven by background analytics pipeline)
    private val _reportPeriod = MutableStateFlow(ReportPeriod.THIS_MONTH)
    val reportPeriod: StateFlow<ReportPeriod> = _reportPeriod.asStateFlow()

    private val _customReportRange = MutableStateFlow(loadInitialCustomReportRange())
    val customReportRange: StateFlow<Pair<Long, Long>> = _customReportRange.asStateFlow()

    private val _reportCategoryMode = MutableStateFlow(0) // 0 = Expense, 1 = Income
    private val _reportSelectedCategoryId = MutableStateFlow<String?>(null)
    private val _reportInspectedAccountId = MutableStateFlow("")

    // Smart Parser UX Preferences
    private val _autoRecordHighConfidence = MutableStateFlow(
        sharedPrefs.getBoolean("auto_record_high_conf", false)
    )
    val autoRecordHighConfidence: StateFlow<Boolean> = _autoRecordHighConfidence.asStateFlow()

    // Incremental Export Tracking (per-book so switching books never hides unexported entries)
    private fun lastExportPrefKey(bookId: String): String = "last_export_ts_$bookId"

    private fun readLastExportTs(bookId: String): Long {
        val key = lastExportPrefKey(bookId)
        if (sharedPrefs.contains(key)) return sharedPrefs.getLong(key, 0L)
        return if (bookId == BookManager.DEFAULT_BOOK_ID) sharedPrefs.getLong("last_export_ts", 0L) else 0L
    }

    private fun writeLastExportTs(bookId: String, timestampMs: Long) {
        _lastExportTimestampMs.value = timestampMs
        sharedPrefs.edit().putLong(lastExportPrefKey(bookId), timestampMs).apply()
    }

    private val _lastExportTimestampMs = MutableStateFlow(
        readLastExportTs(_activeBook.value.id)
    )
    val lastExportTimestampMs: StateFlow<Long> = _lastExportTimestampMs.asStateFlow()

    // Live FX Sync State
    private val _lastFxSyncInfo = MutableStateFlow(sharedPrefs.getString("last_fx_sync_info", null))
    val lastFxSyncInfo: StateFlow<String?> = _lastFxSyncInfo.asStateFlow()

    private val _isFetchingLiveRates = MutableStateFlow(false)
    val isFetchingLiveRates: StateFlow<Boolean> = _isFetchingLiveRates.asStateFlow()

    private val _fxSyncError = MutableStateFlow<String?>(null)
    val fxSyncError: StateFlow<String?> = _fxSyncError.asStateFlow()

    // Instant Auto-Record Undo Banner
    private val _lastAutoRecordedBanner = MutableStateFlow<AutoRecordedToast?>(null)
    val lastAutoRecordedBanner: StateFlow<AutoRecordedToast?> = _lastAutoRecordedBanner.asStateFlow()

    val debugLogCount: StateFlow<Int> = AppDebugLog.entriesCount

    // Learned Merchant Memory & Historical FX (Reactive across Book switches)
    private val merchantRulesState = _activeRepository
        .flatMapLatest { it.merchantRulesFlow }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val merchantRulesCount: StateFlow<Int> = merchantRulesState
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val historicalRates: StateFlow<List<HistoricalRateEntity>> = _activeRepository
        .flatMapLatest { it.historicalRatesFlow }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Exchange Rates
    val exchangeRates: StateFlow<List<ExchangeRate>> = _activeRepository
        .flatMapLatest { it.exchangeRatesFlow }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ratesMap: StateFlow<Map<String, Double>> = combine(exchangeRates, allCurrencies) { list, currencies ->
        val defaults = currencies.associate { it.code to it.defaultRateToTry }.toMutableMap()
        for (rate in list) {
            if (rate.rateToTry > 0.0) {
                defaults[rate.currencyCode.uppercase(Locale.US)] = rate.rateToTry
            }
        }
        defaults["TRY"] = 1.0
        defaults.toMap()
    }.flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            SupportedCurrencies.ALL.associate { it.code to it.defaultRateToTry }
        )

    // Repository Flows (Single shared subscription for both tree & flat accounts)
    private val accountsBundle: StateFlow<GnuCashRepository.AccountsBundle> = _activeRepository
        .flatMapLatest { it.observeAccountsBundle(_baseCurrency) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GnuCashRepository.AccountsBundle())

    val accountsTree: StateFlow<List<Account>> = accountsBundle
        .map { it.tree }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val flatAccounts: StateFlow<List<Account>> = accountsBundle
        .map { it.flat }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accountLookups: StateFlow<AccountLookups> = flatAccounts
        .map { accounts ->
            if (accounts.isEmpty()) return@map AccountLookups()
            val byId = HashMap<String, Account>(accounts.size * 2)
            val childCounts = HashMap<String?, Int>(accounts.size)
            for (acc in accounts) {
                byId[acc.id] = acc
                childCounts[acc.parentId] = (childCounts[acc.parentId] ?: 0) + 1
            }
            val fullPaths = AccountSearchUtils.buildFullPathMap(accounts)
            val parentNames = AccountSearchUtils.buildParentNameMap(accounts)
            val depths = HashMap<String, Int>(accounts.size * 2)
            for (acc in accounts) {
                var d = 0
                var curr = acc.parentId
                while (curr != null && d < 12) {
                    d++
                    curr = byId[curr]?.parentId
                }
                depths[acc.id] = d
            }
            val postable = accounts.filter { !it.isPlaceholder && !it.isHidden }
                .ifEmpty { accounts.filter { !it.isPlaceholder } }
            val postableSorted = postable.sortedBy { (fullPaths[it.id] ?: it.name).lowercase(Locale.ROOT) }
            AccountLookups(
                accountMap = byId,
                fullPathMap = fullPaths,
                parentNameMap = parentNames,
                childCountMap = childCounts,
                depthMap = depths,
                postableAccounts = postable,
                postableSortedByPath = postableSorted
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccountLookups())

    // Lightweight depth state for MainActivity root navigation key so balance updates don't recompose root
    val selectedAccountDepth: StateFlow<Int> = combine(
        _selectedAccountId,
        accountLookups
    ) { selectedId, lookups ->
        if (selectedId == null) 0 else (lookups.depthMap[selectedId] ?: 0)
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val accountLastUsedMap: StateFlow<Map<String, Long>> = _activeRepository
        .flatMapLatest { it.accountLastUsedFlow }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val allTransactions: StateFlow<List<TransactionWithSplits>> = _activeRepository
        .flatMapLatest { it.transactionsFlow }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Pre-indexed lookup from accountId -> transactions touching that account so opening any
     * Account Register is O(1) instead of scanning all 4,500+ ledger transactions on Frame 0.
     */
    val transactionsByAccountId: StateFlow<Map<String, List<TransactionWithSplits>>> = allTransactions
        .map { txns ->
            if (txns.isEmpty()) return@map emptyMap()
            val byAccount = HashMap<String, ArrayList<TransactionWithSplits>>(64)
            val seenAccountIds = HashSet<String>(4)
            for (i in txns.indices) {
                val txn = txns[i]
                val splits = txn.splits
                seenAccountIds.clear()
                for (j in splits.indices) {
                    val accId = splits[j].accountId
                    if (seenAccountIds.add(accId)) {
                        byAccount.getOrPut(accId) { ArrayList() }.add(txn)
                    }
                }
            }
            byAccount
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val newTransactionsSinceLastExport: StateFlow<Int> = combine(
        allTransactions,
        _lastExportTimestampMs
    ) { txns, lastExportTs ->
        if (lastExportTs <= 0L) txns.size else txns.count { maxOf(it.timestamp, it.dateEntered) > lastExportTs }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val scheduledTransactions: StateFlow<List<ScheduledTransaction>> = _activeRepository
        .flatMapLatest { it.scheduledTransactionsFlow }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceMemos: StateFlow<List<VoiceMemo>> = _activeRepository
        .flatMapLatest { it.voiceMemosFlow }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingProposals: StateFlow<List<PendingAiProposal>> = _activeRepository
        .flatMapLatest { it.pendingProposalsFlow }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Background-Computed Rich Reports Dashboard (0 main-thread math, uses historical FX snapshots)
    private data class ReportPeriodCore(
        val txns: List<TransactionWithSplits>,
        val accounts: List<Account>,
        val accountMap: Map<String, Account>,
        val rates: Map<String, Double>,
        val fx: HistoricalRateLookup,
        val histRatesCount: Int,
        val period: ReportPeriod,
        val range: Pair<Long, Long>,
        val baseCurrency: String,
        val language: AppLanguage,
        val inspectable: List<Account>,
        val cashFlow: com.example.ui.reports.CashFlowSummary,
        val netWorthSeries: com.example.ui.reports.NetWorthSeries,
        val monthlyFlow: List<com.example.ui.reports.MonthlyFlowPoint>,
        val accountMovers: List<com.example.ui.reports.AccountMoverItem>,
        val currencyReport: com.example.ui.reports.CurrencyAllocationReport
    )

    // Lazy Reports Dashboard: runs heavy 12-month analytics ONLY when Reports screen is active,
    // and splits period-level analytics from interactive category/account taps so minor taps don't recompute charts.
    val reportsDashboardState: StateFlow<ReportsDashboardState> = _currentScreen
        .map { it == AppScreen.REPORTS }
        .distinctUntilChanged()
        .flatMapLatest { isReportsActive ->
            if (!isReportsActive) {
                flowOf(ReportsDashboardState())
            } else {
                val periodFilters = combine(
                    _reportPeriod,
                    _customReportRange,
                    _baseCurrency,
                    _language
                ) { period, customRange, baseCurr, lang ->
                    Triple(period to customRange, baseCurr, lang)
                }

                val periodCoreFlow = combine(
                    allTransactions,
                    flatAccounts,
                    ratesMap,
                    historicalRates,
                    periodFilters
                ) { txns, accounts, rates, histRates, (periodAndCustom, baseCurr, lang) ->
                    val (period, customRange) = periodAndCustom
                    val fx = HistoricalRateLookup(histRates, rates)
                    val accMap = accounts.associateBy { it.id }
                    val inspectable = accounts
                        .filter { !it.isPlaceholder && !it.isHidden }
                        .sortedWith(compareBy<Account> { it.type.ordinal }.thenByDescending { abs(it.totalBalanceBaseCents) })
                    val range = ReportAnalytics.resolvePeriodRange(
                        period = period,
                        allTransactions = txns,
                        customRange = customRange
                    )

                    val cashFlow = ReportAnalytics.computeCashFlowSummary(
                        txns, accounts, range, rates, baseCurr, histRates,
                        precomputedFx = fx, precomputedAccountMap = accMap
                    )
                    val netWorthSeries = ReportAnalytics.computeNetWorthSeries(
                        txns, accounts, period, range, rates, baseCurr, lang, histRates,
                        precomputedFx = fx, precomputedAccountMap = accMap
                    )
                    val monthlyFlow = ReportAnalytics.computeMonthlyCashFlow(
                        transactions = txns,
                        accounts = accounts,
                        period = period,
                        ratesMap = rates,
                        baseCurrency = baseCurr,
                        language = lang,
                        historicalRates = histRates,
                        customRange = if (period == ReportPeriod.CUSTOM) range else null,
                        range = range,
                        precomputedFx = fx,
                        precomputedAccountMap = accMap
                    )
                    val movers = ReportAnalytics.computeAccountMovers(
                        accounts, txns, range, rates, baseCurr, histRates,
                        precomputedFx = fx
                    )
                    val currReport = ReportAnalytics.computeCurrencyAllocation(accounts, rates, baseCurr)

                    ReportPeriodCore(
                        txns = txns,
                        accounts = accounts,
                        accountMap = accMap,
                        rates = rates,
                        fx = fx,
                        histRatesCount = histRates.size,
                        period = period,
                        range = range,
                        baseCurrency = baseCurr,
                        language = lang,
                        inspectable = inspectable,
                        cashFlow = cashFlow,
                        netWorthSeries = netWorthSeries,
                        monthlyFlow = monthlyFlow,
                        accountMovers = movers,
                        currencyReport = currReport
                    )
                }.flowOn(Dispatchers.Default)

                combine(
                    periodCoreFlow,
                    _reportCategoryMode,
                    _reportSelectedCategoryId,
                    _reportInspectedAccountId
                ) { core, categoryMode, selectedCategoryId, inspectedAccountId ->
                    val resolvedInspectedId = inspectedAccountId.takeIf { id ->
                        id.isNotBlank() && core.inspectable.any { it.id == id }
                    } ?: core.inspectable.firstOrNull { it.type == AccountType.ASSET }?.id
                        ?: core.inspectable.firstOrNull()?.id.orEmpty()

                    val inspectedAcc = core.inspectable.firstOrNull { it.id == resolvedInspectedId }
                    val targetType = if (categoryMode == 0) AccountType.EXPENSE else AccountType.INCOME

                    val categoryItems = ReportAnalytics.computeCategoryBreakdown(
                        core.txns, core.accounts, targetType, core.range, core.rates, core.baseCurrency,
                        precomputedFx = core.fx, precomputedAccountMap = core.accountMap
                    )
                    val topTxns = ReportAnalytics.computeTopTransactions(
                        transactions = core.txns,
                        accounts = core.accounts,
                        targetType = targetType,
                        range = core.range,
                        ratesMap = core.rates,
                        baseCurrency = core.baseCurrency,
                        filterCategoryAccountId = selectedCategoryId,
                        limit = 8,
                        precomputedFx = core.fx,
                        precomputedAccountMap = core.accountMap
                    )
                    val accReport = inspectedAcc?.let { acc ->
                        ReportAnalytics.computeAccountTimeSeries(
                            account = acc,
                            transactions = core.txns,
                            accounts = core.accounts,
                            period = core.period,
                            range = core.range,
                            ratesMap = core.rates,
                            baseCurrency = core.baseCurrency,
                            language = core.language,
                            precomputedFx = core.fx,
                            precomputedAccountMap = core.accountMap
                        )
                    }

                    ReportsDashboardState(
                        isReady = true,
                        period = core.period,
                        rangeStartMs = core.range.first,
                        rangeEndMs = core.range.second,
                        categoryMode = categoryMode,
                        selectedCategoryId = selectedCategoryId,
                        inspectedAccountId = resolvedInspectedId,
                        inspectableAccounts = core.inspectable,
                        cashFlow = core.cashFlow,
                        netWorthSeries = core.netWorthSeries,
                        monthlyFlow = core.monthlyFlow,
                        categoryItems = categoryItems,
                        topTransactions = topTxns,
                        accountReport = accReport,
                        accountMovers = core.accountMovers,
                        currencyReport = core.currencyReport,
                        historicalRatesCount = core.histRatesCount
                    )
                }.flowOn(Dispatchers.Default)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReportsDashboardState())

    // Frequent/recent 2-split payee templates for 1-tap quick entry & autocomplete in TransactionEditorScreen
    val quickTemplates: StateFlow<List<QuickTxnTemplate>> = combine(
        allTransactions,
        flatAccounts
    ) { txns, accounts ->
        val validIds = accounts.filter { !it.isPlaceholder && !it.isHidden }.mapTo(HashSet()) { it.id }
        data class AccBucket(
            val title: String,
            val fromId: String,
            val toId: String,
            val currency: String,
            val lastAmount: Long,
            var count: Int
        )
        val buckets = LinkedHashMap<String, AccBucket>()
        for (txn in txns.take(400)) {
            val cleanTitle = txn.title.trim()
            if (cleanTitle.isBlank() || txn.splits.size != 2) continue
            val credit = txn.splits.firstOrNull { it.type == SplitType.CREDIT } ?: continue
            val debit = txn.splits.firstOrNull { it.type == SplitType.DEBIT } ?: continue
            if (credit.accountId !in validIds || debit.accountId !in validIds) continue
            val key = cleanTitle.lowercase(Locale.ROOT)
            val existing = buckets[key]
            if (existing == null) {
                buckets[key] = AccBucket(
                    title = cleanTitle,
                    fromId = credit.accountId,
                    toId = debit.accountId,
                    currency = txn.currencyCode,
                    lastAmount = debit.amountCents,
                    count = 1
                )
            } else {
                existing.count++
            }
        }
        buckets.values
            .sortedWith(compareByDescending<AccBucket> { it.count })
            .take(12)
            .map {
                QuickTxnTemplate(
                    title = it.title,
                    fromAccountId = it.fromId,
                    toAccountId = it.toId,
                    currencyCode = it.currency,
                    lastAmountCents = it.lastAmount,
                    usageCount = it.count
                )
            }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Filtered Transactions (debounced + offloaded to Dispatchers.Default so typing never stalls UI frames)
    val filteredTransactions: StateFlow<List<TransactionWithSplits>> = combine(
        allTransactions,
        _txnSearchQuery.debounce { if (it.isBlank()) 0L else 150L },
        _txnFilterAccount
    ) { txns, query, filterAccId ->
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty() && filterAccId == null) return@combine txns
        txns.filter { txn ->
            val matchesAccount = filterAccId == null || txn.splits.any { it.accountId == filterAccId }
            if (!matchesAccount) return@filter false
            cleanQuery.isEmpty() ||
                txn.title.contains(cleanQuery, ignoreCase = true) ||
                txn.note.contains(cleanQuery, ignoreCase = true) ||
                txn.transactionNumber.contains(cleanQuery, ignoreCase = true) ||
                txn.currencyCode.contains(cleanQuery, ignoreCase = true)
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Balance Sheet in Base Currency
    val totalAssets: StateFlow<Long> = accountsTree
        .map { accounts -> accounts.filter { it.type == AccountType.ASSET }.sumOf { it.totalBalanceBaseCents } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val totalLiabilities: StateFlow<Long> = accountsTree
        .map { accounts -> accounts.filter { it.type == AccountType.LIABILITY }.sumOf { it.totalBalanceBaseCents } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val netWorth: StateFlow<Long> = combine(totalAssets, totalLiabilities) { assets, liabilities ->
        assets - liabilities
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    // Lightweight financial pulse for the Home screen header (Net Worth + Current Month Income/Expense)
    val homeFinancialPulse: StateFlow<HomeFinancialPulse> = combine(
        netWorth,
        allTransactions,
        flatAccounts,
        ratesMap,
        _baseCurrency
    ) { nw, txns, accounts, rates, baseCurr ->
        val monthRange = getPeriodTimeRange(ReportPeriod.THIS_MONTH)
        val accMap = accounts.associateBy { it.id }
        var income = 0L
        var expense = 0L
        for (txn in txns) {
            if (txn.timestamp !in monthRange.first..monthRange.second) continue
            for (split in txn.splits) {
                val acc = accMap[split.accountId] ?: continue
                when {
                    acc.type == AccountType.INCOME && split.type == SplitType.CREDIT ->
                        income += CurrencyUtils.convertMicrosToCents(split.effectiveAmountMicros, split.currencyCode, baseCurr, rates)
                    acc.type == AccountType.INCOME && split.type == SplitType.DEBIT ->
                        income -= CurrencyUtils.convertMicrosToCents(split.effectiveAmountMicros, split.currencyCode, baseCurr, rates)
                    acc.type == AccountType.EXPENSE && split.type == SplitType.DEBIT ->
                        expense += CurrencyUtils.convertMicrosToCents(split.effectiveAmountMicros, split.currencyCode, baseCurr, rates)
                    acc.type == AccountType.EXPENSE && split.type == SplitType.CREDIT ->
                        expense -= CurrencyUtils.convertMicrosToCents(split.effectiveAmountMicros, split.currencyCode, baseCurr, rates)
                }
            }
        }
        HomeFinancialPulse(
            netWorthBaseCents = nw,
            monthIncomeBaseCents = income.coerceAtLeast(0L),
            monthExpenseBaseCents = expense.coerceAtLeast(0L)
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeFinancialPulse())

    // Multi-currency Reports converted to Base Currency
    val categoryExpenses: StateFlow<List<CategoryExpense>> = combine(
        allTransactions,
        flatAccounts,
        _reportPeriod,
        ratesMap,
        _baseCurrency
    ) { txns, accounts, period, rates, baseCurr ->
        val range = getPeriodTimeRange(period)
        val filteredTxns = txns.filter { it.timestamp in range.first..range.second }
        val accountMap = accounts.associateBy { it.id }

        val expenseSums = mutableMapOf<String, Long>()
        var totalExp = 0L

        for (txn in filteredTxns) {
            for (split in txn.splits) {
                val acc = accountMap[split.accountId]
                if (acc != null && acc.type == AccountType.EXPENSE) {
                    val converted = CurrencyUtils.convertMicrosToCents(split.effectiveAmountMicros, split.currencyCode, baseCurr, rates)
                    val delta = if (split.type == SplitType.DEBIT) converted else -converted
                    expenseSums[acc.name] = expenseSums.getOrDefault(acc.name, 0L) + delta
                }
            }
        }
        val positiveEntries = expenseSums.entries.filter { it.value > 0L }.sortedByDescending { it.value }
        totalExp = positiveEntries.sumOf { it.value }

        val colors = listOf("#C62828", "#E65100", "#F57C00", "#D81B60", "#6A1B9A", "#00838F", "#2E7D32")
        positiveEntries.mapIndexed { idx, entry ->
            val pct = if (totalExp > 0L) entry.value.toFloat() / totalExp.toFloat() else 0f
            CategoryExpense(
                accountName = entry.key,
                amountCents = entry.value,
                percentage = pct,
                colorHex = colors[idx % colors.size]
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val periodIncome: StateFlow<Long> = combine(
        allTransactions,
        flatAccounts,
        _reportPeriod,
        ratesMap,
        _baseCurrency
    ) { txns, accounts, period, rates, baseCurr ->
        val range = getPeriodTimeRange(period)
        val accMap = accounts.associateBy { it.id }
        var sum = 0L
        for (txn in txns) {
            if (txn.timestamp !in range.first..range.second) continue
            for (split in txn.splits) {
                val acc = accMap[split.accountId]
                if (acc != null && acc.type == AccountType.INCOME) {
                    val converted = CurrencyUtils.convertMicrosToCents(split.effectiveAmountMicros, split.currencyCode, baseCurr, rates)
                    sum += if (split.type == SplitType.CREDIT) converted else -converted
                }
            }
        }
        sum.coerceAtLeast(0L)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val periodExpenses: StateFlow<Long> = combine(
        allTransactions,
        flatAccounts,
        _reportPeriod,
        ratesMap,
        _baseCurrency
    ) { txns, accounts, period, rates, baseCurr ->
        val range = getPeriodTimeRange(period)
        val accMap = accounts.associateBy { it.id }
        var sum = 0L
        for (txn in txns) {
            if (txn.timestamp !in range.first..range.second) continue
            for (split in txn.splits) {
                val acc = accMap[split.accountId]
                if (acc != null && acc.type == AccountType.EXPENSE) {
                    val converted = CurrencyUtils.convertMicrosToCents(split.effectiveAmountMicros, split.currencyCode, baseCurr, rates)
                    sum += if (split.type == SplitType.DEBIT) converted else -converted
                }
            }
        }
        sum.coerceAtLeast(0L)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val monthlyBars: StateFlow<List<MonthlyBar>> = combine(
        allTransactions,
        flatAccounts,
        ratesMap,
        _baseCurrency,
        _language
    ) { txns, accounts, rates, baseCurr, lang ->
        val accMap = accounts.associateBy { it.id }
        val bars = mutableListOf<MonthlyBar>()
        val monthNames = if (lang == AppLanguage.TURKISH) {
            listOf("Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara")
        } else {
            listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        }

        for (i in 3 downTo 0) {
            val c = Calendar.getInstance().apply {
                add(Calendar.MONTH, -i)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
            }
            val startMs = c.timeInMillis
            c.set(Calendar.DAY_OF_MONTH, c.getActualMaximum(Calendar.DAY_OF_MONTH))
            c.set(Calendar.HOUR_OF_DAY, 23)
            c.set(Calendar.MINUTE, 59)
            c.set(Calendar.SECOND, 59)
            val endMs = c.timeInMillis

            var inc = 0L
            var exp = 0L
            for (t in txns) {
                if (t.timestamp !in startMs..endMs) continue
                for (s in t.splits) {
                    val a = accMap[s.accountId]
                    if (a != null) {
                        val converted = CurrencyUtils.convertMicrosToCents(s.effectiveAmountMicros, s.currencyCode, baseCurr, rates)
                        if (a.type == AccountType.INCOME) {
                            inc += if (s.type == SplitType.CREDIT) converted else -converted
                        }
                        if (a.type == AccountType.EXPENSE) {
                            exp += if (s.type == SplitType.DEBIT) converted else -converted
                        }
                    }
                }
            }
            bars.add(MonthlyBar(monthNames[c.get(Calendar.MONTH)], inc.coerceAtLeast(0L), exp.coerceAtLeast(0L)))
        }
        bars
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        // Transparently migrate any legacy plaintext PIN out of standard SharedPreferences into salted PBKDF2 hash
        val legacyPlainPin = sharedPrefs.getString("app_pin", null)
        if (!legacyPlainPin.isNullOrBlank()) {
            val hashed = com.example.security.PinSecurityHelper.hashPin(legacyPlainPin)
            securityPrefs.edit().putString("app_pin_hash", hashed).apply()
            sharedPrefs.edit().remove("app_pin").apply()
        }
        val storedHash = securityPrefs.getString("app_pin_hash", null)
        val pinConfigured = !storedHash.isNullOrBlank()
        _hasPin.value = pinConfigured
        if (pinConfigured) {
            _isLocked.value = true
        }

        viewModelScope.launch {
            repository.initializeIfNeeded(_language.value, _activeBook.value.ledgerCurrency)
            val postedDue = runCatching { repository.processDueScheduledTransactions() }.getOrDefault(0)
            if (postedDue > 0) {
                markActiveBookDirty()
                _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                    "$postedDue vadesi gelen planlı işlem otomatik işlendi"
                } else {
                    "$postedDue due scheduled transaction(s) posted automatically"
                }
            }
            // Defer heavy background housekeeping slightly so initial Room queries for first frame complete without I/O contention
            delay(1200L)
            refreshParserGroundingCache()
            refreshBackupsAndIntegrity(createDailyIfDue = true)
            refreshGitHistory()
        }
    }

    fun refreshGitHistory() {
        val bookId = _activeBook.value.id
        viewModelScope.launch {
            val (commits, stats) = withContext(Dispatchers.IO) {
                gitStore.loadCommits(bookId, limit = 150) to gitStore.getStats(bookId)
            }
            _gitCommits.value = commits
            _gitStats.value = stats
        }
    }

    fun revertCommit(commitHash: String) {
        val bookId = _activeBook.value.id
        viewModelScope.launch {
            try {
                val target = withContext(Dispatchers.IO) {
                    gitStore.getCommitByHash(bookId, commitHash)
                } ?: return@launch
                val revertOps = gitStore.buildRevertOps(target)
                if (revertOps.isEmpty()) {
                    _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                        "Bu kayıt geri alınabilir bir değişiklik içermiyor"
                    } else {
                        "This commit has no revertible operations"
                    }
                    return@launch
                }
                val label = "Revert #${target.shortHash}: ${target.message}"
                repository.applyDiffOps(
                    ops = revertOps,
                    origin = CommitOrigin.REVERT,
                    message = label
                )
                markActiveBookDirty()
                refreshParserGroundingCache()
                refreshGitHistory()
                refreshBackupsAndIntegrity(createDailyIfDue = false)
                _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                    "Geri alındı (#${target.shortHash})"
                } else {
                    "Reverted #${target.shortHash}"
                }
            } catch (e: Exception) {
                AppDebugLog.e("GitRevert", "Revert failed: ${e.message}", e)
                _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                    "Geri alma başarısız: ${e.localizedMessage ?: "hata"}"
                } else {
                    "Revert failed: ${e.localizedMessage ?: "error"}"
                }
            }
        }
    }

    private val revertedCommitHashes = mutableSetOf<String>()

    /**
     * 1-Tap Git Undo for Snackbars: reverts the most recent commit that contains actual ledger ops.
     */
    fun undoLatestCommit() {
        val bookId = _activeBook.value.id
        viewModelScope.launch {
            val commits = withContext(Dispatchers.IO) {
                gitStore.loadCommits(bookId, limit = 10)
            }
            // If the very latest commit is already a REVERT, ignore duplicate/consecutive Undo taps
            if (commits.firstOrNull()?.origin == CommitOrigin.REVERT) return@launch
            val latestRevertible = commits.firstOrNull {
                it.ops.isNotEmpty() && it.origin != CommitOrigin.REVERT && it.hash !in revertedCommitHashes
            }
            if (latestRevertible != null) {
                revertedCommitHashes.add(latestRevertible.hash)
                revertCommit(latestRevertible.hash)
            }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        sharedPrefs.edit().putString("app_theme_mode", mode.code).apply()
    }

    fun toggleHideBalances() {
        val next = !_hideBalances.value
        _hideBalances.value = next
        sharedPrefs.edit().putBoolean("hide_balances", next).apply()
    }

    fun setBiometricEnabled(enabled: Boolean) {
        _biometricEnabled.value = enabled
        sharedPrefs.edit().putBoolean("biometric_enabled", enabled).apply()
    }

    fun unlockWithBiometric() {
        _isLocked.value = false
    }

    fun onExternalFilePickerOpened() {
        activeExternalPickerCount.incrementAndGet()
    }

    fun onExternalFilePickerClosed() {
        externalPickerClosedAtMs = System.currentTimeMillis()
        activeExternalPickerCount.updateAndGet { (it - 1).coerceAtLeast(0) }
    }

    /**
     * Called when the app returns to foreground (`ON_RESUME`):
     * 1. Retries any previously failed auto-sync (e.g., network/SMB came back online).
     * 2. Silently checks the mounted file's SHA-256 and automatically 3-way merges external
     *    desktop edits with ZERO clicks if conflict-free and non-destructive, or opens the conflict sheet.
     */
    fun onAppForegrounded() {
        val now = System.currentTimeMillis()
        // Never race with an active or just-completed SAF file picker (Export / Open / Relink)
        if (activeExternalPickerCount.get() > 0 || (now - externalPickerClosedAtMs) < 3_500L) return
        if (now - lastForegroundCheckMs < 4_500L) return
        lastForegroundCheckMs = now

        val book = _activeBook.value
        val uriStr = book.linkedFileUri ?: return
        if (!book.autoSyncEnabled) return
        if (_isAutoSyncing.value || _driveSaveConflict.value != null || _reloadGuardPrompt.value != null) return
        if (_ledgerImportState.value !is LedgerImportState.Idle || _ledgerExportState.value !is LedgerExportState.Idle) return

        // If a previous sync failed while offline and we have unsynced edits, retry push immediately
        if (!_autoSyncError.value.isNullOrBlank() && book.hasUnsyncedChanges) {
            saveToLinkedDriveFile(forceOverwrite = false, silent = true)
            return
        }

        val uri = Uri.parse(uriStr)
        viewModelScope.launch {
            val app = getApplication<Application>()
            var permissionDenied = false
            val remoteFingerprint = withContext(Dispatchers.IO) {
                try {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        LedgerBackupManager.computeStreamSha256(stream)
                    }
                } catch (_: SecurityException) {
                    permissionDenied = true
                    null
                } catch (_: Exception) {
                    null
                }
            }
            if (permissionDenied) {
                _needsFilePermissionRelink.value = true
                return@launch
            }
            _needsFilePermissionRelink.value = false
            if (remoteFingerprint == null) return@launch
            if (!book.linkedFileSha256.isNullOrBlank() && remoteFingerprint.first == book.linkedFileSha256) {
                // Remote unchanged; if we have pending local edits, flush them now
                if (book.hasUnsyncedChanges) {
                    saveToLinkedDriveFile(forceOverwrite = false, silent = true)
                }
                return@launch
            }

            // Stale cloud provider cache guard (e.g. Google Drive serving a previously synced older version):
            // NEVER treat a previously synced SHA-256 as a newer external edit or delete local records!
            if (remoteFingerprint.first in book.previousLinkedFileSha256s) {
                AppDebugLog.w(
                    "FileMount",
                    "Stale cloud cache detected on foreground (sha=${remoteFingerprint.first.take(8)} is in prior synced history); skipping auto-pull."
                )
                if (book.hasUnsyncedChanges) {
                    saveToLinkedDriveFile(forceOverwrite = false, silent = true)
                }
                return@launch
            }

            // Remote file changed externally! Perform silent 3-way merge pull
            _isAutoSyncing.value = true
            try {
                val parsedRemote = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        GnuCashImporter.parseStream(
                            inputStream = stream,
                            fileName = book.linkedFileName,
                            defaultCurrency = book.ledgerCurrency,
                            totalBytesHint = remoteFingerprint.second,
                            cacheDir = app.cacheDir
                        )
                    }
                } ?: return@launch

                val baseState = withContext(Dispatchers.IO) { gitStore.loadBaseState(book.id) }
                val localState = repository.captureStateSnapshot()
                val unpushed = withContext(Dispatchers.IO) { gitStore.loadUnpushedCommits(book.id) }

                if (baseState == null && book.hasUnsyncedChanges) {
                    _driveSaveConflict.value = DriveSaveConflict(
                        bookId = book.id,
                        fileName = book.linkedFileName ?: "ledger.gnucash",
                        expectedSha256Short = book.linkedFileSha256.orEmpty().take(8),
                        remoteSha256Short = remoteFingerprint.first.take(8),
                        remoteSizeBytes = remoteFingerprint.second,
                        localSizeBytes = book.linkedFileSize
                    )
                    return@launch
                }

                val mergeResult = withContext(Dispatchers.IO) {
                    if (baseState != null) {
                        LedgerThreeWayMerger.merge(
                            base = baseState,
                            local = localState,
                            remote = LedgerStateSnapshot(
                                accounts = parsedRemote.accounts,
                                transactions = parsedRemote.transactions,
                                splits = parsedRemote.splits
                            ),
                            localUnpushedCommits = unpushed,
                            conflictStrategy = MergeConflictStrategy.KEEP_LOCAL
                        )
                    } else {
                        // Clean local state with no base -> fast-forward directly to remote
                        val deletedEstimate = (localState.transactions.size - parsedRemote.transactions.size).coerceAtLeast(0)
                        com.example.data.git.ThreeWayMergeResult(
                            mergedAccounts = parsedRemote.accounts,
                            mergedTransactions = parsedRemote.transactions,
                            mergedSplits = parsedRemote.splits,
                            remoteAddedCount = (parsedRemote.transactions.size - localState.transactions.size).coerceAtLeast(0),
                            remoteUpdatedCount = 0,
                            remoteDeletedCount = deletedEstimate,
                            localKeptCount = 0,
                            localDeletesPreservedCount = 0,
                            conflicts = emptyList()
                        )
                    }
                }

                // NEVER silently delete local transactions during background auto-pull (protects against stale Drive reads)
                if (mergeResult.hasConflicts || mergeResult.remoteDeletedCount > 0) {
                    AppDebugLog.w(
                        "FileMount",
                        "Auto-pull paused for confirmation (conflicts=${mergeResult.conflicts.size}, remoteDeleted=${mergeResult.remoteDeletedCount})."
                    )
                    _driveSaveConflict.value = DriveSaveConflict(
                        bookId = book.id,
                        fileName = book.linkedFileName ?: "ledger.gnucash",
                        expectedSha256Short = book.linkedFileSha256.orEmpty().take(8),
                        remoteSha256Short = remoteFingerprint.first.take(8),
                        remoteSizeBytes = remoteFingerprint.second,
                        localSizeBytes = book.linkedFileSize,
                        threeWayConflicts = mergeResult.conflicts
                    )
                    return@launch
                }

                // Conflict-free, non-destructive auto-pull! Save a silent safety snapshot first, then apply merged ledger
                withContext(Dispatchers.IO) {
                    runCatching {
                        LedgerBackupManager.createSnapshot(
                            repository = repository,
                            filesDir = app.filesDir,
                            cacheDir = app.cacheDir,
                            bookId = book.id,
                            trigger = BackupTrigger.PRE_IMPORT
                        )
                    }
                }
                val mergedBook = ParsedGnuCashBook(
                    formatLabel = "Auto-Pull 3-Way",
                    accounts = mergeResult.mergedAccounts,
                    transactions = mergeResult.mergedTransactions,
                    splits = mergeResult.mergedSplits,
                    detectedCurrencies = parsedRemote.detectedCurrencies + mergeResult.mergedAccounts.map { it.currency },
                    historicalRates = parsedRemote.historicalRates,
                    wasGzip = parsedRemote.wasGzip
                )
                repository.importParsedBook(
                    book = mergedBook,
                    mode = ImportMode.REPLACE_LEDGER,
                    startedAtMs = System.currentTimeMillis()
                )
                val syncedAt = System.currentTimeMillis()
                val updated = bookManager.updateBookLink(
                    bookId = book.id,
                    uriString = uriStr,
                    fileName = book.linkedFileName,
                    isGzip = book.linkedFileIsGzip,
                    syncedAt = syncedAt,
                    sha256 = remoteFingerprint.first,
                    fileSize = remoteFingerprint.second
                )
                _books.value = updated
                _activeBook.value = updated.firstOrNull { it.id == book.id } ?: book
                withContext(Dispatchers.IO) {
                    val snap = repository.captureStateSnapshot()
                    gitStore.recordSyncBase(
                        bookId = book.id,
                        state = snap,
                        fileSha256 = remoteFingerprint.first,
                        commitMessage = "Auto-pull (+${mergeResult.remoteAddedCount} new, ~${mergeResult.remoteUpdatedCount} upd)",
                        commitOrigin = CommitOrigin.SYNC_MERGE
                    )
                }
                refreshParserGroundingCache()
                refreshGitHistory()
                refreshBackupsAndIntegrity(createDailyIfDue = false)

                if (book.hasUnsyncedChanges) {
                    // We merged local + remote; push converged ledger back to file silently
                    _isAutoSyncing.value = false
                    saveToLinkedDriveFile(forceOverwrite = false, silent = true)
                } else {
                    _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                        "Bağlı dosyadaki değişiklikler otomatik alındı"
                    } else {
                        "External file changes synced automatically"
                    }
                }
            } catch (e: Exception) {
                AppDebugLog.w("FileMount", "Foreground auto-pull skipped: ${e.message}")
            } finally {
                _isAutoSyncing.value = false
            }
        }
    }

    /**
     * Called when app moves to background (`ON_STOP`): immediately flushes any pending
     * debounced auto-sync so edits are never stranded if the OS kills the process.
     */
    fun onAppBackgrounded() {
        // Do not launch a competing Drive write while the user is in the system SAF Export/Import picker
        if (activeExternalPickerCount.get() > 0) return
        val book = _activeBook.value
        if (
            book.isLinkedToFile &&
            book.autoSyncEnabled &&
            book.hasUnsyncedChanges &&
            !_isAutoSyncing.value &&
            _driveSaveConflict.value == null
        ) {
            autoSyncJob?.cancel()
            saveToLinkedDriveFile(forceOverwrite = false, silent = true)
        }
    }

    /**
     * Re-grants persistable SAF access to a mounted file when Android revokes permission
     * (e.g. after reboot or provider update) WITHOUT wiping any local Room data.
     */
    fun relinkMountedFileWithoutDataLoss(uri: Uri) {
        val app = getApplication<Application>()
        val book = _activeBook.value
        takePersistableFilePermission(uri)
        val displayName = getDisplayNameForUri(uri)
        val probedGzip = runCatching {
            app.contentResolver.openInputStream(uri)?.use { stream ->
                val magic = ByteArray(2)
                val n = stream.read(magic)
                n == 2 && magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte()
            }
        }.getOrNull()
        val isGzip = probedGzip ?: displayName.lowercase(Locale.US).let { it.endsWith(".gnucash") || it.endsWith(".gnca") || it.endsWith(".gz") }
        val updated = bookManager.updateBookLink(
            bookId = book.id,
            uriString = uri.toString(),
            fileName = displayName,
            isGzip = isGzip,
            syncedAt = book.lastSyncedAt,
            sha256 = book.linkedFileSha256,
            fileSize = book.linkedFileSize
        )
        _books.value = updated
        _activeBook.value = updated.firstOrNull { it.id == book.id } ?: book
        _needsFilePermissionRelink.value = false
        _autoSyncError.value = null
        _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
            "Dosya izni yenilendi: $displayName"
        } else {
            "File access restored: $displayName"
        }
        if (_activeBook.value.hasUnsyncedChanges) {
            saveToLinkedDriveFile(forceOverwrite = false, silent = true)
        } else {
            lastForegroundCheckMs = 0L
            onAppForegrounded()
        }
    }

    private suspend fun refreshParserGroundingCache() {
        runCatching {
            cachedUsageCounts = repository.getAccountUsageCounts()
            cachedGrounding = repository.getLedgerGroundingBundle(exampleLimit = 600)
        }
    }

    fun refreshBackupsAndIntegrity(createDailyIfDue: Boolean = false) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val bookId = _activeBook.value.id
            val repo = repository
            val (report, snaps) = withContext(Dispatchers.IO) {
                val integrity = runCatching { repo.computeIntegrityReport() }.getOrNull()
                if (createDailyIfDue && (integrity?.accountCount ?: 0) > 0 &&
                    LedgerBackupManager.shouldCreateDailySnapshot(app.filesDir, bookId)
                ) {
                    runCatching {
                        LedgerBackupManager.createSnapshot(
                            repository = repo,
                            filesDir = app.filesDir,
                            cacheDir = app.cacheDir,
                            bookId = bookId,
                            trigger = BackupTrigger.DAILY_AUTO
                        )
                    }.onSuccess { snap ->
                        if (snap != null) {
                            AppDebugLog.i("Backup", "Created daily automatic snapshot: ${snap.fileName}")
                        }
                    }
                }
                val list = LedgerBackupManager.listSnapshots(app.filesDir, bookId)
                integrity to list
            }
            if (report != null) _integrityReport.value = report
            _localBackups.value = snaps
        }
    }

    fun createManualBackup() {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            try {
                val app = getApplication<Application>()
                val bookId = _activeBook.value.id
                val snap = withContext(Dispatchers.IO) {
                    LedgerBackupManager.createSnapshot(
                        repository = repository,
                        filesDir = app.filesDir,
                        cacheDir = app.cacheDir,
                        bookId = bookId,
                        trigger = BackupTrigger.MANUAL
                    )
                }
                if (snap != null) {
                    AppDebugLog.i("Backup", "Created manual snapshot: ${snap.fileName} (${snap.sizeBytes} bytes)")
                }
                refreshBackupsAndIntegrity(createDailyIfDue = false)
            } catch (e: Exception) {
                AppDebugLog.e("Backup", "Manual snapshot failed: ${e.message}", e)
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    fun restoreFromBackup(snapshot: BackupSnapshot) {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            _ledgerImportState.value = LedgerImportState.Importing(
                phase = ImportPhase.READING,
                progress = 0.05f,
                elapsedMs = 0L
            )
            try {
                val app = getApplication<Application>()
                val active = _activeBook.value
                // Save a safety snapshot of current state before restoring
                withContext(Dispatchers.IO) {
                    runCatching {
                        LedgerBackupManager.createSnapshot(
                            repository = repository,
                            filesDir = app.filesDir,
                            cacheDir = app.cacheDir,
                            bookId = active.id,
                            trigger = BackupTrigger.PRE_IMPORT
                        )
                    }
                }
                val parsedBook = withContext(Dispatchers.IO) {
                    FileInputStream(snapshot.file).use { stream ->
                        GnuCashImporter.parseStream(
                            inputStream = stream,
                            fileName = snapshot.fileName,
                            defaultCurrency = active.ledgerCurrency,
                            totalBytesHint = snapshot.sizeBytes,
                            cacheDir = app.cacheDir,
                            onProgress = { update ->
                                _ledgerImportState.value = LedgerImportState.Importing(
                                    phase = update.phase,
                                    progress = update.progress,
                                    accountsCount = update.accountsCount,
                                    transactionsCount = update.transactionsCount,
                                    splitsCount = update.splitsCount,
                                    elapsedMs = System.currentTimeMillis() - startedAt
                                )
                            }
                        )
                    }
                }
                val summary = repository.importParsedBook(
                    book = parsedBook,
                    mode = ImportMode.REPLACE_LEDGER,
                    startedAtMs = startedAt,
                    onProgress = { update ->
                        _ledgerImportState.value = LedgerImportState.Importing(
                            phase = update.phase,
                            progress = update.progress,
                            accountsCount = update.accountsCount,
                            transactionsCount = update.transactionsCount,
                            splitsCount = update.splitsCount,
                            elapsedMs = System.currentTimeMillis() - startedAt
                        )
                    }
                )
                markActiveBookDirty()
                refreshParserGroundingCache()
                refreshBackupsAndIntegrity(createDailyIfDue = false)
                _currentScreen.value = AppScreen.ACCOUNTS
                _ledgerImportState.value = LedgerImportState.Success(summary)
                AppDebugLog.i("Backup", "Restored snapshot ${snapshot.fileName} (${summary.accountsImported} acc, ${summary.transactionsImported} txn)")
            } catch (e: Exception) {
                AppDebugLog.e("Backup", "Restore from snapshot failed: ${e.message}", e)
                _ledgerImportState.value = LedgerImportState.Error(
                    e.localizedMessage ?: "Failed to restore local backup."
                )
            }
        }
    }

    fun deleteLocalBackup(snapshot: BackupSnapshot) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val bookId = _activeBook.value.id
            val updated = withContext(Dispatchers.IO) {
                LedgerBackupManager.deleteSnapshot(snapshot)
                LedgerBackupManager.listSnapshots(app.filesDir, bookId)
            }
            _localBackups.value = updated
        }
    }

    fun dismissDriveSaveConflict() {
        _driveSaveConflict.value = null
    }

    fun dismissReloadGuard() {
        _reloadGuardPrompt.value = null
    }

    fun clearFileSyncNotice() {
        _fileSyncNotice.value = null
    }

    // --- Multi-Book Management ---
    fun switchBook(bookId: String) {
        val target = _books.value.firstOrNull { it.id == bookId } ?: return
        if (target.id == _activeBook.value.id) return
        autoSyncJob?.cancel()
        bookManager.setActiveBookId(target.id)
        _activeBook.value = target
        _activeRepository.value = openRepoForBook(target)
        _lastExportTimestampMs.value = readLastExportTs(target.id)
        _selectedAccountId.value = null
        _accountBackStack.value = emptyList()
        _driveSaveConflict.value = null
        _reloadGuardPrompt.value = null
        _autoSyncError.value = null
        _currentScreen.value = AppScreen.ACCOUNTS
        GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        viewModelScope.launch {
            repository.initializeIfNeeded(_language.value, target.ledgerCurrency)
            val postedDue = runCatching { repository.processDueScheduledTransactions() }.getOrDefault(0)
            if (postedDue > 0) {
                markActiveBookDirty()
                _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                    "$postedDue vadesi gelen planlı işlem otomatik işlendi"
                } else {
                    "$postedDue due scheduled transaction(s) posted automatically"
                }
            }
            // Defer heavy background housekeeping slightly so initial Room queries for first frame complete without I/O contention
            delay(1200L)
            refreshParserGroundingCache()
            refreshBackupsAndIntegrity(createDailyIfDue = true)
            refreshGitHistory()
        }
    }

    fun createNewBook(name: String, ledgerCurrency: String = _activeBook.value.ledgerCurrency) {
        val created = bookManager.createBook(
            name = name,
            ledgerCurrency = SupportedCurrencies.normalizeCode(ledgerCurrency)
        )
        _books.value = bookManager.getBooks()
        switchBook(created.id)
    }

    fun renameBook(bookId: String, newName: String) {
        val updated = bookManager.renameBook(bookId, newName)
        _books.value = updated
        if (_activeBook.value.id == bookId) {
            _activeBook.value = updated.firstOrNull { it.id == bookId } ?: _activeBook.value
        }
        GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
    }

    fun deleteBook(bookId: String) {
        val allBooks = _books.value
        if (allBooks.size <= 1) return
        val toRemove = allBooks.firstOrNull { it.id == bookId } ?: return
        viewModelScope.launch {
            val app = getApplication<Application>()
            // Preserve a verified local .gnucash safety snapshot before removing the book DB
            withContext(Dispatchers.IO) {
                runCatching {
                    val bookRepo = if (_activeBook.value.id == toRemove.id) repository else openRepoForBook(toRemove)
                    LedgerBackupManager.createSnapshot(
                        repository = bookRepo,
                        filesDir = app.filesDir,
                        cacheDir = app.cacheDir,
                        bookId = toRemove.id,
                        trigger = BackupTrigger.PRE_DELETE_BOOK
                    )
                }
            }
            val (remaining, removed) = bookManager.deleteBook(bookId)
            if (removed == null) return@launch
            _books.value = remaining
            AppDatabase.closeAndRemove(app, removed.dbName)
            GnuCashVoiceWidgetProvider.requestUpdate(app)
            if (_activeBook.value.id == removed.id) {
                autoSyncJob?.cancel()
                val next = remaining.first()
                _activeBook.value = next
                _activeRepository.value = openRepoForBook(next)
                _lastExportTimestampMs.value = readLastExportTs(next.id)
                _selectedAccountId.value = null
                _accountBackStack.value = emptyList()
                _driveSaveConflict.value = null
                _reloadGuardPrompt.value = null
                _autoSyncError.value = null
                repository.initializeIfNeeded(_language.value, next.ledgerCurrency)
                refreshParserGroundingCache()
                refreshBackupsAndIntegrity(createDailyIfDue = true)
            }
        }
    }

    // --- Navigation & Preferences ---
    fun navigateTo(screen: AppScreen) {
        val cur = _currentScreen.value
        if (screen == AppScreen.VOICE_AI) {
            if (cur != AppScreen.VOICE_AI && cur != AppScreen.TRANSACTION_EDITOR) {
                screenBeforeSmartInput = cur
            }
            _currentScreen.value = AppScreen.VOICE_AI
            return
        }
        if (screen == AppScreen.SETTINGS || screen == AppScreen.SCHEDULED ||
            screen == AppScreen.AI_DIAGNOSTICS || screen == AppScreen.MCP_SERVER
        ) {
            if (cur == AppScreen.ACCOUNTS || cur == AppScreen.LEDGER ||
                cur == AppScreen.REPORTS || cur == AppScreen.ACCOUNT_REGISTER
            ) {
                screenBeforeSecondary = cur
            }
        }
        if (screen != AppScreen.ACCOUNT_REGISTER) {
            _accountBackStack.value = emptyList()
        }
        _currentScreen.value = screen
    }

    fun navigateBackFromSecondary() {
        val target = screenBeforeSecondary
        if (target == AppScreen.ACCOUNT_REGISTER && _selectedAccountId.value == null) {
            _currentScreen.value = AppScreen.ACCOUNTS
        } else {
            _currentScreen.value = target
        }
    }

    fun closeSmartInput() {
        val target = screenBeforeSmartInput
        if (target == AppScreen.ACCOUNT_REGISTER && _selectedAccountId.value == null) {
            _currentScreen.value = AppScreen.ACCOUNTS
        } else {
            _currentScreen.value = target
        }
    }

    fun setAccountsTabIndex(index: Int) {
        _accountsTabIndex.value = index.coerceIn(0, 2)
    }

    fun openAccountsTab(tabIndex: Int) {
        _accountsTabIndex.value = tabIndex.coerceIn(0, 2)
        _selectedAccountId.value = null
        _accountBackStack.value = emptyList()
        _currentScreen.value = AppScreen.ACCOUNTS
    }

    fun openAccountRegister(accountId: String) {
        val curScreen = _currentScreen.value
        val current = _selectedAccountId.value
        if (curScreen != AppScreen.ACCOUNT_REGISTER) {
            if (curScreen == AppScreen.ACCOUNTS || curScreen == AppScreen.LEDGER || curScreen == AppScreen.REPORTS) {
                screenBeforeRegister = curScreen
            }
            _accountBackStack.value = emptyList()
        } else if (current != null && current != accountId) {
            val stack = _accountBackStack.value
            val existingIdx = stack.indexOf(accountId)
            _accountBackStack.value = if (existingIdx >= 0) {
                stack.subList(0, existingIdx)
            } else {
                stack + current
            }
        }
        _selectedAccountId.value = accountId
        _currentScreen.value = AppScreen.ACCOUNT_REGISTER
    }

    fun navigateUpFromAccountRegister() {
        val stack = _accountBackStack.value
        if (stack.isNotEmpty()) {
            val previous = stack.last()
            _accountBackStack.value = stack.dropLast(1)
            _selectedAccountId.value = previous
        } else {
            _selectedAccountId.value = null
            _currentScreen.value = screenBeforeRegister
        }
    }

    fun openTransactionEditor(
        contextAccountId: String? = null,
        editingTransaction: TransactionWithSplits? = null,
        openSplitEditorInitially: Boolean = false
    ) {
        if (_currentScreen.value != AppScreen.TRANSACTION_EDITOR) {
            screenBeforeEditor = _currentScreen.value
        }
        _transactionEditorRequest.value = TransactionEditorRequest(
            contextAccountId = contextAccountId,
            editingTransaction = editingTransaction,
            openSplitEditorInitially = openSplitEditorInitially
        )
        _currentScreen.value = AppScreen.TRANSACTION_EDITOR
    }

    fun closeTransactionEditor() {
        _transactionEditorRequest.value = null
        _currentScreen.value = screenBeforeEditor
    }

    fun toggleAccountFavorite(accountId: String, isFavorite: Boolean) {
        viewModelScope.launch {
            repository.setAccountFavorite(accountId, isFavorite)
            markActiveBookDirty()
        }
    }

    private val activeBookMutationVersion = java.util.concurrent.atomic.AtomicLong(0L)

    private fun markActiveBookDirty() {
        activeBookMutationVersion.incrementAndGet()
        refreshGitHistory()
        val current = _activeBook.value
        if (!current.isLinkedToFile) return
        if (!current.hasUnsyncedChanges) {
            val updated = bookManager.markBookDirty(current.id)
            _books.value = updated
            _activeBook.value = updated.firstOrNull { it.id == current.id } ?: current
            GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        }
        if (_activeBook.value.autoSyncEnabled) {
            scheduleAutoSync()
        }
    }

    private fun scheduleAutoSync() {
        val bookId = _activeBook.value.id
        autoSyncJob?.cancel()
        autoSyncJob = viewModelScope.launch {
            delay(1800L)
            val latest = _activeBook.value
            if (
                latest.id == bookId &&
                latest.isLinkedToFile &&
                latest.autoSyncEnabled &&
                latest.hasUnsyncedChanges &&
                _driveSaveConflict.value == null &&
                _reloadGuardPrompt.value == null &&
                _ledgerExportState.value is LedgerExportState.Idle &&
                _ledgerImportState.value is LedgerImportState.Idle
            ) {
                saveToLinkedDriveFile(forceOverwrite = false, silent = true)
            }
        }
    }

    fun setActiveBookAutoSync(enabled: Boolean) {
        val current = _activeBook.value
        val updated = bookManager.setBookAutoSync(current.id, enabled)
        _books.value = updated
        val refreshed = updated.firstOrNull { it.id == current.id } ?: current
        _activeBook.value = refreshed
        _autoSyncError.value = null
        if (!enabled) {
            autoSyncJob?.cancel()
        } else if (refreshed.isLinkedToFile && refreshed.hasUnsyncedChanges) {
            scheduleAutoSync()
        }
    }

    private fun takePersistableFilePermission(uri: Uri): Boolean {
        val resolver = getApplication<Application>().contentResolver
        val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val rwOk = runCatching {
            resolver.takePersistableUriPermission(uri, rwFlags)
        }.isSuccess
        if (!rwOk) {
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        return rwOk
    }

    fun getDisplayNameForUri(uri: Uri): String {
        val (name, _) = queryFileMetadata(getApplication(), uri)
        return name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "ledger.gnucash"
    }

    private fun deriveBookTitleFromFileName(fileName: String?): String {
        val raw = (fileName ?: "").trim()
        if (raw.isEmpty()) return "GnuCash Book"
        val stripped = raw
            .replace(
                Regex("""(\.gnucash\.gz|\.gnca\.gz|\.xml\.gz|\.gnucash|\.gnca|\.xml|\.qif|\.csv|\.gz)$""", RegexOption.IGNORE_CASE),
                ""
            )
            .trim()
        return stripped.ifBlank { raw }
    }

    fun setLanguage(lang: AppLanguage) {
        _language.value = lang
        sharedPrefs.edit().putString("app_language", lang.code).apply()
        GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        mcpController.refreshBackgroundService(getApplication())
    }

    fun setViewCurrency(code: String) {
        val clean = currencyPrefs.setViewCurrency(code)
        _baseCurrency.value = clean
    }

    fun setBaseCurrency(code: String) {
        setViewCurrency(code)
    }

    fun setInputCurrency(code: String) {
        val clean = currencyPrefs.setInputCurrency(code)
        _inputCurrency.value = clean
    }

    fun createCustomCurrency(
        code: String,
        symbol: String,
        name: String,
        rateToLedgerCurrency: Double
    ): Result<CurrencyInfo> {
        return runCatching {
            val rateToTry = CurrencyUtils.convertRelativeRateToTry(
                rateInAnchor = rateToLedgerCurrency,
                anchorCurrency = ledgerCurrency.value,
                ratesToTry = ratesMap.value
            )
            val (created, updatedList) = currencyPrefs.addOrUpdateCustomCurrency(
                code = code,
                symbol = symbol,
                name = name,
                rateToTry = rateToTry
            )
            _customCurrencies.value = updatedList
            viewModelScope.launch {
                repository.updateExchangeRates(mapOf(created.code to rateToTry), source = "MANUAL")
            }
            created
        }
    }

    fun deleteCustomCurrency(code: String) {
        val clean = SupportedCurrencies.sanitizeCode(code)
        val updated = currencyPrefs.deleteCustomCurrency(clean)
        _customCurrencies.value = updated
        val fallback = ledgerCurrency.value
        if (_baseCurrency.value.equals(clean, ignoreCase = true)) {
            setViewCurrency(fallback)
        }
        if (_inputCurrency.value.equals(clean, ignoreCase = true)) {
            setInputCurrency(fallback)
        }
    }

    fun updateExchangeRates(rates: Map<String, Double>) {
        viewModelScope.launch {
            repository.updateExchangeRates(rates, source = "MANUAL")
        }
    }

    /**
     * Saves user-entered manual exchange rates expressed relative to the active book's
     * locked [ledgerCurrency] ("1 <CODE> = value <ledgerCurrency>"), converting them cleanly
     * into the internal TRY-anchored rate table so all FX math & GnuCash pricedb exports stay consistent.
     */
    fun updateManualRatesRelativeToLedger(ratesToLedger: Map<String, Double>) {
        val ledgerCurr = ledgerCurrency.value.uppercase()
        val currentRates = ratesMap.value
        val convertedToTry = mutableMapOf<String, Double>()

        if (ledgerCurr == "TRY") {
            convertedToTry["TRY"] = 1.0
            for ((code, rate) in ratesToLedger) {
                val upper = code.uppercase()
                if (upper != "TRY" && rate.isFinite() && rate > 0.0) {
                    convertedToTry[upper] = rate
                }
            }
        } else {
            val editedTryInLedger = ratesToLedger["TRY"]?.takeIf { it.isFinite() && it > 0.0 }
            val ledgerRateToTry = if (editedTryInLedger != null) {
                1.0 / editedTryInLedger
            } else {
                currentRates[ledgerCurr]?.takeIf { it > 0.0 }
                    ?: SupportedCurrencies.byCode(ledgerCurr).defaultRateToTry
            }
            convertedToTry["TRY"] = 1.0
            convertedToTry[ledgerCurr] = ledgerRateToTry
            for ((code, rateInLedger) in ratesToLedger) {
                val upper = code.uppercase()
                if (upper != "TRY" && upper != ledgerCurr && rateInLedger.isFinite() && rateInLedger > 0.0) {
                    convertedToTry[upper] = rateInLedger * ledgerRateToTry
                }
            }
        }

        // Keep custom currency fallback defaults in sync too
        val updatedCustoms = _customCurrencies.value.map { custom ->
            val newRate = convertedToTry[custom.code]
            if (newRate != null && newRate > 0.0) custom.copy(defaultRateToTry = newRate) else custom
        }
        if (updatedCustoms != _customCurrencies.value) {
            _customCurrencies.value = currencyPrefs.saveCustomCurrencies(updatedCustoms)
        }

        viewModelScope.launch {
            repository.updateExchangeRates(convertedToTry, source = "MANUAL")
        }
    }

    fun fetchLiveExchangeRates() {
        if (_isFetchingLiveRates.value) return
        viewModelScope.launch {
            _isFetchingLiveRates.value = true
            _fxSyncError.value = null
            try {
                val existing = repository.getRatesMap()
                val fetched = ExchangeRateService.fetchLiveRatesToTry(existingRates = existing)
                repository.updateExchangeRates(
                    rates = fetched.ratesToTry,
                    source = fetched.sourceLabel,
                    dateKey = fetched.dateKey
                )
                val info = "${fetched.sourceLabel} · ${fetched.dateKey}"
                _lastFxSyncInfo.value = info
                sharedPrefs.edit().putString("last_fx_sync_info", info).apply()
                AppDebugLog.i("FX", "Live rates updated from ${fetched.sourceLabel} (${fetched.dateKey}): ${fetched.ratesToTry.keys.joinToString()}")
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to fetch live rates"
                _fxSyncError.value = msg
                AppDebugLog.e("FX", "Live rate fetch failed: $msg", e)
            } finally {
                _isFetchingLiveRates.value = false
            }
        }
    }

    fun setAutoRecordHighConfidence(enabled: Boolean) {
        _autoRecordHighConfidence.value = enabled
        sharedPrefs.edit().putBoolean("auto_record_high_conf", enabled).apply()
    }

    fun clearMerchantMemory() {
        viewModelScope.launch {
            repository.clearMerchantRules()
        }
    }

    fun dismissAutoRecordedBanner() {
        _lastAutoRecordedBanner.value = null
    }

    fun undoLastAutoRecorded() {
        val toast = _lastAutoRecordedBanner.value ?: return
        _lastAutoRecordedBanner.value = null
        viewModelScope.launch {
            repository.deleteTransaction(toast.transactionId)
            markActiveBookDirty()
        }
    }

    fun setAccountSearchQuery(query: String) {
        _accountSearchQuery.value = query
    }

    fun setTxnSearchQuery(query: String) {
        _txnSearchQuery.value = query
    }

    fun setTxnFilterAccount(accountId: String?) {
        _txnFilterAccount.value = accountId
    }

    fun setReportPeriod(period: ReportPeriod) {
        _reportPeriod.value = period
        _reportSelectedCategoryId.value = null
    }

    fun setCustomReportRange(startMs: Long, endMs: Long) {
        val normalized = normalizeCustomRange(startMs, endMs)
        _customReportRange.value = normalized
        sharedPrefs.edit()
            .putLong("custom_report_start_ms", normalized.first)
            .putLong("custom_report_end_ms", normalized.second)
            .apply()
        _reportPeriod.value = ReportPeriod.CUSTOM
        _reportSelectedCategoryId.value = null
    }

    private fun loadInitialCustomReportRange(): Pair<Long, Long> {
        val savedStart = sharedPrefs.getLong("custom_report_start_ms", 0L)
        val savedEnd = sharedPrefs.getLong("custom_report_end_ms", 0L)
        if (savedStart > 0L && savedEnd > 0L) {
            return normalizeCustomRange(savedStart, savedEnd)
        }
        val cal = Calendar.getInstance()
        val end = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, -29)
        return normalizeCustomRange(cal.timeInMillis, end)
    }

    private fun normalizeCustomRange(a: Long, b: Long): Pair<Long, Long> {
        val low = minOf(a, b)
        val high = maxOf(a, b)
        val startCal = Calendar.getInstance().apply {
            timeInMillis = low
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            timeInMillis = high
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    fun setReportCategoryMode(mode: Int) {
        _reportCategoryMode.value = mode
        _reportSelectedCategoryId.value = null
    }

    fun setReportSelectedCategory(categoryId: String?) {
        _reportSelectedCategoryId.value = categoryId
    }

    fun setReportInspectedAccount(accountId: String) {
        _reportInspectedAccountId.value = accountId
    }

    // --- Passcode Lock ---
    fun unlock(pin: String): Boolean {
        val storedHash = securityPrefs.getString("app_pin_hash", null)
        if (com.example.security.PinSecurityHelper.verifyPin(pin, storedHash)) {
            _isLocked.value = false
            return true
        }
        return false
    }

    fun setPin(newPin: String?) {
        if (newPin.isNullOrBlank()) {
            securityPrefs.edit().remove("app_pin_hash").apply()
            sharedPrefs.edit().remove("app_pin").apply()
            _hasPin.value = false
            _isLocked.value = false
        } else {
            val hashed = com.example.security.PinSecurityHelper.hashPin(newPin)
            securityPrefs.edit().putString("app_pin_hash", hashed).apply()
            sharedPrefs.edit().remove("app_pin").apply()
            _hasPin.value = true
        }
    }

    fun lockApp() {
        if (_hasPin.value) {
            _isLocked.value = true
        }
    }

    // --- Diagnostics ---
    fun buildDebugLogReport(): String {
        return AppDebugLog.buildFullReport(
            context = getApplication(),
            accountsCount = flatAccounts.value.size,
            merchantRulesCount = merchantRulesCount.value,
            baseCurrency = _baseCurrency.value,
            languageCode = _language.value.code
        )
    }

    fun clearDebugLog() {
        AppDebugLog.clear()
    }

    // --- GnuCash & Google Drive File Open / Link / Sync ---
    fun openAndLinkExternalFile(
        uri: Uri,
        openAsNewBook: Boolean,
        mode: ImportMode = ImportMode.REPLACE_LEDGER
    ) {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            _driveSaveConflict.value = null
            _ledgerImportState.value = LedgerImportState.Importing(
                phase = ImportPhase.READING,
                progress = 0.02f,
                elapsedMs = 0L
            )
            try {
                autoSyncJob?.cancel()
                driveSyncMutex.withLock {
                val app = getApplication<Application>()
                val hasPersistableRw = takePersistableFilePermission(uri)
                val (fileName, fileSize) = queryFileMetadata(app, uri)
                AppDebugLog.i(
                    "Import",
                    "Opening external file: name=${fileName ?: uri.lastPathSegment}, bytes=$fileSize, newBook=$openAsNewBook, mode=$mode, rw=$hasPersistableRw"
                )

                // Single-pass stream parse + SHA-256 fingerprint (no double-read; works on one-shot ACTION_VIEW streams)
                val parsedBook = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        GnuCashImporter.parseStream(
                            inputStream = stream,
                            fileName = fileName,
                            defaultCurrency = _activeBook.value.ledgerCurrency,
                            totalBytesHint = fileSize,
                            cacheDir = app.cacheDir,
                            onProgress = { update ->
                                _ledgerImportState.value = LedgerImportState.Importing(
                                    phase = update.phase,
                                    progress = update.progress,
                                    accountsCount = update.accountsCount,
                                    transactionsCount = update.transactionsCount,
                                    splitsCount = update.splitsCount,
                                    elapsedMs = System.currentTimeMillis() - startedAt
                                )
                            }
                        )
                    } ?: throw IllegalStateException("Cannot open selected file.")
                }
                val sourceSha256 = parsedBook.sourceSha256
                val measuredSize = if (parsedBook.sourceBytes > 0L) parsedBook.sourceBytes else fileSize

                val txnCurrCounts = parsedBook.transactions
                    .asSequence()
                    .map { it.currencyCode.trim() }
                    .filter { it.isNotBlank() }
                    .groupingBy { it }
                    .eachCount()
                val detectedBookCurrency = parsedBook.accounts
                    .asSequence()
                    .filter { !it.isPlaceholder && it.currency.isNotBlank() }
                    .map { it.currency.trim() }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedWith(
                        compareByDescending<Map.Entry<String, Int>> { it.value }
                            .thenByDescending { txnCurrCounts[it.key] ?: 0 }
                            .thenByDescending { if (SupportedCurrencies.isIso4217(it.key)) 1 else 0 }
                    )
                    .firstOrNull()?.key
                    ?: parsedBook.detectedCurrencies.firstOrNull { SupportedCurrencies.isIso4217(it) }
                    ?: parsedBook.detectedCurrencies.firstOrNull()
                    ?: _activeBook.value.ledgerCurrency

                val isSqliteSource = parsedBook.formatLabel.equals("GnuCash SQLite", ignoreCase = true)
                val isWritableGnuCashXml = parsedBook.formatLabel.equals("GnuCash XML", ignoreCase = true) && hasPersistableRw

                val existingLinkedCandidate = if (openAsNewBook && isWritableGnuCashXml) {
                    bookManager.findBookByLinkedUri(uri.toString())
                } else null
                // Never silently overwrite an existing linked book that has unsynced local edits
                val reusableLinkedBook = existingLinkedCandidate?.takeIf { !it.hasUnsyncedChanges }

                val targetBook = if (openAsNewBook) {
                    reusableLinkedBook ?: bookManager.createBook(
                        name = deriveBookTitleFromFileName(fileName),
                        ledgerCurrency = detectedBookCurrency,
                        linkedFileUri = if (isWritableGnuCashXml) uri.toString() else null,
                        linkedFileName = if (isWritableGnuCashXml) (fileName ?: getDisplayNameForUri(uri)) else null,
                        linkedFileIsGzip = isWritableGnuCashXml && (
                            parsedBook.wasGzip ||
                                (fileName?.lowercase(Locale.US)?.let { it.endsWith(".gnucash") || it.endsWith(".gnca") } == true)
                            ),
                        lastSyncedAt = if (isWritableGnuCashXml) System.currentTimeMillis() else 0L,
                        linkedFileSha256 = if (isWritableGnuCashXml) sourceSha256 else null,
                        linkedFileSize = if (isWritableGnuCashXml) measuredSize else 0L
                    )
                } else {
                    _activeBook.value
                }

                // Populate and commit the target DB BEFORE switching _activeRepository so reactive
                // Room flows (accountsTree, flatAccounts, allTransactions) observe committed rows together.
                val targetRepo = if (openAsNewBook) openRepoForBook(targetBook) else repository

                val effectiveMode = if (openAsNewBook) ImportMode.REPLACE_LEDGER else mode
                val isMergingSameLinkedUri = !openAsNewBook &&
                    effectiveMode == ImportMode.MERGE_LEDGER &&
                    targetBook.linkedFileUri == uri.toString()
                val isMutatingExistingBook = !openAsNewBook || reusableLinkedBook != null

                // Always save a verified PRE_IMPORT local snapshot before replacing or merging any existing book
                if (isMutatingExistingBook) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            LedgerBackupManager.createSnapshot(
                                repository = targetRepo,
                                filesDir = app.filesDir,
                                cacheDir = app.cacheDir,
                                bookId = targetBook.id,
                                trigger = BackupTrigger.PRE_IMPORT
                            )
                        }
                    }
                }

                val summary = targetRepo.importParsedBook(
                    book = parsedBook,
                    mode = effectiveMode,
                    startedAtMs = startedAt,
                    onProgress = { update ->
                        _ledgerImportState.value = LedgerImportState.Importing(
                            phase = update.phase,
                            progress = update.progress,
                            accountsCount = update.accountsCount,
                            transactionsCount = update.transactionsCount,
                            splitsCount = update.splitsCount,
                            elapsedMs = System.currentTimeMillis() - startedAt
                        )
                    }
                )

                if (openAsNewBook) {
                    bookManager.setActiveBookId(targetBook.id)
                    _books.value = bookManager.getBooks()
                    _activeBook.value = targetBook
                    _activeRepository.value = targetRepo
                    _lastExportTimestampMs.value = readLastExportTs(targetBook.id)
                    _selectedAccountId.value = null
                    _accountBackStack.value = emptyList()
                }

                if (effectiveMode == ImportMode.REPLACE_LEDGER && detectedBookCurrency.isNotBlank()) {
                    val synced = bookManager.syncBookLedgerCurrencyFromImport(targetBook.id, detectedBookCurrency)
                    _books.value = synced
                    _activeBook.value = synced.firstOrNull { it.id == targetBook.id } ?: targetBook
                }

                if ((openAsNewBook || effectiveMode == ImportMode.REPLACE_LEDGER) &&
                    (!parsedBook.sourceBookGuid.isNullOrBlank() || !parsedBook.sourceRootAccountGuid.isNullOrBlank())
                ) {
                    val guidUpdated = bookManager.updateBookGnuCashGuids(
                        bookId = targetBook.id,
                        sourceBookGuid = parsedBook.sourceBookGuid,
                        sourceRootAccountGuid = parsedBook.sourceRootAccountGuid
                    )
                    _books.value = guidUpdated
                    _activeBook.value = guidUpdated.firstOrNull { it.id == targetBook.id } ?: _activeBook.value
                }

                val lowerName = (fileName ?: "").lowercase(Locale.US)
                if (isSqliteSource) {
                    _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                        "GnuCash SQLite veritabanı salt okunur olarak içe aktarıldı (masaüstü dosyanız korunur)."
                    } else {
                        "GnuCash SQLite imported read-only to protect your original desktop database."
                    }
                } else if (isWritableGnuCashXml && (openAsNewBook || effectiveMode == ImportMode.REPLACE_LEDGER)) {
                    val isGzipFormat = parsedBook.wasGzip || lowerName.endsWith(".gnucash") || lowerName.endsWith(".gnca")
                    val updated = bookManager.updateBookLink(
                        bookId = targetBook.id,
                        uriString = uri.toString(),
                        fileName = fileName ?: getDisplayNameForUri(uri),
                        isGzip = isGzipFormat,
                        syncedAt = System.currentTimeMillis(),
                        sha256 = sourceSha256,
                        fileSize = if (measuredSize > 0L) measuredSize else fileSize
                    )
                    _books.value = updated
                    _activeBook.value = updated.firstOrNull { it.id == targetBook.id } ?: targetBook
                    _autoSyncError.value = null
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val snap = targetRepo.captureStateSnapshot()
                            gitStore.recordSyncBase(
                                bookId = targetBook.id,
                                state = snap,
                                fileSha256 = sourceSha256,
                                commitMessage = "Mount ${fileName ?: "file"} (${summary.transactionsImported} txns)",
                                commitOrigin = CommitOrigin.IMPORT
                            )
                        }
                    }
                } else if (isMergingSameLinkedUri) {
                    // After merging from the mounted file, advance the known remote fingerprint so
                    // saving the merged result writes cleanly without triggering a false conflict.
                    val isGzipFormat = parsedBook.wasGzip || lowerName.endsWith(".gnucash") || lowerName.endsWith(".gnca")
                    bookManager.updateBookLink(
                        bookId = targetBook.id,
                        uriString = uri.toString(),
                        fileName = fileName ?: targetBook.linkedFileName,
                        isGzip = isGzipFormat,
                        syncedAt = System.currentTimeMillis(),
                        sha256 = sourceSha256,
                        fileSize = if (measuredSize > 0L) measuredSize else fileSize
                    )
                    val dirtyBooks = bookManager.markBookDirty(targetBook.id)
                    _books.value = dirtyBooks
                    _activeBook.value = dirtyBooks.firstOrNull { it.id == targetBook.id } ?: targetBook
                    _autoSyncError.value = null
                    if (_activeBook.value.autoSyncEnabled) {
                        scheduleAutoSync()
                    }
                }

                AppDebugLog.i(
                    "Import",
                    "Import done in ${summary.durationMs}ms: ${summary.accountsImported} acc, ${summary.transactionsImported} txn, ${summary.splitsImported} splits"
                )
                refreshParserGroundingCache()
                refreshBackupsAndIntegrity(createDailyIfDue = false)
                refreshGitHistory()
                GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
                _currentScreen.value = AppScreen.ACCOUNTS
                _ledgerImportState.value = LedgerImportState.Success(summary)
                }
            } catch (e: Exception) {
                AppDebugLog.e("Import", "Import failed: ${e.message}", e)
                _ledgerImportState.value = LedgerImportState.Error(
                    e.localizedMessage ?: "Failed to import GnuCash file."
                )
            }
        }
    }

    fun importLedgerFromUri(uri: Uri, mode: ImportMode) {
        openAndLinkExternalFile(uri = uri, openAsNewBook = false, mode = mode)
    }

    /**
     * Safe Reload entrypoint: NEVER silently discards unsaved local changes.
     * - If local edits exist, opens [ReloadGuardPrompt] offering Save First / Merge / Discard.
     * - If local book is clean, checks the mounted file's SHA-256 first and skips redundant reload
     *   when the file is already identical.
     */
    fun requestReloadFromLinkedFile() {
        val book = _activeBook.value
        val uriStr = book.linkedFileUri ?: return
        if (book.hasUnsyncedChanges) {
            _reloadGuardPrompt.value = ReloadGuardPrompt(
                bookId = book.id,
                fileName = book.linkedFileName ?: "ledger.gnucash",
                storageKind = book.storageKind
            )
            return
        }

        val uri = Uri.parse(uriStr)
        viewModelScope.launch {
            val app = getApplication<Application>()
            val remoteFingerprint = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        LedgerBackupManager.computeStreamSha256(stream)
                    }
                }.getOrNull()
            }
            if (remoteFingerprint == null) {
                _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                    "Bağlı dosyaya erişilemedi. Dosya sağlayıcısının (Cihaz / Drive / Ağ) bağlı olduğundan emin olun."
                } else {
                    "Could not read mounted file. Check that your storage provider is online."
                }
                return@launch
            }
            if (!book.linkedFileSha256.isNullOrBlank() && remoteFingerprint.first == book.linkedFileSha256) {
                _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                    "Bağlı dosya zaten güncel"
                } else {
                    "Mounted file is already up to date"
                }
                return@launch
            }
            forceReloadFromLinkedFile()
        }
    }

    fun reloadFromLinkedDriveFile() {
        requestReloadFromLinkedFile()
    }

    fun forceReloadFromLinkedFile() {
        val book = _activeBook.value
        val uriStr = book.linkedFileUri ?: return
        autoSyncJob?.cancel()
        _driveSaveConflict.value = null
        _reloadGuardPrompt.value = null
        _autoSyncError.value = null
        openAndLinkExternalFile(
            uri = Uri.parse(uriStr),
            openAsNewBook = false,
            mode = ImportMode.REPLACE_LEDGER
        )
    }

    /**
     * True Git-style 3-Way Semantic Merge between:
     * - Base ancestor (`base_state.json.gz` from last sync)
     * - Local DB + unpushed commit tombstones
     * - Remote mounted `.gnucash` file
     * Preserves local deletions (no resurrection), pulls remote edits, and pushes converged result.
     */
    fun mergeFromLinkedFile(
        strategy: MergeConflictStrategy = MergeConflictStrategy.KEEP_LOCAL,
        perEntityStrategies: Map<String, MergeConflictStrategy> = emptyMap()
    ) {
        val book = _activeBook.value
        val uriStr = book.linkedFileUri ?: return
        val uri = Uri.parse(uriStr)
        autoSyncJob?.cancel()
        _driveSaveConflict.value = null
        _reloadGuardPrompt.value = null
        _autoSyncError.value = null

        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            _ledgerImportState.value = LedgerImportState.Importing(
                phase = ImportPhase.READING,
                progress = 0.08f
            )
            try {
                val app = getApplication<Application>()
                val (fileName, fileSize) = withContext(Dispatchers.IO) { queryFileMetadata(app, uri) }
                val (remoteSha256, measuredSize) = withContext(Dispatchers.IO) {
                    runCatching {
                        app.contentResolver.openInputStream(uri)?.use { stream ->
                            LedgerBackupManager.computeStreamSha256(stream)
                        }
                    }.getOrNull() ?: (null to fileSize)
                }
                val parsedRemote = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        GnuCashImporter.parseStream(
                            inputStream = stream,
                            fileName = fileName ?: book.linkedFileName,
                            defaultCurrency = book.ledgerCurrency,
                            totalBytesHint = if (measuredSize > 0L) measuredSize else fileSize,
                            cacheDir = app.cacheDir
                        )
                    } ?: throw IllegalStateException("Cannot open mounted file for 3-way merge.")
                }

                // Safety snapshot before applying merged ledger
                withContext(Dispatchers.IO) {
                    runCatching {
                        LedgerBackupManager.createSnapshot(
                            repository = repository,
                            filesDir = app.filesDir,
                            cacheDir = app.cacheDir,
                            bookId = book.id,
                            trigger = BackupTrigger.PRE_IMPORT
                        )
                    }
                }

                val mergeResult = withContext(Dispatchers.IO) {
                    val base = gitStore.loadBaseState(book.id)
                    val local = repository.captureStateSnapshot()
                    val remote = LedgerStateSnapshot(
                        accounts = parsedRemote.accounts,
                        transactions = parsedRemote.transactions,
                        splits = parsedRemote.splits
                    )
                    val unpushed = gitStore.loadUnpushedCommits(book.id)
                    LedgerThreeWayMerger.merge(
                        base = base,
                        local = local,
                        remote = remote,
                        localUnpushedCommits = unpushed,
                        conflictStrategy = strategy,
                        perEntityStrategies = perEntityStrategies
                    )
                }

                val mergedBook = ParsedGnuCashBook(
                    formatLabel = "3-Way Merge (${parsedRemote.formatLabel})",
                    accounts = mergeResult.mergedAccounts,
                    transactions = mergeResult.mergedTransactions,
                    splits = mergeResult.mergedSplits,
                    detectedCurrencies = parsedRemote.detectedCurrencies + mergeResult.mergedAccounts.map { it.currency },
                    historicalRates = parsedRemote.historicalRates,
                    wasGzip = parsedRemote.wasGzip
                )

                val summary = repository.importParsedBook(
                    book = mergedBook,
                    mode = ImportMode.REPLACE_LEDGER,
                    startedAtMs = startedAt
                )

                withContext(Dispatchers.IO) {
                    val msg = "3-way merge (+${mergeResult.remoteAddedCount} remote, ~${mergeResult.remoteUpdatedCount}, -${mergeResult.localDeletesPreservedCount} local del)"
                    gitStore.appendCommit(
                        bookId = book.id,
                        origin = CommitOrigin.SYNC_MERGE,
                        message = msg,
                        ops = emptyList()
                    )
                }

                // Advance remote SHA-256 to the remote version we just merged from so saving writes cleanly
                bookManager.updateBookLink(
                    bookId = book.id,
                    uriString = uriStr,
                    fileName = fileName ?: book.linkedFileName,
                    isGzip = book.linkedFileIsGzip,
                    syncedAt = System.currentTimeMillis(),
                    sha256 = remoteSha256,
                    fileSize = if (measuredSize > 0L) measuredSize else fileSize
                )
                val dirtyBooks = bookManager.markBookDirty(book.id)
                _books.value = dirtyBooks
                _activeBook.value = dirtyBooks.firstOrNull { it.id == book.id } ?: book

                refreshParserGroundingCache()
                refreshBackupsAndIntegrity(createDailyIfDue = false)
                refreshGitHistory()
                GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
                _ledgerImportState.value = LedgerImportState.Idle
                _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                    "3-yönlü birleştirme tamamlandı (+${mergeResult.remoteAddedCount} yeni, ~${mergeResult.remoteUpdatedCount} güncel, ${mergeResult.localKeptCount} yerel)"
                } else {
                    "3-way merge complete (+${mergeResult.remoteAddedCount} remote, ~${mergeResult.remoteUpdatedCount} updated, ${mergeResult.localKeptCount} local)"
                }
                AppDebugLog.i(
                    "GitMerge",
                    "3-way merge done in ${summary.durationMs}ms: +${mergeResult.remoteAddedCount} remote, ~${mergeResult.remoteUpdatedCount} upd, -${mergeResult.remoteDeletedCount} rDel, ${mergeResult.localKeptCount} local, -${mergeResult.localDeletesPreservedCount} lDel, ${mergeResult.conflicts.size} conflicts"
                )
                // Push converged result cleanly back to mounted file
                saveToLinkedDriveFile(forceOverwrite = false, silent = true)
            } catch (e: Exception) {
                AppDebugLog.e("GitMerge", "3-way merge failed: ${e.message}", e)
                _ledgerImportState.value = LedgerImportState.Error(
                    e.localizedMessage ?: "3-way merge failed."
                )
            }
        }
    }

    /**
     * Writes a staged, verified file to a SAF [uri] ensuring proper truncation so writing a smaller
     * GZIP/XML file over a larger previous version NEVER leaves corrupt trailing bytes.
     */
    private fun writeStagedFileToUri(app: Application, uri: Uri, stagedFile: File) {
        val directTruncateStream = runCatching {
            app.contentResolver.openOutputStream(uri, "rwt")
        }.getOrNull() ?: runCatching {
            app.contentResolver.openOutputStream(uri, "wt")
        }.getOrNull()

        if (directTruncateStream != null) {
            directTruncateStream.use { out ->
                LedgerBackupManager.copyFileToStream(stagedFile, out)
                if (out is FileOutputStream) {
                    runCatching { out.fd.sync() }
                }
            }
            return
        }

        val pfd = runCatching { app.contentResolver.openFileDescriptor(uri, "rw") }.getOrNull()
        if (pfd != null) {
            pfd.use { descriptor ->
                FileOutputStream(descriptor.fileDescriptor).use { fos ->
                    runCatching { fos.channel.truncate(0L) }
                    LedgerBackupManager.copyFileToStream(stagedFile, fos)
                    runCatching { fos.fd.sync() }
                }
            }
            return
        }

        val fallbackStream = app.contentResolver.openOutputStream(uri, "w")
            ?: app.contentResolver.openOutputStream(uri)
            ?: throw SecurityException("Write permission not available for this destination file.")

        fallbackStream.use { out ->
            LedgerBackupManager.copyFileToStream(stagedFile, out)
            if (out is FileOutputStream) {
                runCatching { out.fd.sync() }
            }
        }
    }

    fun saveToLinkedDriveFile(forceOverwrite: Boolean = false, silent: Boolean = false) {
        val book = _activeBook.value
        val targetRepo = repository
        val uriStr = book.linkedFileUri ?: return
        val uri = Uri.parse(uriStr)
        val linkedLower = (book.linkedFileName ?: "").lowercase(Locale.US)
        val format = when {
            book.linkedFileIsGzip && linkedLower.endsWith(".gnca") -> ExportFormat.GNUCASH_GNCA
            book.linkedFileIsGzip -> ExportFormat.GNUCASH_GZIP
            else -> ExportFormat.GNUCASH_XML
        }

        if (!silent) {
            autoSyncJob?.cancel()
        }

        viewModelScope.launch {
            driveSyncMutex.withLock {
            val startedAt = System.currentTimeMillis()
            _driveSaveConflict.value = null
            _reloadGuardPrompt.value = null
            _isAutoSyncing.value = true
            if (!silent) {
                _ledgerExportState.value = LedgerExportState.Exporting(
                    format = format,
                    phase = ExportPhase.LOADING,
                    progress = 0.04f,
                    elapsedMs = 0L
                )
            }
            try {
                val app = getApplication<Application>()

                // Capture pre-write fingerprint once so we can both detect external edits AND verify post-write persistence
                val preWriteFingerprint = withContext(Dispatchers.IO) {
                    runCatching {
                        app.contentResolver.openInputStream(uri)?.use { stream ->
                            LedgerBackupManager.computeStreamSha256(stream)
                        }
                    }.getOrNull()
                }
                val preWriteRemoteSha = preWriteFingerprint?.first

                // 1. Conflict Detection + Automatic Conflict-Free, Non-Destructive 3-Way Semantic Merge!
                if (!forceOverwrite && !book.linkedFileSha256.isNullOrBlank()) {
                    val remoteFingerprint = preWriteFingerprint
                    if (remoteFingerprint != null && remoteFingerprint.first != book.linkedFileSha256) {
                        if (remoteFingerprint.first in book.previousLinkedFileSha256s) {
                            // Stale cloud provider cache (e.g. Google Drive returning our own earlier revision)
                            AppDebugLog.w(
                                "FileMount",
                                "Stale cloud cache detected before save (sha=${remoteFingerprint.first.take(8)} matches prior synced version); proceeding with local push."
                            )
                        } else {
                            AppDebugLog.i(
                                "FileMount",
                                "External modification detected (expected=${book.linkedFileSha256.take(8)} remote=${remoteFingerprint.first.take(8)}). Attempting semantic 3-way merge..."
                            )
                            val parsedRemote = withContext(Dispatchers.IO) {
                                runCatching {
                                    app.contentResolver.openInputStream(uri)?.use { stream ->
                                        GnuCashImporter.parseStream(
                                            inputStream = stream,
                                            fileName = book.linkedFileName,
                                            defaultCurrency = book.ledgerCurrency,
                                            totalBytesHint = remoteFingerprint.second,
                                            cacheDir = app.cacheDir
                                        )
                                    }
                                }.getOrNull()
                            }

                            val baseState = withContext(Dispatchers.IO) { gitStore.loadBaseState(book.id) }
                            if (parsedRemote != null && baseState != null) {
                                val localState = repository.captureStateSnapshot()
                                val unpushed = withContext(Dispatchers.IO) { gitStore.loadUnpushedCommits(book.id) }
                                val mergeResult = withContext(Dispatchers.IO) {
                                    LedgerThreeWayMerger.merge(
                                        base = baseState,
                                        local = localState,
                                        remote = LedgerStateSnapshot(
                                            accounts = parsedRemote.accounts,
                                            transactions = parsedRemote.transactions,
                                            splits = parsedRemote.splits
                                        ),
                                        localUnpushedCommits = unpushed,
                                        conflictStrategy = MergeConflictStrategy.KEEP_LOCAL
                                    )
                                }

                                // Never silently drop local transactions during an automatic pre-save merge!
                                if (!mergeResult.hasConflicts && mergeResult.remoteDeletedCount == 0) {
                                    // Clean, conflict-free 3-way merge! Apply locally then write merged ledger back.
                                    withContext(Dispatchers.IO) {
                                        runCatching {
                                            LedgerBackupManager.createSnapshot(
                                                repository = repository,
                                                filesDir = app.filesDir,
                                                cacheDir = app.cacheDir,
                                                bookId = book.id,
                                                trigger = BackupTrigger.PRE_IMPORT
                                            )
                                        }
                                    }
                                    val mergedBook = ParsedGnuCashBook(
                                        formatLabel = "Auto 3-Way Merge",
                                        accounts = mergeResult.mergedAccounts,
                                        transactions = mergeResult.mergedTransactions,
                                        splits = mergeResult.mergedSplits,
                                        detectedCurrencies = parsedRemote.detectedCurrencies + mergeResult.mergedAccounts.map { it.currency },
                                        historicalRates = parsedRemote.historicalRates,
                                        wasGzip = parsedRemote.wasGzip
                                    )
                                    repository.importParsedBook(
                                        book = mergedBook,
                                        mode = ImportMode.REPLACE_LEDGER,
                                        startedAtMs = startedAt
                                    )
                                    withContext(Dispatchers.IO) {
                                        gitStore.appendCommit(
                                            bookId = book.id,
                                            origin = CommitOrigin.SYNC_MERGE,
                                            message = "Auto 3-way merge (+${mergeResult.remoteAddedCount} remote, ~${mergeResult.remoteUpdatedCount}, -${mergeResult.localDeletesPreservedCount} local del)",
                                            ops = emptyList()
                                        )
                                    }
                                    _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                                        "Otomatik 3-yönlü birleştirme yapıldı (+${mergeResult.remoteAddedCount} yeni, ~${mergeResult.remoteUpdatedCount} güncel)"
                                    } else {
                                        "Auto 3-way merged (+${mergeResult.remoteAddedCount} new, ~${mergeResult.remoteUpdatedCount} updated)"
                                    }
                                    AppDebugLog.i(
                                        "GitMerge",
                                        "Conflict-free auto 3-way merge applied before save! (+${mergeResult.remoteAddedCount} remote, ~${mergeResult.remoteUpdatedCount} upd)"
                                    )
                                } else {
                                    // True same-GUID conflict or remote deletion: ask user explicitly instead of erasing data!
                                    if (silent) {
                                        _isAutoSyncing.value = false
                                    } else {
                                        _ledgerExportState.value = LedgerExportState.Idle
                                    }
                                    _driveSaveConflict.value = DriveSaveConflict(
                                        bookId = book.id,
                                        fileName = book.linkedFileName ?: "ledger.gnucash",
                                        expectedSha256Short = book.linkedFileSha256.take(8),
                                        remoteSha256Short = remoteFingerprint.first.take(8),
                                        remoteSizeBytes = remoteFingerprint.second,
                                        localSizeBytes = book.linkedFileSize,
                                        threeWayConflicts = mergeResult.conflicts
                                    )
                                    return@launch
                                }
                            } else {
                                // No base ancestor captured yet: ask user safely via conflict sheet
                                if (silent) {
                                    _isAutoSyncing.value = false
                                } else {
                                    _ledgerExportState.value = LedgerExportState.Idle
                                }
                                _driveSaveConflict.value = DriveSaveConflict(
                                    bookId = book.id,
                                    fileName = book.linkedFileName ?: "ledger.gnucash",
                                    expectedSha256Short = book.linkedFileSha256.take(8),
                                    remoteSha256Short = remoteFingerprint.first.take(8),
                                    remoteSizeBytes = remoteFingerprint.second,
                                    localSizeBytes = book.linkedFileSize
                                )
                                return@launch
                            }
                        }
                    }
                }

                AppDebugLog.i(
                    "FileMount",
                    "Atomic verified save to mounted file: uri=$uriStr, format=$format, force=$forceOverwrite, silent=$silent"
                )
                val mutationVersionAtStart = activeBookMutationVersion.get()

                val (summary, verified) = withContext(Dispatchers.IO) {
                    // 2. If user chose Overwrite Anyway on conflict, preserve a safety copy of remote bytes
                    if (forceOverwrite) {
                        runCatching {
                            app.contentResolver.openInputStream(uri)?.use { remoteIn ->
                                LedgerBackupManager.saveExternalSafetyCopy(app.filesDir, book.id, remoteIn)
                            }
                        }
                    }

                    // 3. Create rolling local snapshot before manual overwrite (keep silent auto-sync lightweight via Git diff log)
                    if (!silent) {
                        runCatching {
                            LedgerBackupManager.createSnapshot(
                                repository = targetRepo,
                                filesDir = app.filesDir,
                                cacheDir = app.cacheDir,
                                bookId = book.id,
                                trigger = BackupTrigger.PRE_DRIVE_SAVE
                            )
                        }
                    }

                    // 4. Atomic Write-Then-Verify: stage to temp file, verify GZIP + XML + non-empty accounts
                    val staged = LedgerBackupManager.stageAndVerifyExport(
                        repository = targetRepo,
                        cacheDir = app.cacheDir,
                        format = format,
                        sinceTimestampMs = null,
                        bookId = book.id,
                        bookGuidOverride = book.sourceBookGuid,
                        rootGuidOverride = book.sourceRootAccountGuid,
                        requireNonEmptyAccounts = true,
                        onProgress = { update ->
                            if (!silent) {
                                _ledgerExportState.value = LedgerExportState.Exporting(
                                    format = format,
                                    phase = update.phase,
                                    progress = update.progress,
                                    itemsWritten = update.itemsWritten,
                                    totalItems = update.totalItems,
                                    elapsedMs = System.currentTimeMillis() - startedAt
                                )
                            }
                        }
                    )
                    try {
                        writeStagedFileToUri(app, uri, staged.stagedFile)

                        // Full post-write readback SHA-256 verification to detect silent write-ignore or 0-byte writes
                        val postWriteFingerprint = runCatching {
                            app.contentResolver.openInputStream(uri)?.use { checkIn ->
                                LedgerBackupManager.computeStreamSha256(checkIn)
                            }
                        }.getOrNull()

                        if (postWriteFingerprint != null) {
                            if (postWriteFingerprint.second <= 0L) {
                                throw IllegalStateException("Write verification failed (destination file appears empty).")
                            }
                            if (
                                preWriteRemoteSha != null &&
                                preWriteRemoteSha != staged.verification.sha256 &&
                                postWriteFingerprint.first == preWriteRemoteSha
                            ) {
                                throw IllegalStateException(
                                    if (_language.value == AppLanguage.TURKISH) {
                                        "Dosya sağlayıcısı (Google Drive/Bulut) üzerine yazmayı uygulamadı; eski içerik değişmedi. 'Kopya Olarak Kaydet' ile yeni dosya olarak kaydedin."
                                    } else {
                                        "Storage provider did not persist the overwrite (file content remained unchanged). Save as a new copy instead."
                                    }
                                )
                            }
                            if (postWriteFingerprint.first != staged.verification.sha256) {
                                AppDebugLog.w(
                                    "FileMount",
                                    "Post-write readback hash mismatch on first pass (expected=${staged.verification.sha256.take(8)}, got=${postWriteFingerprint.first.take(8)}). Retrying write once..."
                                )
                                writeStagedFileToUri(app, uri, staged.stagedFile)
                                val retryFingerprint = runCatching {
                                    app.contentResolver.openInputStream(uri)?.use { checkIn ->
                                        LedgerBackupManager.computeStreamSha256(checkIn)
                                    }
                                }.getOrNull()
                                if (retryFingerprint == null || retryFingerprint.first != staged.verification.sha256) {
                                    throw IllegalStateException(
                                        if (_language.value == AppLanguage.TURKISH) {
                                            "Yazma doğrulaması başarısız (dosya bütünlüğü eşleşmedi). Veri güvenliği için 'Kopya Olarak Kaydet' ile yeni dosya oluşturun."
                                        } else {
                                            "Write verification failed (SHA-256 readback mismatch). Please save as a new copy to protect your ledger."
                                        }
                                    )
                                }
                            }
                        }
                        staged.summary to staged.verification
                    } finally {
                        runCatching { staged.stagedFile.delete() }
                    }
                }
                val finishedAt = System.currentTimeMillis()
                writeLastExportTs(book.id, finishedAt)
                val hadNewEditsDuringSave = activeBookMutationVersion.get() != mutationVersionAtStart &&
                    _activeBook.value.id == book.id
                val syncedBooks = bookManager.markBookSynced(
                    bookId = book.id,
                    syncedAt = finishedAt,
                    sha256 = verified.sha256,
                    fileSize = verified.sizeBytes
                )
                val finalBooks = if (hadNewEditsDuringSave) {
                    bookManager.markBookDirty(book.id)
                } else {
                    syncedBooks
                }
                _books.value = finalBooks
                if (_activeBook.value.id == book.id) {
                    _activeBook.value = finalBooks.firstOrNull { it.id == book.id } ?: book
                }
                _autoSyncError.value = null
                _needsFilePermissionRelink.value = false
                if (!hadNewEditsDuringSave) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val snap = targetRepo.captureStateSnapshot()
                            gitStore.recordSyncBase(
                                bookId = book.id,
                                state = snap,
                                fileSha256 = verified.sha256
                            )
                        }
                    }
                }
                if (hadNewEditsDuringSave && _activeBook.value.id == book.id && _activeBook.value.autoSyncEnabled) {
                    scheduleAutoSync()
                }
                refreshBackupsAndIntegrity(createDailyIfDue = false)
                refreshGitHistory()
                GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
                AppDebugLog.i(
                    "FileMount",
                    "Verified & saved ${summary.bytesWritten} bytes (sha=${verified.sha256.take(8)}) to mounted file in ${summary.durationMs}ms (silent=$silent)"
                )
                if (silent) {
                    _isAutoSyncing.value = false
                } else {
                    _ledgerExportState.value = LedgerExportState.Success(summary)
                }
            } catch (e: SecurityException) {
                AppDebugLog.w("FileMount", "Mounted file is read-only or permission expired: ${e.message}")
                _needsFilePermissionRelink.value = true
                val msg = if (_language.value == AppLanguage.TURKISH) {
                    "Bağlı dosyaya yazma izni yok veya süresi dolmuş. Veriyi kaybetmeden 'Yeniden Bağla' ile izni yenileyebilirsiniz."
                } else {
                    "Write permission expired or read-only provider. Use 'Re-link' to restore access without losing data."
                }
                if (silent) {
                    _isAutoSyncing.value = false
                    _autoSyncError.value = msg
                } else {
                    _ledgerExportState.value = LedgerExportState.Error(msg, needsSaveAs = true)
                }
            } catch (e: Exception) {
                AppDebugLog.e("FileMount", "Save to mounted file failed: ${e.message}", e)
                val msg = e.localizedMessage ?: if (_language.value == AppLanguage.TURKISH) {
                    "Bağlı dosyaya yazılamadı."
                } else {
                    "Failed to save to mounted file."
                }
                if (silent) {
                    _autoSyncError.value = msg
                } else {
                    _ledgerExportState.value = LedgerExportState.Error(msg, needsSaveAs = true)
                }
            } finally {
                _isAutoSyncing.value = false
            }
            }
        }
    }

    fun unlinkDriveFile() {
        autoSyncJob?.cancel()
        val current = _activeBook.value
        val updated = bookManager.clearBookLink(current.id)
        _books.value = updated
        _activeBook.value = updated.firstOrNull { it.id == current.id } ?: current
        _driveSaveConflict.value = null
        _reloadGuardPrompt.value = null
        _autoSyncError.value = null
    }

    fun clearLedgerImportState() {
        _ledgerImportState.value = LedgerImportState.Idle
    }

    // --- 1-Tap Shareable Interactive HTML Ledger Report ---
    fun generateShareableInteractiveHtml(
        onReady: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val active = _activeBook.value
                val file = withContext(Dispatchers.IO) {
                    InteractiveHtmlReportExporter.createShareableHtmlFile(
                        context = app,
                        repository = repository,
                        bookName = active.name,
                        baseCurrency = _baseCurrency.value,
                        ratesToTry = ratesMap.value
                    )
                }
                onReady(file)
            } catch (e: Exception) {
                AppDebugLog.e("Export", "Interactive HTML share failed", e)
                onError(e.message ?: "Export failed")
            }
        }
    }

    // --- Streaming File Export (.gnucash / .xml / .qif / .csv / .html) ---
    fun exportLedgerToUri(
        uri: Uri,
        format: ExportFormat,
        incrementalOnly: Boolean = false,
        linkAfterExport: Boolean = false
    ) {
        autoSyncJob?.cancel()
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            _driveSaveConflict.value = null
            if (format == ExportFormat.INTERACTIVE_HTML) {
                _ledgerExportState.value = LedgerExportState.Exporting(
                    format = format,
                    phase = ExportPhase.WRITING,
                    progress = 0.35f,
                    elapsedMs = 0L
                )
                try {
                    val app = getApplication<Application>()
                    val active = _activeBook.value
                    val summary = driveSyncMutex.withLock {
                        withContext(Dispatchers.IO) {
                            val stagedHtml = java.io.File(app.cacheDir, "html_export_stage_${java.util.UUID.randomUUID().toString().take(8)}.html")
                            try {
                                val res = InteractiveHtmlReportExporter.stageHtmlReportToFile(
                                    context = app,
                                    repository = repository,
                                    bookId = active.id,
                                    bookGuidOverride = active.sourceBookGuid,
                                    rootGuidOverride = active.sourceRootAccountGuid,
                                    bookName = active.name,
                                    baseCurrency = _baseCurrency.value,
                                    ratesToTry = ratesMap.value,
                                    outputFile = stagedHtml
                                )
                                writeStagedFileToUri(app, uri, stagedHtml)
                                val postCheck = runCatching {
                                    app.contentResolver.openInputStream(uri)?.use { LedgerBackupManager.computeStreamSha256(it) }
                                }.getOrNull()
                                if (postCheck != null && postCheck.second <= 0L) {
                                    throw IllegalStateException("Interactive HTML export verification failed (output file is empty).")
                                }
                                res.copy(durationMs = System.currentTimeMillis() - startedAt)
                            } finally {
                                runCatching { stagedHtml.delete() }
                            }
                        }
                    }
                    _ledgerExportState.value = LedgerExportState.Success(summary)
                } catch (e: Exception) {
                    AppDebugLog.e("Export", "Interactive HTML Save-As failed", e)
                    _ledgerExportState.value = LedgerExportState.Error(e.message ?: "Export failed")
                }
                return@launch
            }
            val sinceTs = if (incrementalOnly && _lastExportTimestampMs.value > 0L) {
                _lastExportTimestampMs.value
            } else {
                null
            }
            _ledgerExportState.value = LedgerExportState.Exporting(
                format = format,
                phase = ExportPhase.LOADING,
                progress = 0.04f,
                elapsedMs = 0L
            )
            try {
                val app = getApplication<Application>()
                val active = _activeBook.value
                val isFullGnuCash = !incrementalOnly && format.isGnuCashXml
                AppDebugLog.i("Export", "Starting atomic verified export: format=$format, incremental=$incrementalOnly, sinceTs=$sinceTs, uri=$uri")
                val (summary, verified) = withContext(Dispatchers.IO) {
                    val preWriteSha = runCatching {
                        app.contentResolver.openInputStream(uri)?.use { stream ->
                            LedgerBackupManager.computeStreamSha256(stream)
                        }
                    }.getOrNull()?.takeIf { it.second > 0L }?.first

                    val staged = LedgerBackupManager.stageAndVerifyExport(
                        repository = repository,
                        cacheDir = app.cacheDir,
                        format = format,
                        sinceTimestampMs = sinceTs,
                        bookId = active.id,
                        bookGuidOverride = active.sourceBookGuid,
                        rootGuidOverride = active.sourceRootAccountGuid,
                        requireNonEmptyAccounts = isFullGnuCash,
                        onProgress = { update ->
                            _ledgerExportState.value = LedgerExportState.Exporting(
                                format = format,
                                phase = update.phase,
                                progress = update.progress,
                                itemsWritten = update.itemsWritten,
                                totalItems = update.totalItems,
                                elapsedMs = System.currentTimeMillis() - startedAt
                            )
                        }
                    )
                    try {
                        writeStagedFileToUri(app, uri, staged.stagedFile)

                        val postWrite = runCatching {
                            app.contentResolver.openInputStream(uri)?.use { checkIn ->
                                LedgerBackupManager.computeStreamSha256(checkIn)
                            }
                        }.getOrNull()
                        if (postWrite != null) {
                            if (postWrite.second <= 0L) {
                                throw IllegalStateException("Export verification failed (output file is empty).")
                            }
                            if (
                                preWriteSha != null &&
                                preWriteSha != staged.verification.sha256 &&
                                postWrite.first == preWriteSha
                            ) {
                                throw IllegalStateException(
                                    if (_language.value == AppLanguage.TURKISH) {
                                        "Hedef dosya sağlayıcısı mevcut dosyanın üzerine yazmadı. Lütfen yeni bir dosya adı seçerek dışa aktarın."
                                    } else {
                                        "Destination provider did not overwrite the existing file. Please export using a new file name."
                                    }
                                )
                            }
                            if (postWrite.first != staged.verification.sha256) {
                                writeStagedFileToUri(app, uri, staged.stagedFile)
                                val retryPost = runCatching {
                                    app.contentResolver.openInputStream(uri)?.use { checkIn ->
                                        LedgerBackupManager.computeStreamSha256(checkIn)
                                    }
                                }.getOrNull()
                                if (retryPost == null || retryPost.first != staged.verification.sha256) {
                                    throw IllegalStateException(
                                        if (_language.value == AppLanguage.TURKISH) {
                                            "Dışa aktarma doğrulaması başarısız (SHA-256 uyuşmazlığı). Lütfen yeni bir dosya adıyla tekrar deneyin."
                                        } else {
                                            "Export verification failed (SHA-256 readback mismatch). Please export using a new file name."
                                        }
                                    )
                                }
                            }
                        }
                        staged.summary to staged.verification
                    } finally {
                        runCatching { staged.stagedFile.delete() }
                    }
                }
                val finishedAt = System.currentTimeMillis()
                writeLastExportTs(active.id, finishedAt)

                if (isFullGnuCash && linkAfterExport) {
                    takePersistableFilePermission(uri)
                    val displayName = getDisplayNameForUri(uri)
                    val updated = bookManager.updateBookLink(
                        bookId = active.id,
                        uriString = uri.toString(),
                        fileName = displayName,
                        isGzip = format.isGzip,
                        syncedAt = finishedAt,
                        sha256 = verified.sha256,
                        fileSize = verified.sizeBytes
                    )
                    _books.value = updated
                    _activeBook.value = updated.firstOrNull { it.id == active.id } ?: active
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val snap = repository.captureStateSnapshot()
                            gitStore.recordSyncBase(
                                bookId = active.id,
                                state = snap,
                                fileSha256 = verified.sha256,
                                commitMessage = "Export & link $displayName",
                                commitOrigin = CommitOrigin.CHECKPOINT
                            )
                        }
                    }
                }

                refreshBackupsAndIntegrity(createDailyIfDue = false)
                refreshGitHistory()
                GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
                AppDebugLog.i(
                    "Export",
                    "Verified export done in ${summary.durationMs}ms: ${summary.bytesWritten} bytes (sha=${verified.sha256.take(8)}), ${summary.transactionsExported} txns"
                )
                _ledgerExportState.value = LedgerExportState.Success(summary)
            } catch (e: Exception) {
                AppDebugLog.e("Export", "Export failed: ${e.message}", e)
                _ledgerExportState.value = LedgerExportState.Error(
                    e.localizedMessage ?: "Failed to export ledger file."
                )
            }
        }
    }

    fun clearLedgerExportState() {
        _ledgerExportState.value = LedgerExportState.Idle
    }

    suspend fun getExportPreview(format: ExportFormat, incrementalOnly: Boolean = false): ExportPreviewResult {
        val sinceTs = if (incrementalOnly && _lastExportTimestampMs.value > 0L) {
            _lastExportTimestampMs.value
        } else {
            null
        }
        return repository.generateExportPreview(format, maxChars = 16_000, sinceTimestampMs = sinceTs)
    }

    private fun queryFileMetadata(context: Context, uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = -1L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) name = cursor.getString(nameIdx)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    /**
     * Synchronous <1ms in-memory parse preview for the live typing bar.
     * Uses cached behavioral grounding + merchant memory with zero DB I/O.
     */
    fun previewSmartInput(text: String): SmartParseResult? {
        val trimmed = text.trim()
        if (trimmed.length < 2) return null
        val accounts = flatAccounts.value
        if (accounts.isEmpty()) return null
        return runCatching {
            SmartLedgerParser.parse(
                memoId = "preview",
                text = trimmed,
                accounts = accounts,
                defaultCurrency = _inputCurrency.value,
                language = _language.value,
                merchantRules = merchantRulesState.value,
                accountUsageCounts = cachedUsageCounts,
                historicalExamples = cachedGrounding.examples,
                accountKeywords = cachedGrounding.accountKeywords,
                accountFlowRoles = cachedGrounding.accountFlowRoles
            )
        }.getOrNull()
    }

    /**
     * Synchronous <1ms cursor-aware autosuggestions for `@source`, `#target`, `>` nested paths,
     * `->` flow targets, and learned merchant shortcuts.
     */
    fun suggestSmartInput(text: String, cursorPos: Int): SmartAutocompleteResult {
        val accounts = flatAccounts.value
        if (accounts.isEmpty()) return SmartAutocompleteResult()
        return runCatching {
            SmartAutocompleteEngine.suggestWithContext(
                text = text,
                cursorPos = cursorPos,
                accounts = accounts,
                merchantRules = merchantRulesState.value,
                usageCounts = cachedUsageCounts,
                accountFlowRoles = cachedGrounding.accountFlowRoles,
                language = _language.value
            )
        }.getOrDefault(SmartAutocompleteResult())
    }

    /**
     * Deterministic Bilingual Smart Parser entry point (0ms, 0 MB RAM).
     * Parses both concise shorthand syntax (`->`, `@`, `#`, `+`, `//`) and natural TR/EN speech
     * into 1 or N balanced Confirm Proposals immediately.
     */
    fun addVoiceMemo(text: String) {
        viewModelScope.launch {
            val lang = _language.value
            val createdMemo = repository.addVoiceMemo(text, lang.code) ?: return@launch
            parseAndStoreMemo(createdMemo, lang)
            GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        }
    }

    private suspend fun parseAndStoreMemo(memo: VoiceMemo, lang: AppLanguage) {
        val t0 = System.currentTimeMillis()
        val accountsSnapshot = repository.getAllAccountsSnapshot()
        val merchantRules = repository.getAllMerchantRules()
        val usageCounts = repository.getAccountUsageCounts()
        val groundingBundle = repository.getLedgerGroundingBundle(exampleLimit = 600)
        cachedUsageCounts = usageCounts
        cachedGrounding = groundingBundle

        val result = withContext(Dispatchers.Default) {
            SmartLedgerParser.parse(
                memoId = memo.id,
                text = memo.text,
                accounts = accountsSnapshot,
                defaultCurrency = _inputCurrency.value,
                language = lang,
                merchantRules = merchantRules,
                accountUsageCounts = usageCounts,
                historicalExamples = groundingBundle.examples,
                accountKeywords = groundingBundle.accountKeywords,
                accountFlowRoles = groundingBundle.accountFlowRoles
            )
        }
        val elapsedMs = System.currentTimeMillis() - t0

        if (result.isSuccess) {
            AppDebugLog.i(
                "SmartParser",
                "Parsed '${memo.text.take(48)}' in ${elapsedMs}ms [${result.style.name}] -> ${result.proposals.size} proposal(s)"
            )
            val single = result.proposals.singleOrNull()
            if (
                _autoRecordHighConfidence.value &&
                single != null &&
                single.confidence >= SmartLedgerParser.AUTO_RECORD_CONFIDENCE_THRESHOLD
            ) {
                val txnId = GnuCashRepository.newGnuCashGuid()
                repository.saveSimpleTransfer(
                    id = txnId,
                    title = single.title.trim(),
                    timestamp = single.createdAt,
                    note = single.note.trim(),
                    fromAccountId = single.fromAccountId,
                    toAccountId = single.toAccountId,
                    amountCents = single.amountCents,
                    currencyCode = single.currencyCode
                )
                markActiveBookDirty()
                repository.updateVoiceMemo(
                    memo.copy(status = VoiceMemoStatus.PROCESSED, errorMessage = null)
                )
                val accById = accountsSnapshot.associateBy { it.id }
                _lastAutoRecordedBanner.value = AutoRecordedToast(
                    transactionId = txnId,
                    title = single.title.trim(),
                    amountCents = single.amountCents,
                    currencyCode = single.currencyCode,
                    fromAccountName = accById[single.fromAccountId]?.name ?: "",
                    toAccountName = accById[single.toAccountId]?.name ?: "",
                    confidence = single.confidence
                )
            } else {
                for (p in result.proposals) {
                    repository.savePendingProposal(p)
                }
                repository.updateVoiceMemo(
                    memo.copy(status = VoiceMemoStatus.PROCESSED, errorMessage = null)
                )
            }
        } else {
            val errMsg = result.errorMessage(lang) ?: "Could not parse input."
            AppDebugLog.w(
                "SmartParser",
                "Could not parse '${memo.text.take(48)}' (${elapsedMs}ms): $errMsg"
            )
            repository.updateVoiceMemo(
                memo.copy(status = VoiceMemoStatus.FAILED, errorMessage = errMsg)
            )
        }
    }

    fun updateVoiceMemo(memo: VoiceMemo) {
        viewModelScope.launch {
            repository.updateVoiceMemo(memo)
            if (memo.status == VoiceMemoStatus.PENDING || memo.status == VoiceMemoStatus.FAILED) {
                parseAndStoreMemo(memo.copy(status = VoiceMemoStatus.PENDING, errorMessage = null), _language.value)
            }
            GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun deleteVoiceMemo(id: String) {
        viewModelScope.launch {
            repository.deleteVoiceMemo(id)
            GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun clearProcessedVoiceMemos() {
        viewModelScope.launch {
            repository.clearProcessedVoiceMemos()
            GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun retryFailedMemo(memo: VoiceMemo) {
        viewModelScope.launch {
            parseAndStoreMemo(memo.copy(status = VoiceMemoStatus.PENDING, errorMessage = null), _language.value)
            GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun reparsePendingVoiceMemos() {
        viewModelScope.launch {
            val pendingMemos = repository.getPendingVoiceMemos()
            val lang = _language.value
            for (memo in pendingMemos) {
                parseAndStoreMemo(memo, lang)
            }
            GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        }
    }

    // --- Confirm Widget Actions (Individual & Batch) ---
    fun updateProposal(proposal: PendingAiProposal) {
        viewModelScope.launch {
            repository.updatePendingProposal(proposal)
        }
    }

    fun toggleProposalSelection(proposal: PendingAiProposal) {
        viewModelScope.launch {
            repository.updatePendingProposal(proposal.copy(isSelected = !proposal.isSelected))
        }
    }

    fun acceptProposal(proposal: PendingAiProposal) {
        viewModelScope.launch {
            if (repository.acceptProposal(proposal)) {
                markActiveBookDirty()
            }
        }
    }

    fun denyProposal(proposalId: String) {
        viewModelScope.launch {
            repository.deletePendingProposal(proposalId)
        }
    }

    fun acceptSelectedProposals() {
        viewModelScope.launch {
            val selected = pendingProposals.value.filter { it.isSelected }
            if (selected.isNotEmpty() && repository.acceptProposalsBatch(selected) > 0) {
                markActiveBookDirty()
            }
        }
    }

    fun denySelectedProposals() {
        viewModelScope.launch {
            val selected = pendingProposals.value.filter { it.isSelected }
            for (p in selected) {
                repository.deletePendingProposal(p.id)
            }
        }
    }

    fun acceptAllProposals() {
        viewModelScope.launch {
            val all = pendingProposals.value
            if (all.isNotEmpty() && repository.acceptProposalsBatch(all) > 0) {
                markActiveBookDirty()
            }
        }
    }

    fun denyAllProposals() {
        viewModelScope.launch {
            repository.deleteAllPendingProposals()
        }
    }

    // --- Accounts & Ledger CRUD ---
    fun saveAccount(account: Account) {
        viewModelScope.launch {
            repository.saveAccount(account)
            markActiveBookDirty()
        }
    }

    fun deleteAccount(
        accountId: String,
        onResult: ((com.example.data.repository.AccountDeleteResult) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = repository.deleteAccount(accountId)
            when (result) {
                is com.example.data.repository.AccountDeleteResult.Deleted -> {
                    markActiveBookDirty()
                }
                is com.example.data.repository.AccountDeleteResult.BlockedHasChildren -> {
                    _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                        "\"${result.accountName}\" altında ${result.childCount} alt hesap var. Önce alt hesapları silin veya taşıyın."
                    } else {
                        "\"${result.accountName}\" has ${result.childCount} sub-account(s). Delete or move them first."
                    }
                }
                com.example.data.repository.AccountDeleteResult.NotFound -> Unit
            }
            onResult?.invoke(result)
        }
    }

    fun saveTransaction(
        id: String = GnuCashRepository.newGnuCashGuid(),
        title: String,
        timestamp: Long,
        note: String,
        fromAccountId: String,
        toAccountId: String,
        amountCents: Long,
        currencyCode: String = _inputCurrency.value,
        transactionNumber: String = "",
        amountMicros: Long = 0L
    ) {
        viewModelScope.launch {
            try {
                repository.saveSimpleTransfer(
                    id = id,
                    title = title,
                    timestamp = timestamp,
                    note = note,
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    amountCents = amountCents,
                    currencyCode = currencyCode,
                    transactionNumber = transactionNumber,
                    amountMicros = amountMicros
                )
                markActiveBookDirty()
            } catch (e: IllegalArgumentException) {
                AppDebugLog.w("Ledger", "Rejected invalid transfer: ${e.message}")
                _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                    "Geçersiz işlem: tutar pozitif olmalı ve kaynak/hedef hesaplar farklı olmalıdır."
                } else {
                    "Invalid transaction: amount must be positive and accounts must differ."
                }
            }
        }
    }

    fun saveMultiSplitTransaction(txn: TransactionWithSplits) {
        viewModelScope.launch {
            try {
                repository.saveTransaction(txn)
                markActiveBookDirty()
            } catch (e: IllegalArgumentException) {
                AppDebugLog.w("Ledger", "Rejected unbalanced split transaction: ${e.message}")
                _fileSyncNotice.value = if (_language.value == AppLanguage.TURKISH) {
                    "İşlem kaydedilemedi: borç ve alacak tutarları eşit olmalıdır."
                } else {
                    "Cannot save transaction: debits and credits must balance."
                }
            }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(transactionId)
            markActiveBookDirty()
        }
    }

    fun toggleReconciledState(split: Split) {
        viewModelScope.launch {
            val nextState = when (split.reconciledState) {
                "n" -> "c"
                "c" -> "y"
                else -> "n"
            }
            repository.updateSplitReconciledState(split.id, nextState)
            markActiveBookDirty()
        }
    }

    fun saveScheduledTransaction(sched: ScheduledTransaction) {
        viewModelScope.launch {
            repository.saveScheduledTransaction(sched)
        }
    }

    fun deleteScheduledTransaction(id: String) {
        viewModelScope.launch {
            repository.deleteScheduledTransaction(id)
        }
    }

    fun executeScheduledTransactionNow(id: String) {
        viewModelScope.launch {
            repository.executeScheduledTransaction(id)
            markActiveBookDirty()
        }
    }

    fun resetToDefaultLedger() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val activeId = _activeBook.value.id
            // Preserve a verified local safety snapshot before resetting the book
            withContext(Dispatchers.IO) {
                runCatching {
                    LedgerBackupManager.createSnapshot(
                        repository = repository,
                        filesDir = app.filesDir,
                        cacheDir = app.cacheDir,
                        bookId = activeId,
                        trigger = BackupTrigger.PRE_RESET
                    )
                }
            }
            repository.resetToDefaultData(_language.value, _activeBook.value.ledgerCurrency)
            unlinkDriveFile()
            refreshParserGroundingCache()
            refreshBackupsAndIntegrity(createDailyIfDue = false)
        }
    }

    suspend fun getExportString(format: ExportFormat): String {
        return repository.generateExport(format)
    }

    private fun getPeriodTimeRange(period: ReportPeriod): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        return when (period) {
            ReportPeriod.THIS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                val start = cal.timeInMillis
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                cal.set(Calendar.HOUR_OF_DAY, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                start to cal.timeInMillis
            }
            ReportPeriod.LAST_MONTH -> {
                cal.add(Calendar.MONTH, -1)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                val start = cal.timeInMillis
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                cal.set(Calendar.HOUR_OF_DAY, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                start to cal.timeInMillis
            }
            ReportPeriod.LAST_3_MONTHS -> {
                val end = System.currentTimeMillis()
                cal.add(Calendar.MONTH, -3)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.timeInMillis to end
            }
            ReportPeriod.LAST_6_MONTHS -> {
                val end = System.currentTimeMillis()
                cal.add(Calendar.MONTH, -6)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.timeInMillis to end
            }
            ReportPeriod.THIS_YEAR -> {
                cal.set(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                val start = cal.timeInMillis
                cal.set(Calendar.MONTH, Calendar.DECEMBER)
                cal.set(Calendar.DAY_OF_MONTH, 31)
                cal.set(Calendar.HOUR_OF_DAY, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                start to cal.timeInMillis
            }
            ReportPeriod.LAST_12_MONTHS -> {
                val end = System.currentTimeMillis()
                cal.add(Calendar.YEAR, -1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.timeInMillis to end
            }
            ReportPeriod.ALL_TIME -> 0L to Long.MAX_VALUE
            ReportPeriod.CUSTOM -> _customReportRange.value
        }
    }

    // --- Embedded MCP Server (Granular Permissions + Human Review / Auto-Accept + Foreground Service) ---

    private val mcpController: com.example.mcp.McpServiceController by lazy {
        com.example.mcp.McpServiceController.getInstance(getApplication())
    }

    private val mcpStore: com.example.mcp.McpStore
        get() = mcpController.store

    private val mcpToolEngine: com.example.mcp.McpToolEngine
        get() = mcpController.toolEngine

    private val mcpServer: com.example.mcp.EmbeddedMcpHttpServer
        get() = mcpController.server

    private val mcpBridge: com.example.mcp.McpLedgerBridge by lazy {
        object : com.example.mcp.McpLedgerBridge {
            override fun getActiveBookName(): String = _activeBook.value.name
            override fun getBaseCurrency(): String = _baseCurrency.value
            override fun getLedgerCurrency(): String = _activeBook.value.ledgerCurrency
            override fun isAppLocked(): Boolean = _isLocked.value
            override fun getAccounts(): List<Account> = flatAccounts.value
            override fun getAccountFullPathMap(): Map<String, String> = accountLookups.value.fullPathMap
            override fun getTransactions(): List<TransactionWithSplits> = allTransactions.value
            override fun getScheduledTransactions(): List<ScheduledTransaction> = scheduledTransactions.value
            override fun getRatesMap(): Map<String, Double> = ratesMap.value
            override fun getTotalAssetsCents(): Long = totalAssets.value
            override fun getTotalLiabilitiesCents(): Long = totalLiabilities.value
            override fun getNetWorthCents(): Long = netWorth.value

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
                val id = GnuCashRepository.newGnuCashGuid()
                repository.saveSimpleTransfer(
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
                markActiveBookDirty()
                return id
            }

            override suspend fun updateTransaction(txn: TransactionWithSplits) {
                repository.saveTransaction(txn)
                markActiveBookDirty()
            }

            override suspend fun updateSplitReconciledState(splitId: String, state: String) {
                repository.updateSplitReconciledState(splitId, state)
                markActiveBookDirty()
            }

            override suspend fun deleteTransaction(transactionId: String): Boolean {
                repository.deleteTransaction(transactionId)
                markActiveBookDirty()
                return true
            }

            override suspend fun createAccount(account: Account): String {
                val id = if (account.id.isBlank()) GnuCashRepository.newGnuCashGuid() else account.id
                repository.saveAccount(account.copy(id = id))
                markActiveBookDirty()
                return id
            }

            override suspend fun deleteAccount(accountId: String): String {
                return when (repository.deleteAccount(accountId)) {
                    is com.example.data.repository.AccountDeleteResult.Deleted -> {
                        markActiveBookDirty()
                        "deleted"
                    }
                    is com.example.data.repository.AccountDeleteResult.BlockedHasChildren -> "blocked_has_children"
                    com.example.data.repository.AccountDeleteResult.NotFound -> "not_found"
                }
            }
        }
    }

    init {
        mcpController.attachBridge(mcpBridge)
        if (mcpStore.config.value.enabled) {
            viewModelScope.launch(Dispatchers.IO) {
                mcpController.ensureRunningIfEnabled(getApplication())
            }
        }
    }

    val mcpConfig: StateFlow<com.example.mcp.McpServerConfig>
        get() = mcpController.config

    val mcpRuntimeState: StateFlow<com.example.mcp.McpServerRuntimeState>
        get() = mcpController.runtimeState

    val mcpPendingActions: StateFlow<List<com.example.mcp.McpPendingAction>>
        get() = mcpController.pendingActions

    val mcpAuditLog: StateFlow<List<com.example.mcp.McpAuditEntry>>
        get() = mcpController.auditLog

    fun setMcpServerEnabled(enabled: Boolean) {
        mcpStore.updateConfig { it.copy(enabled = enabled) }
        viewModelScope.launch(Dispatchers.IO) {
            if (enabled) {
                mcpController.startServer(getApplication())
            } else {
                mcpController.stopServer(getApplication(), disableInConfig = true)
            }
        }
    }

    fun setMcpBindMode(mode: com.example.mcp.McpBindMode) {
        mcpStore.updateConfig { it.copy(bindMode = mode) }
        viewModelScope.launch(Dispatchers.IO) {
            mcpController.restartIfRunning(getApplication())
        }
    }

    fun setMcpPort(port: Int) {
        val valid = port.coerceIn(
            com.example.mcp.McpServerConfig.MIN_PORT,
            com.example.mcp.McpServerConfig.MAX_PORT
        )
        mcpStore.updateConfig { it.copy(port = valid) }
        viewModelScope.launch(Dispatchers.IO) {
            mcpController.restartIfRunning(getApplication())
        }
    }

    fun setMcpKeepAwakeWithWakeLock(keepAwake: Boolean) {
        mcpStore.updateConfig { it.copy(keepAwakeWithWakeLock = keepAwake) }
        mcpController.refreshBackgroundService(getApplication())
    }

    fun setMcpCapabilityPolicy(
        capability: com.example.mcp.McpCapability,
        policy: com.example.mcp.McpAccessPolicy
    ) {
        if (policy !in capability.allowedPolicies()) return
        mcpStore.updateConfig { cfg ->
            cfg.copy(policies = cfg.policies + (capability to policy))
        }
    }

    fun applyMcpSafetyPreset(preset: com.example.mcp.McpSafetyPreset) {
        mcpStore.updateConfig { it.withPreset(preset) }
    }

    fun setMcpAutoAcceptCapCents(capCents: Long) {
        mcpStore.updateConfig { it.copy(autoAcceptMaxAmountCents = capCents.coerceAtLeast(0L)) }
    }

    fun setMcpProtectHiddenAccounts(protect: Boolean) {
        mcpStore.updateConfig { it.copy(protectHiddenAccounts = protect) }
    }

    fun setMcpPauseWhenAppLocked(pause: Boolean) {
        mcpStore.updateConfig { it.copy(pauseWhenAppLocked = pause) }
    }

    fun rotateMcpBearerToken() {
        mcpStore.rotateBearerToken()
        mcpServer.invalidateAllSessions()
        mcpStore.recordAudit(
            method = "security/rotate_token",
            clientLabel = "Local User",
            outcome = com.example.mcp.McpAuditOutcome.EXECUTED,
            summary = "Bearer token rotated; active sessions invalidated"
        )
    }

    fun approveMcpAction(actionId: String) {
        viewModelScope.launch {
            mcpToolEngine.approvePendingAction(actionId)
        }
    }

    fun rejectMcpAction(actionId: String) {
        val reason = if (_language.value == AppLanguage.TURKISH) {
            "Kullanıcı tarafından reddedildi"
        } else {
            "Rejected by user"
        }
        mcpToolEngine.rejectPendingAction(actionId, reason)
    }

    fun approveAllMcpActions() {
        viewModelScope.launch {
            val pending = mcpStore.pendingActions.value
                .filter { it.status == com.example.mcp.McpActionStatus.PENDING }
            for (action in pending) {
                mcpToolEngine.approvePendingAction(action.id)
            }
        }
    }

    fun rejectAllMcpActions() {
        val reason = if (_language.value == AppLanguage.TURKISH) {
            "Toplu olarak reddedildi"
        } else {
            "Batch rejected by user"
        }
        val pending = mcpStore.pendingActions.value
            .filter { it.status == com.example.mcp.McpActionStatus.PENDING }
        for (action in pending) {
            mcpToolEngine.rejectPendingAction(action.id, reason)
        }
    }

    fun clearResolvedMcpActions() {
        mcpStore.clearResolvedActions()
    }

    fun clearMcpAuditLog() {
        mcpStore.clearAuditLog()
    }

    fun refreshMcpNetworkInfo() {
        mcpServer.refreshLanIp()
    }

    /**
     * Runs a safe in-app MCP self-test tool call so users can verify their current
     * Human Review vs Auto-Accept vs Deny policy immediately without an external client.
     */
    fun runMcpAgentSelfTest(onOutcome: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val postable = accountLookups.value.postableAccounts.filterNot { it.isHidden }
            val assetAcc = postable.firstOrNull { it.type == AccountType.ASSET } ?: postable.firstOrNull()
            val expenseAcc = postable.firstOrNull { it.type == AccountType.EXPENSE && it.id != assetAcc?.id }
                ?: postable.firstOrNull { it.id != assetAcc?.id }

            val isTr = _language.value == AppLanguage.TURKISH
            if (assetAcc == null || expenseAcc == null) {
                withContext(Dispatchers.Main) {
                    onOutcome(
                        if (isTr) "Test için en az 2 kayıt yapılabilir hesap gerekli."
                        else "At least 2 postable accounts are needed for self-test."
                    )
                }
                return@launch
            }

            val reqJson = com.example.mcp.McpJsonObj().apply {
                put("jsonrpc", "2.0")
                put("id", "selftest-${System.currentTimeMillis()}")
                put("method", "tools/call")
                put(
                    "params",
                    com.example.mcp.McpJsonObj().apply {
                        put("name", "create_transaction")
                        put(
                            "arguments",
                            com.example.mcp.McpJsonObj().apply {
                                put("title", if (isTr) "MCP Test İşlemi (Kahve)" else "MCP Test Transaction (Coffee)")
                                put("amount", 45.0)
                                put("currency", _activeBook.value.ledgerCurrency)
                                put("fromAccount", assetAcc.id)
                                put("toAccount", expenseAcc.id)
                                put("note", "Embedded MCP self-test")
                            }
                        )
                    }
                )
            }.toJsonString()

            val res = mcpToolEngine.handleJsonRpc(reqJson, clientLabel = "MCP Self-Test")
            val msg = runCatching {
                val obj = com.example.mcp.McpJsonObj.parse(res.responseJson ?: "{}")
                if (obj.has("error")) {
                    val errMsg = obj.getObject("error").optString("message", "Denied")
                    if (isTr) "Engellendi: $errMsg" else "Blocked: $errMsg"
                } else {
                    val structured = obj.optObject("result")?.optObject("structuredContent")
                    when (structured?.optString("status")) {
                        "pending_human_review" ->
                            if (isTr) "İnsan Onayı kuyruğuna alındı (Onay sekmesini kontrol edin)"
                            else "Queued for Human Review (check Review tab)"
                        "executed" ->
                            if (isTr) "Otomatik kabul ile deftere işlendi"
                            else "Auto-accepted and posted to ledger"
                        else ->
                            if (isTr) "MCP çağrısı tamamlandı" else "MCP call completed"
                    }
                }
            }.getOrDefault(if (isTr) "Test tamamlandı" else "Self-test completed")

            withContext(Dispatchers.Main) {
                onOutcome(msg)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Detach the ViewModel bridge without stopping the MCP server;
        // McpForegroundService keeps the server alive in the background until explicitly stopped.
        mcpController.detachBridge(mcpBridge)
    }
}
