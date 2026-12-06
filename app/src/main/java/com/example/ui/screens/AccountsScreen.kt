package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
import com.example.model.AccountType
import com.example.ui.dialogs.AccountDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.components.AlvetakMotion
import com.example.ui.components.BouncyToggleIcon
import com.example.ui.components.tactilePress
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashDarkBg
import com.example.ui.theme.GnuCashDarkCard
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.resolveAccountAccentColor
import com.example.ui.util.AccountSearchUtils
import com.example.ui.util.CurrencyUtils
import kotlinx.coroutines.delay

/**
 * Exact GnuCash Android Accounts screen:
 * - Forest Green (#2E7D32) TopAppBar with Navigation Drawer button, Title, Smart Input shortcut, Search, Visibility toggle
 * - 3-tab strip (RECENT | ALL | FAVORITES) with classic Orange (#FF9800) underline indicator
 * - Dark Charcoal (#1C1C1C) canvas with flat #2E2E2E Account Cards + 5dp left accent strip
 * - Classic Orange (#FF9800) circular '+' FAB
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    accountsTree: List<Account>,
    flatAccounts: List<Account>,
    accountLastUsedMap: Map<String, Long>,
    baseCurrency: String,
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

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            delay(80)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    BackHandler(enabled = isSearchActive) {
        isSearchActive = false
        onSearchQueryChange("")
        keyboardController?.hide()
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
                // RECENT: accounts with recorded activity ordered by most recent timestamp
                val used = flatAccounts
                    .filter { !it.isPlaceholder && accountLastUsedMap.containsKey(it.id) }
                    .sortedByDescending { accountLastUsedMap[it.id] ?: 0L }
                if (used.isNotEmpty()) used
                else flatAccounts.filter { !it.isPlaceholder }.take(15)
            }
            selectedTabIndex == 2 -> {
                // FAVORITES: accounts starred with heart
                flatAccounts
                    .filter { it.isFavorite }
                    .sortedBy { it.name.lowercase() }
            }
            else -> {
                // ALL: top-level root accounts (GnuCash exact drill-down hierarchy)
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
        containerColor = GnuCashDarkBg,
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
                                    color = Color.White.copy(alpha = 0.7f),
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
                                Icon(Icons.Default.Close, contentDescription = strings.clearFiltersButton, tint = Color.White)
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

                        Text(
                            text = if (isTr) "Hesaplar" else "Accounts",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp)
                        )

                        // Quick Smart Input action in toolbar
                        IconButton(
                            onClick = onOpenSmartInput,
                            modifier = Modifier.testTag("accounts_smart_input_button")
                        ) {
                            if (pendingProposalCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = GnuCashOrange,
                                            contentColor = Color.White
                                        ) {
                                            Text(pendingProposalCount.toString(), fontSize = 10.sp)
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Bolt,
                                        contentDescription = strings.navVoiceAi,
                                        tint = Color.White
                                    )
                                }
                            } else {
                                Icon(
                                    Icons.Default.Bolt,
                                    contentDescription = strings.navVoiceAi,
                                    tint = Color.White
                                )
                            }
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
                                imageVector = if (hideZeroOrHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (isTr) "Sıfır bakiyeleri gizle" else "Toggle zero balances",
                                tint = Color.White.copy(alpha = if (hideZeroOrHidden) 1f else 0.85f)
                            )
                        }
                    }
                }
                }

                // Classic GnuCash 3-tab strip: RECENT | ALL | FAVORITES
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
        floatingActionButton = {
            AnimatedVisibility(
                visible = !isSearchActive,
                enter = scaleIn(AlvetakMotion.snappySpring()) + fadeIn(),
                exit = scaleOut() + fadeOut()
            ) {
                FloatingActionButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showNewAccountDialog = true
                    },
                    containerColor = GnuCashOrange,
                    contentColor = Color.White,
                    shape = CircleShape,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                    modifier = Modifier
                        .navigationBarsPadding()
                        .tactilePress(0.92f)
                        .testTag("add_account_fab")
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = strings.addAccount,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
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
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            label = "AccountsTabContentTransition"
        ) { activeTab ->
            if (displayedAccounts.isEmpty()) {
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
                            tint = Color(0xFF757575),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = when {
                                activeTab == -1 -> strings.noMatchingAccounts
                                activeTab == 2 -> if (isTr) "Henüz favori hesap yok" else "No favorite accounts yet"
                                activeTab == 0 -> if (isTr) "Son kullanılan hesap yok" else "No recent accounts"
                                else -> if (isTr) "Hesap bulunamadı" else "No accounts found"
                            },
                            color = Color(0xFFBDBDBD),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (activeTab == 2) {
                            Text(
                                text = if (isTr) "Favorilere eklemek için herhangi bir hesaptaki kalp simgesine dokunun"
                                else "Tap the heart icon on any account to pin it here",
                                color = Color(0xFF8A8A8A),
                                fontSize = 13.sp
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

    if (showNewAccountDialog || accountToEdit != null) {
        AccountDialog(
            flatAccounts = flatAccounts,
            accountToEdit = accountToEdit,
            defaultCurrency = baseCurrency,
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
                color = Color(0xFFE0E0E0),
                fontSize = 14.sp
            )
        }
    }
}

/**
 * Exact GnuCash Android flat dark account card (#2E2E2E) with 5dp left accent bar,
 * Account Name, sub-account count or path, Heart favorite toggle, colored balance,
 * quick '+' add-transaction icon, and '⋮' overflow menu.
 * Shared across root AccountsScreen and AccountRegisterScreen (SUB-ACCOUNTS tab).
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
    val stripColor = resolveAccountAccentColor(account)
    var menuExpanded by remember { mutableStateOf(false) }

    val displayCents = if (account.isPlaceholder) account.totalBalanceBaseCents else account.totalBalanceCents
    val displayCurrency = if (account.isPlaceholder) baseCurrency else account.currency
    val balanceColor = when {
        displayCents == 0L -> Color(0xFFA0A0A0)
        account.type == AccountType.EXPENSE -> ExpenseRed
        account.type == AccountType.LIABILITY -> if (displayCents > 0L) ExpenseRed else IncomeGreen
        account.type == AccountType.INCOME -> if (displayCents >= 0L) IncomeGreen else ExpenseRed
        account.type == AccountType.ASSET -> if (displayCents >= 0L) IncomeGreen else ExpenseRed
        else -> Color(0xFFD0D0D0)
    }

    val formattedBalance = remember(displayCents, displayCurrency, strings.language) {
        val raw = CurrencyUtils.formatCents(displayCents, displayCurrency, strings.language.locale)
        // GnuCash displays negative expenses as red or signed cleanly
        raw
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .tactilePress(0.985f)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag("account_item_${account.id}"),
        shape = RoundedCornerShape(4.dp),
        color = GnuCashDarkCard,
        tonalElevation = 0.dp,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Left vertical account color strip (5dp)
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
                // Top Row: Account Name + Subtitle + Favorite Heart
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.name,
                            color = Color(0xFFEEEEEE),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Normal,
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
                                color = Color(0xFF9E9E9E),
                                fontSize = 13.sp,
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
                            inactiveTint = Color(0xFF9E9E9E),
                            contentDescription = if (isTr) "Favori" else "Favorite",
                            iconSize = 21.dp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Bottom Row: Balance + Quick '+' Transaction + '⋮' Menu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.weight(1f))

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formattedBalance,
                            color = balanceColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1
                        )
                        if (!account.isPlaceholder && !account.currency.equals(baseCurrency, ignoreCase = true)) {
                            Text(
                                text = "≈ ${CurrencyUtils.formatCents(account.totalBalanceBaseCents, baseCurrency, strings.language.locale)}",
                                color = Color(0xFF8E8E8E),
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
                                tint = Color(0xFFBDBDBD),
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
                                tint = Color(0xFFBDBDBD),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = Color(0xFF333333)
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isTr) "Hesabı Düzenle" else "Edit Account", color = Color.White) },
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
