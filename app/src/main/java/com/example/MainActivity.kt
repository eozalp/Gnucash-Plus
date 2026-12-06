package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.importexport.ImportMode
import com.example.data.local.LedgerBook
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.AccountRegisterScreen
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.AiAndDiagnosticsScreen
import com.example.ui.screens.PasscodeScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ScheduledScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransactionEditorScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.screens.VoiceAiScreen
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashDarkBg
import com.example.ui.theme.GnuCashDarkCard
import com.example.ui.theme.GnuCashDarkDivider
import com.example.ui.theme.GnuCashDarkDrawer
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.GnuCashViewModel
import com.example.widget.GnuCashVoiceWidgetProvider
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: GnuCashViewModel by viewModels()
    private val focusInputTrigger = mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        when (intent?.getStringExtra(GnuCashVoiceWidgetProvider.EXTRA_WIDGET_ACTION)) {
            GnuCashVoiceWidgetProvider.ACTION_VOICE_CAPTURE -> {
                viewModel.navigateTo(AppScreen.VOICE_AI)
                focusInputTrigger.intValue += 1
                intent.removeExtra(GnuCashVoiceWidgetProvider.EXTRA_WIDGET_ACTION)
            }
            GnuCashVoiceWidgetProvider.ACTION_WAKE_AI -> {
                viewModel.navigateTo(AppScreen.VOICE_AI)
                viewModel.reparsePendingVoiceMemos()
                intent.removeExtra(GnuCashVoiceWidgetProvider.EXTRA_WIDGET_ACTION)
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWidgetIntent(intent)

        setContent {
            val currentLanguage by viewModel.language.collectAsStateWithLifecycle()
            val appStrings = remember(currentLanguage) { stringsFor(currentLanguage) }
            val isTr = currentLanguage == AppLanguage.TURKISH

            CompositionLocalProvider(LocalAppStrings provides appStrings) {
                MyApplicationTheme {
                    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
                    val currentPin by viewModel.currentPin.collectAsStateWithLifecycle()

                    if (isLocked) {
                        PasscodeScreen(
                            onUnlock = { pin -> viewModel.unlock(pin) }
                        )
                    } else {
                        val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
                        val accountsTabIndex by viewModel.accountsTabIndex.collectAsStateWithLifecycle()
                        val books by viewModel.books.collectAsStateWithLifecycle()
                        val activeBook by viewModel.activeBook.collectAsStateWithLifecycle()

                        val accountsTree by viewModel.accountsTree.collectAsStateWithLifecycle()
                        val flatAccounts by viewModel.flatAccounts.collectAsStateWithLifecycle()
                        val accountLastUsedMap by viewModel.accountLastUsedMap.collectAsStateWithLifecycle()
                        val allTransactions by viewModel.allTransactions.collectAsStateWithLifecycle()
                        val filteredTransactions by viewModel.filteredTransactions.collectAsStateWithLifecycle()
                        val scheduledTransactions by viewModel.scheduledTransactions.collectAsStateWithLifecycle()
                        val baseCurrency by viewModel.baseCurrency.collectAsStateWithLifecycle()
                        val exchangeRates by viewModel.exchangeRates.collectAsStateWithLifecycle()
                        val ratesMap by viewModel.ratesMap.collectAsStateWithLifecycle()

                        val autoRecordHighConfidence by viewModel.autoRecordHighConfidence.collectAsStateWithLifecycle()
                        val merchantRulesCount by viewModel.merchantRulesCount.collectAsStateWithLifecycle()
                        val lastAutoRecordedBanner by viewModel.lastAutoRecordedBanner.collectAsStateWithLifecycle()
                        val isFetchingLiveRates by viewModel.isFetchingLiveRates.collectAsStateWithLifecycle()
                        val lastFxSyncInfo by viewModel.lastFxSyncInfo.collectAsStateWithLifecycle()
                        val fxSyncError by viewModel.fxSyncError.collectAsStateWithLifecycle()
                        val lastExportTimestampMs by viewModel.lastExportTimestampMs.collectAsStateWithLifecycle()
                        val newTransactionsSinceLastExport by viewModel.newTransactionsSinceLastExport.collectAsStateWithLifecycle()
                        val voiceMemos by viewModel.voiceMemos.collectAsStateWithLifecycle()
                        val pendingProposals by viewModel.pendingProposals.collectAsStateWithLifecycle()
                        val ledgerImportState by viewModel.ledgerImportState.collectAsStateWithLifecycle()
                        val ledgerExportState by viewModel.ledgerExportState.collectAsStateWithLifecycle()
                        val debugLogCount by viewModel.debugLogCount.collectAsStateWithLifecycle()

                        val accountSearchQuery by viewModel.accountSearchQuery.collectAsStateWithLifecycle()
                        val txnSearchQuery by viewModel.txnSearchQuery.collectAsStateWithLifecycle()
                        val txnFilterAccount by viewModel.txnFilterAccount.collectAsStateWithLifecycle()

                        val reportPeriod by viewModel.reportPeriod.collectAsStateWithLifecycle()
                        val customReportRange by viewModel.customReportRange.collectAsStateWithLifecycle()
                        val reportsDashboardState by viewModel.reportsDashboardState.collectAsStateWithLifecycle()

                        val selectedAccountId by viewModel.selectedAccountId.collectAsStateWithLifecycle()
                        val transactionEditorRequest by viewModel.transactionEditorRequest.collectAsStateWithLifecycle()

                        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                        val scope = rememberCoroutineScope()

                        var showManageBooksDialog by remember { mutableStateOf(false) }
                        var pendingOpenUri by remember { mutableStateOf<Uri?>(null) }

                        val drawerOpenFileLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocument()
                        ) { uri ->
                            if (uri != null) {
                                pendingOpenUri = uri
                            }
                        }

                        // Full-screen routes that manage their own back/app-bar without drawer swipe interference
                        if (currentScreen == AppScreen.TRANSACTION_EDITOR && transactionEditorRequest != null) {
                            val req = transactionEditorRequest!!
                            TransactionEditorScreen(
                                contextAccountId = req.contextAccountId,
                                editingTransaction = req.editingTransaction,
                                openSplitEditorInitially = req.openSplitEditorInitially,
                                flatAccounts = flatAccounts,
                                baseCurrency = baseCurrency,
                                ratesMap = ratesMap,
                                onBack = { viewModel.closeTransactionEditor() },
                                onSaveSimple = { title, time, note, fromAcc, toAcc, amt, curr, num ->
                                    viewModel.saveTransaction(
                                        title = title,
                                        timestamp = time,
                                        note = note,
                                        fromAccountId = fromAcc,
                                        toAccountId = toAcc,
                                        amountCents = amt,
                                        currencyCode = curr,
                                        transactionNumber = num
                                    )
                                    viewModel.closeTransactionEditor()
                                },
                                onSaveSplits = { txn ->
                                    viewModel.saveMultiSplitTransaction(txn)
                                    viewModel.closeTransactionEditor()
                                },
                                onSaveSchedule = { sched ->
                                    viewModel.saveScheduledTransaction(sched)
                                }
                            )
                        } else if (currentScreen == AppScreen.AI_DIAGNOSTICS) {
                            AiAndDiagnosticsScreen(
                                autoRecordHighConfidence = autoRecordHighConfidence,
                                onSetAutoRecordHighConfidence = { viewModel.setAutoRecordHighConfidence(it) },
                                merchantRulesCount = merchantRulesCount,
                                onClearMerchantMemory = { viewModel.clearMerchantMemory() },
                                debugLogCount = debugLogCount,
                                onBuildDebugLog = { viewModel.buildDebugLogReport() },
                                onClearDebugLog = { viewModel.clearDebugLog() },
                                onBack = { viewModel.navigateTo(AppScreen.SETTINGS) }
                            )
                        } else {
                            // Close drawer on system back press when open
                            BackHandler(enabled = drawerState.isOpen) {
                                scope.launch { drawerState.close() }
                            }

                            ModalNavigationDrawer(
                                drawerState = drawerState,
                                drawerContent = {
                                    GnuCashDrawerSheet(
                                        books = books,
                                        activeBook = activeBook,
                                        currentScreen = currentScreen,
                                        accountsTabIndex = accountsTabIndex,
                                        pendingProposalCount = pendingProposals.size,
                                        onSwitchBook = { bookId ->
                                            viewModel.switchBook(bookId)
                                            scope.launch { drawerState.close() }
                                        },
                                        onOpenManageBooks = {
                                            scope.launch { drawerState.close() }
                                            showManageBooksDialog = true
                                        },
                                        onOpenFile = {
                                            scope.launch { drawerState.close() }
                                            drawerOpenFileLauncher.launch(arrayOf("*/*"))
                                        },
                                        onNavigate = { targetScreen ->
                                            viewModel.navigateTo(targetScreen)
                                            scope.launch { drawerState.close() }
                                        },
                                        onOpenAccountsTab = { tabIdx ->
                                            viewModel.openAccountsTab(tabIdx)
                                            scope.launch { drawerState.close() }
                                        }
                                    )
                                }
                            ) {
                                when {
                                    currentScreen == AppScreen.ACCOUNTS -> {
                                        AccountsScreen(
                                            accountsTree = accountsTree,
                                            flatAccounts = flatAccounts,
                                            accountLastUsedMap = accountLastUsedMap,
                                            baseCurrency = baseCurrency,
                                            selectedTabIndex = accountsTabIndex,
                                            onSelectTab = { viewModel.setAccountsTabIndex(it) },
                                            searchQuery = accountSearchQuery,
                                            onSearchQueryChange = { viewModel.setAccountSearchQuery(it) },
                                            pendingProposalCount = pendingProposals.size,
                                            onOpenDrawer = { scope.launch { drawerState.open() } },
                                            onOpenSmartInput = { viewModel.navigateTo(AppScreen.VOICE_AI) },
                                            onOpenAccountRegister = { viewModel.openAccountRegister(it) },
                                            onQuickAddTransaction = { accId ->
                                                viewModel.openTransactionEditor(contextAccountId = accId)
                                            },
                                            onToggleFavorite = { accId, fav ->
                                                viewModel.toggleAccountFavorite(accId, fav)
                                            },
                                            onSaveAccount = { viewModel.saveAccount(it) },
                                            onDeleteAccount = { viewModel.deleteAccount(it) }
                                        )
                                    }

                                    currentScreen == AppScreen.ACCOUNT_REGISTER && selectedAccountId != null -> {
                                        AccountRegisterScreen(
                                            accountId = selectedAccountId!!,
                                            flatAccounts = flatAccounts,
                                            allTransactions = allTransactions,
                                            baseCurrency = baseCurrency,
                                            ratesMap = ratesMap,
                                            pendingProposalCount = pendingProposals.size,
                                            onOpenDrawer = { scope.launch { drawerState.open() } },
                                            onNavigateUp = { viewModel.navigateUpFromAccountRegister() },
                                            onOpenSubAccount = { viewModel.openAccountRegister(it) },
                                            onOpenSmartInput = { viewModel.navigateTo(AppScreen.VOICE_AI) },
                                            onToggleFavorite = { accId, fav ->
                                                viewModel.toggleAccountFavorite(accId, fav)
                                            },
                                            onOpenTransactionEditor = { ctxAccId, editTxn ->
                                                viewModel.openTransactionEditor(
                                                    contextAccountId = ctxAccId,
                                                    editingTransaction = editTxn
                                                )
                                            },
                                            onDeleteTransaction = { viewModel.deleteTransaction(it) },
                                            onDuplicateTransaction = { orig ->
                                                viewModel.saveMultiSplitTransaction(
                                                    orig.copy(
                                                        id = java.util.UUID.randomUUID().toString(),
                                                        timestamp = System.currentTimeMillis(),
                                                        splits = orig.splits.map { s ->
                                                            s.copy(id = java.util.UUID.randomUUID().toString())
                                                        }
                                                    )
                                                )
                                            },
                                            onToggleReconciliation = { viewModel.toggleReconciledState(it) },
                                            onSaveAccount = { viewModel.saveAccount(it) },
                                            onDeleteAccount = {
                                                viewModel.deleteAccount(it)
                                                viewModel.navigateUpFromAccountRegister()
                                            }
                                        )
                                    }

                                    else -> {
                                        // Secondary screens (Smart Input, Search/Ledger, Scheduled, Reports, Settings)
                                        BackHandler {
                                            viewModel.navigateTo(AppScreen.ACCOUNTS)
                                        }

                                        Scaffold(
                                            modifier = Modifier.fillMaxSize(),
                                            containerColor = GnuCashDarkBg,
                                            topBar = {
                                                TopAppBar(
                                                    title = {
                                                        Text(
                                                            text = when (currentScreen) {
                                                                AppScreen.VOICE_AI -> appStrings.titleVoiceAi
                                                                AppScreen.LEDGER -> if (isTr) "İşlem Arama" else "Search Transactions"
                                                                AppScreen.SCHEDULED -> if (isTr) "Planlı İşlemler" else "Scheduled Actions"
                                                                AppScreen.REPORTS -> appStrings.titleReports
                                                                AppScreen.SETTINGS -> appStrings.titleSettings
                                                                else -> appStrings.titleAccounts
                                                            },
                                                            color = Color.White,
                                                            fontSize = 20.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    navigationIcon = {
                                                        IconButton(
                                                            onClick = { scope.launch { drawerState.open() } },
                                                            modifier = Modifier.testTag("secondary_drawer_button")
                                                        ) {
                                                            Icon(
                                                                Icons.Default.Menu,
                                                                contentDescription = "Menu",
                                                                tint = Color.White
                                                            )
                                                        }
                                                    },
                                                    actions = {
                                                        if (currentScreen != AppScreen.VOICE_AI) {
                                                            IconButton(
                                                                onClick = { viewModel.navigateTo(AppScreen.VOICE_AI) },
                                                                modifier = Modifier.testTag("topbar_smart_input_button")
                                                            ) {
                                                                if (pendingProposals.isNotEmpty()) {
                                                                    BadgedBox(
                                                                        badge = {
                                                                            Badge(
                                                                                containerColor = GnuCashOrange,
                                                                                contentColor = Color.White
                                                                            ) {
                                                                                Text(pendingProposals.size.toString(), fontSize = 10.sp)
                                                                            }
                                                                        }
                                                                    ) {
                                                                        Icon(Icons.Default.Bolt, contentDescription = appStrings.navVoiceAi, tint = Color.White)
                                                                    }
                                                                } else {
                                                                    Icon(Icons.Default.Bolt, contentDescription = appStrings.navVoiceAi, tint = Color.White)
                                                                }
                                                            }
                                                        }

                                                        if (!currentPin.isNullOrBlank()) {
                                                            IconButton(
                                                                onClick = { viewModel.lockApp() },
                                                                modifier = Modifier.testTag("lock_app_button")
                                                            ) {
                                                                Icon(Icons.Default.Lock, contentDescription = "Lock", tint = Color.White)
                                                            }
                                                        }
                                                    },
                                                    colors = TopAppBarDefaults.topAppBarColors(
                                                        containerColor = GnuCashGreen
                                                    )
                                                )
                                            }
                                        ) { innerPadding ->
                                            AnimatedContent(
                                                targetState = currentScreen,
                                                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(innerPadding)
                                                    .consumeWindowInsets(innerPadding)
                                                    .imePadding(),
                                                label = "SecondaryScreenTransition"
                                            ) { screen ->
                                                when (screen) {
                                                    AppScreen.VOICE_AI -> {
                                                        VoiceAiScreen(
                                                            merchantRulesCount = merchantRulesCount,
                                                            lastAutoRecordedBanner = lastAutoRecordedBanner,
                                                            onUndoLastAutoRecorded = { viewModel.undoLastAutoRecorded() },
                                                            onDismissAutoRecordedBanner = { viewModel.dismissAutoRecordedBanner() },
                                                            onOpenParserSettings = { viewModel.navigateTo(AppScreen.AI_DIAGNOSTICS) },
                                                            onPreviewParse = { input -> viewModel.previewSmartInput(input) },
                                                            onSuggest = { text, cursor -> viewModel.suggestSmartInput(text, cursor) },
                                                            voiceMemos = voiceMemos,
                                                            pendingProposals = pendingProposals,
                                                            flatAccounts = flatAccounts,
                                                            ratesMap = ratesMap,
                                                            baseCurrency = baseCurrency,
                                                            onAddVoiceMemo = { viewModel.addVoiceMemo(it) },
                                                            onDeleteVoiceMemo = { viewModel.deleteVoiceMemo(it) },
                                                            onRetryFailedMemo = { viewModel.retryFailedMemo(it) },
                                                            onClearProcessedMemos = { viewModel.clearProcessedVoiceMemos() },
                                                            onUpdateProposal = { viewModel.updateProposal(it) },
                                                            onToggleProposalSelection = { viewModel.toggleProposalSelection(it) },
                                                            onAcceptProposal = { viewModel.acceptProposal(it) },
                                                            onDenyProposal = { viewModel.denyProposal(it) },
                                                            onAcceptSelected = { viewModel.acceptSelectedProposals() },
                                                            onDenySelected = { viewModel.denySelectedProposals() },
                                                            onAcceptAll = { viewModel.acceptAllProposals() },
                                                            onDenyAll = { viewModel.denyAllProposals() },
                                                            focusInputTrigger = focusInputTrigger.intValue
                                                        )
                                                    }

                                                    AppScreen.LEDGER -> {
                                                        TransactionsScreen(
                                                            transactions = filteredTransactions,
                                                            flatAccounts = flatAccounts,
                                                            baseCurrency = baseCurrency,
                                                            ratesMap = ratesMap,
                                                            searchQuery = txnSearchQuery,
                                                            onSearchQueryChange = { viewModel.setTxnSearchQuery(it) },
                                                            filterAccountId = txnFilterAccount,
                                                            onFilterAccountChange = { viewModel.setTxnFilterAccount(it) },
                                                            onSaveTransactionSimple = { title, time, note, fromAcc, toAcc, amt, curr, num ->
                                                                viewModel.saveTransaction(
                                                                    title = title,
                                                                    timestamp = time,
                                                                    note = note,
                                                                    fromAccountId = fromAcc,
                                                                    toAccountId = toAcc,
                                                                    amountCents = amt,
                                                                    currencyCode = curr,
                                                                    transactionNumber = num
                                                                )
                                                            },
                                                            onSaveTransactionSplits = { txn -> viewModel.saveMultiSplitTransaction(txn) },
                                                            onDeleteTransaction = { id -> viewModel.deleteTransaction(id) },
                                                            onToggleReconciliation = { split -> viewModel.toggleReconciledState(split) }
                                                        )
                                                    }

                                                    AppScreen.SCHEDULED -> {
                                                        ScheduledScreen(
                                                            scheduledTransactions = scheduledTransactions,
                                                            flatAccounts = flatAccounts,
                                                            baseCurrency = baseCurrency,
                                                            onSaveSchedule = { sched -> viewModel.saveScheduledTransaction(sched) },
                                                            onDeleteSchedule = { id -> viewModel.deleteScheduledTransaction(id) },
                                                            onExecuteNow = { id -> viewModel.executeScheduledTransactionNow(id) }
                                                        )
                                                    }

                                                    AppScreen.REPORTS -> {
                                                        ReportsScreen(
                                                            dashboardState = reportsDashboardState,
                                                            currentPeriod = reportPeriod,
                                                            customRange = customReportRange,
                                                            onPeriodSelected = { viewModel.setReportPeriod(it) },
                                                            onCustomRangeSelected = { startMs, endMs ->
                                                                viewModel.setCustomReportRange(startMs, endMs)
                                                            },
                                                            onCategoryModeChange = { viewModel.setReportCategoryMode(it) },
                                                            onSelectCategory = { viewModel.setReportSelectedCategory(it) },
                                                            onSelectInspectedAccount = { viewModel.setReportInspectedAccount(it) },
                                                            baseCurrency = baseCurrency,
                                                            onOpenAccountRegister = { viewModel.openAccountRegister(it) }
                                                        )
                                                    }

                                                    AppScreen.SETTINGS -> {
                                                        SettingsScreen(
                                                            currentLanguage = currentLanguage,
                                                            onLanguageChange = { viewModel.setLanguage(it) },
                                                            baseCurrency = baseCurrency,
                                                            onBaseCurrencyChange = { viewModel.setBaseCurrency(it) },
                                                            exchangeRates = exchangeRates,
                                                            onUpdateExchangeRates = { viewModel.updateExchangeRates(it) },
                                                            isFetchingLiveRates = isFetchingLiveRates,
                                                            lastFxSyncInfo = lastFxSyncInfo,
                                                            fxSyncError = fxSyncError,
                                                            onFetchLiveRates = { viewModel.fetchLiveExchangeRates() },
                                                            merchantRulesCount = merchantRulesCount,
                                                            debugLogCount = debugLogCount,
                                                            onOpenAiDiagnostics = { viewModel.navigateTo(AppScreen.AI_DIAGNOSTICS) },
                                                            ledgerImportState = ledgerImportState,
                                                            onImportLedgerUri = { uri, mode -> viewModel.importLedgerFromUri(uri, mode) },
                                                            onClearLedgerImportState = { viewModel.clearLedgerImportState() },
                                                            ledgerExportState = ledgerExportState,
                                                            lastExportTimestampMs = lastExportTimestampMs,
                                                            newTransactionsSinceLastExport = newTransactionsSinceLastExport,
                                                            onExportLedgerUri = { uri, format, incremental ->
                                                                viewModel.exportLedgerToUri(uri, format, incremental)
                                                            },
                                                            onClearLedgerExportState = { viewModel.clearLedgerExportState() },
                                                            hasPin = !currentPin.isNullOrBlank(),
                                                            onSetPin = { pin -> viewModel.setPin(pin) },
                                                            onResetData = { viewModel.resetToDefaultLedger() },
                                                            onGenerateExportPreview = { format, incremental ->
                                                                viewModel.getExportPreview(format, incremental)
                                                            }
                                                        )
                                                    }

                                                    else -> {}
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Multi-Book Manager Dialog
                        if (showManageBooksDialog) {
                            ManageBooksDialog(
                                books = books,
                                activeBookId = activeBook.id,
                                onSwitchBook = { viewModel.switchBook(it) },
                                onCreateBook = { viewModel.createNewBook(it) },
                                onRenameBook = { id, name -> viewModel.renameBook(id, name) },
                                onDeleteBook = { viewModel.deleteBook(it) },
                                onDismiss = { showManageBooksDialog = false }
                            )
                        }

                        // Drawer "Open..." GnuCash File Import Mode Dialog
                        pendingOpenUri?.let { uri ->
                            AlertDialog(
                                onDismissRequest = { pendingOpenUri = null },
                                containerColor = GnuCashDarkCard,
                                title = {
                                    Text(
                                        text = if (isTr) "GnuCash Dosyasını Aç" else "Open GnuCash File",
                                        color = Color.White
                                    )
                                },
                                text = {
                                    Text(
                                        text = if (isTr) "Bu dosya mevcut deftere nasıl aktarılsın? (${activeBook.name})"
                                        else "How should this file be imported into \"${activeBook.name}\"?",
                                        color = Color(0xFFBDBDBD)
                                    )
                                },
                                confirmButton = {
                                    TextButton(
                                        onClick = {
                                            pendingOpenUri = null
                                            viewModel.importLedgerFromUri(uri, ImportMode.REPLACE_LEDGER)
                                            viewModel.navigateTo(AppScreen.SETTINGS)
                                        }
                                    ) {
                                        Text(if (isTr) "Üzerine Yaz" else "Replace Book", color = GnuCashOrange, fontWeight = FontWeight.Bold)
                                    }
                                },
                                dismissButton = {
                                    Row {
                                        TextButton(
                                            onClick = {
                                                pendingOpenUri = null
                                                viewModel.importLedgerFromUri(uri, ImportMode.MERGE_LEDGER)
                                                viewModel.navigateTo(AppScreen.SETTINGS)
                                            }
                                        ) {
                                            Text(if (isTr) "Birleştir" else "Merge", color = Color.White)
                                        }
                                        TextButton(onClick = { pendingOpenUri = null }) {
                                            Text(appStrings.cancel, color = Color(0xFF9E9E9E))
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Exact GnuCash Android Navigation Drawer matching reference Screenshots 5 & 6:
 * - Forest Green (#2E7D32) Header with Logo, Title, and Book Selector Dropdown ("@ EV OCAK 2026 ▾" / "Manage Books...")
 * - Dark #262626 body with grouped sections: Open..., Accounts (Accounts, Favorites, Reports),
 *   Transactions (Search, Scheduled Actions, Export..., Price Database), Preferences (Settings)
 *   plus prominent Smart Input shortcut at top.
 */
@Composable
private fun GnuCashDrawerSheet(
    books: List<LedgerBook>,
    activeBook: LedgerBook,
    currentScreen: AppScreen,
    accountsTabIndex: Int,
    pendingProposalCount: Int,
    onSwitchBook: (String) -> Unit,
    onOpenManageBooks: () -> Unit,
    onOpenFile: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onOpenAccountsTab: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    var bookMenuExpanded by remember { mutableStateOf(false) }

    ModalDrawerSheet(
        drawerContainerColor = GnuCashDarkDrawer,
        drawerContentColor = Color.White,
        modifier = Modifier.width(304.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            // Classic GnuCash Green Header with Book Switcher Dropdown
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GnuCashGreen)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.alvetak_logo_1796477002680),
                        contentDescription = strings.appTitle,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Text(
                        text = "Alvetak Ledger",
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { bookMenuExpanded = true }
                            .padding(vertical = 8.dp)
                            .testTag("drawer_book_selector"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = activeBook.name,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = if (isTr) "Defter Değiştir" else "Switch Book",
                            tint = Color.White
                        )
                    }

                    DropdownMenu(
                        expanded = bookMenuExpanded,
                        onDismissRequest = { bookMenuExpanded = false },
                        containerColor = Color(0xFF2B2B2B),
                        modifier = Modifier.width(268.dp)
                    ) {
                        books.forEach { book ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = book.name,
                                        color = if (book.id == activeBook.id) GnuCashOrange else Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = if (book.id == activeBook.id) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                trailingIcon = if (book.id == activeBook.id) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = GnuCashOrange, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    bookMenuExpanded = false
                                    onSwitchBook(book.id)
                                }
                            )
                        }
                        HorizontalDivider(color = GnuCashDarkDivider)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isTr) "Defterleri Yönet..." else "Manage Books...",
                                    color = Color.White,
                                    fontSize = 15.sp
                                )
                            },
                            onClick = {
                                bookMenuExpanded = false
                                onOpenManageBooks()
                            },
                            modifier = Modifier.testTag("drawer_manage_books")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Top items: Smart Input + Open...
            DrawerNavRow(
                icon = Icons.Default.Bolt,
                label = if (isTr) "Akıllı Giriş" else "Smart Input",
                selected = currentScreen == AppScreen.VOICE_AI,
                badgeCount = pendingProposalCount,
                iconTint = GnuCashOrange,
                testTag = "drawer_nav_smart_input",
                onClick = { onNavigate(AppScreen.VOICE_AI) }
            )
            DrawerNavRow(
                icon = Icons.Default.FolderOpen,
                label = if (isTr) "Aç..." else "Open...",
                selected = false,
                testTag = "drawer_nav_open",
                onClick = onOpenFile
            )

            HorizontalDivider(color = GnuCashDarkDivider, modifier = Modifier.padding(vertical = 8.dp))

            DrawerSectionHeader(if (isTr) "Hesaplar" else "Accounts")
            DrawerNavRow(
                icon = Icons.Default.AccountTree,
                label = if (isTr) "Hesaplar" else "Accounts",
                selected = currentScreen == AppScreen.ACCOUNTS && accountsTabIndex != 2,
                testTag = "drawer_nav_accounts",
                onClick = { onOpenAccountsTab(1) }
            )
            DrawerNavRow(
                icon = Icons.Default.Favorite,
                label = if (isTr) "Favoriler" else "Favorites",
                selected = currentScreen == AppScreen.ACCOUNTS && accountsTabIndex == 2,
                testTag = "drawer_nav_favorites",
                onClick = { onOpenAccountsTab(2) }
            )
            DrawerNavRow(
                icon = Icons.Default.BarChart,
                label = if (isTr) "Raporlar" else "Reports",
                selected = currentScreen == AppScreen.REPORTS,
                testTag = "drawer_nav_reports",
                onClick = { onNavigate(AppScreen.REPORTS) }
            )

            HorizontalDivider(color = GnuCashDarkDivider, modifier = Modifier.padding(vertical = 8.dp))

            DrawerSectionHeader(if (isTr) "İşlemler" else "Transactions")
            DrawerNavRow(
                icon = Icons.Default.Search,
                label = if (isTr) "Arama" else "Search",
                selected = currentScreen == AppScreen.LEDGER,
                testTag = "drawer_nav_search",
                onClick = { onNavigate(AppScreen.LEDGER) }
            )
            DrawerNavRow(
                icon = Icons.Default.Schedule,
                label = if (isTr) "Planlı İşlemler" else "Scheduled Actions",
                selected = currentScreen == AppScreen.SCHEDULED,
                testTag = "drawer_nav_scheduled",
                onClick = { onNavigate(AppScreen.SCHEDULED) }
            )
            DrawerNavRow(
                icon = Icons.Default.CloudUpload,
                label = if (isTr) "Dışa Aktar..." else "Export...",
                selected = false,
                testTag = "drawer_nav_export",
                onClick = { onNavigate(AppScreen.SETTINGS) }
            )
            DrawerNavRow(
                icon = Icons.Default.CurrencyExchange,
                label = if (isTr) "Kur Veritabanı" else "Price Database",
                selected = false,
                testTag = "drawer_nav_prices",
                onClick = { onNavigate(AppScreen.SETTINGS) }
            )

            HorizontalDivider(color = GnuCashDarkDivider, modifier = Modifier.padding(vertical = 8.dp))

            DrawerSectionHeader(if (isTr) "Tercihler" else "Preferences")
            DrawerNavRow(
                icon = Icons.Default.Settings,
                label = if (isTr) "Ayarlar" else "Settings",
                selected = currentScreen == AppScreen.SETTINGS,
                testTag = "drawer_nav_settings",
                onClick = { onNavigate(AppScreen.SETTINGS) }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DrawerSectionHeader(title: String) {
    Text(
        text = title,
        color = Color(0xFF9E9E9E),
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
private fun DrawerNavRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badgeCount: Int = 0,
    iconTint: Color? = null,
    testTag: String,
    onClick: () -> Unit
) {
    val bg = if (selected) Color(0xFF333333) else Color.Transparent
    val resolvedIconTint = iconTint ?: if (selected) GnuCashOrange else Color(0xFF9E9E9E)
    val textColor = if (selected) Color.White else Color(0xFFE0E0E0)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = resolvedIconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(24.dp))
        Text(
            text = label,
            color = textColor,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (badgeCount > 0) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = GnuCashOrange
            ) {
                Text(
                    text = badgeCount.toString(),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun ManageBooksDialog(
    books: List<LedgerBook>,
    activeBookId: String,
    onSwitchBook: (String) -> Unit,
    onCreateBook: (String) -> Unit,
    onRenameBook: (String, String) -> Unit,
    onDeleteBook: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    var newBookName by remember { mutableStateOf("") }
    var renamingBook by remember { mutableStateOf<LedgerBook?>(null) }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GnuCashDarkCard,
        title = {
            Text(
                text = if (isTr) "Defterleri Yönet" else "Manage Books",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                books.forEach { book ->
                    val isActive = book.id == activeBookId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isActive) Color(0xFF3A3A3A) else Color(0xFF262626))
                            .clickable {
                                onSwitchBook(book.id)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = book.name,
                                color = if (isActive) GnuCashOrange else Color.White,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isActive) {
                                Text(
                                    text = if (isTr) "Aktif Defter" else "Active Book",
                                    color = Color(0xFF9E9E9E),
                                    fontSize = 11.sp
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                renamingBook = book
                                renameText = book.name
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename", tint = Color(0xFFBDBDBD), modifier = Modifier.size(18.dp))
                        }
                        if (books.size > 1) {
                            IconButton(
                                onClick = { onDeleteBook(book.id) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ExpenseRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                HorizontalDivider(color = GnuCashDarkDivider)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newBookName,
                        onValueChange = { newBookName = it },
                        placeholder = { Text(if (isTr) "Yeni defter adı..." else "New book name...", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (newBookName.isNotBlank()) {
                                onCreateBook(newBookName.trim())
                                newBookName = ""
                                onDismiss()
                            }
                        },
                        enabled = newBookName.isNotBlank()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Create Book", tint = GnuCashOrange)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.close, color = GnuCashOrange)
            }
        }
    )

    renamingBook?.let { book ->
        AlertDialog(
            onDismissRequest = { renamingBook = null },
            containerColor = GnuCashDarkCard,
            title = { Text(if (isTr) "Defteri Yeniden Adlandır" else "Rename Book", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (renameText.isNotBlank()) {
                            onRenameBook(book.id, renameText.trim())
                        }
                        renamingBook = null
                    }
                ) {
                    Text(if (isTr) "Kaydet" else "Save", color = GnuCashOrange, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingBook = null }) {
                    Text(strings.cancel, color = Color(0xFF9E9E9E))
                }
            }
        )
    }
}
