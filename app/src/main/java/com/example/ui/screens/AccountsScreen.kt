package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
import com.example.model.AccountType
import com.example.ui.dialogs.AccountDialog
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldenCoin
import com.example.ui.util.CurrencyUtils

@Composable
fun AccountsScreen(
    accountsTree: List<Account>,
    flatAccounts: List<Account>,
    netWorth: Long,
    totalAssets: Long,
    totalLiabilities: Long,
    baseCurrency: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onOpenAccountRegister: (String) -> Unit,
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var showNewAccountDialog by remember { mutableStateOf(false) }
    var accountToEdit by remember { mutableStateOf<Account?>(null) }
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }

    val filteredRoots = remember(accountsTree, searchQuery) {
        if (searchQuery.isBlank()) {
            accountsTree
        } else {
            fun matchesOrHasMatch(acc: Account): Boolean {
                val selfMatches = acc.name.contains(searchQuery, ignoreCase = true) ||
                    acc.description.contains(searchQuery, ignoreCase = true) ||
                    acc.currency.contains(searchQuery, ignoreCase = true)
                val childrenMatch = acc.subAccounts.any { matchesOrHasMatch(it) }
                return selfMatches || childrenMatch
            }
            accountsTree.filter { matchesOrHasMatch(it) }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    placeholder = { Text(strings.searchAccountsPlaceholder) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("accounts_search_field"),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    singleLine = true
                )
            }

            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("net_worth_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = ForestGreenPrimary)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.netWorthHeader} ($baseCurrency)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Icon(
                                imageVector = Icons.Default.MonetizationOn,
                                contentDescription = null,
                                tint = GoldenCoin,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = CurrencyUtils.formatCents(netWorth, baseCurrency, strings.language.locale),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(strings.totalAssets, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                                Text(
                                    CurrencyUtils.formatCents(totalAssets, baseCurrency, strings.language.locale),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(strings.totalLiabilities, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                                Text(
                                    CurrencyUtils.formatCents(totalLiabilities, baseCurrency, strings.language.locale),
                                    color = Color(0xFFFFCDD2),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = strings.chartOfAccountsHeader,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            items(filteredRoots, key = { it.id }) { rootAcc ->
                AccountTreeItem(
                    account = rootAcc,
                    depth = 0,
                    expandedMap = expandedMap,
                    baseCurrency = baseCurrency,
                    onOpenRegister = onOpenAccountRegister,
                    onEditAccount = { accountToEdit = it }
                )
            }

            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }

        FloatingActionButton(
            onClick = { showNewAccountDialog = true },
            containerColor = ForestGreenPrimary,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_account_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = strings.addAccount)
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
}

@Composable
fun AccountTreeItem(
    account: Account,
    depth: Int,
    expandedMap: MutableMap<String, Boolean>,
    baseCurrency: String,
    onOpenRegister: (String) -> Unit,
    onEditAccount: (Account) -> Unit
) {
    val strings = LocalAppStrings.current
    val isExpanded = expandedMap[account.id] ?: (depth < 2)
    val hasChildren = account.subAccounts.isNotEmpty()
    val typeColor = CurrencyUtils.getAccountTypeColor(account.type)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 12).dp)
            .testTag("account_item_${account.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (depth == 0) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (account.isPlaceholder && hasChildren) {
                            expandedMap[account.id] = !isExpanded
                        } else {
                            onOpenRegister(account.id)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(typeColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = getAccountIcon(account.type, account.isPlaceholder),
                        contentDescription = null,
                        tint = typeColor,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = account.name,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (account.isPlaceholder || depth == 0) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!account.isPlaceholder && !account.currency.equals(baseCurrency, ignoreCase = true)) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = GoldenCoin.copy(alpha = 0.25f)
                            ) {
                                Text(
                                    text = account.currency,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    if (account.description.isNotBlank()) {
                        Text(
                            text = account.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    val displayCents = if (account.isPlaceholder) account.totalBalanceBaseCents else account.totalBalanceCents
                    val displayCurrency = if (account.isPlaceholder) baseCurrency else account.currency

                    Text(
                        text = CurrencyUtils.formatCents(displayCents, displayCurrency, strings.language.locale),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = when (account.type) {
                            AccountType.ASSET -> if (displayCents >= 0) ForestGreenPrimary else MaterialTheme.colorScheme.error
                            AccountType.LIABILITY -> if (displayCents > 0) MaterialTheme.colorScheme.error else ForestGreenPrimary
                            AccountType.EXPENSE -> MaterialTheme.colorScheme.error
                            AccountType.INCOME -> ForestGreenPrimary
                            AccountType.EQUITY -> MaterialTheme.colorScheme.onSurface
                        }
                    )

                    if (!account.isPlaceholder && !account.currency.equals(baseCurrency, ignoreCase = true)) {
                        Text(
                            text = "≈ ${CurrencyUtils.formatCents(account.totalBalanceBaseCents, baseCurrency, strings.language.locale)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (hasChildren) {
                    IconButton(
                        onClick = { expandedMap[account.id] = !isExpanded },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded && hasChildren) {
                Column(
                    modifier = Modifier.padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    account.subAccounts.forEach { subAcc ->
                        AccountTreeItem(
                            account = subAcc,
                            depth = depth + 1,
                            expandedMap = expandedMap,
                            baseCurrency = baseCurrency,
                            onOpenRegister = onOpenRegister,
                            onEditAccount = onEditAccount
                        )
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
