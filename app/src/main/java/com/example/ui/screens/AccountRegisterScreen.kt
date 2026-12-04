package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
import com.example.model.BalanceSide
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.TransactionWithSplits
import com.example.ui.dialogs.AccountDialog
import com.example.ui.dialogs.TransactionDialog
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.IncomeGreen
import com.example.ui.util.CurrencyUtils

data class RegisterRowItem(
    val transaction: TransactionWithSplits,
    val split: Split,
    val otherAccountNames: List<String>,
    val runningBalanceCents: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountRegisterScreen(
    accountId: String,
    flatAccounts: List<Account>,
    allTransactions: List<TransactionWithSplits>,
    baseCurrency: String,
    ratesMap: Map<String, Double>,
    onBack: () -> Unit,
    onSaveTransactionSimple: (String, Long, String, String, String, Long, String, String) -> Unit,
    onSaveTransactionSplits: (TransactionWithSplits) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onToggleReconciliation: (Split) -> Unit,
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (String) -> Unit
) {
    BackHandler { onBack() }
    val strings = LocalAppStrings.current

    val account = flatAccounts.firstOrNull { it.id == accountId }
    val accountsMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }

    var showAddTxnDialog by remember { mutableStateOf(false) }
    var showEditAccountDialog by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }

    val ledgerItems = remember(allTransactions, accountId, account, ratesMap) {
        if (account == null) emptyList()
        else {
            val relevantTxns = allTransactions
                .filter { txn -> txn.splits.any { it.accountId == accountId } }
                .sortedBy { it.timestamp }

            var currentRunningBalance = 0L
            val isNormalDebit = account.type.normalBalance == BalanceSide.DEBIT

            val list = mutableListOf<RegisterRowItem>()
            for (txn in relevantTxns) {
                val split = txn.splits.firstOrNull { it.accountId == accountId } ?: continue
                val converted = CurrencyUtils.convertCents(split.amountCents, split.currencyCode, account.currency, ratesMap)
                val delta = if (isNormalDebit) {
                    if (split.type == SplitType.DEBIT) converted else -converted
                } else {
                    if (split.type == SplitType.CREDIT) converted else -converted
                }
                currentRunningBalance += delta

                val otherAccs = txn.splits.filter { it.accountId != accountId }
                    .map { accountsMap[it.accountId]?.name ?: "Split" }

                list.add(
                    RegisterRowItem(
                        transaction = txn,
                        split = split,
                        otherAccountNames = otherAccs,
                        runningBalanceCents = currentRunningBalance
                    )
                )
            }
            list.reversed()
        }
    }

    if (account == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Account not found")
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "${account.name} (${account.currency})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        Text(
                            text = "${strings.accountTypeName(account.type)} · ${strings.ledgerRegisterSubtitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showEditAccountDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = strings.editAccount)
                    }
                    IconButton(onClick = { showDeleteAccountConfirm = true }) {
                        Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddTxnDialog = true },
                containerColor = ForestGreenPrimary,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_register_txn_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = strings.newTransactionTitle)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.currentBalanceHeader} (${account.currency})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.sp
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CurrencyUtils.getAccountTypeColor(account.type).copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = strings.accountTypeName(account.type),
                                    color = CurrencyUtils.getAccountTypeColor(account.type),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = CurrencyUtils.formatCents(account.totalBalanceCents, account.currency, strings.language.locale),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (!account.currency.equals(baseCurrency, ignoreCase = true)) {
                            Text(
                                text = "${strings.baseEquivalentPrefix} ${CurrencyUtils.formatCents(account.totalBalanceBaseCents, baseCurrency, strings.language.locale)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ForestGreenPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (account.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = account.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                        text = strings.transactionsRegisterHeader,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${ledgerItems.size} ${strings.entriesCountSuffix}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (ledgerItems.isEmpty()) {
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
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(strings.noTransactionsInAccount, fontWeight = FontWeight.SemiBold)
                            Text(strings.tapPlusToRecord, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                items(ledgerItems, key = { it.transaction.id + "_" + it.split.id }) { row ->
                    RegisterRow(
                        item = row,
                        accountCurrency = account.currency,
                        onToggleReconcile = { onToggleReconciliation(row.split) }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }

    if (showAddTxnDialog) {
        TransactionDialog(
            flatAccounts = flatAccounts,
            baseCurrency = account.currency,
            ratesMap = ratesMap,
            initialAccountId = accountId,
            onDismiss = { showAddTxnDialog = false },
            onSaveSimple = { title, time, note, fromAcc, toAcc, amt, curr, num ->
                onSaveTransactionSimple(title, time, note, fromAcc, toAcc, amt, curr, num)
                showAddTxnDialog = false
            },
            onSaveSplits = { txn ->
                onSaveTransactionSplits(txn)
                showAddTxnDialog = false
            }
        )
    }

    if (showEditAccountDialog) {
        AccountDialog(
            flatAccounts = flatAccounts,
            accountToEdit = account,
            defaultCurrency = account.currency,
            onDismiss = { showEditAccountDialog = false },
            onSave = { acc ->
                onSaveAccount(acc)
                showEditAccountDialog = false
            }
        )
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            title = { Text(strings.deleteAccountTitle) },
            text = { Text("${account.name} ${strings.deleteAccountConfirm}") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAccount(account.id)
                        showDeleteAccountConfirm = false
                        onBack()
                    }
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountConfirm = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
fun RegisterRow(
    item: RegisterRowItem,
    accountCurrency: String,
    onToggleReconcile: () -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        when (item.split.reconciledState) {
                            "y" -> ForestGreenPrimary
                            "c" -> Color(0xFF0288D1)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
                    .clickable { onToggleReconcile() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.split.reconciledState.uppercase(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (item.split.reconciledState == "n") MaterialTheme.colorScheme.onSurfaceVariant else Color.White
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.transaction.title,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = if (item.otherAccountNames.isNotEmpty()) "⇄ " + item.otherAccountNames.joinToString(", ") else "Split",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = CurrencyUtils.formatDate(item.transaction.timestamp, strings.language.locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                val isDebit = item.split.type == SplitType.DEBIT
                val sign = if (isDebit) "+" else "-"
                Text(
                    text = "$sign${CurrencyUtils.formatCents(item.split.amountCents, item.split.currencyCode, strings.language.locale)}",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isDebit) IncomeGreen else ExpenseRed
                )
                Text(
                    text = CurrencyUtils.formatCents(item.runningBalanceCents, accountCurrency, strings.language.locale),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
