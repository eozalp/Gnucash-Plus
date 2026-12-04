package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.Account
import com.example.model.AccountType
import com.example.ui.dialogs.AccountDialog
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.DeepVaultBright
import com.example.ui.theme.DeepVaultDark
import com.example.ui.theme.DeepVaultMid
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.util.AccountSearchUtils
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
    var selectedTypeFilter by remember { mutableStateOf<AccountType?>(null) }
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }
    val isLargeTree = flatAccounts.size > 35
    val defaultExpandDepth = if (isLargeTree) 0 else 2
    val parentNameMap = remember(flatAccounts) { AccountSearchUtils.buildParentNameMap(flatAccounts) }

    val visibleRows = remember(
        accountsTree,
        searchQuery,
        selectedTypeFilter,
        expandedMap.toMap(),
        defaultExpandDepth,
        parentNameMap
    ) {
        val out = mutableListOf<VisibleAccountRow>()
        val isFiltering = searchQuery.isNotBlank() || selectedTypeFilter != null

        fun filterTree(acc: Account): Account? {
            if (!isFiltering) return acc
            val typeOk = selectedTypeFilter == null || acc.type == selectedTypeFilter
            val queryOk = searchQuery.isBlank() || AccountSearchUtils.matchesAccount(
                account = acc,
                rawQuery = searchQuery,
                parentName = parentNameMap[acc.id].orEmpty(),
                typeLabel = strings.accountTypeName(acc.type)
            )
            val selfMatches = typeOk && queryOk
            val matchingChildren = acc.subAccounts.mapNotNull { filterTree(it) }
            return if (selfMatches || matchingChildren.isNotEmpty()) {
                val childrenToKeep = if (selfMatches && selectedTypeFilter == null && searchQuery.isNotBlank()) {
                    acc.subAccounts
                } else {
                    matchingChildren
                }
                acc.copy(subAccounts = childrenToKeep)
            } else {
                null
            }
        }

        fun flatten(acc: Account, depth: Int) {
            val hasChildren = acc.subAccounts.isNotEmpty()
            val isExpanded = if (isFiltering) true else (expandedMap[acc.id] ?: (depth < defaultExpandDepth))
            out.add(
                VisibleAccountRow(
                    account = acc,
                    depth = depth,
                    hasChildren = hasChildren,
                    childCount = acc.subAccounts.size,
                    isExpanded = isExpanded
                )
            )
            if (hasChildren && isExpanded) {
                acc.subAccounts.forEach { child -> flatten(child, depth + 1) }
            }
        }

        accountsTree.mapNotNull { filterTree(it) }.forEach { root -> flatten(root, 0) }
        out
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Luxury Vault Net Worth Hero Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("net_worth_card"),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = DeepVaultDark),
                    border = BorderStroke(1.2.dp, GoldShimmer.copy(alpha = 0.45f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_vault_hero_bg_1796403067071),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    scaleX = 1.26f
                                    scaleY = 1.26f
                                    alpha = 0.56f
                                }
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            DeepVaultDark.copy(alpha = 0.84f),
                                            DeepVaultMid.copy(alpha = 0.55f),
                                            DeepVaultBright.copy(alpha = 0.35f)
                                        )
                                    )
                                )
                        )

                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color.White.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "${strings.netWorthHeader} · $baseCurrency",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = GoldShimmer,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(GoldShimmer.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MonetizationOn,
                                        contentDescription = null,
                                        tint = GoldShimmer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = CurrencyUtils.formatCents(netWorth, baseCurrency, strings.language.locale),
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.8).sp,
                                color = Color.White
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White.copy(alpha = 0.11f),
                                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF6EF0BD))
                                            )
                                            Text(
                                                strings.totalAssets,
                                                color = Color.White.copy(alpha = 0.78f),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            CurrencyUtils.formatCents(totalAssets, baseCurrency, strings.language.locale),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontSize = 15.sp,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White.copy(alpha = 0.11f),
                                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFFF9E9E))
                                            )
                                            Text(
                                                strings.totalLiabilities,
                                                color = Color.White.copy(alpha = 0.78f),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            CurrencyUtils.formatCents(totalLiabilities, baseCurrency, strings.language.locale),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontSize = 15.sp,
                                            color = Color(0xFFFFD6D6),
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Soft Pill Instant Search Bar + Type Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.testTag("accounts_search_clear")
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = strings.clearFiltersButton)
                                }
                            }
                        },
                        placeholder = { Text(strings.searchAccountsPlaceholder) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accounts_search_field"),
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        singleLine = true
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedTypeFilter == null,
                                onClick = { selectedTypeFilter = null },
                                label = { Text(strings.filterAllTypes, fontSize = 12.sp) }
                            )
                        }
                        items(AccountType.entries) { accType ->
                            FilterChip(
                                selected = selectedTypeFilter == accType,
                                onClick = {
                                    selectedTypeFilter = if (selectedTypeFilter == accType) null else accType
                                },
                                label = { Text(strings.accountTypeName(accType), fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(14.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = strings.chartOfAccountsHeader,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                    Text(
                        text = "${visibleRows.size} / ${flatAccounts.size}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (visibleRows.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(strings.noMatchingAccounts, fontWeight = FontWeight.SemiBold)
                            if (searchQuery.isNotBlank() || selectedTypeFilter != null) {
                                TextButton(
                                    onClick = {
                                        onSearchQueryChange("")
                                        selectedTypeFilter = null
                                    }
                                ) {
                                    Text(strings.clearFiltersButton)
                                }
                            }
                        }
                    }
                }
            } else {
                items(visibleRows, key = { it.account.id }) { row ->
                    AccountRowItem(
                        row = row,
                        baseCurrency = baseCurrency,
                        onToggleExpand = { expandedMap[row.account.id] = !row.isExpanded },
                        onOpenRegister = onOpenAccountRegister,
                        onEditAccount = { accountToEdit = it }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { showNewAccountDialog = true },
            containerColor = ForestGreenPrimary,
            contentColor = Color.White,
            shape = RoundedCornerShape(18.dp),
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

private data class VisibleAccountRow(
    val account: Account,
    val depth: Int,
    val hasChildren: Boolean,
    val childCount: Int,
    val isExpanded: Boolean
)

@Composable
private fun AccountRowItem(
    row: VisibleAccountRow,
    baseCurrency: String,
    onToggleExpand: () -> Unit,
    onOpenRegister: (String) -> Unit,
    onEditAccount: (Account) -> Unit
) {
    val strings = LocalAppStrings.current
    val account = row.account
    val depth = row.depth
    val hasChildren = row.hasChildren
    val isExpanded = row.isExpanded
    val typeColor = CurrencyUtils.getAccountTypeColor(account.type)
    val indentDp = (depth.coerceAtMost(5) * 14).dp

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp)
            .testTag("account_item_${account.id}"),
        shape = RoundedCornerShape(if (depth == 0) 20.dp else 15.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (depth == 0) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(
            width = if (depth == 0) 1.dp else 0.6.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (depth == 0) 1f else 0.7f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (account.isPlaceholder && hasChildren) {
                        onToggleExpand()
                    } else {
                        onOpenRegister(account.id)
                    }
                }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(typeColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = getAccountIcon(account.type, account.isPlaceholder),
                    contentDescription = null,
                    tint = typeColor,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (account.isPlaceholder || depth == 0) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (hasChildren) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = "${row.childCount}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (!account.isPlaceholder && !account.currency.equals(baseCurrency, ignoreCase = true)) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = GoldenCoin.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = account.currency,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (account.description.isNotBlank()) {
                    Text(
                        text = account.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                val displayCents = if (account.isPlaceholder) account.totalBalanceBaseCents else account.totalBalanceCents
                val displayCurrency = if (account.isPlaceholder) baseCurrency else account.currency

                Text(
                    text = CurrencyUtils.formatCents(displayCents, displayCurrency, strings.language.locale),
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (account.type) {
                        AccountType.ASSET -> if (displayCents >= 0) IncomeGreen else ExpenseRed
                        AccountType.LIABILITY -> if (displayCents > 0) ExpenseRed else IncomeGreen
                        AccountType.EXPENSE -> ExpenseRed
                        AccountType.INCOME -> IncomeGreen
                        AccountType.EQUITY -> MaterialTheme.colorScheme.onSurface
                    }
                )

                if (!account.isPlaceholder && !account.currency.equals(baseCurrency, ignoreCase = true)) {
                    Text(
                        text = "≈ ${CurrencyUtils.formatCents(account.totalBalanceBaseCents, baseCurrency, strings.language.locale)}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (hasChildren) {
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
