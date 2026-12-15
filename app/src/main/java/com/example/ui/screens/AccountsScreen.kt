package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.lerp
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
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
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.LocalHideBalances
import com.example.ui.theme.maskIfPrivate
import com.example.ui.theme.resolveAccountAccentColor
import com.example.ui.util.AccountSearchUtils
import com.example.ui.util.CurrencyUtils
import com.example.ui.viewmodel.AccountLookups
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
    accountLookups: AccountLookups? = null,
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

    val fullPathMap = accountLookups?.fullPathMap ?: remember(flatAccounts) { AccountSearchUtils.buildFullPathMap(flatAccounts) }
    val parentNameMap = accountLookups?.parentNameMap ?: remember(flatAccounts) { AccountSearchUtils.buildParentNameMap(flatAccounts) }
    val childCountMap = accountLookups?.childCountMap ?: remember(flatAccounts) {
        flatAccounts.groupingBy { it.parentId }.eachCount()
    }

    val pagerState = rememberPagerState(
        initialPage = selectedTabIndex.coerceIn(0, 2),
        pageCount = { 3 }
    )
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { settled ->
            if (settled != selectedTabIndex) {
                onSelectTab(settled)
            }
        }
    }

    LaunchedEffect(selectedTabIndex) {
        val target = selectedTabIndex.coerceIn(0, 2)
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(
                page = target,
                animationSpec = tween(220, easing = AlvetakMotion.EmphasizedDecelerate)
            )
        }
    }

    fun applyVisibilityFilter(list: List<Account>): List<Account> =
        if (hideZeroOrHidden) {
            list.filter { acc ->
                !acc.isHidden && (acc.totalBalanceCents != 0L || acc.totalBalanceBaseCents != 0L || (childCountMap[acc.id] ?: 0) > 0)
            }
        } else {
            list.filter { !it.isHidden }
        }

    val recentAccounts = remember(flatAccounts, accountLastUsedMap, hideZeroOrHidden, childCountMap) {
        val used = flatAccounts
            .filter { !it.isPlaceholder && accountLastUsedMap.containsKey(it.id) }
            .sortedByDescending { accountLastUsedMap[it.id] ?: 0L }
        val base = if (used.isNotEmpty()) used else flatAccounts.filter { !it.isPlaceholder }.take(15)
        applyVisibilityFilter(base)
    }

    val allTabAccounts = remember(accountsTree, hideZeroOrHidden, childCountMap) {
        applyVisibilityFilter(accountsTree.sortedBy { it.name.lowercase() })
    }

    val favoriteAccounts = remember(flatAccounts, hideZeroOrHidden, childCountMap) {
        applyVisibilityFilter(flatAccounts.filter { it.isFavorite }.sortedBy { it.name.lowercase() })
    }

    val searchAccounts = remember(
        flatAccounts,
        searchQuery,
        isSearchActive,
        hideZeroOrHidden,
        fullPathMap,
        childCountMap
    ) {
        if (!isSearchActive) {
            emptyList()
        } else {
            val base = if (searchQuery.isNotBlank()) {
                val queryTokens = AccountSearchUtils.tokenizeQuery(searchQuery)
                flatAccounts.filter { acc ->
                    AccountSearchUtils.matchesAccountTokens(
                        account = acc,
                        tokens = queryTokens,
                        parentName = fullPathMap[acc.id].orEmpty(),
                        typeLabel = strings.accountTypeName(acc.type)
                    )
                }.sortedBy { it.name.lowercase() }
            } else {
                accountsTree.sortedBy { it.name.lowercase() }
            }
            applyVisibilityFilter(base)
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
                                    cursorBrush = SolidColor(Color.White),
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
                                    .clip(CircleShape)
                                    .background(if (hideBalances) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                    .tactilePress(0.90f)
                                    .testTag("accounts_privacy_toggle")
                            ) {
                                Icon(
                                    imageVector = if (hideBalances) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (isTr) "Bakiyeleri gizle/göster" else "Hide/show balances",
                                    tint = Color.White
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
                                    .clip(CircleShape)
                                    .background(if (hideZeroOrHidden) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                    .tactilePress(0.90f)
                                    .testTag("accounts_visibility_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = if (isTr) "Sıfır bakiyeleri gizle" else "Toggle zero balances",
                                    tint = Color.White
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
                        selectedTabIndex = pagerState.currentPage,
                        containerColor = GnuCashGreen,
                        contentColor = Color.White,
                        indicator = { tabPositions ->
                            val currentIdx = pagerState.currentPage
                            val offset = pagerState.currentPageOffsetFraction
                            if (currentIdx in tabPositions.indices) {
                                val currentTab = tabPositions[currentIdx]
                                val targetIdx = when {
                                    offset > 0f && currentIdx + 1 < tabPositions.size -> currentIdx + 1
                                    offset < 0f && currentIdx - 1 >= 0 -> currentIdx - 1
                                    else -> currentIdx
                                }
                                val targetTab = tabPositions[targetIdx]
                                val fraction = kotlin.math.abs(offset).coerceIn(0f, 1f)
                                val indicatorLeft = lerp(currentTab.left, targetTab.left, fraction)
                                val indicatorWidth = lerp(currentTab.width, targetTab.width, fraction)
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .wrapContentSize(Alignment.BottomStart)
                                        .offset(x = indicatorLeft)
                                        .width(indicatorWidth),
                                    height = 3.dp,
                                    color = GnuCashOrange
                                )
                            }
                        },
                        divider = {}
                    ) {
                        tabTitles.forEachIndexed { index, title ->
                            val selected = pagerState.currentPage == index
                            Tab(
                                selected = selected,
                                onClick = {
                                    if (pagerState.currentPage != index) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectTab(index)
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(
                                                page = index,
                                                animationSpec = tween(220, easing = AlvetakMotion.EmphasizedDecelerate)
                                            )
                                        }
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("accounts_fab_more_toggle")
                        ) {
                            Icon(
                                imageVector = if (fabMenuExpanded) Icons.Default.Close else Icons.Default.ExpandLess,
                                contentDescription = if (isTr) "Diğer işlemler" else "More actions",
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // 1-tap default primary FAB -> New Transaction
                        FloatingActionButton(
                            onClick = {
                                fabMenuExpanded = false
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenNewTransaction()
                            },
                            containerColor = GnuCashOrange,
                            contentColor = Color.White,
                            shape = CircleShape,
                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
                            modifier = Modifier.testTag("add_transaction_fab")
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
            if (isSearchActive) {
                if (searchAccounts.isEmpty()) {
                    EmptyAccountsState(activeTab = -1, isTr = isTr, noMatchingLabel = strings.noMatchingAccounts)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            items = searchAccounts,
                            key = { it.id },
                            contentType = { "account_card" }
                        ) { account ->
                            val subCount = childCountMap[account.id] ?: account.subAccounts.size
                            val pathParent = fullPathMap[account.id]?.substringBeforeLast(":", "")?.takeIf { it.isNotBlank() }
                            GnuCashAccountCard(
                                account = account,
                                subAccountCount = subCount,
                                parentPathSubtitle = pathParent,
                                baseCurrency = baseCurrency,
                                onClick = { onOpenAccountRegister(account.id) },
                                onToggleFavorite = { onToggleFavorite(account.id, !account.isFavorite) },
                                onQuickAddTransaction = { onQuickAddTransaction(account.id) },
                                onEdit = { accountToEdit = account },
                                onDelete = { accountToDelete = account }
                            )
                        }
                    }
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val pageAccounts = when (page) {
                        0 -> recentAccounts
                        2 -> favoriteAccounts
                        else -> allTabAccounts
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (pageAccounts.isEmpty()) {
                            item(key = "empty_tab_state_$page", contentType = "empty_state") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp)
                                ) {
                                    EmptyAccountsState(
                                        activeTab = page,
                                        isTr = isTr,
                                        noMatchingLabel = strings.noMatchingAccounts
                                    )
                                }
                            }
                        } else {
                            items(
                                items = pageAccounts,
                                key = { it.id },
                                contentType = { "account_card" }
                            ) { account ->
                                val subCount = childCountMap[account.id] ?: account.subAccounts.size
                                val showPathSubtitle = page == 0 || page == 2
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
                                    onDelete = { accountToDelete = account }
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
        val childCount = remember(flatAccounts, acc.id) {
            flatAccounts.count { it.parentId == acc.id }
        }
        val hasChildren = childCount > 0
        var deleteAccountApproved by remember(acc.id) { mutableStateOf(false) }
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
                        enabled = !hasChildren && deleteAccountApproved,
                        colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTr) "Sil" else "Delete", fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            if (hasChildren) {
                Text(
                    text = if (isTr) {
                        "\"${acc.name}\" hesabının $childCount alt hesabı var. Çift kayıt düzenini korumak için önce alt hesapları silin veya başka bir yere taşıyın."
                    } else {
                        "\"${acc.name}\" has $childCount sub-account(s). Delete or move sub-accounts first before removing this account."
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp
                )
            } else {
                com.example.ui.components.DangerApprovalBox(
                    warningTitle = if (isTr) "Hesap ve Bağlı İşlemler Silinecek" else "Account & Linked Transactions Will Be Deleted",
                    consequences = if (isTr) listOf(
                        "\"${acc.name}\" hesabı defterden kaldırılacak.",
                        "Bu hesaba bağlı tüm işlemler çift kayıt dengesini korumak için eksiksiz olarak silinecek (Geri Al / Git Geçmişi ile kurtarılabilir)."
                    ) else listOf(
                        "\"${acc.name}\" will be removed from your Chart of Accounts.",
                        "All transactions linked to this account will be deleted as complete entries to keep your ledger balanced (recoverable via Undo / Git History)."
                    ),
                    approvalLabel = if (isTr) "Hesabın ve bağlı işlemlerin silinmesini onaylıyorum" else "I understand and approve deleting this account and its linked transactions",
                    approved = deleteAccountApproved,
                    onApprovedChange = { deleteAccountApproved = it }
                )
            }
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
    val financeColors = LocalFinanceColors.current
    val stripColor = resolveAccountAccentColor(account)
    var menuExpanded by remember { mutableStateOf(false) }

    val displayCents = account.totalBalanceBaseCents
    val displayCurrency = baseCurrency
    val balanceColor = when {
        displayCents == 0L -> MaterialTheme.colorScheme.onSurfaceVariant
        account.type == AccountType.EXPENSE -> financeColors.expense
        account.type == AccountType.LIABILITY -> if (displayCents > 0L) financeColors.expense else financeColors.income
        account.type == AccountType.INCOME -> if (displayCents >= 0L) financeColors.income else financeColors.expense
        account.type == AccountType.ASSET -> if (displayCents >= 0L) financeColors.income else financeColors.expense
        else -> MaterialTheme.colorScheme.onSurface
    }

    val formattedBalance = remember(displayCents, displayCurrency, strings.language) {
        CurrencyUtils.formatCents(displayCents, displayCurrency, strings.language.locale)
    }.maskIfPrivate(hideBalances)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag("account_item_${account.id}"),
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = stripColor,
                        size = Size(4.5.dp.toPx(), size.height)
                    )
                }
                .padding(start = 15.dp, end = 4.dp, top = 10.dp, bottom = 6.dp)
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
                                "$parentPathSubtitle · " + (if (isTr) "$subAccountCount alt hesap" else if (subAccountCount == 1) "1 sub-account" else "$subAccountCount sub-accounts")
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
                            activeTint = financeColors.expense,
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
                            val formattedNativeBalance = remember(account.totalBalanceCents, account.currency, strings.language) {
                                CurrencyUtils.formatCents(account.totalBalanceCents, account.currency, strings.language.locale)
                            }.maskIfPrivate(hideBalances)
                            Text(
                                text = formattedNativeBalance,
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
                        if (menuExpanded) {
                            DropdownMenu(
                                expanded = true,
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
