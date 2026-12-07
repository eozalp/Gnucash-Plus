package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import com.example.ui.components.AlvetakMotion
import com.example.ui.components.tactilePress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.TransactionWithSplits
import androidx.compose.foundation.BorderStroke
import com.example.ui.dialogs.AccountSearchPickerDialog
import com.example.ui.dialogs.TransactionDialog
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.util.CurrencyUtils

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    var showAddDialog by remember { mutableStateOf(false) }
    var showAccountFilterPicker by remember { mutableStateOf(false) }
    var txnToDelete by remember { mutableStateOf<TransactionWithSplits?>(null) }
    val expandedTxns = remember { mutableStateMapOf<String, Boolean>() }
    var visibleCount by remember(searchQuery, filterAccountId) { mutableIntStateOf(100) }
    val displayedTransactions = remember(transactions, visibleCount) {
        if (transactions.size <= visibleCount) transactions else transactions.take(visibleCount)
    }

    val usableAccounts = remember(flatAccounts) { flatAccounts.filter { !it.isPlaceholder } }
    val accountMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = null)
                            }
                        }
                    },
                    placeholder = { Text(strings.searchTransactionsPlaceholder) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transactions_search_input"),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    singleLine = true
                )
            }

            item {
                val activeFilterAcc = filterAccountId?.let { accountMap[it] }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = activeFilterAcc != null,
                        onClick = { showAccountFilterPicker = true },
                        leadingIcon = {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(activeFilterAcc?.name ?: strings.filterByAccountButton) },
                        modifier = Modifier.testTag("transactions_account_filter_chip")
                    )
                    if (activeFilterAcc != null) {
                        TextButton(
                            onClick = { onFilterAccountChange(null) },
                            modifier = Modifier.testTag("transactions_clear_account_filter")
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(strings.clearFiltersButton, fontSize = 12.sp)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.transactionsStreamHeader,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${transactions.size} ${strings.recordsCountSuffix}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (transactions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(strings.noTransactionsFound, fontWeight = FontWeight.SemiBold)
                            Text(strings.tapPlusToRecord, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                items(displayedTransactions, key = { it.id }) { txn ->
                    val isExpanded = expandedTxns[txn.id] == true
                    val cardBg by animateColorAsState(
                        targetValue = if (isExpanded) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        animationSpec = tween(200),
                        label = "txnCardBg"
                    )
                    val chevronRotation by animateFloatAsState(
                        targetValue = if (isExpanded) 180f else 0f,
                        animationSpec = AlvetakMotion.snappySpring(),
                        label = "txnChevronRot"
                    )

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(placementSpec = AlvetakMotion.itemPlacementSpring())
                            .testTag("transaction_card_${txn.id}"),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = cardBg)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        expandedTxns[txn.id] = !isExpanded
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Receipt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = txn.title,
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (txn.transactionNumber.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                                            ) {
                                                Text(
                                                    text = "#${txn.transactionNumber}",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    val debits = txn.splits.filter { it.type == SplitType.DEBIT }
                                    val credits = txn.splits.filter { it.type == SplitType.CREDIT }
                                    val preferredCredit = credits.firstOrNull {
                                        val a = accountMap[it.accountId]
                                        a?.gnuCashType != "TRADING" && (it.valueCents > 0L || it.amountCents > 0L)
                                    } ?: credits.firstOrNull()
                                    val preferredDebit = debits.firstOrNull {
                                        val a = accountMap[it.accountId]
                                        a?.gnuCashType != "TRADING" && (it.valueCents > 0L || it.amountCents > 0L)
                                    } ?: debits.firstOrNull()
                                    val fromName = preferredCredit?.let { accountMap[it.accountId]?.name } ?: "Source"
                                    val toName = preferredDebit?.let { accountMap[it.accountId]?.name } ?: "Destination"

                                    Text(
                                        text = "$fromName ➔ $toName",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Text(
                                        text = CurrencyUtils.formatDateTime(txn.timestamp, strings.language.locale),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    )
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(horizontalAlignment = Alignment.End) {
                                    val viewCents = CurrencyUtils.convertCents(
                                        txn.totalAmountCents,
                                        txn.primaryCurrencyCode,
                                        baseCurrency,
                                        ratesMap
                                    )
                                    Text(
                                        text = CurrencyUtils.formatCents(viewCents, baseCurrency, strings.language.locale),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (!txn.primaryCurrencyCode.equals(baseCurrency, ignoreCase = true) && txn.totalAmountCents != 0L) {
                                        Text(
                                            text = CurrencyUtils.formatCents(txn.totalAmountCents, txn.primaryCurrencyCode, strings.language.locale),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (txn.isBalanced) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = strings.balancedLabel, tint = IncomeGreen, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(strings.balancedLabel, fontSize = 11.sp, color = IncomeGreen, maxLines = 1)
                                        } else {
                                            Icon(Icons.Default.Warning, contentDescription = strings.unbalancedLabel, tint = ExpenseRed, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(strings.unbalancedLabel, fontSize = 11.sp, color = ExpenseRed, maxLines = 1)
                                        }

                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                expandedTxns[txn.id] = !isExpanded
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ExpandMore,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .graphicsLayer { rotationZ = chevronRotation }
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = isExpanded,
                                enter = AlvetakMotion.panelExpandEnter(),
                                exit = AlvetakMotion.panelExpandExit()
                            ) {
                                Column(modifier = Modifier.padding(top = 12.dp)) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Spacer(modifier = Modifier.height(10.dp))

                                    Text(
                                        text = "${strings.doubleEntrySplitsHeader} (${txn.splits.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            txn.splits.forEachIndexed { idx, split ->
                                                if (idx > 0) {
                                                    HorizontalDivider(
                                                        thickness = 0.5.dp,
                                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                                    )
                                                }
                                                val acc = accountMap[split.accountId]
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        modifier = Modifier.weight(1f),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(24.dp)
                                                                .clip(CircleShape)
                                                                .background(
                                                                    when (split.reconciledState) {
                                                                        "y" -> MaterialTheme.colorScheme.primary
                                                                        "c" -> MaterialTheme.colorScheme.tertiary
                                                                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                                                    }
                                                                )
                                                                .clickable { onToggleReconciliation(split) },
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = split.reconciledState.uppercase(),
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = when (split.reconciledState) {
                                                                    "y" -> MaterialTheme.colorScheme.onPrimary
                                                                    "c" -> MaterialTheme.colorScheme.onTertiary
                                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                                }
                                                            )
                                                        }

                                                        Spacer(modifier = Modifier.width(10.dp))

                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = acc?.let { "${it.name} (${split.currencyCode})" } ?: split.accountId,
                                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            if (split.memo.isNotBlank()) {
                                                                Text(
                                                                    text = split.memo,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }

                                                    Spacer(modifier = Modifier.width(10.dp))

                                                    Text(
                                                        text = "${if (split.type == SplitType.DEBIT) "→ " else "← "}${CurrencyUtils.formatCents(split.amountCents, split.currencyCode, strings.language.locale)}",
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (split.type == SplitType.DEBIT) IncomeGreen else ExpenseRed,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (txn.note.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "${strings.memoNoteLabel}: ${txn.note}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { txnToDelete = txn }) {
                                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.delete, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (displayedTransactions.size < transactions.size) {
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
                                transactions.size
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = { visibleCount += 100 },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("load_more_transactions_button")
                        ) {
                            Text("${strings.loadMoreTransactions} (+100)")
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_transaction_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = strings.newTransactionTitle)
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
        com.example.ui.components.AlvetakBottomSheet(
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
                    androidx.compose.material3.Button(
                        onClick = {
                            txnToDelete?.let { onDeleteTransaction(it.id) }
                            txnToDelete = null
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
                text = "'${txnToDelete?.title}' ${strings.deleteTransactionConfirm}",
                color = Color(0xFFE0E0E0),
                fontSize = 14.sp
            )
        }
    }
}
