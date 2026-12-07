package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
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
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalHideBalances
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.maskIfPrivate
import com.example.ui.util.CurrencyUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class LedgerDayGroup(
    val dayKey: String,
    val label: String,
    val totalViewCents: Long,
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

    val filteredByReconcile = remember(transactions, reconcileFilter) {
        if (reconcileFilter == null) transactions
        else transactions.filter { txn ->
            txn.splits.any { it.reconciledState.equals(reconcileFilter, ignoreCase = true) }
        }
    }

    val displayedTransactions = remember(filteredByReconcile, visibleCount) {
        if (filteredByReconcile.size <= visibleCount) filteredByReconcile else filteredByReconcile.take(visibleCount)
    }

    val groupedDays = remember(displayedTransactions, baseCurrency, ratesMap, strings.language) {
        groupLedgerTransactionsByDay(
            transactions = displayedTransactions,
            baseCurrency = baseCurrency,
            ratesMap = ratesMap,
            language = strings.language
        )
    }

    val usableAccounts = remember(flatAccounts) { flatAccounts.filter { !it.isPlaceholder } }
    val accountMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "ledger_search") {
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
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    singleLine = true
                )
            }

            item(key = "ledger_filters") {
                val activeFilterAcc = filterAccountId?.let { accountMap[it] }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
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

                    val recFilters = listOf(
                        null to (if (isTr) "Tümü" else "All"),
                        "n" to "n",
                        "c" to "c",
                        "y" to "y"
                    )
                    recFilters.forEach { (code, label) ->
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

            item(key = "ledger_header") {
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
                        text = "${filteredByReconcile.size} ${strings.recordsCountSuffix}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (filteredByReconcile.isEmpty()) {
                item(key = "ledger_empty") {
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
                groupedDays.forEach { dayGroup ->
                    item(key = "ledger_day_${dayGroup.dayKey}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${dayGroup.label} (${dayGroup.transactions.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = CurrencyUtils.formatCents(dayGroup.totalViewCents, baseCurrency, strings.language.locale)
                                    .maskIfPrivate(hideBalances),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    items(dayGroup.transactions, key = { it.id }) { txn ->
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

                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                when (value) {
                                    SwipeToDismissBoxValue.StartToEnd -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        txn.splits.firstOrNull()?.let { onToggleReconciliation(it) }
                                        false
                                    }
                                    SwipeToDismissBoxValue.EndToStart -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onDeleteTransaction(txn.id)
                                        true
                                    }
                                    SwipeToDismissBoxValue.Settled -> false
                                }
                            }
                        )

                        SwipeToDismissBox(
                            state = dismissState,
                            modifier = Modifier.animateItem(placementSpec = AlvetakMotion.itemPlacementSpring()),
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
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(bgColor)
                                        .padding(horizontal = 20.dp),
                                    contentAlignment = align
                                ) {
                                    if (dir == SwipeToDismissBoxValue.StartToEnd) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                            Text(if (isTr) "Mutabakat" else "Reconcile", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                    } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(if (isTr) "Sil" else "Delete", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Icon(Icons.Default.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        ) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("transaction_card_${txn.id}"),
                                shape = RoundedCornerShape(16.dp),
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
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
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
                                                text = CurrencyUtils.formatCents(viewCents, baseCurrency, strings.language.locale)
                                                    .maskIfPrivate(hideBalances),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            if (!txn.primaryCurrencyCode.equals(baseCurrency, ignoreCase = true) && txn.totalAmountCents != 0L) {
                                                Text(
                                                    text = CurrencyUtils.formatCents(txn.totalAmountCents, txn.primaryCurrencyCode, strings.language.locale)
                                                        .maskIfPrivate(hideBalances),
                                                    fontFamily = JetBrainsMonoFontFamily,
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
                                                                text = "${if (split.type == SplitType.DEBIT) "→ " else "← "}${CurrencyUtils.formatCents(split.amountCents, split.currencyCode, strings.language.locale).maskIfPrivate(hideBalances)}",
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("load_more_transactions_button")
                        ) {
                            Text("${strings.loadMoreTransactions} (+100)")
                        }
                    }
                }
            }

            item(key = "ledger_bottom_spacer") {
                Spacer(modifier = Modifier.height(84.dp))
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

private fun groupLedgerTransactionsByDay(
    transactions: List<TransactionWithSplits>,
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
        val totalCents = list.sumOf { txn ->
            CurrencyUtils.convertCents(txn.totalAmountCents, txn.primaryCurrencyCode, baseCurrency, ratesMap)
        }
        LedgerDayGroup(
            dayKey = key,
            label = label,
            totalViewCents = totalCents,
            transactions = list
        )
    }
}
