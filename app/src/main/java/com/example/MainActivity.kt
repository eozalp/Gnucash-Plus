package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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
import com.example.ui.screens.TransactionsScreen
import com.example.ui.screens.VoiceAiScreen
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.GnuCashViewModel
import com.example.widget.GnuCashVoiceWidgetProvider

class MainActivity : ComponentActivity() {

    private val viewModel: GnuCashViewModel by viewModels()
    private val autoStartVoiceTrigger = mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        when (intent?.getStringExtra(GnuCashVoiceWidgetProvider.EXTRA_WIDGET_ACTION)) {
            GnuCashVoiceWidgetProvider.ACTION_VOICE_CAPTURE -> {
                viewModel.navigateTo(AppScreen.VOICE_AI)
                autoStartVoiceTrigger.intValue += 1
                intent.removeExtra(GnuCashVoiceWidgetProvider.EXTRA_WIDGET_ACTION)
            }
            GnuCashVoiceWidgetProvider.ACTION_WAKE_AI -> {
                viewModel.navigateTo(AppScreen.VOICE_AI)
                viewModel.wakeAndProcessVoiceQueue()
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
                        val accountsTree by viewModel.accountsTree.collectAsStateWithLifecycle()
                        val flatAccounts by viewModel.flatAccounts.collectAsStateWithLifecycle()
                        val allTransactions by viewModel.allTransactions.collectAsStateWithLifecycle()
                        val filteredTransactions by viewModel.filteredTransactions.collectAsStateWithLifecycle()
                        val scheduledTransactions by viewModel.scheduledTransactions.collectAsStateWithLifecycle()
                        val netWorth by viewModel.netWorth.collectAsStateWithLifecycle()
                        val totalAssets by viewModel.totalAssets.collectAsStateWithLifecycle()
                        val totalLiabilities by viewModel.totalLiabilities.collectAsStateWithLifecycle()
                        val baseCurrency by viewModel.baseCurrency.collectAsStateWithLifecycle()
                        val exchangeRates by viewModel.exchangeRates.collectAsStateWithLifecycle()
                        val ratesMap by viewModel.ratesMap.collectAsStateWithLifecycle()

                        val llmState by viewModel.llmState.collectAsStateWithLifecycle()
                        val importedModel by viewModel.importedModel.collectAsStateWithLifecycle()
                        val llmBackend by viewModel.llmBackend.collectAsStateWithLifecycle()
                        val savedHfToken by viewModel.savedHfToken.collectAsStateWithLifecycle()
                        val fastBrainEnabled by viewModel.fastBrainEnabled.collectAsStateWithLifecycle()
                        val giantWakePolicy by viewModel.giantWakePolicy.collectAsStateWithLifecycle()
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
                        val reportsDashboardState by viewModel.reportsDashboardState.collectAsStateWithLifecycle()

                        val selectedAccountId by viewModel.selectedAccountId.collectAsStateWithLifecycle()

                        if (currentScreen == AppScreen.ACCOUNT_REGISTER && selectedAccountId != null) {
                            AccountRegisterScreen(
                                accountId = selectedAccountId!!,
                                flatAccounts = flatAccounts,
                                allTransactions = allTransactions,
                                baseCurrency = baseCurrency,
                                ratesMap = ratesMap,
                                onBack = { viewModel.navigateTo(AppScreen.ACCOUNTS) },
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
                                onToggleReconciliation = { split -> viewModel.toggleReconciledState(split) },
                                onSaveAccount = { acc -> viewModel.saveAccount(acc) },
                                onDeleteAccount = { id -> viewModel.deleteAccount(id) }
                            )
                        } else if (currentScreen == AppScreen.AI_DIAGNOSTICS) {
                            AiAndDiagnosticsScreen(
                                fastBrainEnabled = fastBrainEnabled,
                                onSetFastBrainEnabled = { viewModel.setFastBrainEnabled(it) },
                                giantWakePolicy = giantWakePolicy,
                                onSetGiantWakePolicy = { viewModel.setGiantWakePolicy(it) },
                                autoRecordHighConfidence = autoRecordHighConfidence,
                                onSetAutoRecordHighConfidence = { viewModel.setAutoRecordHighConfidence(it) },
                                merchantRulesCount = merchantRulesCount,
                                onClearMerchantMemory = { viewModel.clearMerchantMemory() },
                                importedModel = importedModel,
                                llmBackend = llmBackend,
                                savedHfToken = savedHfToken,
                                onSaveHfToken = { viewModel.saveHfToken(it) },
                                onImportModelUri = { viewModel.importModelFromUri(it) },
                                onDownloadHfModel = { url, name, token -> viewModel.downloadHfModel(url, name, token) },
                                onRemoveModel = { viewModel.removeImportedModel() },
                                onSetLlmBackend = { viewModel.setLlmBackend(it) },
                                debugLogCount = debugLogCount,
                                onBuildDebugLog = { viewModel.buildDebugLogReport() },
                                onClearDebugLog = { viewModel.clearDebugLog() },
                                onBack = { viewModel.navigateTo(AppScreen.SETTINGS) }
                            )
                        } else {
                            var ledgerSubTab by remember { mutableIntStateOf(0) }

                            Scaffold(
                                modifier = Modifier.fillMaxSize(),
                                containerColor = MaterialTheme.colorScheme.background,
                                topBar = {
                                    TopAppBar(
                                        title = {
                                            Column {
                                                Text(
                                                    text = when (currentScreen) {
                                                        AppScreen.VOICE_AI -> appStrings.titleVoiceAi
                                                        AppScreen.ACCOUNTS -> appStrings.titleAccounts
                                                        AppScreen.LEDGER -> appStrings.titleLedger
                                                        AppScreen.REPORTS -> appStrings.titleReports
                                                        AppScreen.SETTINGS -> appStrings.titleSettings
                                                        AppScreen.AI_DIAGNOSTICS -> appStrings.titleAiDiagnostics
                                                        AppScreen.ACCOUNT_REGISTER -> appStrings.titleAccounts
                                                    },
                                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        navigationIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .padding(start = 16.dp, end = 10.dp)
                                                    .size(36.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(1.2.dp, GoldenCoin.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                            ) {
                                                Image(
                                                    painter = painterResource(id = R.drawable.gnucash_icon),
                                                    contentDescription = appStrings.appTitle,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        },
                                        actions = {
                                            Surface(
                                                onClick = {
                                                    val next = if (currentLanguage == AppLanguage.TURKISH) {
                                                        AppLanguage.ENGLISH
                                                    } else {
                                                        AppLanguage.TURKISH
                                                    }
                                                    viewModel.setLanguage(next)
                                                },
                                                shape = RoundedCornerShape(20.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier
                                                    .padding(end = 10.dp)
                                                    .testTag("topbar_language_toggle")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(GoldenCoin)
                                                    )
                                                    Text(
                                                        text = "${currentLanguage.code.uppercase()} · $baseCurrency",
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }

                                            if (!currentPin.isNullOrBlank()) {
                                                IconButton(
                                                    onClick = { viewModel.lockApp() },
                                                    modifier = Modifier
                                                        .padding(end = 4.dp)
                                                        .testTag("lock_app_button")
                                                ) {
                                                    Icon(
                                                        Icons.Default.Lock,
                                                        contentDescription = "Lock",
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        },
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = MaterialTheme.colorScheme.background
                                        )
                                    )
                                },
                                bottomBar = {
                                    GnuCashBottomBar(
                                        currentScreen = currentScreen,
                                        pendingProposalCount = pendingProposals.size,
                                        onScreenSelected = { viewModel.navigateTo(it) }
                                    )
                                }
                            ) { innerPadding ->
                                AnimatedContent(
                                    targetState = currentScreen,
                                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding),
                                    label = "ScreenTransition"
                                ) { screen ->
                                    when (screen) {
                                        AppScreen.VOICE_AI -> {
                                            VoiceAiScreen(
                                                llmState = llmState,
                                                importedModel = importedModel,
                                                llmBackend = llmBackend,
                                                savedHfToken = savedHfToken,
                                                onSaveHfToken = { viewModel.saveHfToken(it) },
                                                fastBrainEnabled = fastBrainEnabled,
                                                onToggleFastBrain = { viewModel.setFastBrainEnabled(it) },
                                                giantWakePolicy = giantWakePolicy,
                                                merchantRulesCount = merchantRulesCount,
                                                lastAutoRecordedBanner = lastAutoRecordedBanner,
                                                onUndoLastAutoRecorded = { viewModel.undoLastAutoRecorded() },
                                                onDismissAutoRecordedBanner = { viewModel.dismissAutoRecordedBanner() },
                                                onOpenAiSettings = { viewModel.navigateTo(AppScreen.AI_DIAGNOSTICS) },
                                                voiceMemos = voiceMemos,
                                                pendingProposals = pendingProposals,
                                                flatAccounts = flatAccounts,
                                                ratesMap = ratesMap,
                                                baseCurrency = baseCurrency,
                                                onImportModelUri = { viewModel.importModelFromUri(it) },
                                                onDownloadHfModel = { url, name, token -> viewModel.downloadHfModel(url, name, token) },
                                                onCancelModelTransfer = { viewModel.cancelModelTransfer() },
                                                onRemoveModel = { viewModel.removeImportedModel() },
                                                onSetLlmBackend = { viewModel.setLlmBackend(it) },
                                                onAddVoiceMemo = { viewModel.addVoiceMemo(it) },
                                                onDeleteVoiceMemo = { viewModel.deleteVoiceMemo(it) },
                                                onRetryFailedMemo = { viewModel.retryFailedMemo(it) },
                                                onClearProcessedMemos = { viewModel.clearProcessedVoiceMemos() },
                                                onWakeAndProcess = { viewModel.wakeAndProcessVoiceQueue() },
                                                onPutToSleep = { viewModel.putLlmToSleep() },
                                                onUpdateProposal = { viewModel.updateProposal(it) },
                                                onToggleProposalSelection = { viewModel.toggleProposalSelection(it) },
                                                onAcceptProposal = { viewModel.acceptProposal(it) },
                                                onDenyProposal = { viewModel.denyProposal(it) },
                                                onAcceptSelected = { viewModel.acceptSelectedProposals() },
                                                onDenySelected = { viewModel.denySelectedProposals() },
                                                onAcceptAll = { viewModel.acceptAllProposals() },
                                                onDenyAll = { viewModel.denyAllProposals() },
                                                autoStartVoiceTrigger = autoStartVoiceTrigger.intValue
                                            )
                                        }

                                        AppScreen.ACCOUNTS -> {
                                            AccountsScreen(
                                                accountsTree = accountsTree,
                                                flatAccounts = flatAccounts,
                                                netWorth = netWorth,
                                                totalAssets = totalAssets,
                                                totalLiabilities = totalLiabilities,
                                                baseCurrency = baseCurrency,
                                                searchQuery = accountSearchQuery,
                                                onSearchQueryChange = { viewModel.setAccountSearchQuery(it) },
                                                onOpenAccountRegister = { viewModel.openAccountRegister(it) },
                                                onSaveAccount = { viewModel.saveAccount(it) },
                                                onDeleteAccount = { viewModel.deleteAccount(it) }
                                            )
                                        }

                                        AppScreen.LEDGER -> {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                // Refined Ergonomic Pill Segmented Control
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(4.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        listOf(
                                                            appStrings.ledgerTabTransactions,
                                                            appStrings.ledgerTabScheduled
                                                        ).forEachIndexed { idx, label ->
                                                            val selected = ledgerSubTab == idx
                                                            val bg by animateColorAsState(
                                                                targetValue = if (selected) ForestGreenPrimary else Color.Transparent,
                                                                label = "LedgerTabBg"
                                                            )
                                                            val fg by animateColorAsState(
                                                                targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                label = "LedgerTabFg"
                                                            )
                                                            Box(
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .height(42.dp)
                                                                    .clip(RoundedCornerShape(12.dp))
                                                                    .background(bg)
                                                                    .clickable { ledgerSubTab = idx },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(
                                                                    text = label,
                                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                                    ),
                                                                    color = fg
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                if (ledgerSubTab == 0) {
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
                                                } else {
                                                    ScheduledScreen(
                                                        scheduledTransactions = scheduledTransactions,
                                                        flatAccounts = flatAccounts,
                                                        baseCurrency = baseCurrency,
                                                        onSaveSchedule = { sched -> viewModel.saveScheduledTransaction(sched) },
                                                        onDeleteSchedule = { id -> viewModel.deleteScheduledTransaction(id) },
                                                        onExecuteNow = { id -> viewModel.executeScheduledTransactionNow(id) }
                                                    )
                                                }
                                            }
                                        }

                                        AppScreen.REPORTS -> {
                                            ReportsScreen(
                                                dashboardState = reportsDashboardState,
                                                currentPeriod = reportPeriod,
                                                onPeriodSelected = { viewModel.setReportPeriod(it) },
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
                                                importedModel = importedModel,
                                                giantWakePolicy = giantWakePolicy,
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

                                        AppScreen.AI_DIAGNOSTICS, AppScreen.ACCOUNT_REGISTER -> {}
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

data class NavItem(
    val screen: AppScreen,
    val title: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
    val testTag: String,
    val badgeCount: Int = 0
)

@Composable
fun GnuCashBottomBar(
    currentScreen: AppScreen,
    pendingProposalCount: Int,
    onScreenSelected: (AppScreen) -> Unit
) {
    val strings = LocalAppStrings.current
    val items = listOf(
        NavItem(AppScreen.VOICE_AI, strings.navVoiceAi, Icons.Filled.Mic, Icons.Outlined.Mic, "nav_voice_ai", pendingProposalCount),
        NavItem(AppScreen.ACCOUNTS, strings.navAccounts, Icons.Filled.AccountTree, Icons.Outlined.AccountTree, "nav_accounts"),
        NavItem(AppScreen.LEDGER, strings.navLedger, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_transactions"),
        NavItem(AppScreen.REPORTS, strings.navReports, Icons.Filled.PieChart, Icons.Outlined.PieChart, "nav_reports"),
        NavItem(AppScreen.SETTINGS, strings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
    )

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = currentScreen == item.screen
                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                    label = "NavPillBg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "NavContentColor"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onScreenSelected(item.screen) }
                        .padding(vertical = 4.dp)
                        .testTag(item.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(pillBg)
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.badgeCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge(containerColor = GoldenCoin, contentColor = Color(0xFF1F1400)) {
                                        Text(item.badgeCount.toString(), fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isSelected) item.activeIcon else item.inactiveIcon,
                                    contentDescription = item.title,
                                    tint = contentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = if (isSelected) item.activeIcon else item.inactiveIcon,
                                contentDescription = item.title,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Text(
                        text = item.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = contentColor
                    )
                }
            }
        }
    }
}
