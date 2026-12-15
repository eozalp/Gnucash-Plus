package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.BalanceSide
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.TransactionWithSplits
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.components.AlvetakMotion
import com.example.ui.components.BouncyToggleIcon
import com.example.ui.components.tactilePress
import com.example.ui.dialogs.AccountDialog
import com.example.ui.dialogs.AccountSearchPickerDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalHideBalances
import com.example.ui.theme.maskIfPrivate
import com.example.ui.theme.resolveAccountHeaderBarColor
import com.example.ui.util.AccountSearchUtils
import com.example.ui.util.CurrencyUtils
import com.example.ui.util.DateFormatUtils
import com.example.ui.viewmodel.AccountLookups
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

@Immutable
private data class RegisterDayGroup(
    val dayKey: Int,
    val label: String,
    val dailyNetViewCents: Long,
    val transactions: List<TransactionWithSplits>
)

@Immutable
private data class RegisterComputedData(
    val accountTransactions: List<TransactionWithSplits> = emptyList(),
    val runningBalanceViewMap: Map<String, Long> = emptyMap(),
    val groupedDays: List<RegisterDayGroup> = emptyList(),
    val isReady: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountRegisterScreen(
    accountId: String,
    flatAccounts: List<Account>,
    allTransactions: List<TransactionWithSplits>,
    baseCurrency: String,
    ratesMap: Map<String, Double>,
    pendingProposalCount: Int,
    onOpenDrawer: () -> Unit,
    onNavigateUp: () -> Unit,
    onOpenSubAccount: (String) -> Unit,
    onOpenSmartInput: () -> Unit,
    onToggleFavorite: (String, Boolean) -> Unit,
    onOpenTransactionEditor: (contextAccountId: String, editingTransaction: TransactionWithSplits?) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onDuplicateTransaction: (TransactionWithSplits) -> Unit,
    onMoveTransaction: (TransactionWithSplits, fromAccountId: String, targetAccountId: String) -> Unit = { _, _, _ -> },
    onToggleReconciliation: (Split) -> Unit = {},
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (String) -> Unit,
    accountLookups: AccountLookups? = null,
    preFilteredAccountTransactions: List<TransactionWithSplits>? = null
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val haptic = LocalHapticFeedback.current
    val hideBalances = LocalHideBalances.current

    val accountMap = accountLookups?.accountMap ?: remember(flatAccounts) { flatAccounts.associateBy { it.id } }
    val fullPathMap = accountLookups?.fullPathMap ?: remember(flatAccounts) { AccountSearchUtils.buildFullPathMap(flatAccounts) }
    val childCountMap = accountLookups?.childCountMap ?: remember(flatAccounts) { flatAccounts.groupingBy { it.parentId }.eachCount() }
    val postableAccounts = accountLookups?.postableSortedByPath ?: remember(flatAccounts) {
        flatAccounts.filter { !it.isPlaceholder && !it.isHidden }.sortedBy { (fullPathMap[it.id] ?: it.name).lowercase() }
    }

    val account = accountMap[accountId]
    LaunchedEffect(account == null) {
        if (account == null) {
            onNavigateUp()
        }
    }
    if (account == null) return

    val headerColor = resolveAccountHeaderBarColor(account)
    val fullColonPath = fullPathMap[account.id] ?: account.name

    val directChildren = remember(flatAccounts, accountId) {
        flatAccounts
            .filter { it.parentId == accountId && !it.isHidden }
            .sortedBy { it.name.lowercase() }
    }

    var hideZeroSubAccounts by remember { mutableStateOf(false) }
    var compactView by remember { mutableStateOf(false) }
    var formatAbsoluteDate by remember { mutableStateOf(false) }
    var showRegisterSearch by remember(accountId) { mutableStateOf(false) }
    var registerSearchQuery by remember(accountId) { mutableStateOf("") }

    BackHandler {
        if (showRegisterSearch) {
            showRegisterSearch = false
            registerSearchQuery = ""
        } else {
            onNavigateUp()
        }
    }
    var showBreadcrumbMenu by remember { mutableStateOf(false) }
    var showHeaderOverflow by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var accountToDelete by remember { mutableStateOf<Account?>(null) }
    var txnToDelete by remember { mutableStateOf<TransactionWithSplits?>(null) }
    var txnToMove by remember { mutableStateOf<TransactionWithSplits?>(null) }
    var txnToInspect by remember { mutableStateOf<TransactionWithSplits?>(null) }

    // Stage 1: Single-pass chronological sort, running balance map, and day grouping.
    // When pre-filtered per-account transactions are supplied by GnuCashViewModel (O(1) lookup),
    // up to 250 txns compute synchronously on Frame 0 so slide-in has zero blank flash or mid-animation layout jump.
    val sourceTxns = preFilteredAccountTransactions ?: allTransactions
    val isPreFiltered = preFilteredAccountTransactions != null
    val syncBase = remember(sourceTxns, isPreFiltered, account, baseCurrency, ratesMap, strings.language) {
        if ((isPreFiltered && sourceTxns.size <= 250) || (!isPreFiltered && sourceTxns.size <= 40)) {
            computeRegisterBaseData(
                sourceTransactions = sourceTxns,
                alreadyFilteredForAccount = isPreFiltered,
                account = account,
                baseCurrency = baseCurrency,
                ratesMap = ratesMap,
                language = strings.language
            )
        } else {
            null
        }
    }

    val asyncBase by produceState(
        initialValue = syncBase ?: RegisterComputedData(),
        sourceTxns,
        isPreFiltered,
        account,
        baseCurrency,
        ratesMap,
        strings.language
    ) {
        if (syncBase != null) {
            value = syncBase
        } else {
            value = withContext(Dispatchers.Default) {
                computeRegisterBaseData(
                    sourceTransactions = sourceTxns,
                    alreadyFilteredForAccount = isPreFiltered,
                    account = account,
                    baseCurrency = baseCurrency,
                    ratesMap = ratesMap,
                    language = strings.language
                )
            }
        }
    }

    val baseRegisterData = syncBase ?: asyncBase
    val accountTransactions = baseRegisterData.accountTransactions
    val runningBalanceViewMap = baseRegisterData.runningBalanceViewMap

    // Stage 2: Search filter only runs when query is non-blank; blank search reuses Stage 1 groupedDays directly.
    val syncSearchDays = remember(baseRegisterData, registerSearchQuery, fullPathMap, account, baseCurrency, ratesMap, strings.language) {
        when {
            registerSearchQuery.isBlank() -> baseRegisterData.groupedDays
            accountTransactions.size <= 250 -> filterAndGroupRegisterDays(
                accountTransactions = accountTransactions,
                account = account,
                baseCurrency = baseCurrency,
                ratesMap = ratesMap,
                searchQuery = registerSearchQuery,
                fullPathMap = fullPathMap,
                language = strings.language
            )
            else -> null
        }
    }

    val asyncSearchDays by produceState(
        initialValue = syncSearchDays ?: emptyList(),
        baseRegisterData,
        registerSearchQuery,
        fullPathMap,
        account,
        baseCurrency,
        ratesMap,
        strings.language
    ) {
        if (syncSearchDays != null) {
            value = syncSearchDays
        } else {
            value = withContext(Dispatchers.Default) {
                filterAndGroupRegisterDays(
                    accountTransactions = accountTransactions,
                    account = account,
                    baseCurrency = baseCurrency,
                    ratesMap = ratesMap,
                    searchQuery = registerSearchQuery,
                    fullPathMap = fullPathMap,
                    language = strings.language
                )
            }
        }
    }

    val groupedRegisterDays = syncSearchDays ?: asyncSearchDays

    val breadcrumbJumpTargets = remember(flatAccounts, account) {
        val ancestors = mutableListOf<Account>()
        var currParent = account.parentId?.let { accountMap[it] }
        var guard = 0
        while (currParent != null && guard < 10) {
            ancestors.add(currParent)
            currParent = currParent.parentId?.let { accountMap[it] }
            guard++
        }
        ancestors.reverse()
        val siblings = flatAccounts
            .filter { it.parentId == account.parentId && !it.isHidden }
            .sortedBy { it.name.lowercase() }
        ancestors to siblings
    }

    val showTransactionsTab = !account.isPlaceholder
    val tabTitles = remember(showTransactionsTab, isTr) {
        if (showTransactionsTab) {
            if (isTr) listOf("ALT HESAPLAR", "İŞLEMLER") else listOf("SUB-ACCOUNTS", "TRANSACTIONS")
        } else {
            if (isTr) listOf("ALT HESAPLAR") else listOf("SUB-ACCOUNTS")
        }
    }

    val initialTab = remember(accountId, showTransactionsTab, directChildren.isEmpty()) {
        if (!showTransactionsTab) 0
        else if (directChildren.isEmpty() || account.directBalanceCents != 0L || accountTransactions.isNotEmpty()) 1
        else 0
    }
    val pagerState = rememberPagerState(
        initialPage = initialTab.coerceIn(0, (tabTitles.size - 1).coerceAtLeast(0)),
        pageCount = { tabTitles.size }
    )
    val pagerScope = rememberCoroutineScope()
    LaunchedEffect(accountId, showTransactionsTab) {
        val target = initialTab.coerceIn(0, (tabTitles.size - 1).coerceAtLeast(0))
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
    }
    val selectedTab = pagerState.currentPage

    val displayedChildren = remember(directChildren, hideZeroSubAccounts, childCountMap) {
        if (hideZeroSubAccounts) {
            directChildren.filter { it.totalBalanceCents != 0L || it.totalBalanceBaseCents != 0L || (childCountMap[it.id] ?: 0) > 0 }
        } else {
            directChildren
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateUp,
                        modifier = Modifier.testTag("register_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isTr) "Geri" else "Back",
                            tint = Color.White
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { showBreadcrumbMenu = true }
                                .padding(horizontal = 6.dp, vertical = 8.dp)
                                .testTag("register_breadcrumb_spinner"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = fullColonPath,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            val breadcrumbChevronRotation by animateFloatAsState(
                                targetValue = if (showBreadcrumbMenu) 180f else 0f,
                                animationSpec = AlvetakMotion.snappySpring(),
                                label = "breadcrumbChevronRotation"
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer { rotationZ = breadcrumbChevronRotation }
                            )
                        }

                        DropdownMenu(
                            expanded = showBreadcrumbMenu,
                            onDismissRequest = { showBreadcrumbMenu = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            val (ancestors, siblings) = breadcrumbJumpTargets
                            ancestors.forEach { anc ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "↑ ${fullPathMap[anc.id] ?: anc.name}",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 14.sp
                                        )
                                    },
                                    onClick = {
                                        showBreadcrumbMenu = false
                                        onOpenSubAccount(anc.id)
                                    }
                                )
                            }
                            if (ancestors.isNotEmpty() && siblings.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            siblings.forEach { sib ->
                                val isCurrent = sib.id == account.id
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = fullPathMap[sib.id] ?: sib.name,
                                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 14.sp
                                        )
                                    },
                                    onClick = {
                                        showBreadcrumbMenu = false
                                        if (!isCurrent) onOpenSubAccount(sib.id)
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFavorite(account.id, !account.isFavorite)
                        },
                        modifier = Modifier.testTag("register_favorite_toggle")
                    ) {
                        BouncyToggleIcon(
                            active = account.isFavorite,
                            activeIcon = Icons.Default.Favorite,
                            inactiveIcon = Icons.Default.FavoriteBorder,
                            activeTint = Color.White,
                            inactiveTint = Color.White.copy(alpha = 0.85f),
                            contentDescription = if (isTr) "Favori" else "Favorite",
                            iconSize = 23.dp
                        )
                    }

                    if (selectedTab == 0) {
                        IconButton(
                            onClick = { hideZeroSubAccounts = !hideZeroSubAccounts },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (hideZeroSubAccounts) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                .testTag("register_visibility_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = "Toggle zero balances",
                                tint = Color.White
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                showRegisterSearch = !showRegisterSearch
                                if (!showRegisterSearch) registerSearchQuery = ""
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (showRegisterSearch) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                .testTag("register_search_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = if (isTr) "Ara" else "Search",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = onOpenSmartInput,
                            modifier = Modifier.testTag("register_smart_input_button")
                        ) {
                            if (pendingProposalCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(containerColor = Color.White, contentColor = GnuCashGreen) {
                                            Text(pendingProposalCount.toString(), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Bolt, contentDescription = strings.navVoiceAi, tint = Color.White)
                                }
                            } else {
                                Icon(Icons.Default.Bolt, contentDescription = strings.navVoiceAi, tint = Color.White)
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showHeaderOverflow = true },
                            modifier = Modifier.testTag("register_overflow_button")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = showHeaderOverflow,
                            onDismissRequest = { showHeaderOverflow = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            if (showTransactionsTab) {
                                DropdownMenuItem(
                                    text = { Text(if (isTr) "Kompakt Görünüm" else "Compact View", color = MaterialTheme.colorScheme.onSurface) },
                                    trailingIcon = {
                                        Checkbox(
                                            checked = compactView,
                                            onCheckedChange = null
                                        )
                                    },
                                    onClick = {
                                        compactView = !compactView
                                        showHeaderOverflow = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isTr) "Tam Tarih Göster" else "Format absolute date", color = MaterialTheme.colorScheme.onSurface) },
                                    trailingIcon = {
                                        Checkbox(
                                            checked = formatAbsoluteDate,
                                            onCheckedChange = null
                                        )
                                    },
                                    onClick = {
                                        formatAbsoluteDate = !formatAbsoluteDate
                                        showHeaderOverflow = false
                                    }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            DropdownMenuItem(
                                text = { Text(if (isTr) "Hesabı Düzenle" else "Edit Account", color = MaterialTheme.colorScheme.onSurface) },
                                onClick = {
                                    showHeaderOverflow = false
                                    editingAccount = account
                                    showAccountDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isTr) "Hesabı Sil" else "Delete Account", color = ExpenseRed) },
                                onClick = {
                                    showHeaderOverflow = false
                                    accountToDelete = account
                                }
                            )
                        }
                    }
                }

                TabRow(
                    selectedTabIndex = selectedTab.coerceIn(0, tabTitles.lastIndex),
                    containerColor = headerColor,
                    contentColor = Color.White,
                    indicator = { tabPositions ->
                        val idx = selectedTab.coerceIn(0, tabPositions.lastIndex)
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[idx]),
                            height = 3.dp,
                            color = GnuCashOrange
                        )
                    },
                    divider = {}
                ) {
                    tabTitles.forEachIndexed { idx, title ->
                        val isSelected = selectedTab == idx
                        Tab(
                            selected = isSelected,
                            onClick = {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    pagerScope.launch {
                                        pagerState.animateScrollToPage(
                                            page = idx,
                                            animationSpec = tween(220, easing = AlvetakMotion.EmphasizedDecelerate)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.testTag("register_tab_$idx"),
                            text = {
                                Text(
                                    text = title,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.72f),
                                    letterSpacing = 0.6.sp,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (selectedTab == 0) {
                        editingAccount = null
                        showAccountDialog = true
                    } else {
                        onOpenTransactionEditor(account.id, null)
                    }
                },
                containerColor = GnuCashOrange,
                contentColor = Color.White,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("register_fab")
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = if (selectedTab == 0) strings.addAccount else (if (isTr) "Yeni işlem" else "New transaction"),
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { page ->
            if (page == 0) {
                if (displayedChildren.isEmpty()) {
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
                            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
                            Text(
                                text = if (isTr) "Alt hesap yok" else "No sub-accounts",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp
                            )
                            Text(
                                text = if (isTr) "Yeni alt hesap eklemek için + düğmesine dokunun"
                                else "Tap + to create a sub-account under ${account.name}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            items = displayedChildren,
                            key = { it.id },
                            contentType = { "sub_account_card" }
                        ) { child ->
                            GnuCashAccountCard(
                                account = child,
                                subAccountCount = childCountMap[child.id] ?: 0,
                                parentPathSubtitle = null,
                                baseCurrency = baseCurrency,
                                onClick = { onOpenSubAccount(child.id) },
                                onToggleFavorite = { onToggleFavorite(child.id, !child.isFavorite) },
                                onQuickAddTransaction = { onOpenTransactionEditor(child.id, null) },
                                onEdit = {
                                    editingAccount = child
                                    showAccountDialog = true
                                },
                                onDelete = { accountToDelete = child }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showRegisterSearch || registerSearchQuery.isNotEmpty()) {
                        item(key = "register_filter_bar", contentType = "search_bar") {
                            OutlinedTextField(
                                value = registerSearchQuery,
                                onValueChange = { registerSearchQuery = it },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    IconButton(onClick = {
                                        registerSearchQuery = ""
                                        showRegisterSearch = false
                                    }) {
                                        Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                },
                                placeholder = {
                                    Text(
                                        if (isTr) "Bu hesapta ara..." else "Search in register...",
                                        fontSize = 13.sp
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    focusedBorderColor = GnuCashOrange,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_search_input")
                            )
                        }
                    }

                    if (!baseRegisterData.isReady) {
                        // Brief empty placeholder while background register compute finishes (<1 frame on huge ledgers)
                        item(key = "register_loading", contentType = "loading") {
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    } else if (groupedRegisterDays.isEmpty()) {
                        item(key = "register_empty_txns", contentType = "empty_txns") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 56.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
                                    Text(
                                        text = if (accountTransactions.isEmpty()) {
                                            if (isTr) "Bu hesapta henüz işlem yok" else "No transactions to display"
                                        } else {
                                            if (isTr) "Filtreye uyan işlem bulunamadı" else "No matching transactions"
                                        },
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    } else {
                        groupedRegisterDays.forEach { dayGroup ->
                            item(key = "day_hdr_${dayGroup.dayKey}", contentType = "day_header") {
                                RegisterDateSectionHeader(
                                    label = dayGroup.label,
                                    dailyNetViewCents = dayGroup.dailyNetViewCents,
                                    viewCurrency = baseCurrency,
                                    hideBalances = hideBalances,
                                    locale = strings.language.locale
                                )
                            }
                            items(
                                items = dayGroup.transactions,
                                key = { it.id },
                                contentType = { "register_txn_card" }
                            ) { txn ->
                                val runningBal = runningBalanceViewMap[txn.id]
                                GnuCashTransactionCard(
                                    transaction = txn,
                                    contextAccount = account,
                                    fullPathMap = fullPathMap,
                                    viewCurrency = baseCurrency,
                                    ratesMap = ratesMap,
                                    runningBalanceViewCents = runningBal,
                                    compactView = compactView,
                                    formatAbsoluteDate = formatAbsoluteDate,
                                    language = strings.language,
                                    onClick = { txnToInspect = txn },
                                    onEdit = { onOpenTransactionEditor(account.id, txn) },
                                    onMove = { txnToMove = txn },
                                    onDuplicate = { onDuplicateTransaction(txn) },
                                    onDelete = { txnToDelete = txn }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    txnToInspect?.let { inspected ->
        val liveTxn = remember(allTransactions, inspected.id) {
            allTransactions.firstOrNull { it.id == inspected.id } ?: inspected
        }
        com.example.ui.dialogs.TransactionDetailSheet(
            transaction = liveTxn,
            contextAccount = account,
            accountMap = accountMap,
            fullPathMap = fullPathMap,
            baseCurrency = baseCurrency,
            ratesMap = ratesMap,
            runningBalanceViewCents = runningBalanceViewMap[liveTxn.id],
            onDismiss = { txnToInspect = null },
            onEdit = { onOpenTransactionEditor(account.id, liveTxn) },
            onDelete = { txnToDelete = liveTxn },
            onDuplicate = { onDuplicateTransaction(liveTxn) },
            onMove = { txnToMove = liveTxn },
            onToggleReconciliation = onToggleReconciliation,
            onOpenAccount = { targetAccId -> onOpenSubAccount(targetAccId) }
        )
    }

    if (showAccountDialog) {
        AccountDialog(
            flatAccounts = flatAccounts,
            accountToEdit = editingAccount,
            defaultType = editingAccount?.type ?: account.type,
            defaultCurrency = editingAccount?.currency ?: account.currency,
            initialParentId = if (editingAccount == null) account.id else editingAccount?.parentId,
            onDismiss = {
                showAccountDialog = false
                editingAccount = null
            },
            onSave = { saved ->
                onSaveAccount(saved)
                showAccountDialog = false
                editingAccount = null
            }
        )
    }

    accountToDelete?.let { acc ->
        val childCount = remember(flatAccounts, acc.id) {
            flatAccounts.count { it.parentId == acc.id }
        }
        val affectedTxnCount = remember(allTransactions, acc.id) {
            allTransactions.count { txn -> txn.splits.any { it.accountId == acc.id } }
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
                        enabled = !hasChildren && (affectedTxnCount == 0 || deleteAccountApproved),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ExpenseRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTr) "Sil" else "Delete", fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            when {
                hasChildren -> {
                    Text(
                        text = if (isTr) {
                            "\"${acc.name}\" hesabının $childCount alt hesabı var. Önce alt hesapları silin veya taşıyın."
                        } else {
                            "\"${acc.name}\" has $childCount sub-account(s). Delete or move them first."
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                }
                affectedTxnCount > 0 -> {
                    com.example.ui.components.DangerApprovalBox(
                        warningTitle = if (isTr) "Dikkat: $affectedTxnCount İşlem de Silinecek" else "Warning: $affectedTxnCount Linked Transaction(s) Will Be Deleted",
                        consequences = if (isTr) listOf(
                            "\"${acc.name}\" hesabına bağlı $affectedTxnCount işlem bulunuyor.",
                            "Çift kayıt dengesini korumak için bu $affectedTxnCount işlemin tamamı silinecek (Geri Al / Git Geçmişi ile kurtarılabilir)."
                        ) else listOf(
                            "\"${acc.name}\" has $affectedTxnCount linked transaction(s).",
                            "All $affectedTxnCount complete transactions will be deleted to keep your ledger balanced (recoverable via Undo / Git History)."
                        ),
                        approvalLabel = if (isTr) "Hesabın ve $affectedTxnCount işlemin silinmesini onaylıyorum" else "I understand and approve deleting this account and $affectedTxnCount transaction(s)",
                        approved = deleteAccountApproved,
                        onApprovedChange = { deleteAccountApproved = it }
                    )
                }
                else -> {
                    Text(
                        text = if (isTr) "\"${acc.name}\" hesabını silmek istediğinizden emin misiniz?" else "Are you sure you want to delete \"${acc.name}\"?",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }

    txnToDelete?.let { txn ->
        AlvetakBottomSheet(
            onDismissRequest = { txnToDelete = null },
            title = if (isTr) "İşlemi Sil" else "Delete Transaction",
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = { txnToDelete = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            onDeleteTransaction(txn.id)
                            txnToDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ExpenseRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTr) "Sil" else "Delete", fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(
                text = if (isTr) "\"${txn.title}\" işlemini silmek istiyor musunuz?"
                else "Delete \"${txn.title}\"?",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    }

    txnToMove?.let { movingTxn ->
        val eligibleTargets = remember(postableAccounts, account.id) {
            postableAccounts.filter { it.id != account.id }
        }
        AccountSearchPickerDialog(
            title = if (isTr) "İşlemi Taşı" else "Move transaction",
            selectedAccountId = null,
            accounts = eligibleTargets,
            onDismiss = { txnToMove = null },
            onAccountSelected = { targetId ->
                onMoveTransaction(movingTxn, account.id, targetId)
                txnToMove = null
            }
        )
    }
}

@Composable
private fun RegisterDateSectionHeader(
    label: String,
    dailyNetViewCents: Long,
    viewCurrency: String,
    hideBalances: Boolean,
    locale: Locale
) {
    val netText = remember(dailyNetViewCents, viewCurrency, locale) {
        val absStr = CurrencyUtils.formatCents(abs(dailyNetViewCents), viewCurrency, locale)
        when {
            dailyNetViewCents > 0L -> "+$absStr"
            dailyNetViewCents < 0L -> "-$absStr"
            else -> absStr
        }
    }.maskIfPrivate(hideBalances)

    val netColor = when {
        dailyNetViewCents > 0L -> IncomeGreen
        dailyNetViewCents < 0L -> ExpenseRed
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = netText,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = netColor
        )
    }
}

@Composable
private fun GnuCashTransactionCard(
    transaction: TransactionWithSplits,
    contextAccount: Account,
    fullPathMap: Map<String, String>,
    viewCurrency: String,
    ratesMap: Map<String, Double>,
    runningBalanceViewCents: Long?,
    compactView: Boolean,
    formatAbsoluteDate: Boolean,
    language: AppLanguage,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTr = language == AppLanguage.TURKISH
    val hideBalances = LocalHideBalances.current
    var menuExpanded by remember { mutableStateOf(false) }

    val splitSummary = remember(transaction, contextAccount) {
        val accSplits = transaction.splits.filter { it.accountId == contextAccount.id }
        val otherSplits = transaction.splits.filter { it.accountId != contextAccount.id }
        val signedMicros = computeAccountRegisterDisplayMicros(transaction, contextAccount)
        val splitCurr = accSplits.firstOrNull()?.currencyCode ?: contextAccount.currency
        Triple(otherSplits, signedMicros, splitCurr)
    }
    val otherSplits = splitSummary.first
    val signedDisplayMicros = splitSummary.second
    val splitCurrency = splitSummary.third

    val convertedViewCents = remember(signedDisplayMicros, splitCurrency, viewCurrency, ratesMap) {
        if (splitCurrency.equals(viewCurrency, ignoreCase = true)) {
            CurrencyUtils.microsToCents(signedDisplayMicros)
        } else {
            val mag = CurrencyUtils.convertMicrosToCents(abs(signedDisplayMicros), splitCurrency, viewCurrency, ratesMap)
            if (signedDisplayMicros < 0L) -mag else mag
        }
    }
    val showNativeSubtitle = !splitCurrency.equals(viewCurrency, ignoreCase = true) && signedDisplayMicros != 0L
    val amountColor = when {
        convertedViewCents < 0L -> ExpenseRed
        convertedViewCents > 0L -> IncomeGreen
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val counterpartyText = remember(otherSplits, fullPathMap, isTr) {
        when {
            otherSplits.isEmpty() -> fullPathMap[contextAccount.id] ?: contextAccount.name
            otherSplits.size == 1 -> fullPathMap[otherSplits.first().accountId] ?: otherSplits.first().accountId
            else -> if (isTr) "${transaction.splits.size} bölünmüş kalem" else "${transaction.splits.size} splits"
        }
    }

    val formattedDate = remember(transaction.timestamp, language, formatAbsoluteDate) {
        if (formatAbsoluteDate) {
            formatGnuCashAbsoluteDateTime(transaction.timestamp, language)
        } else {
            formatGnuCashRelativeDateTime(transaction.timestamp, language)
        }
    }

    val formattedAmount = remember(convertedViewCents, signedDisplayMicros, splitCurrency, viewCurrency, language) {
        if (splitCurrency.equals(viewCurrency, ignoreCase = true) && abs(signedDisplayMicros) % CurrencyUtils.MICROS_PER_CENT != 0L) {
            val absFormatted = CurrencyUtils.formatMicros(abs(signedDisplayMicros), viewCurrency, language.locale)
            if (signedDisplayMicros < 0L) "-$absFormatted" else absFormatted
        } else {
            val absFormatted = CurrencyUtils.formatCents(abs(convertedViewCents), viewCurrency, language.locale)
            if (convertedViewCents < 0L) "-$absFormatted" else absFormatted
        }
    }.maskIfPrivate(hideBalances)

    val formattedNativeAmount = remember(signedDisplayMicros, splitCurrency, language, showNativeSubtitle) {
        if (!showNativeSubtitle) ""
        else {
            val absFormatted = CurrencyUtils.formatMicros(abs(signedDisplayMicros), splitCurrency, language.locale)
            if (signedDisplayMicros < 0L) "-$absFormatted" else absFormatted
        }
    }.maskIfPrivate(hideBalances)

    val runningBalanceText = remember(runningBalanceViewCents, viewCurrency, language) {
        runningBalanceViewCents?.let { bal ->
            val absFormatted = CurrencyUtils.formatCents(abs(bal), viewCurrency, language.locale)
            if (bal < 0L) "-$absFormatted" else absFormatted
        }
    }?.maskIfPrivate(hideBalances)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag("register_txn_card_${transaction.id}"),
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 14.dp,
                    end = 4.dp,
                    top = if (compactView) 6.dp else 8.dp,
                    bottom = if (compactView) 6.dp else 8.dp
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = transaction.title.ifBlank { if (isTr) "(Açıklamasız)" else "(No description)" },
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (transaction.splits.size > 2) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier.padding(start = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.CallSplit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "${transaction.splits.size}",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("register_txn_edit_${transaction.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = if (isTr) "Düzenle" else "Edit",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            if (!compactView) {
                Text(
                    text = counterpartyText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 12.dp)
                )

                Spacer(modifier = Modifier.height(6.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formattedDate,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formattedAmount,
                        color = amountColor,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    if (showNativeSubtitle) {
                        Text(
                            text = formattedNativeAmount,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    if (!compactView && runningBalanceText != null) {
                        Text(
                            text = (if (isTr) "Bak: " else "Bal: ") + runningBalanceText,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("register_txn_menu_${transaction.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    if (menuExpanded) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isTr) "Düzenle" else "Edit", color = MaterialTheme.colorScheme.onSurface) },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isTr) "Taşı..." else "Move...", color = MaterialTheme.colorScheme.onSurface) },
                                onClick = {
                                    menuExpanded = false
                                    onMove()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isTr) "Çoğalt" else "Duplicate", color = MaterialTheme.colorScheme.onSurface) },
                                onClick = {
                                    menuExpanded = false
                                    onDuplicate()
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

private fun computeAccountRegisterDisplayMicros(
    transaction: TransactionWithSplits,
    contextAccount: Account
): Long {
    var netDebitMinusCredit = 0L
    val splits = transaction.splits
    for (i in splits.indices) {
        val s = splits[i]
        if (s.accountId == contextAccount.id) {
            netDebitMinusCredit += if (s.type == SplitType.DEBIT) s.effectiveAmountMicros else -s.effectiveAmountMicros
        }
    }
    return when (contextAccount.type) {
        AccountType.EXPENSE -> -netDebitMinusCredit
        AccountType.ASSET -> netDebitMinusCredit
        AccountType.INCOME -> -netDebitMinusCredit
        AccountType.LIABILITY -> netDebitMinusCredit
        AccountType.EQUITY -> if (contextAccount.type.normalBalance == BalanceSide.DEBIT) netDebitMinusCredit else -netDebitMinusCredit
    }
}

private fun computeRegisterBaseData(
    sourceTransactions: List<TransactionWithSplits>,
    alreadyFilteredForAccount: Boolean,
    account: Account,
    baseCurrency: String,
    ratesMap: Map<String, Double>,
    language: AppLanguage
): RegisterComputedData {
    val accountId = account.id
    val chronological = if (alreadyFilteredForAccount) {
        ArrayList(sourceTransactions)
    } else {
        ArrayList<TransactionWithSplits>().apply {
            for (i in sourceTransactions.indices) {
                val txn = sourceTransactions[i]
                val splits = txn.splits
                var matched = false
                for (j in splits.indices) {
                    if (splits[j].accountId == accountId) {
                        matched = true
                        break
                    }
                }
                if (matched) add(txn)
            }
        }
    }
    // Single sort ascending for running balance, then reverse once for newest-first display
    chronological.sortWith(compareBy<TransactionWithSplits> { it.timestamp }.thenBy { it.id })

    var runningNativeMicros = 0L
    val runningMap = HashMap<String, Long>(chronological.size * 2)
    val isNormalDebit = account.type.normalBalance == BalanceSide.DEBIT
    val sameAsBase = account.currency.equals(baseCurrency, ignoreCase = true)
    for (i in chronological.indices) {
        val txn = chronological[i]
        var netDebitMinusCreditMicros = 0L
        val splits = txn.splits
        for (j in splits.indices) {
            val s = splits[j]
            if (s.accountId == accountId) {
                val m = CurrencyUtils.convertMicros(s.effectiveAmountMicros, s.currencyCode, account.currency, ratesMap)
                netDebitMinusCreditMicros += if (s.type == SplitType.DEBIT) m else -m
            }
        }
        val normalDelta = if (isNormalDebit) netDebitMinusCreditMicros else -netDebitMinusCreditMicros
        runningNativeMicros += normalDelta
        val converted = if (sameAsBase) {
            CurrencyUtils.microsToCents(runningNativeMicros)
        } else {
            val mag = CurrencyUtils.convertMicrosToCents(abs(runningNativeMicros), account.currency, baseCurrency, ratesMap)
            if (runningNativeMicros < 0L) -mag else mag
        }
        runningMap[txn.id] = converted
    }

    val newestFirst = ArrayList<TransactionWithSplits>(chronological.size)
    for (i in chronological.lastIndex downTo 0) {
        newestFirst.add(chronological[i])
    }

    val groupedDays = groupRegisterTransactionsByDay(
        transactions = newestFirst,
        contextAccount = account,
        viewCurrency = baseCurrency,
        ratesMap = ratesMap,
        language = language
    )

    return RegisterComputedData(
        accountTransactions = newestFirst,
        runningBalanceViewMap = runningMap,
        groupedDays = groupedDays,
        isReady = true
    )
}

private fun filterAndGroupRegisterDays(
    accountTransactions: List<TransactionWithSplits>,
    account: Account,
    baseCurrency: String,
    ratesMap: Map<String, Double>,
    searchQuery: String,
    fullPathMap: Map<String, String>,
    language: AppLanguage
): List<RegisterDayGroup> {
    val accountId = account.id
    val tokens = AccountSearchUtils.tokenizeQuery(searchQuery)
    val filtered = if (tokens.isEmpty()) {
        accountTransactions
    } else {
        accountTransactions.filter { txn ->
            val titleNorm = AccountSearchUtils.normalize(txn.title)
            val noteNorm = AccountSearchUtils.normalize(txn.note)
            val otherPathsNorm = txn.splits
                .filter { it.accountId != accountId }
                .mapNotNull { fullPathMap[it.accountId]?.let(AccountSearchUtils::normalize) }
            tokens.all { token ->
                titleNorm.contains(token) ||
                    noteNorm.contains(token) ||
                    otherPathsNorm.any { it.contains(token) }
            }
        }
    }
    return groupRegisterTransactionsByDay(
        transactions = filtered,
        contextAccount = account,
        viewCurrency = baseCurrency,
        ratesMap = ratesMap,
        language = language
    )
}

private fun groupRegisterTransactionsByDay(
    transactions: List<TransactionWithSplits>,
    contextAccount: Account,
    viewCurrency: String,
    ratesMap: Map<String, Double>,
    language: AppLanguage
): List<RegisterDayGroup> {
    if (transactions.isEmpty()) return emptyList()
    val nowMs = System.currentTimeMillis()
    val todayKey = DateFormatUtils.localDayIntKey(nowMs)
    val yesterdayKey = DateFormatUtils.localDayIntKey(nowMs - 86_400_000L)

    val grouped = LinkedHashMap<Int, ArrayList<TransactionWithSplits>>()
    for (i in transactions.indices) {
        val txn = transactions[i]
        val key = DateFormatUtils.localDayIntKey(txn.timestamp)
        grouped.getOrPut(key) { ArrayList() }.add(txn)
    }

    val out = ArrayList<RegisterDayGroup>(grouped.size)
    for ((key, list) in grouped) {
        val label = DateFormatUtils.formatDayHeaderLabel(
            timestampMs = list[0].timestamp,
            language = language,
            todayKey = todayKey,
            yesterdayKey = yesterdayKey,
            dayKey = key
        )
        var dailyNet = 0L
        for (i in list.indices) {
            val txn = list[i]
            val signedMicros = computeAccountRegisterDisplayMicros(txn, contextAccount)
            var splitCurr = contextAccount.currency
            val splits = txn.splits
            for (j in splits.indices) {
                if (splits[j].accountId == contextAccount.id) {
                    splitCurr = splits[j].currencyCode
                    break
                }
            }
            dailyNet += if (splitCurr.equals(viewCurrency, ignoreCase = true)) {
                CurrencyUtils.microsToCents(signedMicros)
            } else {
                val mag = CurrencyUtils.convertMicrosToCents(abs(signedMicros), splitCurr, viewCurrency, ratesMap)
                if (signedMicros < 0L) -mag else mag
            }
        }
        out.add(
            RegisterDayGroup(
                dayKey = key,
                label = label,
                dailyNetViewCents = dailyNet,
                transactions = list
            )
        )
    }
    return out
}

private fun formatGnuCashRelativeDateTime(timestampMs: Long, language: AppLanguage): String =
    DateFormatUtils.formatRelativeDateTime(timestampMs, language)

private fun formatGnuCashAbsoluteDateTime(timestampMs: Long, language: AppLanguage): String =
    DateFormatUtils.formatAbsoluteDateTime(timestampMs, language)
