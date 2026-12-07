package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.ui.components.AlvetakMotion
import com.example.ui.components.BouncyToggleIcon
import com.example.ui.components.tactilePress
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
import com.example.ui.dialogs.AccountDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashDarkBg
import com.example.ui.theme.GnuCashDarkCard
import com.example.ui.theme.GnuCashDarkDivider
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.resolveAccountHeaderBarColor
import com.example.ui.util.AccountSearchUtils
import com.example.ui.util.CurrencyUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Exact GnuCash Android Account Drill-Down / Register Screen (Screenshots 3 & 4):
 * - Dynamic account-colored TopAppBar (e.g. Red #E51C23 for Expense, Green #2E7D32 for Asset/Income)
 * - Breadcrumb colon path spinner ("Gider:Fatura ▾") to jump to parent or sibling accounts
 * - Tabs: SUB-ACCOUNTS | TRANSACTIONS with Orange (#FF9800) underline indicator
 * - Flat dark #2E2E2E transaction cards with Description, Edit pencil, counterparty colon path,
 *   relative date-time, signed colored amount, and '⋮' menu
 * - Circular Orange (#FF9800) '+' FAB (adds sub-account on SUB-ACCOUNTS tab or new transaction on TRANSACTIONS tab)
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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

    // Sibling & ancestor accounts for the breadcrumb spinner dropdown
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

    // Default to TRANSACTIONS for postable accounts that have no children (or have transactions), else SUB-ACCOUNTS
    var selectedTab by remember(accountId, showTransactionsTab, directChildren.isEmpty()) {
        mutableIntStateOf(
            if (!showTransactionsTab) 0
            else if (directChildren.isEmpty() || accountTransactions.isNotEmpty()) 1
            else 0
        )
    }

    var hideZeroSubAccounts by remember { mutableStateOf(false) }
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

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = GnuCashDarkBg,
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

                    // Breadcrumb colon path spinner ("Gider:Fatura ▾")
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
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Medium,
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
                            containerColor = Color(0xFF2B2B2B)
                        ) {
                            val (ancestors, siblings) = breadcrumbJumpTargets
                            ancestors.forEach { anc ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "↑ ${fullPathMap[anc.id] ?: anc.name}",
                                            color = Color(0xFFBDBDBD),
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
                                HorizontalDivider(color = GnuCashDarkDivider)
                            }
                            siblings.forEach { sib ->
                                val isCurrent = sib.id == account.id
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = fullPathMap[sib.id] ?: sib.name,
                                            color = if (isCurrent) GnuCashOrange else Color.White,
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

                    // Favorite Heart Toggle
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
                            iconSize = 24.dp
                        )
                    }

                    // Visibility Toggle (sub-accounts) or Smart Input
                    if (selectedTab == 0) {
                        IconButton(
                            onClick = { hideZeroSubAccounts = !hideZeroSubAccounts },
                            modifier = Modifier.testTag("register_visibility_toggle")
                        ) {
                            Icon(
                                imageVector = if (hideZeroSubAccounts) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = "Toggle zero balances",
                                tint = Color.White.copy(alpha = if (hideZeroSubAccounts) 1f else 0.85f)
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
                                        Badge(containerColor = GnuCashOrange, contentColor = Color.White) {
                                            Text(pendingProposalCount.toString(), fontSize = 10.sp)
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
                            containerColor = Color(0xFF333333)
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isTr) "Hesabı Düzenle" else "Edit Account", color = Color.White) },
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

                // SUB-ACCOUNTS | TRANSACTIONS Tab Strip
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
                containerColor = GnuCashOrange,
                contentColor = Color.White,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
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
                // SUB-ACCOUNTS TAB (Screenshot 3)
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
                            Icon(Icons.Default.Folder, contentDescription = null, tint = Color(0xFF757575), modifier = Modifier.size(44.dp))
                            Text(
                                text = if (isTr) "Alt hesap yok" else "No sub-accounts",
                                color = Color(0xFFBDBDBD),
                                fontSize = 15.sp
                            )
                            Text(
                                text = if (isTr) "Yeni alt hesap eklemek için + düğmesine dokunun"
                                else "Tap + to create a sub-account under ${account.name}",
                                color = Color(0xFF8A8A8A),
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
                // TRANSACTIONS TAB (Screenshot 4)
                if (accountTransactions.isEmpty()) {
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
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = Color(0xFF757575), modifier = Modifier.size(44.dp))
                            Text(
                                text = if (isTr) "Bu hesapta henüz işlem yok" else "No transactions to display",
                                color = Color(0xFFBDBDBD),
                                fontSize = 15.sp
                            )
                            Text(
                                text = if (isTr) "Yeni işlem kaydetmek için + düğmesine dokunun"
                                else "Tap + to record a transaction in ${account.name}",
                                color = Color(0xFF8A8A8A),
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
                        items(accountTransactions, key = { it.id }) { txn ->
                            GnuCashTransactionCard(
                                transaction = txn,
                                contextAccount = account,
                                fullPathMap = fullPathMap,
                                viewCurrency = baseCurrency,
                                ratesMap = ratesMap,
                                language = strings.language,
                                onClick = { onOpenTransactionEditor(account.id, txn) },
                                onEdit = { onOpenTransactionEditor(account.id, txn) },
                                onDuplicate = { onDuplicateTransaction(txn) },
                                onToggleReconcile = {
                                    txn.splits.firstOrNull { it.accountId == account.id }?.let { onToggleReconciliation(it) }
                                },
                                onDelete = { txnToDelete = txn },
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
        com.example.ui.components.AlvetakBottomSheet(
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
                        Text(strings.cancel, color = Color(0xFF9E9E9E))
                    }
                    androidx.compose.material3.Button(
                        onClick = {
                            onDeleteAccount(acc.id)
                            accountToDelete = null
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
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
                color = Color(0xFFE0E0E0),
                fontSize = 14.sp
            )
        }
    }

    txnToDelete?.let { txn ->
        com.example.ui.components.AlvetakBottomSheet(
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
                        Text(strings.cancel, color = Color(0xFF9E9E9E))
                    }
                    androidx.compose.material3.Button(
                        onClick = {
                            onDeleteTransaction(txn.id)
                            txnToDelete = null
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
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
                color = Color(0xFFE0E0E0),
                fontSize = 14.sp
            )
        }
    }
}

/**
 * Exact GnuCash Android Transaction Card (Screenshot 4):
 * - Flat dark #2E2E2E card with 4dp corners
 * - Row 1: Description (white 17sp) + Edit pencil icon (✎)
 * - Row 2: Counterparty full colon path ("Varlık:#Nakit" or "3 splits")
 * - Row 3: Relative/short date-time ("5 days ago, 12:54 PM") + signed colored amount ("-₺2,000.00") + '⋮' menu
 */
@Composable
private fun GnuCashTransactionCard(
    transaction: TransactionWithSplits,
    contextAccount: Account,
    fullPathMap: Map<String, String>,
    viewCurrency: String,
    ratesMap: Map<String, Double>,
    language: AppLanguage,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleReconcile: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTr = language == AppLanguage.TURKISH
    var menuExpanded by remember { mutableStateOf(false) }

    // Compute net split amount for contextAccount
    val accountSplits = transaction.splits.filter { it.accountId == contextAccount.id }
    val otherSplits = transaction.splits.filter { it.accountId != contextAccount.id }

    val netDebitMinusCredit = accountSplits.sumOf { s ->
        if (s.type == SplitType.DEBIT) s.amountCents else -s.amountCents
    }
    // GnuCash Android register display sign:
    // - Expense debit -> shown as red negative outflow ("-₺2,000.00") matching Screenshot 4
    // - Asset debit -> green positive ("₺2,000.00"), Asset credit -> red negative ("-₺2,000.00")
    // - Income credit -> green positive, Liability credit -> red negative
    val signedDisplayCents = when (contextAccount.type) {
        AccountType.EXPENSE -> -netDebitMinusCredit
        AccountType.ASSET -> netDebitMinusCredit
        AccountType.INCOME -> -netDebitMinusCredit
        AccountType.LIABILITY -> netDebitMinusCredit
        AccountType.EQUITY -> if (contextAccount.type.normalBalance == BalanceSide.DEBIT) netDebitMinusCredit else -netDebitMinusCredit
    }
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
        else -> Color(0xFFBDBDBD)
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
    }
    val formattedNativeAmount = remember(signedDisplayCents, splitCurrency, language, showNativeSubtitle) {
        if (!showNativeSubtitle) ""
        else {
            val absFormatted = CurrencyUtils.formatCents(abs(signedDisplayCents), splitCurrency, language.locale)
            if (signedDisplayCents < 0L) "-$absFormatted" else absFormatted
        }
    }

    val isReconciled = accountSplits.any { it.reconciledState == "y" || it.reconciledState == "c" }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag("register_txn_card_${transaction.id}"),
        shape = RoundedCornerShape(4.dp),
        color = GnuCashDarkCard,
        tonalElevation = 0.dp,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 6.dp)
        ) {
            // Row 1: Description + Edit pencil
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = transaction.title.ifBlank { if (isTr) "(Açıklamasız)" else "(No description)" },
                    color = Color(0xFFEEEEEE),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Normal,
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
                        tint = Color(0xFF9E9E9E),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Row 2: Counterparty full colon path ("Varlık:#Nakit")
            Text(
                text = counterpartyText,
                color = Color(0xFF9E9E9E),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 12.dp)
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Row 3: Date-Time + Signed Colored Amount + '⋮' Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isReconciled) "$formattedDate · ✓" else formattedDate,
                    color = Color(0xFF9E9E9E),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formattedAmount,
                        color = amountColor,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1
                    )
                    if (showNativeSubtitle) {
                        Text(
                            text = formattedNativeAmount,
                            color = Color(0xFF8E8E8E),
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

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
                            tint = Color(0xFF9E9E9E),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = Color(0xFF333333)
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isTr) "Düzenle" else "Edit", color = Color.White) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isTr) "Çoğalt" else "Duplicate", color = Color.White) },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isReconciled) {
                                        if (isTr) "Mutabakatı Kaldır" else "Mark Unreconciled"
                                    } else {
                                        if (isTr) "Mutabık İşaretle" else "Mark Reconciled"
                                    },
                                    color = Color.White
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
