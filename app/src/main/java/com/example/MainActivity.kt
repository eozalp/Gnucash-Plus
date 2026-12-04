package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.widget.GnuCashVoiceWidgetProvider
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.AccountRegisterScreen
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.PasscodeScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ScheduledScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.screens.VoiceAiScreen
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.GnuCashViewModel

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
                        val voiceMemos by viewModel.voiceMemos.collectAsStateWithLifecycle()
                        val pendingProposals by viewModel.pendingProposals.collectAsStateWithLifecycle()
                        val ledgerImportState by viewModel.ledgerImportState.collectAsStateWithLifecycle()

                        val accountSearchQuery by viewModel.accountSearchQuery.collectAsStateWithLifecycle()
                        val txnSearchQuery by viewModel.txnSearchQuery.collectAsStateWithLifecycle()
                        val txnFilterAccount by viewModel.txnFilterAccount.collectAsStateWithLifecycle()

                        val reportPeriod by viewModel.reportPeriod.collectAsStateWithLifecycle()
                        val periodIncome by viewModel.periodIncome.collectAsStateWithLifecycle()
                        val periodExpenses by viewModel.periodExpenses.collectAsStateWithLifecycle()
                        val categoryExpenses by viewModel.categoryExpenses.collectAsStateWithLifecycle()
                        val monthlyBars by viewModel.monthlyBars.collectAsStateWithLifecycle()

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
                        } else {
                            var ledgerSubTab by remember { mutableIntStateOf(0) }

                            Scaffold(
                                modifier = Modifier.fillMaxSize(),
                                topBar = {
                                    TopAppBar(
                                        title = {
                                            Text(
                                                text = when (currentScreen) {
                                                    AppScreen.VOICE_AI -> appStrings.titleVoiceAi
                                                    AppScreen.ACCOUNTS -> appStrings.titleAccounts
                                                    AppScreen.LEDGER -> appStrings.titleLedger
                                                    AppScreen.REPORTS -> appStrings.titleReports
                                                    AppScreen.SETTINGS -> appStrings.titleSettings
                                                    AppScreen.ACCOUNT_REGISTER -> appStrings.titleAccounts
                                                },
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.titleLarge
                                            )
                                        },
                                        navigationIcon = {
                                            Box(modifier = Modifier.padding(start = 12.dp, end = 8.dp)) {
                                                Image(
                                                    painter = painterResource(id = R.drawable.gnucash_icon),
                                                    contentDescription = appStrings.appTitle,
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                )
                                            }
                                        },
                                        actions = {
                                            // Quick Language Toggle Pill (TR / EN)
                                            Surface(
                                                onClick = {
                                                    val next = if (currentLanguage == AppLanguage.TURKISH) {
                                                        AppLanguage.ENGLISH
                                                    } else {
                                                        AppLanguage.TURKISH
                                                    }
                                                    viewModel.setLanguage(next)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                color = ForestGreenPrimary.copy(alpha = 0.14f),
                                                modifier = Modifier
                                                    .padding(end = 8.dp)
                                                    .testTag("topbar_language_toggle")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${currentLanguage.code.uppercase()} · $baseCurrency",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = ForestGreenPrimary
                                                    )
                                                }
                                            }

                                            if (!currentPin.isNullOrBlank()) {
                                                IconButton(
                                                    onClick = { viewModel.lockApp() },
                                                    modifier = Modifier.testTag("lock_app_button")
                                                ) {
                                                    Icon(
                                                        Icons.Default.Lock,
                                                        contentDescription = "Lock",
                                                        tint = ForestGreenPrimary
                                                    )
                                                }
                                            }
                                        },
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = MaterialTheme.colorScheme.surface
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
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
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
                                                TabRow(selectedTabIndex = ledgerSubTab) {
                                                    Tab(
                                                        selected = ledgerSubTab == 0,
                                                        onClick = { ledgerSubTab = 0 },
                                                        text = { Text(appStrings.ledgerTabTransactions, fontWeight = FontWeight.SemiBold) }
                                                    )
                                                    Tab(
                                                        selected = ledgerSubTab == 1,
                                                        onClick = { ledgerSubTab = 1 },
                                                        text = { Text(appStrings.ledgerTabScheduled, fontWeight = FontWeight.SemiBold) }
                                                    )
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
                                                currentPeriod = reportPeriod,
                                                onPeriodSelected = { viewModel.setReportPeriod(it) },
                                                periodIncome = periodIncome,
                                                periodExpenses = periodExpenses,
                                                categoryExpenses = categoryExpenses,
                                                monthlyBars = monthlyBars,
                                                totalAssets = totalAssets,
                                                totalLiabilities = totalLiabilities,
                                                netWorth = netWorth,
                                                baseCurrency = baseCurrency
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
                                                importedModel = importedModel,
                                                llmBackend = llmBackend,
                                                onImportModelUri = { viewModel.importModelFromUri(it) },
                                                onDownloadHfModel = { url, name, token -> viewModel.downloadHfModel(url, name, token) },
                                                onRemoveModel = { viewModel.removeImportedModel() },
                                                onSetLlmBackend = { viewModel.setLlmBackend(it) },
                                                ledgerImportState = ledgerImportState,
                                                onImportLedgerUri = { uri, mode -> viewModel.importLedgerFromUri(uri, mode) },
                                                onClearLedgerImportState = { viewModel.clearLedgerImportState() },
                                                hasPin = !currentPin.isNullOrBlank(),
                                                onSetPin = { pin -> viewModel.setPin(pin) },
                                                onResetData = { viewModel.resetToDefaultLedger() },
                                                onGenerateExport = { format -> viewModel.getExportString(format) }
                                            )
                                        }

                                        AppScreen.ACCOUNT_REGISTER -> {}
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

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        items.forEach { item ->
            val isSelected = currentScreen == item.screen
            NavigationBarItem(
                selected = isSelected,
                onClick = { onScreenSelected(item.screen) },
                icon = {
                    if (item.badgeCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(containerColor = ForestGreenPrimary, contentColor = Color.White) {
                                    Text(item.badgeCount.toString())
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isSelected) item.activeIcon else item.inactiveIcon,
                                contentDescription = item.title
                            )
                        }
                    } else {
                        Icon(
                            imageVector = if (isSelected) item.activeIcon else item.inactiveIcon,
                            contentDescription = item.title
                        )
                    }
                },
                label = { Text(item.title, maxLines = 1, fontSize = 11.sp) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = ForestGreenPrimary.copy(alpha = 0.2f),
                    selectedIconColor = ForestGreenPrimary,
                    selectedTextColor = ForestGreenPrimary
                ),
                modifier = Modifier.testTag(item.testTag)
            )
        }
    }
}
