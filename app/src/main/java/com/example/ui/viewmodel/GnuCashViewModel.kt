package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AppDebugLog
import com.example.ai.GiantWakePolicy
import com.example.ai.HybridRouteDecision
import com.example.ai.HybridVoiceRouter
import com.example.ai.ImportedModelInfo
import com.example.ai.LlmBackendChoice
import com.example.ai.LlmEngineState
import com.example.ai.LocalLlmEngine
import android.provider.OpenableColumns
import com.example.data.fx.ExchangeRateService
import com.example.data.importexport.GnuCashImportSummary
import com.example.data.importexport.GnuCashImporter
import com.example.data.importexport.ImportMode
import com.example.data.importexport.ImportPhase
import com.example.data.local.AppDatabase
import com.example.data.local.HistoricalRateEntity
import com.example.data.repository.ExportFormat
import com.example.data.repository.ExportPhase
import com.example.data.repository.ExportPreviewResult
import com.example.data.repository.GnuCashExportSummary
import com.example.data.repository.GnuCashRepository
import com.example.ui.reports.ReportAnalytics
import com.example.ui.reports.ReportsDashboardState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import com.example.model.Account
import com.example.model.AccountType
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
import kotlinx.coroutines.Job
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

enum class AppScreen {
    VOICE_AI,
    ACCOUNTS,
    LEDGER,
    REPORTS,
    SETTINGS,
    AI_DIAGNOSTICS,
    ACCOUNT_REGISTER
}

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
    ALL_TIME
}

data class CategoryExpense(
    val accountName: String,
    val amountCents: Long,
    val percentage: Float,
    val colorHex: String
)

data class MonthlyBar(
    val monthName: String,
    val incomeCents: Long,
    val expenseCents: Long
)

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
    data class Error(val message: String) : LedgerExportState()
}

class GnuCashViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = GnuCashRepository(database.gnuCashDao(), database)
    private val localLlmEngine = LocalLlmEngine(application)
    private val sharedPrefs = application.getSharedPreferences("gnucash_prefs", Context.MODE_PRIVATE)

    private var batchJob: Job? = null
    private var modelTransferJob: Job? = null

    private val _ledgerImportState = MutableStateFlow<LedgerImportState>(LedgerImportState.Idle)
    val ledgerImportState: StateFlow<LedgerImportState> = _ledgerImportState.asStateFlow()

    private val _ledgerExportState = MutableStateFlow<LedgerExportState>(LedgerExportState.Idle)
    val ledgerExportState: StateFlow<LedgerExportState> = _ledgerExportState.asStateFlow()

    // Language (Main = Turkish / Türkiye)
    private val _language = MutableStateFlow(
        AppLanguage.fromCode(sharedPrefs.getString("app_language", AppLanguage.TURKISH.code))
    )
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    // Base Reporting Currency (Main = TRY)
    private val _baseCurrency = MutableStateFlow(
        SupportedCurrencies.normalizeCode(sharedPrefs.getString("base_currency", SupportedCurrencies.DEFAULT_CODE))
    )
    val baseCurrency: StateFlow<String> = _baseCurrency.asStateFlow()

    // Navigation
    private val _currentScreen = MutableStateFlow(AppScreen.VOICE_AI)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _selectedAccountId = MutableStateFlow<String?>(null)
    val selectedAccountId: StateFlow<String?> = _selectedAccountId.asStateFlow()

    // Passcode security
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _currentPin = MutableStateFlow<String?>(null)
    val currentPin: StateFlow<String?> = _currentPin.asStateFlow()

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

    private val _reportCategoryMode = MutableStateFlow(0) // 0 = Expense, 1 = Income
    private val _reportSelectedCategoryId = MutableStateFlow<String?>(null)
    private val _reportInspectedAccountId = MutableStateFlow("")

    // Hybrid Router & UX Preferences
    private val _fastBrainEnabled = MutableStateFlow(
        sharedPrefs.getBoolean("fast_brain_enabled", true)
    )
    val fastBrainEnabled: StateFlow<Boolean> = _fastBrainEnabled.asStateFlow()

    private val _giantWakePolicy = MutableStateFlow(
        runCatching {
            GiantWakePolicy.valueOf(
                sharedPrefs.getString("giant_wake_policy", GiantWakePolicy.MANUAL_BATCH.name)
                    ?: GiantWakePolicy.MANUAL_BATCH.name
            )
        }.getOrDefault(GiantWakePolicy.MANUAL_BATCH)
    )
    val giantWakePolicy: StateFlow<GiantWakePolicy> = _giantWakePolicy.asStateFlow()

    private val _autoRecordHighConfidence = MutableStateFlow(
        sharedPrefs.getBoolean("auto_record_high_conf", false)
    )
    val autoRecordHighConfidence: StateFlow<Boolean> = _autoRecordHighConfidence.asStateFlow()

    // Incremental Export Tracking
    private val _lastExportTimestampMs = MutableStateFlow(
        sharedPrefs.getLong("last_export_ts", 0L)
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

    // Local LLM Engine Flows
    val llmState: StateFlow<LlmEngineState> = localLlmEngine.state
    val importedModel: StateFlow<ImportedModelInfo?> = localLlmEngine.modelInfo
    val llmBackend: StateFlow<LlmBackendChoice> = localLlmEngine.backend
    val savedHfToken: StateFlow<String> = localLlmEngine.savedHfToken
    val debugLogCount: StateFlow<Int> = AppDebugLog.entriesCount

    // Learned Merchant Memory & Historical FX
    val merchantRulesCount: StateFlow<Int> = repository.merchantRulesFlow
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val historicalRates: StateFlow<List<HistoricalRateEntity>> = repository.historicalRatesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Exchange Rates
    val exchangeRates: StateFlow<List<ExchangeRate>> = repository.exchangeRatesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ratesMap: StateFlow<Map<String, Double>> = exchangeRates
        .map { list ->
            if (list.isEmpty()) SupportedCurrencies.ALL.associate { it.code to it.defaultRateToTry }
            else list.associate { it.currencyCode to it.rateToTry }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            SupportedCurrencies.ALL.associate { it.code to it.defaultRateToTry }
        )

    // Repository Flows
    val accountsTree: StateFlow<List<Account>> = repository.observeAccountsTree(_baseCurrency)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val flatAccounts: StateFlow<List<Account>> = repository.observeFlatAccounts(_baseCurrency)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTransactions: StateFlow<List<TransactionWithSplits>> = repository.transactionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val newTransactionsSinceLastExport: StateFlow<Int> = combine(
        allTransactions,
        _lastExportTimestampMs
    ) { txns, lastExportTs ->
        if (lastExportTs <= 0L) txns.size else txns.count { it.timestamp > lastExportTs }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val scheduledTransactions: StateFlow<List<ScheduledTransaction>> = repository.scheduledTransactionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceMemos: StateFlow<List<VoiceMemo>> = repository.voiceMemosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingProposals: StateFlow<List<PendingAiProposal>> = repository.pendingProposalsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Background-Computed Rich Reports Dashboard (0 main-thread math, uses historical FX snapshots)
    private data class ReportFilterTuple(
        val period: ReportPeriod,
        val categoryMode: Int,
        val selectedCategoryId: String?,
        val inspectedAccountId: String,
        val baseCurrency: String,
        val language: AppLanguage
    )

    private val reportFilterFlow = combine(
        _reportPeriod,
        _reportCategoryMode,
        _reportSelectedCategoryId,
        _reportInspectedAccountId,
        combine(_baseCurrency, _language) { bc, lang -> bc to lang }
    ) { period, catMode, selCat, inspAcc, (bc, lang) ->
        ReportFilterTuple(period, catMode, selCat, inspAcc, bc, lang)
    }

    val reportsDashboardState: StateFlow<ReportsDashboardState> = combine(
        allTransactions,
        flatAccounts,
        ratesMap,
        historicalRates,
        reportFilterFlow
    ) { txns, accounts, rates, histRates, filters ->
        val inspectable = accounts
            .filter { !it.isPlaceholder && !it.isHidden }
            .sortedWith(compareBy<Account> { it.type.ordinal }.thenByDescending { abs(it.totalBalanceBaseCents) })

        val resolvedInspectedId = filters.inspectedAccountId.takeIf { id ->
            id.isNotBlank() && inspectable.any { it.id == id }
        } ?: inspectable.firstOrNull { it.type == AccountType.ASSET }?.id
            ?: inspectable.firstOrNull()?.id.orEmpty()

        val inspectedAcc = inspectable.firstOrNull { it.id == resolvedInspectedId }
        val range = ReportAnalytics.resolvePeriodRange(filters.period, txns)
        val targetType = if (filters.categoryMode == 0) AccountType.EXPENSE else AccountType.INCOME

        val cashFlow = ReportAnalytics.computeCashFlowSummary(txns, accounts, range, rates, filters.baseCurrency, histRates)
        val netWorthSeries = ReportAnalytics.computeNetWorthSeries(txns, accounts, filters.period, range, rates, filters.baseCurrency, filters.language, histRates)
        val monthlyFlow = ReportAnalytics.computeMonthlyCashFlow(txns, accounts, filters.period, rates, filters.baseCurrency, filters.language, historicalRates = histRates)
        val categoryItems = ReportAnalytics.computeCategoryBreakdown(txns, accounts, targetType, range, rates, filters.baseCurrency, histRates)
        val topTxns = ReportAnalytics.computeTopTransactions(
            transactions = txns,
            accounts = accounts,
            targetType = targetType,
            range = range,
            ratesMap = rates,
            baseCurrency = filters.baseCurrency,
            filterCategoryAccountId = filters.selectedCategoryId,
            limit = 8,
            historicalRates = histRates
        )
        val accReport = inspectedAcc?.let { acc ->
            ReportAnalytics.computeAccountTimeSeries(
                account = acc,
                transactions = txns,
                accounts = accounts,
                period = filters.period,
                range = range,
                ratesMap = rates,
                baseCurrency = filters.baseCurrency,
                language = filters.language,
                historicalRates = histRates
            )
        }
        val movers = ReportAnalytics.computeAccountMovers(accounts, txns, range, rates, filters.baseCurrency, histRates)
        val currReport = ReportAnalytics.computeCurrencyAllocation(accounts, rates, filters.baseCurrency)

        ReportsDashboardState(
            isReady = true,
            period = filters.period,
            categoryMode = filters.categoryMode,
            selectedCategoryId = filters.selectedCategoryId,
            inspectedAccountId = resolvedInspectedId,
            inspectableAccounts = inspectable,
            cashFlow = cashFlow,
            netWorthSeries = netWorthSeries,
            monthlyFlow = monthlyFlow,
            categoryItems = categoryItems,
            topTransactions = topTxns,
            accountReport = accReport,
            accountMovers = movers,
            currencyReport = currReport,
            historicalRatesCount = histRates.size
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReportsDashboardState())

    // Filtered Transactions
    val filteredTransactions: StateFlow<List<TransactionWithSplits>> = combine(
        allTransactions,
        _txnSearchQuery,
        _txnFilterAccount
    ) { txns, query, filterAccId ->
        txns.filter { txn ->
            val matchesQuery = query.isBlank() ||
                txn.title.contains(query, ignoreCase = true) ||
                txn.note.contains(query, ignoreCase = true) ||
                txn.transactionNumber.contains(query, ignoreCase = true) ||
                txn.currencyCode.contains(query, ignoreCase = true)

            val matchesAccount = filterAccId == null || txn.splits.any { it.accountId == filterAccId }
            matchesQuery && matchesAccount
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Balance Sheet in Base Currency
    val totalAssets: StateFlow<Long> = accountsTree
        .map { accounts -> accounts.filter { it.type == AccountType.ASSET }.sumOf { it.totalBalanceBaseCents } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val totalLiabilities: StateFlow<Long> = accountsTree
        .map { accounts -> accounts.filter { it.type == AccountType.LIABILITY }.sumOf { it.totalBalanceBaseCents } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val netWorth: StateFlow<Long> = combine(totalAssets, totalLiabilities) { assets, liabilities ->
        assets - liabilities
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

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
                if (acc != null && acc.type == AccountType.EXPENSE && split.type == SplitType.DEBIT) {
                    val converted = CurrencyUtils.convertCents(split.amountCents, split.currencyCode, baseCurr, rates)
                    expenseSums[acc.name] = expenseSums.getOrDefault(acc.name, 0L) + converted
                    totalExp += converted
                }
            }
        }

        val colors = listOf("#C62828", "#E65100", "#F57C00", "#D81B60", "#6A1B9A", "#00838F", "#2E7D32")
        expenseSums.entries.sortedByDescending { it.value }.mapIndexed { idx, entry ->
            val pct = if (totalExp > 0L) entry.value.toFloat() / totalExp.toFloat() else 0f
            CategoryExpense(
                accountName = entry.key,
                amountCents = entry.value,
                percentage = pct,
                colorHex = colors[idx % colors.size]
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val periodIncome: StateFlow<Long> = combine(
        allTransactions,
        flatAccounts,
        _reportPeriod,
        ratesMap,
        _baseCurrency
    ) { txns, accounts, period, rates, baseCurr ->
        val range = getPeriodTimeRange(period)
        val filteredTxns = txns.filter { it.timestamp in range.first..range.second }
        val accMap = accounts.associateBy { it.id }
        var sum = 0L
        for (txn in filteredTxns) {
            for (split in txn.splits) {
                val acc = accMap[split.accountId]
                if (acc != null && acc.type == AccountType.INCOME && split.type == SplitType.CREDIT) {
                    sum += CurrencyUtils.convertCents(split.amountCents, split.currencyCode, baseCurr, rates)
                }
            }
        }
        sum
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val periodExpenses: StateFlow<Long> = combine(
        allTransactions,
        flatAccounts,
        _reportPeriod,
        ratesMap,
        _baseCurrency
    ) { txns, accounts, period, rates, baseCurr ->
        val range = getPeriodTimeRange(period)
        val filteredTxns = txns.filter { it.timestamp in range.first..range.second }
        val accMap = accounts.associateBy { it.id }
        var sum = 0L
        for (txn in filteredTxns) {
            for (split in txn.splits) {
                val acc = accMap[split.accountId]
                if (acc != null && acc.type == AccountType.EXPENSE && split.type == SplitType.DEBIT) {
                    sum += CurrencyUtils.convertCents(split.amountCents, split.currencyCode, baseCurr, rates)
                }
            }
        }
        sum
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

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

            val monthTxns = txns.filter { it.timestamp in startMs..endMs }
            var inc = 0L
            var exp = 0L
            for (t in monthTxns) {
                for (s in t.splits) {
                    val a = accMap[s.accountId]
                    if (a != null) {
                        val converted = CurrencyUtils.convertCents(s.amountCents, s.currencyCode, baseCurr, rates)
                        if (a.type == AccountType.INCOME && s.type == SplitType.CREDIT) inc += converted
                        if (a.type == AccountType.EXPENSE && s.type == SplitType.DEBIT) exp += converted
                    }
                }
            }
            bars.add(MonthlyBar(monthNames[c.get(Calendar.MONTH)], inc, exp))
        }
        bars
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        val savedPin = sharedPrefs.getString("app_pin", null)
        _currentPin.value = savedPin
        if (!savedPin.isNullOrBlank()) {
            _isLocked.value = true
        }

        viewModelScope.launch {
            repository.initializeIfNeeded(_language.value)
        }
    }

    override fun onCleared() {
        super.onCleared()
        batchJob?.cancel()
        localLlmEngine.releaseOnDestroy()
    }

    // --- Navigation & Preferences ---
    fun navigateTo(screen: AppScreen) {
        _currentScreen.value = screen
    }

    fun openAccountRegister(accountId: String) {
        _selectedAccountId.value = accountId
        _currentScreen.value = AppScreen.ACCOUNT_REGISTER
    }

    fun setLanguage(lang: AppLanguage) {
        _language.value = lang
        sharedPrefs.edit().putString("app_language", lang.code).apply()
        GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
    }

    fun setBaseCurrency(code: String) {
        val normalized = SupportedCurrencies.normalizeCode(code)
        _baseCurrency.value = normalized
        sharedPrefs.edit().putString("base_currency", normalized).apply()
    }

    fun updateExchangeRates(rates: Map<String, Double>) {
        viewModelScope.launch {
            repository.updateExchangeRates(rates, source = "MANUAL")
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

    fun setFastBrainEnabled(enabled: Boolean) {
        _fastBrainEnabled.value = enabled
        sharedPrefs.edit().putBoolean("fast_brain_enabled", enabled).apply()
        AppDebugLog.i("HybridRouter", "Fast Brain toggled: enabled=$enabled")
    }

    fun setGiantWakePolicy(policy: GiantWakePolicy) {
        _giantWakePolicy.value = policy
        sharedPrefs.edit().putString("giant_wake_policy", policy.name).apply()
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
        if (pin == _currentPin.value) {
            _isLocked.value = false
            return true
        }
        return false
    }

    fun setPin(newPin: String?) {
        _currentPin.value = newPin
        sharedPrefs.edit().putString("app_pin", newPin).apply()
        if (newPin == null) {
            _isLocked.value = false
        }
    }

    fun lockApp() {
        if (!_currentPin.value.isNullOrBlank()) {
            _isLocked.value = true
        }
    }

    // --- Local LLM Lifecycle & Voice Inbox ---
    fun importModelFromUri(uri: Uri) {
        modelTransferJob?.cancel()
        modelTransferJob = viewModelScope.launch {
            localLlmEngine.importModelFromUri(uri)
        }
    }

    fun downloadHfModel(downloadUrl: String, fileName: String, hfToken: String? = null) {
        modelTransferJob?.cancel()
        modelTransferJob = viewModelScope.launch {
            localLlmEngine.downloadModelFromUrl(downloadUrl, fileName, hfToken)
        }
    }

    fun cancelModelTransfer() {
        modelTransferJob?.cancel()
        modelTransferJob = null
    }

    fun removeImportedModel() {
        batchJob?.cancel()
        modelTransferJob?.cancel()
        viewModelScope.launch {
            localLlmEngine.removeImportedModel()
        }
    }

    fun setLlmBackend(choice: LlmBackendChoice) {
        localLlmEngine.setBackend(choice)
    }

    fun saveHfToken(token: String) {
        localLlmEngine.saveHfToken(token)
    }

    fun buildDebugLogReport(): String {
        return AppDebugLog.buildFullReport(
            context = getApplication(),
            importedModel = importedModel.value,
            llmBackend = llmBackend.value,
            llmStateLabel = llmState.value.toString(),
            hasHfToken = savedHfToken.value.isNotBlank()
        )
    }

    fun clearDebugLog() {
        AppDebugLog.clear()
    }

    // --- GnuCash Ledger File Import (.gnucash / .xml / .qif / .csv) ---
    fun importLedgerFromUri(uri: Uri, mode: ImportMode) {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            _ledgerImportState.value = LedgerImportState.Importing(
                phase = ImportPhase.READING,
                progress = 0.02f,
                elapsedMs = 0L
            )
            try {
                val app = getApplication<Application>()
                val (fileName, fileSize) = queryFileMetadata(app, uri)
                AppDebugLog.i("Import", "Starting import: file=${fileName ?: uri.lastPathSegment}, bytes=$fileSize, mode=$mode")

                val parsedBook = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        GnuCashImporter.parseStream(
                            inputStream = stream,
                            fileName = fileName,
                            defaultCurrency = _baseCurrency.value,
                            totalBytesHint = fileSize,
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

                val summary = repository.importParsedBook(
                    book = parsedBook,
                    mode = mode,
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
                AppDebugLog.i(
                    "Import",
                    "Import done in ${summary.durationMs}ms: ${summary.accountsImported} acc, ${summary.transactionsImported} txn, ${summary.splitsImported} splits"
                )
                _ledgerImportState.value = LedgerImportState.Success(summary)
            } catch (e: Exception) {
                AppDebugLog.e("Import", "Import failed: ${e.message}", e)
                _ledgerImportState.value = LedgerImportState.Error(
                    e.localizedMessage ?: "Failed to import GnuCash file."
                )
            }
        }
    }

    fun clearLedgerImportState() {
        _ledgerImportState.value = LedgerImportState.Idle
    }

    // --- Streaming File Export (.gnucash / .xml / .qif / .csv) ---
    fun exportLedgerToUri(uri: Uri, format: ExportFormat, incrementalOnly: Boolean = false) {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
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
                AppDebugLog.i("Export", "Starting streaming export: format=$format, incremental=$incrementalOnly, sinceTs=$sinceTs, uri=$uri")
                val summary = withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        repository.exportToStream(
                            format = format,
                            outputStream = out,
                            sinceTimestampMs = sinceTs,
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
                    } ?: throw IllegalStateException("Cannot open destination file for writing.")
                }
                val finishedAt = System.currentTimeMillis()
                _lastExportTimestampMs.value = finishedAt
                sharedPrefs.edit().putLong("last_export_ts", finishedAt).apply()
                AppDebugLog.i(
                    "Export",
                    "Export done in ${summary.durationMs}ms: ${summary.bytesWritten} bytes, ${summary.transactionsExported} txns"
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
     * Two-Tier Hybrid Router entry point:
     * Tier 1 ("Fast Brain" — 0 MB RAM, ~2ms) tries to parse clear single transactions using
     * Learned Merchant Memory + Chart-of-Accounts scoring.
     * Tier 2 ("The Giant" — Local LLM) is only called when the note is complex/ambiguous,
     * governed by the user's [giantWakePolicy].
     */
    fun addVoiceMemo(text: String) {
        viewModelScope.launch {
            val lang = _language.value
            val createdMemo = repository.addVoiceMemo(text, lang.code) ?: return@launch

            if (!_fastBrainEnabled.value) {
                AppDebugLog.i(
                    "HybridRouter",
                    "Fast Brain disabled — queued '${createdMemo.text.take(40)}' directly for Local LLM"
                )
                if (_giantWakePolicy.value == GiantWakePolicy.AUTO_WAKE_ON_COMPLEX && importedModel.value != null) {
                    wakeAndProcessVoiceQueue()
                }
                GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
                return@launch
            }

            val accountsSnapshot = repository.getAllAccountsSnapshot()
            val merchantRules = repository.getAllMerchantRules()
            val usageCounts = repository.getAccountUsageCounts()

            val decision = withContext(Dispatchers.Default) {
                HybridVoiceRouter.route(
                    memoId = createdMemo.id,
                    text = createdMemo.text,
                    accounts = accountsSnapshot,
                    merchantRules = merchantRules,
                    accountUsageCounts = usageCounts,
                    defaultCurrency = _baseCurrency.value,
                    language = lang
                )
            }

            when (decision) {
                is HybridRouteDecision.InstantProposal -> {
                    val p = decision.proposal
                    AppDebugLog.i(
                        "HybridRouter",
                        "Fast Brain handled '${createdMemo.text.take(40)}' (conf=${"%.2f".format(p.confidence)}, memory=${decision.matchedMemory})"
                    )
                    if (_autoRecordHighConfidence.value && decision.isHighConfidence) {
                        val txnId = UUID.randomUUID().toString()
                        repository.saveSimpleTransfer(
                            id = txnId,
                            title = p.title,
                            timestamp = p.createdAt,
                            note = p.note.ifBlank { p.sourceText },
                            fromAccountId = p.fromAccountId,
                            toAccountId = p.toAccountId,
                            amountCents = p.amountCents,
                            currencyCode = p.currencyCode
                        )
                        repository.updateVoiceMemo(
                            createdMemo.copy(status = VoiceMemoStatus.PROCESSED, errorMessage = null)
                        )
                        val accById = accountsSnapshot.associateBy { it.id }
                        _lastAutoRecordedBanner.value = AutoRecordedToast(
                            transactionId = txnId,
                            title = p.title,
                            amountCents = p.amountCents,
                            currencyCode = p.currencyCode,
                            fromAccountName = accById[p.fromAccountId]?.name ?: "",
                            toAccountName = accById[p.toAccountId]?.name ?: "",
                            confidence = p.confidence
                        )
                    } else {
                        repository.savePendingProposal(p)
                        repository.updateVoiceMemo(
                            createdMemo.copy(status = VoiceMemoStatus.PROCESSED, errorMessage = null)
                        )
                    }
                }
                is HybridRouteDecision.EscalateToGiant -> {
                    val reasonText = decision.explanation(lang)
                    AppDebugLog.i(
                        "HybridRouter",
                        "Escalated '${createdMemo.text.take(40)}' to Giant LLM: ${decision.reason.name}"
                    )
                    repository.updateVoiceMemo(
                        createdMemo.copy(
                            status = VoiceMemoStatus.PENDING,
                            errorMessage = reasonText
                        )
                    )
                    if (_giantWakePolicy.value == GiantWakePolicy.AUTO_WAKE_ON_COMPLEX && importedModel.value != null) {
                        wakeAndProcessVoiceQueue()
                    }
                }
            }
            GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun updateVoiceMemo(memo: VoiceMemo) {
        viewModelScope.launch {
            repository.updateVoiceMemo(memo)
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
            repository.updateVoiceMemo(memo.copy(status = VoiceMemoStatus.PENDING, errorMessage = null))
            GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        }
    }

    /**
     * Wakes up the local LLM, processes all pending daily voice memos one by one
     * according to the Chart of Accounts, creates Confirm Widgets, and puts the LLM back to sleep.
     */
    fun wakeAndProcessVoiceQueue() {
        if (batchJob?.isActive == true) return
        batchJob = viewModelScope.launch {
            val pendingMemos = repository.getPendingVoiceMemos()
            if (pendingMemos.isEmpty()) return@launch
            val accountsSnapshot = repository.getAllAccountsSnapshot()
            val usageCounts = repository.getAccountUsageCounts()
            val groundingBundle = repository.getLedgerGroundingBundle(exampleLimit = 800)
            val merchantRules = repository.getAllMerchantRules()

            localLlmEngine.wakeProcessAndSleep(
                memos = pendingMemos,
                accounts = accountsSnapshot,
                language = _language.value,
                defaultCurrency = _baseCurrency.value,
                accountUsageCounts = usageCounts,
                historicalExamples = groundingBundle.examples,
                merchantRules = merchantRules,
                accountKeywords = groundingBundle.accountKeywords,
                accountFlowRoles = groundingBundle.accountFlowRoles,
                onMemoProcessed = { memo, proposals ->
                    for (proposal in proposals) {
                        repository.savePendingProposal(proposal)
                    }
                    repository.updateVoiceMemo(
                        memo.copy(status = VoiceMemoStatus.PROCESSED, errorMessage = null)
                    )
                    GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
                },
                onMemoFailed = { memo, errMsg ->
                    repository.updateVoiceMemo(
                        memo.copy(status = VoiceMemoStatus.FAILED, errorMessage = errMsg)
                    )
                    GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
                }
            )
            GnuCashVoiceWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun putLlmToSleep() {
        batchJob?.cancel()
        viewModelScope.launch {
            localLlmEngine.sleepNow()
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
            repository.acceptProposal(proposal)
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
            if (selected.isNotEmpty()) {
                repository.acceptProposalsBatch(selected)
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
            if (all.isNotEmpty()) {
                repository.acceptProposalsBatch(all)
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
        }
    }

    fun deleteAccount(accountId: String) {
        viewModelScope.launch {
            repository.deleteAccount(accountId)
        }
    }

    fun saveTransaction(
        id: String = UUID.randomUUID().toString(),
        title: String,
        timestamp: Long,
        note: String,
        fromAccountId: String,
        toAccountId: String,
        amountCents: Long,
        currencyCode: String = _baseCurrency.value,
        transactionNumber: String = ""
    ) {
        viewModelScope.launch {
            repository.saveSimpleTransfer(
                id = id,
                title = title,
                timestamp = timestamp,
                note = note,
                fromAccountId = fromAccountId,
                toAccountId = toAccountId,
                amountCents = amountCents,
                currencyCode = currencyCode,
                transactionNumber = transactionNumber
            )
        }
    }

    fun saveMultiSplitTransaction(txn: TransactionWithSplits) {
        viewModelScope.launch {
            repository.saveTransaction(txn)
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(transactionId)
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
        }
    }

    fun resetToDefaultLedger() {
        viewModelScope.launch {
            repository.resetToDefaultData(_language.value)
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
        }
    }
}
