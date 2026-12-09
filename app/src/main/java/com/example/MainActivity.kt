package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.git.MergeConflictStrategy
import com.example.data.importexport.ImportMode
import com.example.data.local.LedgerBook
import com.example.data.local.LinkedStorageKind
import com.example.data.repository.ExportFormat
import com.example.data.repository.GnuCashRepository
import com.example.model.CurrencyInfo
import com.example.ui.components.AlvetakMotion
import com.example.ui.components.AlvetakSnackbarHost
import com.example.ui.components.tactilePress
import com.example.ui.dialogs.DriveConflictDialog
import com.example.ui.dialogs.ExportGnuCashDialog
import com.example.ui.dialogs.GitHistorySheet
import com.example.ui.dialogs.LedgerTransferProgressDialogs
import com.example.ui.dialogs.LocalBackupsSheet
import com.example.ui.dialogs.OpenGnuCashFileDialog
import com.example.ui.dialogs.ReloadGuardSheet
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarResult
import com.example.ui.components.AlvetakBottomNavBar
import com.example.ui.theme.LocalHideBalances
import com.example.ui.viewmodel.AppThemeMode
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.GnuCashViewModel
import com.example.widget.GnuCashVoiceWidgetProvider
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: GnuCashViewModel by viewModels()
    private val focusInputTrigger = mutableIntStateOf(0)
    private val incomingExternalFileUri = mutableStateOf<Uri?>(null)

    override fun onResume() {
        super.onResume()
        viewModel.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                if (intent.data != null) {
                    incomingExternalFileUri.value = intent.data
                    return
                }
            }
            "com.example.ACTION_QUICK_TRANSACTION" -> {
                viewModel.openTransactionEditor(contextAccountId = null)
                intent.action = null
                return
            }
            "com.example.ACTION_SMART_INPUT" -> {
                viewModel.navigateTo(AppScreen.VOICE_AI)
                focusInputTrigger.intValue += 1
                intent.action = null
                return
            }
        }
        when (intent.getStringExtra(GnuCashVoiceWidgetProvider.EXTRA_WIDGET_ACTION)) {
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
        handleIncomingIntent(intent)

        setContent {
            val currentLanguage by viewModel.language.collectAsStateWithLifecycle()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val hideBalances by viewModel.hideBalances.collectAsStateWithLifecycle()
            val biometricEnabled by viewModel.biometricEnabled.collectAsStateWithLifecycle()
            val appStrings = remember(currentLanguage) { stringsFor(currentLanguage) }
            val isTr = currentLanguage == AppLanguage.TURKISH
            val useDarkTheme = when (themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            CompositionLocalProvider(
                LocalAppStrings provides appStrings,
                LocalHideBalances provides hideBalances
            ) {
                MyApplicationTheme(darkTheme = useDarkTheme) {
                    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
                    val hasPin by viewModel.hasPin.collectAsStateWithLifecycle()

                    AnimatedContent(
                        targetState = isLocked,
                        transitionSpec = {
                            fadeIn(tween(160, easing = AlvetakMotion.EmphasizedDecelerate)) togetherWith
                                fadeOut(tween(120))
                        },
                        label = "AppLockTransition"
                    ) { locked ->
                    if (locked) {
                        PasscodeScreen(
                            onUnlock = { pin -> viewModel.unlock(pin) },
                            biometricEnabled = biometricEnabled,
                            onBiometricUnlock = { viewModel.unlockWithBiometric() }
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
                        val ledgerCurrency by viewModel.ledgerCurrency.collectAsStateWithLifecycle()
                        val inputCurrency by viewModel.inputCurrency.collectAsStateWithLifecycle()
                        val allCurrencies by viewModel.allCurrencies.collectAsStateWithLifecycle()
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
                        val localBackups by viewModel.localBackups.collectAsStateWithLifecycle()
                        val integrityReport by viewModel.integrityReport.collectAsStateWithLifecycle()
                        val driveSaveConflict by viewModel.driveSaveConflict.collectAsStateWithLifecycle()
                        val reloadGuardPrompt by viewModel.reloadGuardPrompt.collectAsStateWithLifecycle()
                        val isAutoSyncing by viewModel.isAutoSyncing.collectAsStateWithLifecycle()
                        val autoSyncError by viewModel.autoSyncError.collectAsStateWithLifecycle()
                        val fileSyncNotice by viewModel.fileSyncNotice.collectAsStateWithLifecycle()
                        val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
                        val gitCommits by viewModel.gitCommits.collectAsStateWithLifecycle()
                        val gitStats by viewModel.gitStats.collectAsStateWithLifecycle()
                        val needsFilePermissionRelink by viewModel.needsFilePermissionRelink.collectAsStateWithLifecycle()
                        val quickTemplates by viewModel.quickTemplates.collectAsStateWithLifecycle()
                        val homeFinancialPulse by viewModel.homeFinancialPulse.collectAsStateWithLifecycle()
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
                        val snackbarHostState = remember { SnackbarHostState() }
                        val haptic = LocalHapticFeedback.current
                        val scope = rememberCoroutineScope()

                        fun showFeedback(
                            messageTr: String,
                            messageEn: String,
                            strongHaptic: Boolean = false,
                            allowUndo: Boolean = false
                        ) {
                            haptic.performHapticFeedback(
                                if (strongHaptic) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                            )
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val res = snackbarHostState.showSnackbar(
                                    message = if (isTr) messageTr else messageEn,
                                    actionLabel = if (allowUndo) (if (isTr) "Geri Al" else "Undo") else null,
                                    duration = if (allowUndo) SnackbarDuration.Long else SnackbarDuration.Short
                                )
                                if (allowUndo && res == SnackbarResult.ActionPerformed) {
                                    viewModel.undoLatestCommit()
                                }
                            }
                        }

                        LaunchedEffect(fileSyncNotice) {
                            val notice = fileSyncNotice ?: return@LaunchedEffect
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                message = notice,
                                duration = SnackbarDuration.Short
                            )
                            viewModel.clearFileSyncNotice()
                        }

                        var showManageBooksDialog by remember { mutableStateOf(false) }
                        var showExportDialog by remember { mutableStateOf(false) }
                        var showLocalBackupsSheet by remember { mutableStateOf(false) }
                        var showGitHistorySheet by remember { mutableStateOf(false) }
                        var pendingExportFormatName by rememberSaveable { mutableStateOf(ExportFormat.GNUCASH_GZIP.name) }
                        var pendingExportIncremental by rememberSaveable { mutableStateOf(false) }
                        var pendingLinkAfterExport by rememberSaveable { mutableStateOf(false) }

                        val openFileLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocument()
                        ) { uri ->
                            viewModel.onExternalFilePickerClosed()
                            if (uri != null) {
                                incomingExternalFileUri.value = uri
                            }
                        }

                        val relinkFileLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocument()
                        ) { uri ->
                            viewModel.onExternalFilePickerClosed()
                            if (uri != null) {
                                viewModel.relinkMountedFileWithoutDataLoss(uri)
                            }
                        }

                        val createExportFileLauncher = rememberLauncherForActivityResult(
                            contract = CreateExportDocumentContract
                        ) { uri ->
                            viewModel.onExternalFilePickerClosed()
                            if (uri != null) {
                                val resolvedFormat = runCatching {
                                    ExportFormat.valueOf(pendingExportFormatName)
                                }.getOrDefault(ExportFormat.GNUCASH_GZIP)
                                viewModel.exportLedgerToUri(
                                    uri = uri,
                                    format = resolvedFormat,
                                    incrementalOnly = pendingExportIncremental,
                                    linkAfterExport = pendingLinkAfterExport
                                )
                            }
                            pendingLinkAfterExport = false
                        }

                        fun launchOpenFilePicker() {
                            viewModel.onExternalFilePickerOpened()
                            openFileLauncher.launch(arrayOf("*/*"))
                        }

                        fun launchRelinkFilePicker() {
                            viewModel.onExternalFilePickerOpened()
                            relinkFileLauncher.launch(arrayOf("*/*"))
                        }

                        fun launchExportSaveAs(format: ExportFormat, incremental: Boolean, linkOnSave: Boolean = false) {
                            pendingExportFormatName = format.name
                            pendingExportIncremental = incremental
                            pendingLinkAfterExport = linkOnSave
                            val suggestedName = format.suggestedFileName(
                                linkedFileName = activeBook.linkedFileName,
                                incremental = incremental
                            )
                            viewModel.onExternalFilePickerOpened()
                            createExportFileLauncher.launch(suggestedName to format.mimeType)
                        }

                        val accountDepthMap = remember(flatAccounts) {
                            val byId = flatAccounts.associateBy { it.id }
                            flatAccounts.associate { acc ->
                                var d = 0
                                var curr = acc.parentId
                                while (curr != null && d < 12) {
                                    d++
                                    curr = byId[curr]?.parentId
                                }
                                acc.id to d
                            }
                        }

                        var lastMainTabScreen by remember { mutableStateOf(AppScreen.ACCOUNTS) }
                        if (currentScreen == AppScreen.ACCOUNTS || currentScreen == AppScreen.LEDGER || currentScreen == AppScreen.REPORTS) {
                            lastMainTabScreen = currentScreen
                        }
                        var lastSecondaryScreen by remember { mutableStateOf(AppScreen.SETTINGS) }
                        if (currentScreen == AppScreen.SCHEDULED || currentScreen == AppScreen.SETTINGS) {
                            lastSecondaryScreen = currentScreen
                        }

                        val activeBucket = when {
                            currentScreen == AppScreen.TRANSACTION_EDITOR && transactionEditorRequest != null -> NavBucket.EDITOR
                            currentScreen == AppScreen.VOICE_AI -> NavBucket.SMART_INPUT
                            currentScreen == AppScreen.AI_DIAGNOSTICS -> NavBucket.AI_DIAGNOSTICS
                            currentScreen == AppScreen.ACCOUNTS || currentScreen == AppScreen.LEDGER || currentScreen == AppScreen.REPORTS -> NavBucket.MAIN_TABS
                            currentScreen == AppScreen.ACCOUNT_REGISTER && selectedAccountId != null -> NavBucket.REGISTER
                            else -> NavBucket.SECONDARY
                        }

                        val rootNavKey = RootNavKey(
                            bucket = activeBucket,
                            accountId = if (activeBucket == NavBucket.REGISTER) selectedAccountId else null,
                            accountDepth = if (activeBucket == NavBucket.REGISTER) (accountDepthMap[selectedAccountId] ?: 0) else 0,
                            editorRequest = if (activeBucket == NavBucket.EDITOR) transactionEditorRequest else null
                        )

                        BackHandler(enabled = drawerState.isOpen) {
                            scope.launch { drawerState.close() }
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                            ModalNavigationDrawer(
                                drawerState = drawerState,
                                gesturesEnabled = activeBucket != NavBucket.EDITOR && activeBucket != NavBucket.SMART_INPUT && activeBucket != NavBucket.AI_DIAGNOSTICS,
                                drawerContent = {
                                    GnuCashDrawerSheet(
                                        books = books,
                                        activeBook = activeBook,
                                        currentScreen = currentScreen,
                                        pendingProposalCount = pendingProposals.size,
                                        isAutoSyncing = isAutoSyncing,
                                        onSwitchBook = { bookId ->
                                            val chosenName = books.firstOrNull { it.id == bookId }?.name.orEmpty()
                                            viewModel.switchBook(bookId)
                                            scope.launch { drawerState.close() }
                                            if (chosenName.isNotBlank()) {
                                                showFeedback("Defter: $chosenName", "Book: $chosenName")
                                            }
                                        },
                                        onOpenManageBooks = {
                                            scope.launch { drawerState.close() }
                                            showManageBooksDialog = true
                                        },
                                        onSaveToLinkedDrive = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            scope.launch { drawerState.close() }
                                            viewModel.saveToLinkedDriveFile()
                                        },
                                        onReloadFromLinkedDrive = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            scope.launch { drawerState.close() }
                                            viewModel.requestReloadFromLinkedFile()
                                        },
                                        onOpenFile = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            scope.launch { drawerState.close() }
                                            launchOpenFilePicker()
                                        },
                                        onOpenExport = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            scope.launch { drawerState.close() }
                                            showExportDialog = true
                                        },
                                        onNavigate = { targetScreen ->
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.navigateTo(targetScreen)
                                            scope.launch { drawerState.close() }
                                        }
                                    )
                                }
                            ) {
                                AnimatedContent(
                                    targetState = rootNavKey,
                                    modifier = Modifier.fillMaxSize(),
                                    transitionSpec = {
                                        when {
                                            targetState.bucket == NavBucket.EDITOR || targetState.bucket == NavBucket.SMART_INPUT -> AlvetakMotion.modalSlideUpTransition()
                                            initialState.bucket == NavBucket.EDITOR || initialState.bucket == NavBucket.SMART_INPUT -> AlvetakMotion.modalSlideDownTransition()
                                            targetState.bucket == NavBucket.AI_DIAGNOSTICS -> AlvetakMotion.drillInTransition()
                                            initialState.bucket == NavBucket.AI_DIAGNOSTICS -> AlvetakMotion.drillOutTransition()
                                            initialState.bucket == NavBucket.MAIN_TABS && targetState.bucket == NavBucket.REGISTER ->
                                                AlvetakMotion.drillInTransition()
                                            initialState.bucket == NavBucket.REGISTER && targetState.bucket == NavBucket.MAIN_TABS ->
                                                AlvetakMotion.drillOutTransition()
                                            initialState.bucket == NavBucket.REGISTER && targetState.bucket == NavBucket.REGISTER -> {
                                                when {
                                                    targetState.accountDepth > initialState.accountDepth -> AlvetakMotion.drillInTransition()
                                                    targetState.accountDepth < initialState.accountDepth -> AlvetakMotion.drillOutTransition()
                                                    else -> AlvetakMotion.tabSlideTransition(forward = true)
                                                }
                                            }
                                            targetState.bucket == NavBucket.REGISTER -> AlvetakMotion.drillInTransition()
                                            initialState.bucket == NavBucket.REGISTER -> AlvetakMotion.drillOutTransition()
                                            else -> AlvetakMotion.drawerDestinationTransition()
                                        }
                                    },
                                    label = "RootScreenTransition"
                                ) { nav ->
                                    when (nav.bucket) {
                                        NavBucket.EDITOR -> {
                                            val req = nav.editorRequest ?: transactionEditorRequest
                                            if (req != null) {
                                                TransactionEditorScreen(
                                                    contextAccountId = req.contextAccountId,
                                                    editingTransaction = req.editingTransaction,
                                                    openSplitEditorInitially = req.openSplitEditorInitially,
                                                    flatAccounts = flatAccounts,
                                                    baseCurrency = baseCurrency,
                                                    inputCurrency = inputCurrency,
                                                    ledgerCurrency = ledgerCurrency,
                                                    allCurrencies = allCurrencies,
                                                    ratesMap = ratesMap,
                                                    allTransactions = allTransactions,
                                                    quickTemplates = quickTemplates,
                                                    onBack = { viewModel.closeTransactionEditor() },
                                                    onSaveSimple = { title, time, note, fromAcc, toAcc, amt, curr, num, amtMicros ->
                                                        viewModel.saveTransaction(
                                                            title = title,
                                                            timestamp = time,
                                                            note = note,
                                                            fromAccountId = fromAcc,
                                                            toAccountId = toAcc,
                                                            amountCents = amt,
                                                            currencyCode = curr,
                                                            transactionNumber = num,
                                                            amountMicros = amtMicros
                                                        )
                                                        viewModel.closeTransactionEditor()
                                                        showFeedback("İşlem kaydedildi", "Transaction saved", strongHaptic = true, allowUndo = true)
                                                    },
                                                    onSaveSplits = { txn ->
                                                        viewModel.saveMultiSplitTransaction(txn)
                                                        viewModel.closeTransactionEditor()
                                                        showFeedback("İşlem kaydedildi", "Transaction saved", strongHaptic = true, allowUndo = true)
                                                    },
                                                    onSaveSchedule = { sched ->
                                                        viewModel.saveScheduledTransaction(sched)
                                                    }
                                                )
                                            }
                                        }

                                        NavBucket.SMART_INPUT -> {
                                            VoiceAiScreen(
                                                merchantRulesCount = merchantRulesCount,
                                                lastAutoRecordedBanner = lastAutoRecordedBanner,
                                                onUndoLastAutoRecorded = {
                                                    viewModel.undoLastAutoRecorded()
                                                    showFeedback("Otomatik kayıt geri alındı", "Auto-recorded entry undone")
                                                },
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
                                                onAcceptProposal = {
                                                    viewModel.acceptProposal(it)
                                                    showFeedback("Deftere işlendi", "Posted to ledger", strongHaptic = true)
                                                },
                                                onDenyProposal = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewModel.denyProposal(it)
                                                },
                                                onAcceptSelected = {
                                                    viewModel.acceptSelectedProposals()
                                                    showFeedback("Seçilenler deftere işlendi", "Selected entries posted", strongHaptic = true)
                                                },
                                                onDenySelected = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewModel.denySelectedProposals()
                                                },
                                                onAcceptAll = {
                                                    viewModel.acceptAllProposals()
                                                    showFeedback("Tümü deftere işlendi", "All entries posted", strongHaptic = true)
                                                },
                                                onDenyAll = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewModel.denyAllProposals()
                                                },
                                                focusInputTrigger = focusInputTrigger.intValue,
                                                onBack = { viewModel.closeSmartInput() }
                                            )
                                        }

                                        NavBucket.AI_DIAGNOSTICS -> {
                                            AiAndDiagnosticsScreen(
                                                autoRecordHighConfidence = autoRecordHighConfidence,
                                                onSetAutoRecordHighConfidence = { viewModel.setAutoRecordHighConfidence(it) },
                                                merchantRulesCount = merchantRulesCount,
                                                onClearMerchantMemory = {
                                                    viewModel.clearMerchantMemory()
                                                    showFeedback("Öğrenilen kurallar temizlendi", "Merchant memory cleared")
                                                },
                                                debugLogCount = debugLogCount,
                                                onBuildDebugLog = { viewModel.buildDebugLogReport() },
                                                onClearDebugLog = {
                                                    viewModel.clearDebugLog()
                                                    showFeedback("Kayıt günlüğü temizlendi", "Debug log cleared")
                                                },
                                                onBack = { viewModel.navigateTo(AppScreen.SETTINGS) }
                                            )
                                        }

                                        NavBucket.MAIN_TABS -> {
                                            BackHandler(enabled = lastMainTabScreen != AppScreen.ACCOUNTS) {
                                                viewModel.navigateTo(AppScreen.ACCOUNTS)
                                            }

                                            Scaffold(
                                                modifier = Modifier.fillMaxSize(),
                                                containerColor = MaterialTheme.colorScheme.background,
                                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                                bottomBar = {
                                                    AlvetakBottomNavBar(
                                                        currentScreen = lastMainTabScreen,
                                                        pendingProposalCount = pendingProposals.size,
                                                        onSelectScreen = { viewModel.navigateTo(it) }
                                                    )
                                                }
                                            ) { mainTabPadding ->
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(mainTabPadding)
                                                        .consumeWindowInsets(mainTabPadding)
                                                ) {
                                                    val tabScreen = lastMainTabScreen
                                                    when (tabScreen) {
                                                        AppScreen.ACCOUNTS -> {
                                                            AccountsScreen(
                                                                accountsTree = accountsTree,
                                                                flatAccounts = flatAccounts,
                                                                accountLastUsedMap = accountLastUsedMap,
                                                                baseCurrency = baseCurrency,
                                                                ledgerCurrency = ledgerCurrency,
                                                                selectedTabIndex = accountsTabIndex,
                                                                onSelectTab = { viewModel.setAccountsTabIndex(it) },
                                                                searchQuery = accountSearchQuery,
                                                                onSearchQueryChange = { viewModel.setAccountSearchQuery(it) },
                                                                pendingProposalCount = pendingProposals.size,
                                                                onOpenDrawer = {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    scope.launch { drawerState.open() }
                                                                },
                                                                onOpenSmartInput = {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    viewModel.navigateTo(AppScreen.VOICE_AI)
                                                                },
                                                                onOpenAccountRegister = { viewModel.openAccountRegister(it) },
                                                                onQuickAddTransaction = { accId ->
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    viewModel.openTransactionEditor(contextAccountId = accId)
                                                                },
                                                                onToggleFavorite = { accId, fav ->
                                                                    viewModel.toggleAccountFavorite(accId, fav)
                                                                },
                                                                onSaveAccount = {
                                                                    viewModel.saveAccount(it)
                                                                    showFeedback("Hesap kaydedildi", "Account saved")
                                                                },
                                                                onDeleteAccount = { accId ->
                                                                    viewModel.deleteAccount(accId) { result ->
                                                                        if (result is com.example.data.repository.AccountDeleteResult.Deleted) {
                                                                            showFeedback(
                                                                                if (result.deletedTransactionsCount > 0) "Hesap ve ${result.deletedTransactionsCount} işlem silindi" else "Hesap silindi",
                                                                                if (result.deletedTransactionsCount > 0) "Account & ${result.deletedTransactionsCount} txn(s) deleted" else "Account deleted",
                                                                                allowUndo = true
                                                                            )
                                                                        }
                                                                    }
                                                                },
                                                                financialPulse = homeFinancialPulse,
                                                                activeBook = activeBook,
                                                                isAutoSyncing = isAutoSyncing,
                                                                autoSyncError = autoSyncError,
                                                                needsFilePermissionRelink = needsFilePermissionRelink,
                                                                gitStats = gitStats,
                                                                hideBalances = hideBalances,
                                                                onToggleHideBalances = { viewModel.toggleHideBalances() },
                                                                onOpenReports = { viewModel.navigateTo(AppScreen.REPORTS) },
                                                                onOpenSyncOrGit = {
                                                                    when {
                                                                        needsFilePermissionRelink -> launchRelinkFilePicker()
                                                                        activeBook.isLinkedToFile -> viewModel.navigateTo(AppScreen.SETTINGS)
                                                                        else -> {
                                                                            viewModel.refreshGitHistory()
                                                                            showGitHistorySheet = true
                                                                        }
                                                                    }
                                                                },
                                                                onOpenNewTransaction = {
                                                                    viewModel.openTransactionEditor(contextAccountId = null)
                                                                },
                                                                bottomBar = {}
                                                            )
                                                        }

                                                        AppScreen.LEDGER, AppScreen.REPORTS -> {
                                                            Scaffold(
                                                                modifier = Modifier.fillMaxSize(),
                                                                containerColor = MaterialTheme.colorScheme.background,
                                                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                                                topBar = {
                                                                    TopAppBar(
                                                                        title = {
                                                                            val titleText = if (tabScreen == AppScreen.LEDGER) {
                                                                                if (isTr) "İşlem Arama" else "Search Transactions"
                                                                            } else {
                                                                                appStrings.titleReports
                                                                            }
                                                                            Text(
                                                                                text = titleText,
                                                                                color = Color.White,
                                                                                fontSize = 20.sp,
                                                                                fontWeight = FontWeight.Medium,
                                                                                maxLines = 1,
                                                                                overflow = TextOverflow.Ellipsis
                                                                            )
                                                                        },
                                                                        navigationIcon = {
                                                                            IconButton(
                                                                                onClick = {
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                                    scope.launch { drawerState.open() }
                                                                                },
                                                                                modifier = Modifier
                                                                                    .tactilePress(0.90f)
                                                                                    .testTag("secondary_drawer_button")
                                                                            ) {
                                                                                Icon(
                                                                                    Icons.Default.Menu,
                                                                                    contentDescription = "Menu",
                                                                                    tint = Color.White
                                                                                )
                                                                            }
                                                                        },
                                                                        actions = {
                                                                            IconButton(
                                                                                onClick = {
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                                    viewModel.navigateTo(AppScreen.VOICE_AI)
                                                                                },
                                                                                modifier = Modifier
                                                                                    .tactilePress(0.90f)
                                                                                    .testTag("topbar_smart_input_button")
                                                                            ) {
                                                                                if (pendingProposals.isNotEmpty()) {
                                                                                    BadgedBox(
                                                                                        badge = {
                                                                                            Badge(
                                                                                                containerColor = Color.White,
                                                                                                contentColor = GnuCashGreen
                                                                                            ) {
                                                                                                Text(pendingProposals.size.toString(), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                                                            }
                                                                                        }
                                                                                    ) {
                                                                                        Icon(Icons.Default.Bolt, contentDescription = appStrings.navVoiceAi, tint = Color.White)
                                                                                    }
                                                                                } else {
                                                                                    Icon(Icons.Default.Bolt, contentDescription = appStrings.navVoiceAi, tint = Color.White)
                                                                                }
                                                                            }

                                                                            if (hasPin) {
                                                                                IconButton(
                                                                                    onClick = {
                                                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                                        viewModel.lockApp()
                                                                                    },
                                                                                    modifier = Modifier
                                                                                        .tactilePress(0.90f)
                                                                                        .testTag("lock_app_button")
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
                                                            ) { tabInnerPadding ->
                                                                Box(
                                                                    modifier = Modifier
                                                                        .fillMaxSize()
                                                                        .padding(tabInnerPadding)
                                                                        .consumeWindowInsets(tabInnerPadding)
                                                                        .imePadding()
                                                                ) {
                                                                    when (tabScreen) {
                                                                        AppScreen.LEDGER -> {
                                                                            TransactionsScreen(
                                                                                transactions = filteredTransactions,
                                                                                flatAccounts = flatAccounts,
                                                                                baseCurrency = baseCurrency,
                                                                                inputCurrency = inputCurrency,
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
                                                                                    showFeedback("İşlem kaydedildi", "Transaction saved", strongHaptic = true, allowUndo = true)
                                                                                },
                                                                                onSaveTransactionSplits = { txn ->
                                                                                    viewModel.saveMultiSplitTransaction(txn)
                                                                                    showFeedback("İşlem kaydedildi", "Transaction saved", strongHaptic = true, allowUndo = true)
                                                                                },
                                                                                onDeleteTransaction = { id ->
                                                                                    viewModel.deleteTransaction(id)
                                                                                    showFeedback("İşlem silindi", "Transaction deleted", allowUndo = true)
                                                                                },
                                                                                onToggleReconciliation = { split ->
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                                    viewModel.toggleReconciledState(split)
                                                                                },
                                                                                onOpenTransactionEditor = { ctxAccId, editTxn ->
                                                                                    viewModel.openTransactionEditor(
                                                                                        contextAccountId = ctxAccId,
                                                                                        editingTransaction = editTxn
                                                                                    )
                                                                                }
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

                                                                        else -> Unit
                                                                    }
                                                                }
                                                            }
                                                        }

                                                        else -> Unit
                                                    }
                                                }
                                            }
                                        }

                                        NavBucket.REGISTER -> {
                                            val regAccountId = nav.accountId
                                            if (regAccountId != null) {
                                                AccountRegisterScreen(
                                                    accountId = regAccountId,
                                                    flatAccounts = flatAccounts,
                                                    allTransactions = allTransactions,
                                                    baseCurrency = baseCurrency,
                                                    ratesMap = ratesMap,
                                                    pendingProposalCount = pendingProposals.size,
                                                    onOpenDrawer = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        scope.launch { drawerState.open() }
                                                    },
                                                    onNavigateUp = { viewModel.navigateUpFromAccountRegister() },
                                                    onOpenSubAccount = { viewModel.openAccountRegister(it) },
                                                    onOpenSmartInput = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        viewModel.navigateTo(AppScreen.VOICE_AI)
                                                    },
                                                    onToggleFavorite = { accId, fav ->
                                                        viewModel.toggleAccountFavorite(accId, fav)
                                                    },
                                                    onOpenTransactionEditor = { ctxAccId, editTxn ->
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        viewModel.openTransactionEditor(
                                                            contextAccountId = ctxAccId,
                                                            editingTransaction = editTxn
                                                        )
                                                    },
                                                    onDeleteTransaction = {
                                                        viewModel.deleteTransaction(it)
                                                        showFeedback("İşlem silindi", "Transaction deleted", allowUndo = true)
                                                    },
                                                    onDuplicateTransaction = { orig ->
                                                        viewModel.saveMultiSplitTransaction(
                                                            orig.copy(
                                                                id = GnuCashRepository.newGnuCashGuid(),
                                                                timestamp = System.currentTimeMillis(),
                                                                splits = orig.splits.map { s ->
                                                                    s.copy(id = GnuCashRepository.newGnuCashGuid())
                                                                }
                                                            )
                                                        )
                                                        showFeedback("İşlem çoğaltıldı", "Transaction duplicated", allowUndo = true)
                                                    },
                                                    onMoveTransaction = { orig, fromAccId, targetAccId ->
                                                        val targetAcc = flatAccounts.firstOrNull { it.id == targetAccId }
                                                        if (targetAcc != null && fromAccId != targetAccId) {
                                                            val moved = orig.copy(
                                                                splits = orig.splits.map { s ->
                                                                    if (s.accountId == fromAccId) {
                                                                        s.copy(accountId = targetAccId)
                                                                    } else s
                                                                }
                                                            )
                                                            viewModel.saveMultiSplitTransaction(moved)
                                                            showFeedback(
                                                                "İşlem taşındı: ${targetAcc.name}",
                                                                "Moved to ${targetAcc.name}",
                                                                allowUndo = true
                                                            )
                                                        }
                                                    },
                                                    onToggleReconciliation = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        viewModel.toggleReconciledState(it)
                                                    },
                                                    onSaveAccount = {
                                                        viewModel.saveAccount(it)
                                                        showFeedback("Hesap kaydedildi", "Account saved")
                                                    },
                                                    onDeleteAccount = { accId ->
                                                        viewModel.deleteAccount(accId) { result ->
                                                            if (result is com.example.data.repository.AccountDeleteResult.Deleted) {
                                                                viewModel.navigateUpFromAccountRegister()
                                                                showFeedback(
                                                                    if (result.deletedTransactionsCount > 0) "Hesap ve ${result.deletedTransactionsCount} işlem silindi" else "Hesap silindi",
                                                                    if (result.deletedTransactionsCount > 0) "Account & ${result.deletedTransactionsCount} txn(s) deleted" else "Account deleted",
                                                                    allowUndo = true
                                                                )
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                        }

                                        NavBucket.SECONDARY -> {
                                            BackHandler {
                                                viewModel.navigateTo(AppScreen.ACCOUNTS)
                                            }

                                            Scaffold(
                                                modifier = Modifier.fillMaxSize(),
                                                containerColor = MaterialTheme.colorScheme.background,
                                                topBar = {
                                                    TopAppBar(
                                                        title = {
                                                            val titleText = when (lastSecondaryScreen) {
                                                                AppScreen.SCHEDULED -> if (isTr) "Planlı İşlemler" else "Scheduled Actions"
                                                                AppScreen.SETTINGS -> appStrings.titleSettings
                                                                else -> appStrings.titleAccounts
                                                            }
                                                            Text(
                                                                text = titleText,
                                                                color = Color.White,
                                                                fontSize = 20.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        },
                                                        navigationIcon = {
                                                            IconButton(
                                                                onClick = {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    scope.launch { drawerState.open() }
                                                                },
                                                                modifier = Modifier
                                                                    .tactilePress(0.90f)
                                                                    .testTag("secondary_drawer_button")
                                                            ) {
                                                                Icon(
                                                                    Icons.Default.Menu,
                                                                    contentDescription = "Menu",
                                                                    tint = Color.White
                                                                )
                                                            }
                                                        },
                                                        actions = {
                                                            IconButton(
                                                                onClick = {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    viewModel.navigateTo(AppScreen.VOICE_AI)
                                                                },
                                                                modifier = Modifier
                                                                    .tactilePress(0.90f)
                                                                    .testTag("topbar_smart_input_button")
                                                            ) {
                                                                if (pendingProposals.isNotEmpty()) {
                                                                    BadgedBox(
                                                                        badge = {
                                                                            Badge(
                                                                                containerColor = Color.White,
                                                                                contentColor = GnuCashGreen
                                                                            ) {
                                                                                Text(pendingProposals.size.toString(), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                                            }
                                                                        }
                                                                    ) {
                                                                        Icon(Icons.Default.Bolt, contentDescription = appStrings.navVoiceAi, tint = Color.White)
                                                                    }
                                                                } else {
                                                                    Icon(Icons.Default.Bolt, contentDescription = appStrings.navVoiceAi, tint = Color.White)
                                                                }
                                                            }

                                                            if (hasPin) {
                                                                IconButton(
                                                                    onClick = {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                        viewModel.lockApp()
                                                                    },
                                                                    modifier = Modifier
                                                                        .tactilePress(0.90f)
                                                                        .testTag("lock_app_button")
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
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(innerPadding)
                                                        .consumeWindowInsets(innerPadding)
                                                        .imePadding()
                                                ) {
                                                    when (lastSecondaryScreen) {
                                                        AppScreen.SCHEDULED -> {
                                                            ScheduledScreen(
                                                                scheduledTransactions = scheduledTransactions,
                                                                flatAccounts = flatAccounts,
                                                                baseCurrency = baseCurrency,
                                                                onSaveSchedule = { sched ->
                                                                    viewModel.saveScheduledTransaction(sched)
                                                                    showFeedback("Planlı işlem kaydedildi", "Schedule saved")
                                                                },
                                                                onDeleteSchedule = { id ->
                                                                    viewModel.deleteScheduledTransaction(id)
                                                                    showFeedback("Planlı işlem silindi", "Schedule deleted")
                                                                },
                                                                onExecuteNow = { id ->
                                                                    viewModel.executeScheduledTransactionNow(id)
                                                                    showFeedback("Planlı işlem kaydedildi", "Scheduled transaction posted", strongHaptic = true)
                                                                }
                                                            )
                                                        }

                                                        AppScreen.SETTINGS -> {
                                                            SettingsScreen(
                                                                activeBook = activeBook,
                                                                currentLanguage = currentLanguage,
                                                                onLanguageChange = { viewModel.setLanguage(it) },
                                                                ledgerCurrency = ledgerCurrency,
                                                                viewCurrency = baseCurrency,
                                                                onViewCurrencyChange = { viewModel.setViewCurrency(it) },
                                                                inputCurrency = inputCurrency,
                                                                onInputCurrencyChange = { viewModel.setInputCurrency(it) },
                                                                allCurrencies = allCurrencies,
                                                                ratesMap = ratesMap,
                                                                exchangeRates = exchangeRates,
                                                                onUpdateManualRatesRelativeToLedger = {
                                                                    viewModel.updateManualRatesRelativeToLedger(it)
                                                                    showFeedback("Kurlar güncellendi", "Exchange rates updated")
                                                                },
                                                                onCreateCustomCurrency = { code, sym, name, rate ->
                                                                    val res = viewModel.createCustomCurrency(code, sym, name, rate)
                                                                    if (res.isSuccess) {
                                                                        showFeedback("Para birimi oluşturuldu", "Currency created")
                                                                    }
                                                                    res
                                                                },
                                                                onDeleteCustomCurrency = { code ->
                                                                    viewModel.deleteCustomCurrency(code)
                                                                    showFeedback("Özel para birimi silindi", "Custom currency deleted")
                                                                },
                                                                isFetchingLiveRates = isFetchingLiveRates,
                                                                lastFxSyncInfo = lastFxSyncInfo,
                                                                fxSyncError = fxSyncError,
                                                                onFetchLiveRates = { viewModel.fetchLiveExchangeRates() },
                                                                onOpenAiDiagnostics = { viewModel.navigateTo(AppScreen.AI_DIAGNOSTICS) },
                                                                onOpenFilePicker = { launchOpenFilePicker() },
                                                                onOpenExportDialog = { showExportDialog = true },
                                                                onSaveToLinkedDrive = { viewModel.saveToLinkedDriveFile() },
                                                                onReloadFromLinkedDrive = { viewModel.requestReloadFromLinkedFile() },
                                                                onUnlinkDriveFile = { viewModel.unlinkDriveFile() },
                                                                isAutoSyncing = isAutoSyncing,
                                                                autoSyncError = autoSyncError,
                                                                needsFilePermissionRelink = needsFilePermissionRelink,
                                                                onRelinkMountedFile = { launchRelinkFilePicker() },
                                                                onToggleAutoSync = { viewModel.setActiveBookAutoSync(it) },
                                                                localBackups = localBackups,
                                                                integrityReport = integrityReport,
                                                                isBackupBusy = isBackupBusy,
                                                                onCreateManualBackup = {
                                                                    viewModel.createManualBackup()
                                                                    showFeedback("Yerel yedek oluşturuluyor", "Creating verified local backup")
                                                                },
                                                                onOpenLocalBackups = {
                                                                    viewModel.refreshBackupsAndIntegrity(createDailyIfDue = false)
                                                                    showLocalBackupsSheet = true
                                                                },
                                                                gitStats = gitStats,
                                                                onOpenGitHistory = {
                                                                    viewModel.refreshGitHistory()
                                                                    showGitHistorySheet = true
                                                                },
                                                                themeMode = themeMode,
                                                                onThemeModeChange = { viewModel.setThemeMode(it) },
                                                                hideBalances = hideBalances,
                                                                onToggleHideBalances = { viewModel.toggleHideBalances() },
                                                                biometricEnabled = biometricEnabled,
                                                                onBiometricEnabledChange = { viewModel.setBiometricEnabled(it) },
                                                                hasPin = hasPin,
                                                                onSetPin = { pin -> viewModel.setPin(pin) },
                                                                onResetData = { viewModel.resetToDefaultLedger() }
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

                            val hasBottomBarVisible = activeBucket == NavBucket.MAIN_TABS
                            AlvetakSnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = if (hasBottomBarVisible) 80.dp else 0.dp)
                            )
                        }

                        if (showManageBooksDialog) {
                            ManageBooksDialog(
                                books = books,
                                activeBookId = activeBook.id,
                                allCurrencies = allCurrencies,
                                defaultNewBookCurrency = ledgerCurrency,
                                onSwitchBook = { viewModel.switchBook(it) },
                                onCreateBook = { name, curr -> viewModel.createNewBook(name, curr) },
                                onRenameBook = { id, name -> viewModel.renameBook(id, name) },
                                onDeleteBook = { viewModel.deleteBook(it) },
                                onDismiss = { showManageBooksDialog = false }
                            )
                        }

                        incomingExternalFileUri.value?.let { uri ->
                            val fileName = remember(uri) { viewModel.getDisplayNameForUri(uri) }
                            OpenGnuCashFileDialog(
                                fileName = fileName,
                                activeBookName = activeBook.name,
                                onOpenAsLinkedBook = {
                                    incomingExternalFileUri.value = null
                                    viewModel.openAndLinkExternalFile(uri, openAsNewBook = true)
                                },
                                onReplaceCurrentBook = {
                                    incomingExternalFileUri.value = null
                                    viewModel.openAndLinkExternalFile(uri, openAsNewBook = false, mode = ImportMode.REPLACE_LEDGER)
                                },
                                onMergeIntoCurrentBook = {
                                    incomingExternalFileUri.value = null
                                    viewModel.openAndLinkExternalFile(uri, openAsNewBook = false, mode = ImportMode.MERGE_LEDGER)
                                },
                                onDismiss = { incomingExternalFileUri.value = null }
                            )
                        }

                        if (showExportDialog) {
                            ExportGnuCashDialog(
                                activeBook = activeBook,
                                lastExportTimestampMs = lastExportTimestampMs,
                                newTransactionsSinceLastExport = newTransactionsSinceLastExport,
                                onSaveToLinkedDrive = { viewModel.saveToLinkedDriveFile() },
                                onLaunchSaveAs = { fmt, inc -> launchExportSaveAs(fmt, inc, linkOnSave = !inc && !activeBook.isLinkedToFile) },
                                onDismiss = { showExportDialog = false }
                            )
                        }

                        LedgerTransferProgressDialogs(
                            ledgerImportState = ledgerImportState,
                            ledgerExportState = ledgerExportState,
                            onClearImportState = { viewModel.clearLedgerImportState() },
                            onClearExportState = { viewModel.clearLedgerExportState() },
                            onSaveCopyToDrive = {
                                val linkedLower = (activeBook.linkedFileName ?: "").lowercase()
                                val fmt = when {
                                    activeBook.linkedFileIsGzip && linkedLower.endsWith(".gnca") -> ExportFormat.GNUCASH_GNCA
                                    activeBook.linkedFileIsGzip -> ExportFormat.GNUCASH_GZIP
                                    else -> ExportFormat.GNUCASH_XML
                                }
                                launchExportSaveAs(fmt, incremental = false, linkOnSave = true)
                            }
                        )

                        if (showLocalBackupsSheet) {
                            LocalBackupsSheet(
                                bookName = activeBook.name,
                                snapshots = localBackups,
                                integrityReport = integrityReport,
                                isBackupBusy = isBackupBusy,
                                onCreateBackupNow = {
                                    viewModel.createManualBackup()
                                    showFeedback("Doğrulanmış yedek kaydediliyor", "Saving verified snapshot")
                                },
                                onRestoreSnapshot = { snap ->
                                    viewModel.restoreFromBackup(snap)
                                },
                                onDeleteSnapshot = { snap ->
                                    viewModel.deleteLocalBackup(snap)
                                    showFeedback("Yedek silindi", "Snapshot deleted")
                                },
                                onDismiss = { showLocalBackupsSheet = false }
                            )
                        }

                        if (showGitHistorySheet) {
                            GitHistorySheet(
                                bookName = activeBook.name,
                                commits = gitCommits,
                                stats = gitStats,
                                isLinkedToFile = activeBook.isLinkedToFile,
                                onRevertCommit = { hash ->
                                    viewModel.revertCommit(hash)
                                },
                                onDismiss = { showGitHistorySheet = false }
                            )
                        }

                        reloadGuardPrompt?.let { prompt ->
                            ReloadGuardSheet(
                                prompt = prompt,
                                onSaveLocalFirst = {
                                    viewModel.dismissReloadGuard()
                                    viewModel.saveToLinkedDriveFile()
                                },
                                onMergeWithFile = {
                                    viewModel.mergeFromLinkedFile(MergeConflictStrategy.KEEP_LOCAL)
                                },
                                onDiscardAndReload = {
                                    viewModel.forceReloadFromLinkedFile()
                                },
                                onDismiss = { viewModel.dismissReloadGuard() }
                            )
                        }

                        driveSaveConflict?.let { conflict ->
                            DriveConflictDialog(
                                conflict = conflict,
                                onMergeWithFile = {
                                    viewModel.mergeFromLinkedFile(MergeConflictStrategy.KEEP_LOCAL)
                                },
                                onMergeKeepRemote = {
                                    viewModel.mergeFromLinkedFile(MergeConflictStrategy.KEEP_REMOTE)
                                },
                                onMergeWithPerItemChoices = { choices ->
                                    viewModel.mergeFromLinkedFile(
                                        strategy = MergeConflictStrategy.KEEP_LOCAL,
                                        perEntityStrategies = choices
                                    )
                                },
                                onSaveAsNewCopy = {
                                    viewModel.dismissDriveSaveConflict()
                                    val linkedLower = (activeBook.linkedFileName ?: "").lowercase()
                                    val fmt = when {
                                        activeBook.linkedFileIsGzip && linkedLower.endsWith(".gnca") -> ExportFormat.GNUCASH_GNCA
                                        activeBook.linkedFileIsGzip -> ExportFormat.GNUCASH_GZIP
                                        else -> ExportFormat.GNUCASH_XML
                                    }
                                    launchExportSaveAs(fmt, incremental = false, linkOnSave = true)
                                },
                                onReloadFromDrive = {
                                    viewModel.forceReloadFromLinkedFile()
                                },
                                onOverwriteAnyway = {
                                    viewModel.saveToLinkedDriveFile(forceOverwrite = true)
                                },
                                onDismiss = { viewModel.dismissDriveSaveConflict() }
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}

private object CreateExportDocumentContract : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent {
        val (fileName, mimeType) = input
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, fileName)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == Activity.RESULT_OK) intent?.data else null
    }
}

private enum class NavBucket {
    MAIN_TABS,
    REGISTER,
    SECONDARY,
    EDITOR,
    SMART_INPUT,
    AI_DIAGNOSTICS
}

private data class RootNavKey(
    val bucket: NavBucket,
    val accountId: String? = null,
    val accountDepth: Int = 0,
    val editorRequest: com.example.ui.viewmodel.TransactionEditorRequest? = null
)

/**
 * Streamlined GnuCash Navigation Drawer — every row has a single, unique action with zero
 * repetitive redirects, plus a compact Google Drive / Linked File quick-sync bar inside the header.
 */
@Composable
private fun GnuCashDrawerSheet(
    books: List<LedgerBook>,
    activeBook: LedgerBook,
    currentScreen: AppScreen,
    pendingProposalCount: Int,
    isAutoSyncing: Boolean = false,
    onSwitchBook: (String) -> Unit,
    onOpenManageBooks: () -> Unit,
    onSaveToLinkedDrive: () -> Unit,
    onReloadFromLinkedDrive: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenExport: () -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    var bookMenuExpanded by remember { mutableStateOf(false) }

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.width(304.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            // Classic GnuCash Green Header with Book Switcher + Linked Drive Sync Strip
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
                        painter = painterResource(id = R.drawable.pocket_plus_logo_1796747988605),
                        contentDescription = strings.appTitle,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Text(
                        text = strings.appTitle,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { bookMenuExpanded = true }
                            .padding(vertical = 6.dp)
                            .testTag("drawer_book_selector"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = activeBook.name,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val chevronRotation by animateFloatAsState(
                            targetValue = if (bookMenuExpanded) 180f else 0f,
                            animationSpec = AlvetakMotion.snappySpring(),
                            label = "drawerBookChevron"
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = if (isTr) "Defter Değiştir" else "Switch Book",
                            tint = Color.White,
                            modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                        )
                    }

                    DropdownMenu(
                        expanded = bookMenuExpanded,
                        onDismissRequest = { bookMenuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.width(268.dp)
                    ) {
                        books.forEach { book ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = book.name,
                                            color = if (book.id == activeBook.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp,
                                            fontWeight = if (book.id == activeBook.id) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (book.isLinkedToFile) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Default.CloudDone,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                },
                                trailingIcon = if (book.id == activeBook.id) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    bookMenuExpanded = false
                                    onSwitchBook(book.id)
                                }
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isTr) "Defterleri Yönet..." else "Manage Books...",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp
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

                // Compact Mounted File Sync Strip (Local / Drive / Nextcloud / CX File Explorer SMB-WebDAV)
                if (activeBook.isLinkedToFile) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.22f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isAutoSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.8.dp,
                                    color = Color.White
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (activeBook.hasUnsyncedChanges) GnuCashOrange else Color(0xFF81C784))
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = activeBook.linkedFileName ?: if (isTr) "Bağlı Dosya" else "Mounted File",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onSaveToLinkedDrive,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("drawer_save_to_drive")
                            ) {
                                Icon(
                                    Icons.Default.Save,
                                    contentDescription = if (isTr) "Kaydet" else "Save",
                                    tint = if (activeBook.hasUnsyncedChanges) GnuCashOrange else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onReloadFromLinkedDrive,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("drawer_reload_from_drive")
                            ) {
                                Icon(
                                    Icons.Default.Sync,
                                    contentDescription = if (isTr) "Yenile" else "Reload",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Primary actions: Smart Input + Mounted File Open + Direct Export
            DrawerNavRow(
                icon = Icons.Default.Bolt,
                label = if (isTr) "Akıllı Giriş" else "Smart Input",
                selected = currentScreen == AppScreen.VOICE_AI,
                badgeCount = pendingProposalCount,
                iconTint = MaterialTheme.colorScheme.primary,
                testTag = "drawer_nav_smart_input",
                onClick = { onNavigate(AppScreen.VOICE_AI) }
            )
            DrawerNavRow(
                icon = Icons.Default.FolderOpen,
                label = if (isTr) "Dosya Aç / Bağla..." else "Open / Mount File...",
                selected = false,
                testTag = "drawer_nav_open",
                onClick = onOpenFile
            )
            DrawerNavRow(
                icon = Icons.Default.CloudUpload,
                label = if (isTr) "Kaydet / Dışa Aktar..." else "Export...",
                selected = false,
                testTag = "drawer_nav_export",
                onClick = onOpenExport
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 8.dp))

            DrawerNavRow(
                icon = Icons.Default.AccountTree,
                label = if (isTr) "Hesaplar" else "Accounts",
                selected = currentScreen == AppScreen.ACCOUNTS,
                testTag = "drawer_nav_accounts",
                onClick = { onNavigate(AppScreen.ACCOUNTS) }
            )
            DrawerNavRow(
                icon = Icons.Default.BarChart,
                label = if (isTr) "Raporlar" else "Reports",
                selected = currentScreen == AppScreen.REPORTS,
                testTag = "drawer_nav_reports",
                onClick = { onNavigate(AppScreen.REPORTS) }
            )
            DrawerNavRow(
                icon = Icons.Default.Search,
                label = if (isTr) "İşlem Arama" else "Search",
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 8.dp))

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
private fun DrawerNavRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badgeCount: Int = 0,
    iconTint: Color? = null,
    testTag: String,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent,
        animationSpec = tween(180),
        label = "drawerRowBg"
    )
    val resolvedIconTint by animateColorAsState(
        targetValue = iconTint ?: if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "drawerRowIcon"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
        animationSpec = tween(180),
        label = "drawerRowText"
    )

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
                color = MaterialTheme.colorScheme.primary
            ) {
                Text(
                    text = badgeCount.toString(),
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageBooksDialog(
    books: List<LedgerBook>,
    activeBookId: String,
    allCurrencies: List<CurrencyInfo>,
    defaultNewBookCurrency: String,
    onSwitchBook: (String) -> Unit,
    onCreateBook: (String, String) -> Unit,
    onRenameBook: (String, String) -> Unit,
    onDeleteBook: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    var newBookName by remember { mutableStateOf("") }
    var newBookCurrency by remember(defaultNewBookCurrency) { mutableStateOf(defaultNewBookCurrency) }
    var renamingBook by remember { mutableStateOf<LedgerBook?>(null) }
    var renameText by remember { mutableStateOf("") }
    var bookToDelete by remember { mutableStateOf<LedgerBook?>(null) }

    com.example.ui.components.AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "Defterleri Yönet" else "Manage Books",
        titleIcon = Icons.Default.AccountTree,
        titleIconTint = MaterialTheme.colorScheme.primary,
        scrollable = true
    ) {
        books.forEach { book ->
            val isActive = book.id == activeBookId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                    .clickable {
                        onSwitchBook(book.id)
                        onDismiss()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = book.name,
                            color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = book.ledgerCurrency,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    val sub = when {
                        book.isLinkedToFile -> book.linkedFileName ?: "Google Drive"
                        isActive -> if (isTr) "Aktif Defter" else "Active Book"
                        else -> null
                    }
                    if (sub != null) {
                        Text(
                            text = sub,
                            color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = {
                        renamingBook = book
                        renameText = book.name
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Rename",
                        tint = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (books.size > 1) {
                    IconButton(
                        onClick = { bookToDelete = book },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ExpenseRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isTr) {
                    "Varsayılan defter para birimi (oluşturulunca kilitlenir):"
                } else {
                    "Default ledger currency (locked once created):"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                allCurrencies.forEach { curr ->
                    FilterChip(
                        selected = newBookCurrency.equals(curr.code, ignoreCase = true),
                        onClick = { newBookCurrency = curr.code },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        label = { Text("${curr.code} (${curr.symbol.trim()})", fontSize = 12.sp) }
                    )
                }
            }
        }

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
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            Surface(
                onClick = {
                    if (newBookName.isNotBlank()) {
                        onCreateBook(newBookName.trim(), newBookCurrency)
                        newBookName = ""
                        onDismiss()
                    }
                },
                enabled = newBookName.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                color = if (newBookName.isNotBlank()) GnuCashGreen else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(50.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Create Book",
                        tint = if (newBookName.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }

    renamingBook?.let { book ->
        com.example.ui.components.AlvetakBottomSheet(
            onDismissRequest = { renamingBook = null },
            title = if (isTr) "Defteri Yeniden Adlandır" else "Rename Book",
            titleIcon = Icons.Default.Edit,
            titleIconTint = MaterialTheme.colorScheme.primary,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { renamingBook = null }) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    androidx.compose.material3.Button(
                        onClick = {
                            if (renameText.isNotBlank()) {
                                onRenameBook(book.id, renameText.trim())
                            }
                            renamingBook = null
                        },
                        enabled = renameText.isNotBlank(),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = GnuCashGreen,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (isTr) "Kaydet" else "Save", fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            OutlinedTextField(
                value = renameText,
                onValueChange = { renameText = it },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    bookToDelete?.let { book ->
        com.example.ui.components.AlvetakBottomSheet(
            onDismissRequest = { bookToDelete = null },
            title = if (isTr) "Defteri Sil" else "Delete Book",
            titleIcon = Icons.Default.Delete,
            titleIconTint = ExpenseRed,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = { bookToDelete = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Button(
                        onClick = {
                            onDeleteBook(book.id)
                            bookToDelete = null
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = ExpenseRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.delete, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(
                text = if (isTr) {
                    "\"${book.name}\" defterini ve içindeki tüm yerel kayıtları silmek istediğinizden emin misiniz? Bu işlem geri alınamaz."
                } else {
                    "Are you sure you want to permanently delete the ledger book \"${book.name}\" and all its local records?"
                },
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    }
}
