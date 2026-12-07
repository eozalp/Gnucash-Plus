package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.git.GitRepoStats
import com.example.data.local.LedgerBook
import com.example.model.Account
import com.example.model.AccountType
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.components.AlvetakMotion
import com.example.ui.components.BouncyToggleIcon
import com.example.ui.components.tactilePress
import com.example.ui.dialogs.AccountDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalHideBalances
import com.example.ui.theme.maskIfPrivate
import com.example.ui.theme.resolveAccountAccentColor
import com.example.ui.util.AccountSearchUtils
import com.example.ui.util.CurrencyUtils
import com.example.ui.viewmodel.HomeFinancialPulse
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    accountsTree: List<Account>,
    flatAccounts: List<Account>,
    accountLastUsedMap: Map<String, Long>,
    baseCurrency: String,
    ledgerCurrency: String = baseCurrency,
    selectedTabIndex: Int,
    onSelectTab: (Int) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    pendingProposalCount: Int,
    onOpenDrawer: () -> Unit,
    onOpenSmartInput: () -> Unit,
    onOpenAccountRegister: (String) -> Unit,
    onQuickAddTransaction: (String) -> Unit,
    onToggleFavorite: (String, Boolean) -> Unit,
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (String) -> Unit,
    financialPulse: HomeFinancialPulse = HomeFinancialPulse(),
    activeBook: LedgerBook? = null,
    isAutoSyncing: Boolean = false,
    autoSyncError: String? = null,
    needsFilePermissionRelink: Boolean = false,
    gitStats: GitRepoStats = GitRepoStats(),
    hideBalances: Boolean = LocalHideBalances.current,
    onToggleHideBalances: () -> Unit = {},
    onOpenReports: () -> Unit = {},
    onOpenSyncOrGit: () -> Unit = {},
    onOpenNewTransaction: () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val haptic = LocalHapticFeedback.current
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var isSearchActive by remember { mutableStateOf(searchQuery.isNotBlank()) }
    var hideZeroOrHidden by remember { mutableStateOf(false) }
    var showNewAccountDialog by remember { mutableStateOf(false) }
    var accountToEdit by remember { mutableStateOf<Account?>(null) }
    var accountToDelete by remember { mutableStateOf<Account?>(null) }
    var fabMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            fabMenuExpanded = false
            delay(80)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    BackHandler(enabled = isSearchActive || fabMenuExpanded) {
        if (fabMenuExpanded) {
            fabMenuExpanded = false
        } else {
            isSearchActive = false
            onSearchQueryChange("")
            keyboardController?.hide()
        }
    }

    val fullPathMap = remember(flatAccounts) { AccountSearchUtils.buildFullPathMap(flatAccounts) }
    val parentNameMap = remember(flatAccounts) { AccountSearchUtils.buildParentNameMap(flatAccounts) }
    val childCountMap = remember(flatAccounts) {
        flatAccounts.groupingBy { it.parentId }.eachCount()
    }

    val displayedAccounts = remember(
        accountsTree,
        flatAccounts,
        accountLastUsedMap,
        selectedTabIndex,
        searchQuery,
        isSearchActive,
        hideZeroOrHidden,
        parentNameMap
    ) {
        val baseList = when {
            isSearchActive && searchQuery.isNotBlank() -> {
                flatAccounts.filter { acc ->
                    AccountSearchUtils.matchesAccount(
                        account = acc,
                        rawQuery = searchQuery,
                        parentName = fullPathMap[acc.id].orEmpty(),
                        typeLabel = strings.accountTypeName(acc.type)
                    )
                }.sortedBy { it.name.lowercase() }
            }
            selectedTabIndex == 0 -> {
                val used = flatAccounts
                    .filter { !it.isPlaceholder && accountLastUsedMap.containsKey(it.id) }
                    .sortedByDescending { accountLastUsedMap[it.id] ?: 0L }
                if (used.isNotEmpty()) used
                else flatAccounts.filter { !it.isPlaceholder }.take(15)
            }
            selectedTabIndex == 2 -> {
                flatAccounts
                    .filter { it.isFavorite }
                    .sortedBy { it.name.lowercase() }
            }
            else -> {
                accountsTree.sortedBy { it.name.lowercase() }
            }
        }

        if (hideZeroOrHidden) {
            baseList.filter { acc ->
                !acc.isHidden && (acc.totalBalanceCents != 0L || acc.totalBalanceBaseCents != 0L || (childCountMap[acc.id] ?: 0) > 0)
            }
        } else {
            baseList.filter { !it.isHidden }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GnuCashGreen)
                    .statusBarsPadding()
            ) {
                AnimatedContent(
                    targetState = isSearchActive,
                    transitionSpec = { AlvetakMotion.toolbarSwapTransition(toSearch = targetState) },
                    label = "AccountsToolbarSearchSwap"
                ) { searchMode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (searchMode) {
                            IconButton(
                                onClick = {
                                    isSearchActive = false
                                    onSearchQueryChange("")
                                },
                                modifier = Modifier.testTag("accounts_search_back")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (isTr) "Geri" else "Back",
                                    tint = Color.White
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = strings.searchAccountsPlaceholder,
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = 17.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    cursorBrush = SolidColor(GnuCashOrange),
                                    textStyle = TextStyle(
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Normal
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(searchFocusRequester)
                                        .testTag("accounts_search_field")
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.testTag("accounts_search_clear")
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = strings.clearFiltersButton,
                                        tint = Color.White
                                    )
                                }
                            }
                        } else {
                            IconButton(
                                onClick = onOpenDrawer,
                                modifier = Modifier.testTag("accounts_drawer_button")
                            ) {
                                Icon(
                                    Icons.Default.Menu,
                                    contentDescription = "Menu",
                                    tint = Color.White
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 6.dp)
                            ) {
                                Text(
                                    text = if (isTr) "Hesaplar" else "Accounts",
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                activeBook?.name?.let { bookName ->
                                    Text(
                                        text = bookName,
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Privacy Mode toggle (masks all monetary amounts across the app)
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleHideBalances()
                                },
                                modifier = Modifier
                                    .tactilePress(0.90f)
                                    .testTag("accounts_privacy_toggle")
                            ) {
                                Icon(
                                    imageVector = if (hideBalances) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (isTr) "Bakiyeleri gizle/göster" else "Hide/show balances",
                                    tint = if (hideBalances) GnuCashOrange else Color.White.copy(alpha = 0.90f)
                                )
                            }

                            IconButton(
                                onClick = { isSearchActive = true },
                                modifier = Modifier.testTag("accounts_search_toggle")
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = strings.searchAccountsPlaceholder,
                                    tint = Color.White
                                )
                            }

                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    hideZeroOrHidden = !hideZeroOrHidden
                                },
                                modifier = Modifier
                                    .tactilePress(0.90f)
                                    .testTag("accounts_visibility_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = if (isTr) "Sıfır bakiyeleri gizle" else "Toggle zero balances",
                                    tint = if (hideZeroOrHidden) GnuCashOrange else Color.White.copy(alpha = 0.88f)
                                )
                            }
                        }
                    }
                }

                // 3-tab strip: RECENT | ALL | FAVORITES
                AnimatedVisibility(
                    visible = !isSearchActive,
                    enter = AlvetakMotion.panelExpandEnter(),
                    exit = AlvetakMotion.panelExpandExit()
                ) {
                    val tabTitles = if (isTr) {
                        listOf("SON", "TÜMÜ", "FAVORİLER")
                    } else {
                        listOf("RECENT", "ALL", "FAVORITES")
                    }
                    TabRow(
                        selectedTabIndex = selectedTabIndex,
                        containerColor = GnuCashGreen,
                        contentColor = Color.White,
                        indicator = { tabPositions ->
                            if (selectedTabIndex in tabPositions.indices) {
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                                    height = 3.dp,
                                    color = GnuCashOrange
                                )
                            }
                        },
                        divider = {}
                    ) {
                        tabTitles.forEachIndexed { index, title ->
                            val selected = selectedTabIndex == index
                            Tab(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectTab(index)
                                    }
                                },
                                modifier = Modifier.testTag("accounts_tab_$index"),
                                text = {
                                    Text(
                                        text = title,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                                        letterSpacing = 0.6.sp,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }
            }
        },
        bottomBar = bottomBar,
        floatingActionButton = {
            AnimatedVisibility(
                visible = !isSearchActive,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(100))
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(
                        visible = fabMenuExpanded,
                        enter = fadeIn(tween(140)) + expandVertically(expandFrom = Alignment.Bottom),
                        exit = fadeOut(tween(100)) + shrinkVertically(shrinkTowards = Alignment.Bottom)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SpeedDialActionPill(
                                label = if (isTr) "Akıllı Giriş" else "Smart Input",
                                icon = Icons.Default.Bolt,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                testTag = "fab_action_smart_input",
                                onClick = {
                                    fabMenuExpanded = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenSmartInput()
                                }
                            )
                            SpeedDialActionPill(
                                label = if (isTr) "Yeni Hesap" else "New Account",
                                icon = Icons.Default.CreateNewFolder,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                testTag = "add_account_fab",
                                onClick = {
                                    fabMenuExpanded = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showNewAccountDialog = true
                                }
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                fabMenuExpanded = !fabMenuExpanded
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            shape = CircleShape,
                            modifier = Modifier.testTag("accounts_fab_more_toggle")
                        ) {
                            Icon(
                                imageVector = if (fabMenuExpanded) Icons.Default.Close else Icons.Default.ExpandLess,
                                contentDescription = if (isTr) "Diğer işlemler" else "More actions",
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // 1-tap default primary FAB -> New Transaction (fastest common action!)
                        FloatingActionButton(
                            onClick = {
                                fabMenuExpanded = false
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenNewTransaction()
                            },
                            containerColor = GnuCashOrange,
                            contentColor = Color.White,
                            shape = CircleShape,
                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                            modifier = Modifier
                                .tactilePress(0.92f)
                                .testTag("add_transaction_fab")
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = if (isTr) "Yeni İşlem" else "New Transaction",
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val contentTabKey = if (isSearchActive) -1 else selectedTabIndex
            AnimatedContent(
                targetState = contentTabKey,
                transitionSpec = {
                    if (initialState == -1 || targetState == -1) {
                        AlvetakMotion.drawerDestinationTransition()
                    } else {
                        AlvetakMotion.tabSlideTransition(forward = targetState > initialState)
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "AccountsTabContentTransition"
            ) { activeTab ->
                if (displayedAccounts.isEmpty() && activeTab == -1) {
                    EmptyAccountsState(activeTab = activeTab, isTr = isTr, noMatchingLabel = strings.noMatchingAccounts)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (activeTab != -1) {
                            item(key = "home_financial_pulse") {
                                FinancialPulseHeaderCard(
                                    pulse = financialPulse,
                                    baseCurrency = baseCurrency,
                                    hideBalances = hideBalances,
                                    activeBook = activeBook,
                                    isAutoSyncing = isAutoSyncing,
                                    autoSyncError = autoSyncError,
                                    needsFilePermissionRelink = needsFilePermissionRelink,
                                    gitStats = gitStats,
                                    onOpenReports = onOpenReports,
                                    onOpenSyncOrGit = onOpenSyncOrGit
                                )
                            }
                        }

                        if (displayedAccounts.isEmpty()) {
                            item(key = "empty_tab_state") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp)
                                ) {
                                    EmptyAccountsState(
                                        activeTab = activeTab,
                                        isTr = isTr,
                                        noMatchingLabel = strings.noMatchingAccounts
                                    )
                                }
                            }
                        } else {
                            items(displayedAccounts, key = { it.id }) { account ->
                                val subCount = childCountMap[account.id] ?: account.subAccounts.size
                                val showPathSubtitle = activeTab == -1 || activeTab == 0 || activeTab == 2
                                val pathParent = if (showPathSubtitle) {
                                    fullPathMap[account.id]?.substringBeforeLast(":", "")?.takeIf { it.isNotBlank() }
                                } else null

                                GnuCashAccountCard(
                                    account = account,
                                    subAccountCount = subCount,
                                    parentPathSubtitle = pathParent,
                                    baseCurrency = baseCurrency,
                                    onClick = { onOpenAccountRegister(account.id) },
                                    onToggleFavorite = { onToggleFavorite(account.id, !account.isFavorite) },
                                    onQuickAddTransaction = { onQuickAddTransaction(account.id) },
                                    onEdit = { accountToEdit = account },
                                    onDelete = { accountToDelete = account },
                                    modifier = Modifier.animateItem(
                                        placementSpec = AlvetakMotion.itemPlacementSpring()
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (fabMenuExpanded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable { fabMenuExpanded = false }
                )
            }
        }
    }

    if (showNewAccountDialog || accountToEdit != null) {
        AccountDialog(
            flatAccounts = flatAccounts,
            accountToEdit = accountToEdit,
            defaultCurrency = ledgerCurrency,
            onDismiss = {
                showNewAccountDialog = false
                accountToEdit = null
            },
            onSave = { acc ->
                onSaveAccount(acc)
                showNewAccountDialog = false
                accountToEdit = null
            }
        )
    }

    accountToDelete?.let { acc ->
        AlvetakBottomSheet(
            onDismissRequest = { accountToDelete = null },
            title = if (isTr) "Hesabı Sil" else "Delete Account",
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = { accountToDelete = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            onDeleteAccount(acc.id)
                            accountToDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTr) "Sil" else "Delete", fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(
                text = if (isTr) "\"${acc.name}\" hesabını silmek istediğinizden emin misiniz?"
                else "Are you sure you want to delete \"${acc.name}\"?",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun FinancialPulseHeaderCard(
    pulse: HomeFinancialPulse,
    baseCurrency: String,
    hideBalances: Boolean,
    activeBook: LedgerBook?,
    isAutoSyncing: Boolean,
    autoSyncError: String?,
    needsFilePermissionRelink: Boolean,
    gitStats: GitRepoStats,
    onOpenReports: () -> Unit,
    onOpenSyncOrGit: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val locale = strings.language.locale

    val netWorthText = remember(pulse.netWorthBaseCents, baseCurrency, locale) {
        CurrencyUtils.formatCents(pulse.netWorthBaseCents, baseCurrency, locale)
    }.maskIfPrivate(hideBalances)

    val monthIncomeText = remember(pulse.monthIncomeBaseCents, baseCurrency, locale) {
        "+" + CurrencyUtils.formatCents(pulse.monthIncomeBaseCents, baseCurrency, locale)
    }.maskIfPrivate(hideBalances)

    val monthExpenseText = remember(pulse.monthExpenseBaseCents, baseCurrency, locale) {
        "-" + CurrencyUtils.formatCents(pulse.monthExpenseBaseCents, baseCurrency, locale)
    }.maskIfPrivate(hideBalances)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_financial_pulse_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        shadowElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top clickable analytics pulse row
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenReports)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isTr) "NET VARLIK" else "NET WORTH",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = if (isTr) "Raporlar" else "Reports",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = netWorthText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    color = if (pulse.netWorthBaseCents >= 0L) MaterialTheme.colorScheme.onSurface else ExpenseRed,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PulseMetricChip(
                        label = if (isTr) "Bu ay gelir" else "Month in",
                        value = monthIncomeText,
                        tint = IncomeGreen,
                        modifier = Modifier.weight(1f)
                    )
                    PulseMetricChip(
                        label = if (isTr) "Bu ay gider" else "Month out",
                        value = monthExpenseText,
                        tint = ExpenseRed,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Live Sync + Git status footer pill
            val hasError = needsFilePermissionRelink || autoSyncError != null
            val statusBg = when {
                hasError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                activeBook?.isLinkedToFile == true -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
            }
            val statusFg = when {
                hasError -> MaterialTheme.colorScheme.onErrorContainer
                activeBook?.isLinkedToFile == true -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val statusText = when {
                needsFilePermissionRelink -> if (isTr) "Dosya erişim izni yenilenmeli · Dokun" else "File permission expired · Tap to relink"
                isAutoSyncing -> if (isTr) "Dosya senkronize ediliyor..." else "Syncing linked file..."
                autoSyncError != null -> if (isTr) "Senkron bekliyor · Dokun" else "Sync pending · Tap to check"
                activeBook?.isLinkedToFile == true -> {
                    val fileName = activeBook.linkedFileName ?: "gnucash"
                    if (isTr) "Bağlı: $fileName · ${gitStats.commitCount} git" else "Mounted: $fileName · ${gitStats.commitCount} git"
                }
                else -> if (isTr) "Yerel defter · ${gitStats.commitCount} git kayıt" else "Local book · ${gitStats.commitCount} git commits"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(statusBg)
                    .clickable(onClick = onOpenSyncOrGit)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .testTag("home_sync_status_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    isAutoSyncing -> CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 2.dp,
                        color = statusFg
                    )
                    hasError -> Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = statusFg,
                        modifier = Modifier.size(15.dp)
                    )
                    activeBook?.isLinkedToFile == true -> Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = statusFg,
                        modifier = Modifier.size(15.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = statusFg,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = statusText,
                    color = statusFg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PulseMetricChip(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = 0.10f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SpeedDialActionPill(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 4.dp,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(18.dp))
            Text(text = label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun EmptyAccountsState(
    activeTab: Int,
    isTr: Boolean,
    noMatchingLabel: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = when {
                    activeTab == -1 -> Icons.Default.Search
                    activeTab == 2 -> Icons.Default.FavoriteBorder
                    else -> Icons.Default.Folder
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = when {
                    activeTab == -1 -> noMatchingLabel
                    activeTab == 2 -> if (isTr) "Henüz favori hesap yok" else "No favorite accounts yet"
                    activeTab == 0 -> if (isTr) "Son kullanılan hesap yok" else "No recent accounts"
                    else -> if (isTr) "Hesap bulunamadı" else "No accounts found"
                },
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            if (activeTab == 2) {
                Text(
                    text = if (isTr) "Favorilere eklemek için herhangi bir hesaptaki kalp simgesine dokunun"
                    else "Tap the heart icon on any account to pin it here",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        }
    }
}

/**
 * Shared Account Card across root AccountsScreen and AccountRegisterScreen (SUB-ACCOUNTS tab).
 * Adapts seamlessly to Dark & Light Material 3 themes and respects LocalHideBalances.
 */
@Composable
fun GnuCashAccountCard(
    account: Account,
    subAccountCount: Int,
    parentPathSubtitle: String?,
    baseCurrency: String,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onQuickAddTransaction: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val haptic = LocalHapticFeedback.current
    val hideBalances = LocalHideBalances.current
    val stripColor = resolveAccountAccentColor(account)
    var menuExpanded by remember { mutableStateOf(false) }

    val displayCents = account.totalBalanceBaseCents
    val displayCurrency = baseCurrency
    val balanceColor = when {
        displayCents == 0L -> MaterialTheme.colorScheme.onSurfaceVariant
        account.type == AccountType.EXPENSE -> ExpenseRed
        account.type == AccountType.LIABILITY -> if (displayCents > 0L) ExpenseRed else IncomeGreen
        account.type == AccountType.INCOME -> if (displayCents >= 0L) IncomeGreen else ExpenseRed
        account.type == AccountType.ASSET -> if (displayCents >= 0L) IncomeGreen else ExpenseRed
        else -> MaterialTheme.colorScheme.onSurface
    }

    val formattedBalance = remember(displayCents, displayCurrency, strings.language) {
        CurrencyUtils.formatCents(displayCents, displayCurrency, strings.language.locale)
    }.maskIfPrivate(hideBalances)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("account_item_${account.id}"),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
        tonalElevation = 0.dp,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(stripColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.name,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitleText = when {
                            !parentPathSubtitle.isNullOrBlank() && subAccountCount > 0 ->
                                "$parentPathSubtitle · " + (if (isTr) "$subAccountCount alt hesap" else "$subAccountCount sub-accounts")
                            !parentPathSubtitle.isNullOrBlank() -> parentPathSubtitle
                            subAccountCount > 0 ->
                                if (isTr) "$subAccountCount alt hesap" else if (subAccountCount == 1) "1 sub-account" else "$subAccountCount sub-accounts"
                            else -> null
                        }
                        if (subtitleText != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitleText,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFavorite()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("favorite_account_${account.id}")
                    ) {
                        BouncyToggleIcon(
                            active = account.isFavorite,
                            activeIcon = Icons.Default.Favorite,
                            inactiveIcon = Icons.Default.FavoriteBorder,
                            activeTint = Color(0xFFE53935),
                            inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            contentDescription = if (isTr) "Favori" else "Favorite",
                            iconSize = 21.dp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.weight(1f))

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formattedBalance,
                            color = balanceColor,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        if (!account.isPlaceholder && !account.currency.equals(baseCurrency, ignoreCase = true) && account.totalBalanceCents != 0L) {
                            Text(
                                text = CurrencyUtils.formatCents(account.totalBalanceCents, account.currency, strings.language.locale)
                                    .maskIfPrivate(hideBalances),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    if (!account.isPlaceholder) {
                        IconButton(
                            onClick = onQuickAddTransaction,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("quick_add_txn_${account.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = if (isTr) "Yeni işlem" else "New transaction",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("account_menu_${account.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = if (isTr) "Diğer" else "More",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isTr) "Hesabı Düzenle" else "Edit Account", color = MaterialTheme.colorScheme.onSurface) },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isTr) "Sil" else "Delete", color = ExpenseRed) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

fun getAccountIcon(type: AccountType, isPlaceholder: Boolean): ImageVector {
    if (isPlaceholder) return Icons.Default.Folder
    return when (type) {
        AccountType.ASSET -> Icons.Default.AccountBalance
        AccountType.LIABILITY -> Icons.Default.CreditCard
        AccountType.INCOME -> Icons.Default.TrendingUp
        AccountType.EXPENSE -> Icons.Default.TrendingDown
        AccountType.EQUITY -> Icons.Default.MonetizationOn
    }
}
