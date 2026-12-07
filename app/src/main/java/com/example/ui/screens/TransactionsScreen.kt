package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.ui.dialogs.AccountSearchPickerDialog
import com.example.ui.dialogs.TransactionDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalHideBalances
import com.example.ui.theme.maskIfPrivate
import com.example.ui.util.CurrencyUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private data class LedgerDayGroup(
    val dayKey: String,
    val label: String,
    val dailyAmountViewCents: Long,
    val isSignedNet: Boolean,
    val transactions: List<TransactionWithSplits>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    transactions: List<TransactionWithSplits>,
    flatAccounts: List<Account>,
    baseCurrency: String,
    inputCurrency: String = baseCurrency,
    ratesMap: Map<String, Double>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    filterAccountId: String?,
    onFilterAccountChange: (String?) -> Unit,
    onSaveTransactionSimple: (String, Long, String, String, String, Long, String, String) -> Unit,
    onSaveTransactionSplits: (TransactionWithSplits) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onToggleReconciliation: (Split) -> Unit,
    onOpenTransactionEditor: ((contextAccountId: String?, editingTransaction: TransactionWithSplits?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val haptic = LocalHapticFeedback.current
    val hideBalances = LocalHideBalances.current

    var showAddDialog by remember { mutableStateOf(false) }
    var showAccountFilterPicker by remember { mutableStateOf(false) }
    var txnToDelete by remember { mutableStateOf<TransactionWithSplits?>(null) }
    var reconcileFilter by remember { mutableStateOf<String?>(null) }
    val expandedTxns = remember { mutableStateMapOf<String, Boolean>() }
    var visibleCount by remember(searchQuery, filterAccountId, reconcileFilter) { mutableIntStateOf(100) }

    val usableAccounts = remember(flatAccounts) { flatAccounts.filter { !it.isPlaceholder } }
    val accountMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }
    val activeFilterAccount = filterAccountId?.let { accountMap[it] }

    val fullPathMap = remember(flatAccounts) {
        val byId = flatAccounts.associateBy { it.id }
        val memo = HashMap<String, String>(flatAccounts.size)
        fun resolvePath(acc: Account, depth: Int = 0): String {
            memo[acc.id]?.let { return it }
            if (depth > 20 || acc.parentId == null) {
                memo[acc.id] = acc.name
                return acc.name
            }
            val parent = byId[acc.parentId]
            val path = if (parent != null) "${resolvePath(parent, depth + 1)}:${acc.name}" else acc.name
            memo[acc.id] = path
            return path
        }
        flatAccounts.forEach { resolvePath(it) }
        memo
    }

    val filteredByReconcile = remember(transactions, reconcileFilter, filterAccountId) {
        if (reconcileFilter == null) transactions
        else transactions.filter { txn ->
            val relevantSplit = filterAccountId?.let { id -> txn.splits.firstOrNull { it.accountId == id } }
            if (relevantSplit != null) {
                relevantSplit.reconciledState.equals(reconcileFilter, ignoreCase = true)
            } else {
                txn.splits.any { it.reconciledState.equals(reconcileFilter, ignoreCase = true) }
            }
        }
    }

    val displayedTransactions = remember(filteredByReconcile, visibleCount) {
        if (filteredByReconcile.size <= visibleCount) filteredByReconcile else filteredByReconcile.take(visibleCount)
    }

    val groupedDays = remember(displayedTransactions, activeFilterAccount, accountMap, baseCurrency, ratesMap, strings.language) {
        groupLedgerTransactionsByDay(
            transactions = displayedTransactions,
            contextAccount = activeFilterAccount,
            accountMap = accountMap,
            baseCurrency = baseCurrency,
            ratesMap = ratesMap,
            language = strings.language
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item(key = "ledger_search_filter") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(
                                text = strings.searchTransactionsPlaceholder,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transactions_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = activeFilterAccount != null,
                            onClick = { showAccountFilterPicker = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = activeFilterAccount?.name ?: strings.filterByAccountButton,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("transactions_account_filter_chip")
                        )

                        if (activeFilterAccount != null) {
                            FilterChip(
                                selected = false,
                                onClick = { onFilterAccountChange(null) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = { Text(strings.clearFiltersButton, fontSize = 12.sp) },
                                modifier = Modifier.testTag("transactions_clear_account_filter")
                            )
                        }

                        val filters = listOf(
                            null to (if (isTr) "Tümü (${transactions.size})" else "All (${transactions.size})"),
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
                                modifier = Modifier.testTag("ledger_reconcile_filter_${code ?: "all"}")
                            )
                        }
                    }
                }
            }

            if (filteredByReconcile.isEmpty()) {
                item(key = "ledger_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Receipt,
                                contentDescription = null,
                                modifier = Modifier.size(44.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = strings.noTransactionsFound,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = strings.tapPlusToRecord,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                }
            } else {
                groupedDays.forEach { dayGroup ->
                    item(key = "ledger_day_${dayGroup.dayKey}") {
                        LedgerDateSectionHeader(
                            label = dayGroup.label,
                            dailyAmountViewCents = dayGroup.dailyAmountViewCents,
                            isSignedNet = dayGroup.isSignedNet,
                            viewCurrency = baseCurrency,
                            hideBalances = hideBalances,
                            locale = strings.language.locale
                        )
                    }

                    items(dayGroup.transactions, key = { it.id }) { txn ->
                        val isExpanded = expandedTxns[txn.id] == true
                        val primarySplit = remember(txn, filterAccountId) {
                            filterAccountId?.let { id -> txn.splits.firstOrNull { it.accountId == id } }
                                ?: txn.splits.firstOrNull()
                        }

                        SwipeableLedgerTransactionRow(
                            transaction = txn,
                            contextAccount = activeFilterAccount,
                            accountMap = accountMap,
                            fullPathMap = fullPathMap,
                            viewCurrency = baseCurrency,
                            ratesMap = ratesMap,
                            language = strings.language,
                            isExpanded = isExpanded,
                            onClick = {
                                if (onOpenTransactionEditor != null) {
                                    onOpenTransactionEditor(filterAccountId, txn)
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    expandedTxns[txn.id] = !isExpanded
                                }
                            },
                            onEdit = {
                                if (onOpenTransactionEditor != null) {
                                    onOpenTransactionEditor(filterAccountId, txn)
                                } else {
                                    expandedTxns[txn.id] = !isExpanded
                                }
                            },
                            onToggleDetails = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                expandedTxns[txn.id] = !isExpanded
                            },
                            onDuplicate = {
                                val duplicated = txn.copy(
                                    id = UUID.randomUUID().toString(),
                                    timestamp = System.currentTimeMillis(),
                                    splits = txn.splits.map { s ->
                                        s.copy(id = UUID.randomUUID().toString(), reconciledState = "n")
                                    }
                                )
                                onSaveTransactionSplits(duplicated)
                            },
                            onToggleReconcile = {
                                primarySplit?.let { onToggleReconciliation(it) }
                            },
                            onToggleSplitReconcile = onToggleReconciliation,
                            onSwipeDelete = { onDeleteTransaction(txn.id) },
                            onMenuDelete = { txnToDelete = txn },
                            modifier = Modifier.animateItem(
                                placementSpec = AlvetakMotion.itemPlacementSpring()
                            )
                        )
                    }
                }
            }

            if (displayedTransactions.size < filteredByReconcile.size) {
                item(key = "load_more_txns") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = String.format(
                                strings.showingRecordsFormat,
                                displayedTransactions.size,
                                filteredByReconcile.size
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = { visibleCount += 100 },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("load_more_transactions_button")
                        ) {
                            Text("${strings.loadMoreTransactions} (+100)")
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (onOpenTransactionEditor != null) {
                    onOpenTransactionEditor(filterAccountId, null)
                } else {
                    showAddDialog = true
                }
            },
            containerColor = GnuCashGreen,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_transaction_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = strings.newTransactionTitle, modifier = Modifier.size(26.dp))
        }
    }

    if (showAccountFilterPicker) {
        AccountSearchPickerDialog(
            title = strings.filterByAccountButton,
            selectedAccountId = filterAccountId,
            accounts = usableAccounts,
            onDismiss = { showAccountFilterPicker = false },
            onAccountSelected = { id ->
                onFilterAccountChange(id)
                showAccountFilterPicker = false
            },
            allowClearSelection = true,
            clearSelectionLabel = strings.filterAllTypes,
            onClearSelection = {
                onFilterAccountChange(null)
                showAccountFilterPicker = false
            }
        )
    }

    if (showAddDialog) {
        TransactionDialog(
            flatAccounts = flatAccounts,
            baseCurrency = inputCurrency,
            ratesMap = ratesMap,
            initialAccountId = filterAccountId,
            onDismiss = { showAddDialog = false },
            onSaveSimple = { title, time, note, fromAcc, toAcc, amt, curr, num ->
                onSaveTransactionSimple(title, time, note, fromAcc, toAcc, amt, curr, num)
                showAddDialog = false
            },
            onSaveSplits = { txn ->
                onSaveTransactionSplits(txn)
                showAddDialog = false
            }
        )
    }

    if (txnToDelete != null) {
        AlvetakBottomSheet(
            onDismissRequest = { txnToDelete = null },
            title = strings.deleteTransactionTitle,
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
                            txnToDelete?.let { onDeleteTransaction(it.id) }
                            txnToDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(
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
                text = "'${txnToDelete?.title}' ${strings.deleteTransactionConfirm}",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun LedgerDateSectionHeader(
    label: String,
    dailyAmountViewCents: Long,
    isSignedNet: Boolean,
    viewCurrency: String,
    hideBalances: Boolean,
    locale: Locale
) {
    val amountText = remember(dailyAmountViewCents, isSignedNet, viewCurrency, locale) {
        val absText = CurrencyUtils.formatCents(abs(dailyAmountViewCents), viewCurrency, locale)
        if (!isSignedNet) absText
        else when {
            dailyAmountViewCents > 0L -> "+$absText"
            dailyAmountViewCents < 0L -> "-$absText"
            else -> absText
        }
    }.maskIfPrivate(hideBalances)

    val amountColor = if (!isSignedNet) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else when {
        dailyAmountViewCents > 0L -> IncomeGreen
        dailyAmountViewCents < 0L -> ExpenseRed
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
            text = amountText,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = amountColor
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableLedgerTransactionRow(
    transaction: TransactionWithSplits,
    contextAccount: Account?,
    accountMap: Map<String, Account>,
    fullPathMap: Map<String, String>,
    viewCurrency: String,
    ratesMap: Map<String, Double>,
    language: AppLanguage,
    isExpanded: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onToggleDetails: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleReconcile: () -> Unit,
    onToggleSplitReconcile: (Split) -> Unit,
    onSwipeDelete: () -> Unit,
    onMenuDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTr = language == AppLanguage.TURKISH
    val haptic = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleReconcile()
                    false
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
        modifier = modifier.fillMaxWidth(),
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> IncomeGreen.copy(alpha = 0.85f)
                SwipeToDismissBoxValue.EndToStart -> ExpenseRed.copy(alpha = 0.88f)
                else -> Color.Transparent
            }
            val align = when (direction) {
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
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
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
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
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
        LedgerTransactionCard(
            transaction = transaction,
            contextAccount = contextAccount,
            accountMap = accountMap,
            fullPathMap = fullPathMap,
            viewCurrency = viewCurrency,
            ratesMap = ratesMap,
            language = language,
            isExpanded = isExpanded,
            onClick = onClick,
            onEdit = onEdit,
            onToggleDetails = onToggleDetails,
            onDuplicate = onDuplicate,
            onToggleReconcile = onToggleReconcile,
            onToggleSplitReconcile = onToggleSplitReconcile,
            onDelete = onMenuDelete
        )
    }
}

@Composable
private fun LedgerTransactionCard(
    transaction: TransactionWithSplits,
    contextAccount: Account?,
    accountMap: Map<String, Account>,
    fullPathMap: Map<String, String>,
    viewCurrency: String,
    ratesMap: Map<String, Double>,
    language: AppLanguage,
    isExpanded: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onToggleDetails: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleReconcile: () -> Unit,
    onToggleSplitReconcile: (Split) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTr = language == AppLanguage.TURKISH
    val hideBalances = LocalHideBalances.current
    var menuExpanded by remember { mutableStateOf(false) }

    val amountSpec = remember(transaction, contextAccount, accountMap, viewCurrency, ratesMap) {
        computeLedgerDisplayAmount(
            transaction = transaction,
            contextAccount = contextAccount,
            accountMap = accountMap,
            viewCurrency = viewCurrency,
            ratesMap = ratesMap
        )
    }

    val amountColor = when (amountSpec.polarity) {
        1 -> IncomeGreen
        -1 -> ExpenseRed
        else -> MaterialTheme.colorScheme.onSurface
    }

    val formattedAmount = remember(amountSpec, viewCurrency, language) {
        val absFormatted = CurrencyUtils.formatCents(abs(amountSpec.viewCents), viewCurrency, language.locale)
        when (amountSpec.polarity) {
            -1 -> "-$absFormatted"
            1 -> "+$absFormatted"
            else -> absFormatted
        }
    }.maskIfPrivate(hideBalances)

    val showNativeSubtitle = !amountSpec.nativeCurrency.equals(viewCurrency, ignoreCase = true) && amountSpec.nativeCents != 0L
    val formattedNativeAmount = remember(amountSpec, language, showNativeSubtitle) {
        if (!showNativeSubtitle) ""
        else {
            val absFormatted = CurrencyUtils.formatCents(abs(amountSpec.nativeCents), amountSpec.nativeCurrency, language.locale)
            when (amountSpec.polarity) {
                -1 -> "-$absFormatted"
                1 -> "+$absFormatted"
                else -> absFormatted
            }
        }
    }.maskIfPrivate(hideBalances)

    val counterpartyText = remember(transaction, contextAccount, accountMap, fullPathMap, isTr) {
        if (contextAccount != null) {
            val otherSplits = transaction.splits.filter { it.accountId != contextAccount.id }
            when {
                otherSplits.isEmpty() -> fullPathMap[contextAccount.id] ?: contextAccount.name
                otherSplits.size == 1 -> fullPathMap[otherSplits.first().accountId] ?: otherSplits.first().accountId
                else -> if (isTr) "${transaction.splits.size} bölünmüş kalem" else "${transaction.splits.size} splits"
            }
        } else {
            val nonTradingSplits = transaction.splits.filter { accountMap[it.accountId]?.gnuCashType != "TRADING" }
            if (nonTradingSplits.size > 2) {
                if (isTr) "${transaction.splits.size} bölünmüş kalem" else "${transaction.splits.size} splits"
            } else {
                val credits = transaction.splits.filter { it.type == SplitType.CREDIT }
                val debits = transaction.splits.filter { it.type == SplitType.DEBIT }
                val preferredCredit = credits.firstOrNull {
                    val a = accountMap[it.accountId]
                    a?.gnuCashType != "TRADING" && (it.valueCents > 0L || it.amountCents > 0L)
                } ?: credits.firstOrNull()
                val preferredDebit = debits.firstOrNull {
                    val a = accountMap[it.accountId]
                    a?.gnuCashType != "TRADING" && (it.valueCents > 0L || it.amountCents > 0L)
                } ?: debits.firstOrNull()
                val fromName = preferredCredit?.let { accountMap[it.accountId]?.name } ?: ""
                val toName = preferredDebit?.let { accountMap[it.accountId]?.name } ?: ""
                if (fromName.isNotBlank() && toName.isNotBlank()) "$fromName → $toName"
                else fromName.ifBlank { toName }
            }
        }
    }

    val formattedDate = remember(transaction.timestamp, language) {
        formatLedgerRelativeDateTime(transaction.timestamp, language)
    }

    val reconcileState = remember(transaction, contextAccount) {
        val split = contextAccount?.let { ctx -> transaction.splits.firstOrNull { it.accountId == ctx.id } }
            ?: transaction.splits.firstOrNull()
        split?.reconciledState ?: "n"
    }
    val isReconciled = reconcileState == "y" || reconcileState == "c"

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("transaction_card_${transaction.id}"),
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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = transaction.title.ifBlank { if (isTr) "(Açıklamasız)" else "(No description)" },
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (transaction.transactionNumber.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "#${transaction.transactionNumber}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("ledger_txn_edit_${transaction.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = if (isTr) "Düzenle" else "Edit",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            if (counterpartyText.isNotBlank()) {
                Text(
                    text = counterpartyText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                    if (!transaction.isBalanced) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = strings.unbalancedLabel,
                            tint = ExpenseRed,
                            modifier = Modifier.size(14.dp)
                        )
                    }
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
                }

                Spacer(modifier = Modifier.width(2.dp))

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("ledger_txn_menu_${transaction.id}")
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
                            text = {
                                Text(
                                    if (isExpanded) {
                                        if (isTr) "Bölünmeleri Gizle" else "Hide Splits"
                                    } else {
                                        if (isTr) "Bölünmeleri Göster" else "Show Splits"
                                    },
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleDetails()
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

            AnimatedVisibility(
                visible = isExpanded,
                enter = AlvetakMotion.panelExpandEnter(),
                exit = AlvetakMotion.panelExpandExit()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, end = 10.dp, bottom = 4.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(6.dp))
                    transaction.splits.forEachIndexed { idx, split ->
                        if (idx > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        val acc = accountMap[split.accountId]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = { onToggleSplitReconcile(split) },
                                shape = RoundedCornerShape(5.dp),
                                color = when (split.reconciledState) {
                                    "y" -> IncomeGreen.copy(alpha = 0.18f)
                                    "c" -> MaterialTheme.colorScheme.tertiaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ) {
                                Text(
                                    text = split.reconciledState.uppercase(),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when (split.reconciledState) {
                                        "y" -> IncomeGreen
                                        "c" -> MaterialTheme.colorScheme.onTertiaryContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = acc?.name ?: split.accountId,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${if (split.type == SplitType.DEBIT) "→ " else "← "}${CurrencyUtils.formatCents(split.amountCents, split.currencyCode, language.locale).maskIfPrivate(hideBalances)}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (split.type == SplitType.DEBIT) IncomeGreen else ExpenseRed,
                                maxLines = 1
                            )
                        }
                    }
                    if (transaction.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${strings.memoNoteLabel}: ${transaction.note}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private data class LedgerAmountDisplay(
    val viewCents: Long,
    val nativeCents: Long,
    val nativeCurrency: String,
    val polarity: Int // 1 = positive/income, -1 = negative/expense, 0 = neutral transfer
)

private fun computeLedgerDisplayAmount(
    transaction: TransactionWithSplits,
    contextAccount: Account?,
    accountMap: Map<String, Account>,
    viewCurrency: String,
    ratesMap: Map<String, Double>
): LedgerAmountDisplay {
    if (contextAccount != null) {
        val accountSplits = transaction.splits.filter { it.accountId == contextAccount.id }
        val netDebitMinusCredit = accountSplits.sumOf { s ->
            if (s.type == SplitType.DEBIT) s.amountCents else -s.amountCents
        }
        val signedNative = when (contextAccount.type) {
            AccountType.EXPENSE -> -netDebitMinusCredit
            AccountType.ASSET -> netDebitMinusCredit
            AccountType.INCOME -> -netDebitMinusCredit
            AccountType.LIABILITY -> netDebitMinusCredit
            AccountType.EQUITY -> if (contextAccount.type.normalBalance == BalanceSide.DEBIT) netDebitMinusCredit else -netDebitMinusCredit
        }
        val splitCurrency = accountSplits.firstOrNull()?.currencyCode ?: contextAccount.currency
        val convertedMag = if (splitCurrency.equals(viewCurrency, ignoreCase = true)) {
            abs(signedNative)
        } else {
            CurrencyUtils.convertCents(abs(signedNative), splitCurrency, viewCurrency, ratesMap)
        }
        val polarity = when {
            signedNative > 0L -> 1
            signedNative < 0L -> -1
            else -> 0
        }
        return LedgerAmountDisplay(
            viewCents = if (signedNative < 0L) -convertedMag else convertedMag,
            nativeCents = signedNative,
            nativeCurrency = splitCurrency,
            polarity = polarity
        )
    }

    val nativeCents = transaction.totalAmountCents
    val nativeCurrency = transaction.primaryCurrencyCode
    val viewCents = CurrencyUtils.convertCents(nativeCents, nativeCurrency, viewCurrency, ratesMap)

    var expenseNet = 0L
    var incomeNet = 0L
    for (s in transaction.splits) {
        val acc = accountMap[s.accountId] ?: continue
        when (acc.type) {
            AccountType.EXPENSE -> expenseNet += if (s.type == SplitType.DEBIT) s.amountCents else -s.amountCents
            AccountType.INCOME -> incomeNet += if (s.type == SplitType.CREDIT) s.amountCents else -s.amountCents
            else -> Unit
        }
    }
    val polarity = when {
        expenseNet > 0L && incomeNet <= 0L -> -1
        incomeNet > 0L && expenseNet <= 0L -> 1
        else -> 0
    }
    return LedgerAmountDisplay(
        viewCents = if (polarity < 0) -viewCents else viewCents,
        nativeCents = if (polarity < 0) -nativeCents else nativeCents,
        nativeCurrency = nativeCurrency,
        polarity = polarity
    )
}

private fun groupLedgerTransactionsByDay(
    transactions: List<TransactionWithSplits>,
    contextAccount: Account?,
    accountMap: Map<String, Account>,
    baseCurrency: String,
    ratesMap: Map<String, Double>,
    language: AppLanguage
): List<LedgerDayGroup> {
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
        val dailyAmount = if (contextAccount != null) {
            list.sumOf { txn ->
                computeLedgerDisplayAmount(txn, contextAccount, accountMap, baseCurrency, ratesMap).viewCents
            }
        } else {
            list.sumOf { txn ->
                CurrencyUtils.convertCents(txn.totalAmountCents, txn.primaryCurrencyCode, baseCurrency, ratesMap)
            }
        }
        LedgerDayGroup(
            dayKey = key,
            label = label,
            dailyAmountViewCents = dailyAmount,
            isSignedNet = contextAccount != null,
            transactions = list
        )
    }
}

private fun formatLedgerRelativeDateTime(timestampMs: Long, language: AppLanguage): String {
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
