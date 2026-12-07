package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalHideBalances
import com.example.ui.theme.maskIfPrivate
import com.example.ui.theme.resolveAccountHeaderBarColor
import com.example.ui.util.AccountSearchUtils
import com.example.ui.util.CurrencyUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private data class RegisterDayGroup(
    val dayKey: String,
    val label: String,
    val dailyNetViewCents: Long,
    val transactions: List<TransactionWithSplits>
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
    onToggleReconciliation: (Split) -> Unit,
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val haptic = LocalHapticFeedback.current
    val hideBalances = LocalHideBalances.current

    BackHandler { onNavigateUp() }

    val accountMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }
    val fullPathMap = remember(flatAccounts) { AccountSearchUtils.buildFullPathMap(flatAccounts) }
    val childCountMap = remember(flatAccounts) { flatAccounts.groupingBy { it.parentId }.eachCount() }

    val account = accountMap[accountId]
    if (account == null) {
        onNavigateUp()
        return
    }

    val headerColor by animateColorAsState(
        targetValue = resolveAccountHeaderBarColor(account),
        animationSpec = tween(260),
        label = "registerHeaderColor"
    )
    val fullColonPath = fullPathMap[account.id] ?: account.name

    val directChildren = remember(flatAccounts, accountId) {
        flatAccounts
            .filter { it.parentId == accountId && !it.isHidden }
            .sortedBy { it.name.lowercase() }
    }

    val accountTransactions = remember(allTransactions, accountId) {
        allTransactions
            .filter { txn -> txn.splits.any { it.accountId == accountId } }
            .sortedByDescending { it.timestamp }
    }

    // Compute true historical running balance (in view currency) chronologically across all account txns
    val runningBalanceViewMap = remember(accountTransactions, account, baseCurrency, ratesMap) {
        val chronological = accountTransactions.sortedWith(
            compareBy<TransactionWithSplits> { it.timestamp }.thenBy { it.id }
        )
        var runningNative = 0L
        val result = HashMap<String, Long>(chronological.size)
        for (txn in chronological) {
            val accSplits = txn.splits.filter { it.accountId == account.id }
            val netDebitMinusCredit = accSplits.sumOf { s ->
                if (s.type == SplitType.DEBIT) s.amountCents else -s.amountCents
            }
            val normalDelta = if (account.type.normalBalance == BalanceSide.DEBIT) {
                netDebitMinusCredit
            } else {
                -netDebitMinusCredit
            }
            runningNative += normalDelta
            val converted = if (account.currency.equals(baseCurrency, ignoreCase = true)) {
                runningNative
            } else {
                val mag = CurrencyUtils.convertCents(abs(runningNative), account.currency, baseCurrency, ratesMap)
                if (runningNative < 0L) -mag else mag
            }
            result[txn.id] = converted
        }
        result
    }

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

    var selectedTab by remember(accountId, showTransactionsTab, directChildren.isEmpty()) {
        mutableIntStateOf(
            if (!showTransactionsTab) 0
            else if (directChildren.isEmpty() || accountTransactions.isNotEmpty()) 1
            else 0
        )
    }

    var hideZeroSubAccounts by remember { mutableStateOf(false) }
    var registerSearchQuery by remember(accountId) { mutableStateOf("") }
    var reconcileFilter by remember(accountId) { mutableStateOf<String?>(null) } // null = all, "n", "c", "y"
    var showBreadcrumbMenu by remember { mutableStateOf(false) }
    var showHeaderOverflow by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var accountToDelete by remember { mutableStateOf<Account?>(null) }
    var txnToDelete by remember { mutableStateOf<TransactionWithSplits?>(null) }

    val displayedChildren = remember(directChildren, hideZeroSubAccounts, childCountMap) {
        if (hideZeroSubAccounts) {
            directChildren.filter { it.totalBalanceCents != 0L || it.totalBalanceBaseCents != 0L || (childCountMap[it.id] ?: 0) > 0 }
        } else {
            directChildren
        }
    }

    val filteredTransactions = remember(accountTransactions, registerSearchQuery, reconcileFilter, fullPathMap, account.id) {
        val q = registerSearchQuery.trim().lowercase()
        accountTransactions.filter { txn ->
            val accSplits = txn.splits.filter { it.accountId == account.id }
            val matchesReconcile = reconcileFilter == null || accSplits.any { it.reconciledState.equals(reconcileFilter, ignoreCase = true) }
            if (!matchesReconcile) return@filter false
            if (q.isEmpty()) return@filter true
            val titleMatch = txn.title.lowercase().contains(q)
            val noteMatch = txn.note.lowercase().contains(q)
            val counterpartyMatch = txn.splits.any { s ->
                s.accountId != account.id && (fullPathMap[s.accountId]?.lowercase()?.contains(q) == true)
            }
            titleMatch || noteMatch || counterpartyMatch
        }
    }

    val groupedRegisterDays = remember(filteredTransactions, account, baseCurrency, ratesMap, strings.language) {
        groupRegisterTransactionsByDay(
            transactions = filteredTransactions,
            contextAccount = account,
            viewCurrency = baseCurrency,
            ratesMap = ratesMap,
            language = strings.language
        )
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
                            color = Color.White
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
                                    selectedTab = idx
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
                containerColor = GnuCashGreen,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .navigationBarsPadding()
                    .tactilePress(0.92f)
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
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { AlvetakMotion.tabSlideTransition(forward = targetState > initialState) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            label = "RegisterTabContentTransition"
        ) { tab ->
            if (tab == 0) {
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
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(displayedChildren, key = { it.id }) { child ->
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
                                onDelete = { accountToDelete = child },
                                modifier = Modifier.animateItem(
                                    placementSpec = AlvetakMotion.itemPlacementSpring()
                                )
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // In-register search & reconcile filter strip
                    item(key = "register_filter_bar") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = registerSearchQuery,
                                onValueChange = { registerSearchQuery = it },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    if (registerSearchQuery.isNotEmpty()) {
                                        IconButton(onClick = { registerSearchQuery = "" }) {
                                            Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                placeholder = {
                                    Text(
                                        if (isTr) "Bu hesapta ara..." else "Search in register...",
                                        fontSize = 13.sp
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_search_input")
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val filters = listOf(
                                    null to (if (isTr) "Tümü (${accountTransactions.size})" else "All (${accountTransactions.size})"),
                                    "n" to (if (isTr) "Bekliyor (n)" else "New (n)"),
                                    "c" to (if (isTr) "Onaylı (c)" else "Cleared (c)"),
                                    "y" to (if (isTr) "Mutabık (y)" else "Reconciled (y)")
                                )
                                filters.forEach { (code, label) ->
                                    FilterChip(
                                        selected = reconcileFilter == code,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            reconcileFilter = code
                                        },
                                        label = { Text(label, fontSize = 12.sp) },
                                        modifier = Modifier.testTag("register_reconcile_filter_${code ?: "all"}")
                                    )
                                }
                            }
                        }
                    }

                    if (groupedRegisterDays.isEmpty()) {
                        item(key = "register_empty_txns") {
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
                            item(key = "day_hdr_${dayGroup.dayKey}") {
                                RegisterDateSectionHeader(
                                    label = dayGroup.label,
                                    dailyNetViewCents = dayGroup.dailyNetViewCents,
                                    viewCurrency = baseCurrency,
                                    hideBalances = hideBalances,
                                    locale = strings.language.locale
                                )
                            }
                            items(dayGroup.transactions, key = { it.id }) { txn ->
                                val runningBal = runningBalanceViewMap[txn.id]
                                SwipeableRegisterTransactionRow(
                                    transaction = txn,
                                    contextAccount = account,
                                    fullPathMap = fullPathMap,
                                    viewCurrency = baseCurrency,
                                    ratesMap = ratesMap,
                                    runningBalanceViewCents = runningBal,
                                    language = strings.language,
                                    onClick = { onOpenTransactionEditor(account.id, txn) },
                                    onEdit = { onOpenTransactionEditor(account.id, txn) },
                                    onDuplicate = { onDuplicateTransaction(txn) },
                                    onToggleReconcile = {
                                        txn.splits.firstOrNull { it.accountId == account.id }?.let { onToggleReconciliation(it) }
                                    },
                                    onSwipeDelete = { onDeleteTransaction(txn.id) },
                                    onMenuDelete = { txnToDelete = txn },
                                    modifier = Modifier.animateItem(
                                        placementSpec = AlvetakMotion.itemPlacementSpring()
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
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
                text = if (isTr) "\"${acc.name}\" hesabını silmek istediğinizden emin misiniz?"
                else "Are you sure you want to delete \"${acc.name}\"?",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableRegisterTransactionRow(
    transaction: TransactionWithSplits,
    contextAccount: Account,
    fullPathMap: Map<String, String>,
    viewCurrency: String,
    ratesMap: Map<String, Double>,
    runningBalanceViewCents: Long?,
    language: AppLanguage,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleReconcile: () -> Unit,
    onSwipeDelete: () -> Unit,
    onMenuDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isTr = language == AppLanguage.TURKISH
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleReconcile()
                    false // Snap back after toggling reconcile state
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSwipeDelete()
                    true
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        backgroundContent = {
            val dir = dismissState.dismissDirection
            val bgColor = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> IncomeGreen.copy(alpha = 0.85f)
                SwipeToDismissBoxValue.EndToStart -> ExpenseRed.copy(alpha = 0.88f)
                else -> Color.Transparent
            }
            val align = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                else -> Alignment.Center
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = align
            ) {
                if (dir == SwipeToDismissBoxValue.StartToEnd) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text(
                            text = if (isTr) "Mutabakat" else "Reconcile",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isTr) "Sil" else "Delete",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    ) {
        GnuCashTransactionCard(
            transaction = transaction,
            contextAccount = contextAccount,
            fullPathMap = fullPathMap,
            viewCurrency = viewCurrency,
            ratesMap = ratesMap,
            runningBalanceViewCents = runningBalanceViewCents,
            language = language,
            onClick = onClick,
            onEdit = onEdit,
            onDuplicate = onDuplicate,
            onToggleReconcile = onToggleReconcile,
            onDelete = onMenuDelete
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
    language: AppLanguage,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleReconcile: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTr = language == AppLanguage.TURKISH
    val hideBalances = LocalHideBalances.current
    var menuExpanded by remember { mutableStateOf(false) }

    val accountSplits = transaction.splits.filter { it.accountId == contextAccount.id }
    val otherSplits = transaction.splits.filter { it.accountId != contextAccount.id }

    val signedDisplayCents = computeAccountRegisterDisplayCents(transaction, contextAccount)
    val splitCurrency = accountSplits.firstOrNull()?.currencyCode ?: contextAccount.currency
    val convertedViewCents = remember(signedDisplayCents, splitCurrency, viewCurrency, ratesMap) {
        if (splitCurrency.equals(viewCurrency, ignoreCase = true)) {
            signedDisplayCents
        } else {
            val mag = CurrencyUtils.convertCents(abs(signedDisplayCents), splitCurrency, viewCurrency, ratesMap)
            if (signedDisplayCents < 0L) -mag else mag
        }
    }
    val showNativeSubtitle = !splitCurrency.equals(viewCurrency, ignoreCase = true) && signedDisplayCents != 0L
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

    val formattedDate = remember(transaction.timestamp, language) {
        formatGnuCashRelativeDateTime(transaction.timestamp, language)
    }

    val formattedAmount = remember(convertedViewCents, viewCurrency, language) {
        val absFormatted = CurrencyUtils.formatCents(abs(convertedViewCents), viewCurrency, language.locale)
        if (convertedViewCents < 0L) "-$absFormatted" else absFormatted
    }.maskIfPrivate(hideBalances)

    val formattedNativeAmount = remember(signedDisplayCents, splitCurrency, language, showNativeSubtitle) {
        if (!showNativeSubtitle) ""
        else {
            val absFormatted = CurrencyUtils.formatCents(abs(signedDisplayCents), splitCurrency, language.locale)
            if (signedDisplayCents < 0L) "-$absFormatted" else absFormatted
        }
    }.maskIfPrivate(hideBalances)

    val runningBalanceText = remember(runningBalanceViewCents, viewCurrency, language) {
        runningBalanceViewCents?.let { bal ->
            val absFormatted = CurrencyUtils.formatCents(abs(bal), viewCurrency, language.locale)
            if (bal < 0L) "-$absFormatted" else absFormatted
        }
    }?.maskIfPrivate(hideBalances)

    val reconcileState = accountSplits.firstOrNull()?.reconciledState ?: "n"
    val isReconciled = reconcileState == "y" || reconcileState == "c"

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("register_txn_card_${transaction.id}"),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        tonalElevation = 0.dp,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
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

            Text(
                text = counterpartyText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 12.dp)
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Reconcile state pill + timestamp
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = onToggleReconcile,
                        shape = RoundedCornerShape(6.dp),
                        color = when (reconcileState) {
                            "y" -> IncomeGreen.copy(alpha = 0.18f)
                            "c" -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Text(
                            text = reconcileState.uppercase(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = when (reconcileState) {
                                "y" -> IncomeGreen
                                "c" -> MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = formattedDate,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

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
                    if (runningBalanceText != null) {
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
                    DropdownMenu(
                        expanded = menuExpanded,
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
                            text = { Text(if (isTr) "Çoğalt" else "Duplicate", color = MaterialTheme.colorScheme.onSurface) },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isReconciled) {
                                        if (isTr) "Mutabakatı Değiştir" else "Cycle Reconcile"
                                    } else {
                                        if (isTr) "Mutabık İşaretle" else "Mark Reconciled"
                                    },
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleReconcile()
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

private fun computeAccountRegisterDisplayCents(
    transaction: TransactionWithSplits,
    contextAccount: Account
): Long {
    val accountSplits = transaction.splits.filter { it.accountId == contextAccount.id }
    val netDebitMinusCredit = accountSplits.sumOf { s ->
        if (s.type == SplitType.DEBIT) s.amountCents else -s.amountCents
    }
    return when (contextAccount.type) {
        AccountType.EXPENSE -> -netDebitMinusCredit
        AccountType.ASSET -> netDebitMinusCredit
        AccountType.INCOME -> -netDebitMinusCredit
        AccountType.LIABILITY -> netDebitMinusCredit
        AccountType.EQUITY -> if (contextAccount.type.normalBalance == BalanceSide.DEBIT) netDebitMinusCredit else -netDebitMinusCredit
    }
}

private fun groupRegisterTransactionsByDay(
    transactions: List<TransactionWithSplits>,
    contextAccount: Account,
    viewCurrency: String,
    ratesMap: Map<String, Double>,
    language: AppLanguage
): List<RegisterDayGroup> {
    if (transactions.isEmpty()) return emptyList()
    val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val todayKey = dayKeyFmt.format(Date())
    val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val yesterdayKey = dayKeyFmt.format(yestCal.time)
    val displayFmt = SimpleDateFormat(
        if (language == AppLanguage.TURKISH) "d MMM yyyy" else "MMM d, yyyy",
        language.locale
    )

    val grouped = LinkedHashMap<String, MutableList<TransactionWithSplits>>()
    for (txn in transactions) {
        val key = dayKeyFmt.format(Date(txn.timestamp))
        grouped.getOrPut(key) { mutableListOf() }.add(txn)
    }

    return grouped.map { (key, list) ->
        val label = when (key) {
            todayKey -> if (language == AppLanguage.TURKISH) "Bugün" else "Today"
            yesterdayKey -> if (language == AppLanguage.TURKISH) "Dün" else "Yesterday"
            else -> displayFmt.format(Date(list.first().timestamp))
        }
        val dailyNet = list.sumOf { txn ->
            val signed = computeAccountRegisterDisplayCents(txn, contextAccount)
            val splitCurr = txn.splits.firstOrNull { it.accountId == contextAccount.id }?.currencyCode ?: contextAccount.currency
            if (splitCurr.equals(viewCurrency, ignoreCase = true)) {
                signed
            } else {
                val mag = CurrencyUtils.convertCents(abs(signed), splitCurr, viewCurrency, ratesMap)
                if (signed < 0L) -mag else mag
            }
        }
        RegisterDayGroup(
            dayKey = key,
            label = label,
            dailyNetViewCents = dailyNet,
            transactions = list
        )
    }
}

private fun formatGnuCashRelativeDateTime(timestampMs: Long, language: AppLanguage): String {
    val now = System.currentTimeMillis()
    val diffMs = now - timestampMs
    val timeFmt = SimpleDateFormat(
        if (language == AppLanguage.TURKISH) "HH:mm" else "h:mm a",
        language.locale
    )
    val timeStr = timeFmt.format(Date(timestampMs))

    if (diffMs >= 0L) {
        val days = TimeUnit.MILLISECONDS.toDays(diffMs)
        when {
            days == 0L -> return if (language == AppLanguage.TURKISH) "Bugün, $timeStr" else "Today, $timeStr"
            days == 1L -> return if (language == AppLanguage.TURKISH) "Dün, $timeStr" else "Yesterday, $timeStr"
            days in 2L..6L -> return if (language == AppLanguage.TURKISH) "$days gün önce, $timeStr" else "$days days ago, $timeStr"
        }
    }
    val dateFmt = SimpleDateFormat(
        if (language == AppLanguage.TURKISH) "dd MMM, HH:mm" else "MMM d, h:mm a",
        language.locale
    )
    return dateFmt.format(Date(timestampMs))
}
