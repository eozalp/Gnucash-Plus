package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.TransactionWithSplits
import com.example.ui.dialogs.AccountDropdownPicker
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.reports.AccountMoverItem
import com.example.ui.reports.AccountTimeSeriesReport
import com.example.ui.reports.CashFlowSummary
import com.example.ui.reports.CategoryBreakdownItem
import com.example.ui.reports.CurrencyAllocationReport
import com.example.ui.reports.CurrencyAllocationStackedBar
import com.example.ui.reports.InteractiveAreaLineChart
import com.example.ui.reports.InteractiveDonutChart
import com.example.ui.reports.InteractiveMonthlyFlowChart
import com.example.ui.reports.LineChartSeries
import com.example.ui.reports.MonthlyFlowPoint
import com.example.ui.reports.NetWorthSeries
import com.example.ui.reports.ReportAnalytics
import com.example.ui.reports.ReportsDashboardState
import com.example.ui.reports.TopTransactionItem
import com.example.ui.reports.parseColorSafe
import com.example.ui.theme.DeepVaultBright
import com.example.ui.theme.DeepVaultDark
import com.example.ui.theme.DeepVaultMid
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import com.example.ui.util.AccountSearchUtils
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.util.CurrencyUtils
import com.example.ui.viewmodel.ReportPeriod
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ReportTab {
    OVERVIEW,
    CATEGORIES,
    ACCOUNTS,
    CURRENCIES
}

@Composable
fun ReportsScreen(
    dashboardState: ReportsDashboardState,
    currentPeriod: ReportPeriod,
    onPeriodSelected: (ReportPeriod) -> Unit,
    onCategoryModeChange: (Int) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSelectInspectedAccount: (String) -> Unit,
    baseCurrency: String,
    onOpenAccountRegister: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val locale = strings.language.locale

    var selectedTab by remember { mutableStateOf(ReportTab.OVERVIEW) }

    val categoryMode = dashboardState.categoryMode
    val selectedCategoryId = dashboardState.selectedCategoryId
    val inspectableAccounts = dashboardState.inspectableAccounts
    val inspectedAccountId = dashboardState.inspectedAccountId
    val cashFlow = dashboardState.cashFlow
    val netWorthSeries = dashboardState.netWorthSeries
    val monthlyFlow = dashboardState.monthlyFlow
    val categoryItems = dashboardState.categoryItems
    val topTransactions = dashboardState.topTransactions
    val accountReport = dashboardState.accountReport
    val accountMovers = dashboardState.accountMovers
    val currencyReport = dashboardState.currencyReport

    val periods = remember(strings) {
        listOf(
            ReportPeriod.THIS_MONTH to strings.periodThisMonth,
            ReportPeriod.LAST_MONTH to strings.periodLastMonth,
            ReportPeriod.LAST_3_MONTHS to strings.periodLast3Months,
            ReportPeriod.LAST_6_MONTHS to strings.periodLast6Months,
            ReportPeriod.THIS_YEAR to strings.periodThisYear,
            ReportPeriod.LAST_12_MONTHS to strings.periodLast12Months,
            ReportPeriod.ALL_TIME to strings.periodAllTime
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Flexible Time-Range Strip
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                items(periods, key = { it.first.name }) { (period, label) ->
                    FilterChip(
                        selected = currentPeriod == period,
                        onClick = { onPeriodSelected(period) },
                        label = {
                            Text(
                                text = label,
                                fontWeight = if (currentPeriod == period) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ForestGreenPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("period_${period.name.lowercase()}")
                    )
                }
            }
        }

        // 4-Lens Pill Segmented Control
        item {
            ReportLensBar(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it },
                strings = strings,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        when (selectedTab) {
            ReportTab.OVERVIEW -> {
                item {
                    CashFlowHeroCard(
                        summary = cashFlow,
                        baseCurrency = baseCurrency,
                        locale = locale,
                        strings = strings,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                item {
                    NetWorthTrendCard(
                        series = netWorthSeries,
                        baseCurrency = baseCurrency,
                        locale = locale,
                        strings = strings,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                item {
                    MonthlyCashFlowCard(
                        bars = monthlyFlow,
                        baseCurrency = baseCurrency,
                        locale = locale,
                        strings = strings,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            ReportTab.CATEGORIES -> {
                item {
                    CategoryModeSwitch(
                        mode = categoryMode,
                        onModeChange = onCategoryModeChange,
                        strings = strings,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                item {
                    CategoryDonutCard(
                        items = categoryItems,
                        selectedCategoryId = selectedCategoryId,
                        onSelectCategory = onSelectCategory,
                        onOpenRegister = onOpenAccountRegister,
                        baseCurrency = baseCurrency,
                        locale = locale,
                        strings = strings,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                if (topTransactions.isNotEmpty()) {
                    item {
                        TopTransactionsCard(
                            transactions = topTransactions,
                            selectedCategoryName = categoryItems.firstOrNull { it.accountId == selectedCategoryId }?.accountName,
                            onClearFilter = { onSelectCategory(null) },
                            onOpenAccount = onOpenAccountRegister,
                            baseCurrency = baseCurrency,
                            locale = locale,
                            strings = strings,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }

            ReportTab.ACCOUNTS -> {
                item {
                    AccountInspectorCard(
                        inspectableAccounts = inspectableAccounts,
                        selectedAccountId = inspectedAccountId,
                        report = accountReport,
                        baseCurrency = baseCurrency,
                        locale = locale,
                        strings = strings,
                        onSelectAccount = onSelectInspectedAccount,
                        onOpenRegister = onOpenAccountRegister,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                if (accountMovers.isNotEmpty()) {
                    item {
                        AccountMoversCard(
                            movers = accountMovers.take(12),
                            selectedAccountId = inspectedAccountId,
                            baseCurrency = baseCurrency,
                            locale = locale,
                            strings = strings,
                            onInspectAccount = onSelectInspectedAccount,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }

            ReportTab.CURRENCIES -> {
                item {
                    BalanceSheetHealthCard(
                        report = currencyReport,
                        baseCurrency = baseCurrency,
                        locale = locale,
                        strings = strings,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                item {
                    CurrencyAllocationCard(
                        report = currencyReport,
                        baseCurrency = baseCurrency,
                        locale = locale,
                        strings = strings,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportLensBar(
    selectedTab: ReportTab,
    onSelectTab: (ReportTab) -> Unit,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val tabs = listOf(
        Triple(ReportTab.OVERVIEW, strings.reportTabOverview, Icons.Default.ShowChart),
        Triple(ReportTab.CATEGORIES, strings.reportTabCategories, Icons.Default.PieChart),
        Triple(ReportTab.ACCOUNTS, strings.reportTabAccounts, Icons.Default.AccountBalance),
        Triple(ReportTab.CURRENCIES, strings.reportTabCurrencies, Icons.Default.CurrencyExchange)
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEach { (tab, label, icon) ->
                val selected = selectedTab == tab
                val bg by animateColorAsState(
                    targetValue = if (selected) ForestGreenPrimary else Color.Transparent,
                    label = "ReportLensBg"
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "ReportLensFg"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bg)
                        .clickable { onSelectTab(tab) }
                        .testTag("report_tab_${tab.name.lowercase()}"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CashFlowHeroCard(
    summary: CashFlowSummary,
    baseCurrency: String,
    locale: Locale,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val totalFlow = (summary.incomeCents + summary.expenseCents).coerceAtLeast(1L)
    val incomeShare = (summary.incomeCents.toFloat() / totalFlow.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(DeepVaultDark, DeepVaultMid, DeepVaultBright)
                )
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.netCashFlowHeader} ($baseCurrency)",
                    style = MaterialTheme.typography.labelMedium,
                    color = GoldShimmer,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                summary.savingsRatePct?.let { rate ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (rate >= 0f) Color(0xFF22C55E).copy(alpha = 0.22f) else Color(0xFFEF4444).copy(alpha = 0.25f)
                    ) {
                        Text(
                            text = "${strings.savingsRateLabel}: ${String.format(Locale.US, "%+.0f%%", rate)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (rate >= 0f) Color(0xFFA7F3D0) else Color(0xFFFECACA),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                text = (if (summary.netCashFlowCents >= 0L) "+" else "") +
                    CurrencyUtils.formatCents(summary.netCashFlowCents, baseCurrency, locale),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )

            // Income vs Expense Proportion Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                if (summary.incomeCents > 0L || summary.expenseCents > 0L) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (incomeShare > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .weight(incomeShare)
                                    .fillMaxHeight()
                                    .background(Color(0xFF4ADE80))
                            )
                        }
                        if (1f - incomeShare > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .weight((1f - incomeShare).coerceAtLeast(0.01f))
                                    .fillMaxHeight()
                                    .background(Color(0xFFF87171))
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(strings.totalIncome, fontSize = 11.sp, color = Color.White.copy(alpha = 0.72f))
                    Text(
                        text = CurrencyUtils.formatCents(summary.incomeCents, baseCurrency, locale),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color(0xFFA7F3D0)
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(strings.totalExpenses, fontSize = 11.sp, color = Color.White.copy(alpha = 0.72f))
                    Text(
                        text = CurrencyUtils.formatCents(summary.expenseCents, baseCurrency, locale),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color(0xFFFECACA)
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${strings.dailyAvgSpendLabel}: ${CurrencyUtils.formatCents(summary.dailyAverageExpenseCents, baseCurrency, locale)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Text(
                    text = "${summary.transactionCount} ${strings.txnCountLabel}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = GoldShimmer
                )
            }
        }
    }
}

@Composable
private fun NetWorthTrendCard(
    series: NetWorthSeries,
    baseCurrency: String,
    locale: Locale,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    var showNet by remember { mutableStateOf(true) }
    var showAssets by remember { mutableStateOf(true) }
    var showLiabilities by remember { mutableStateOf(false) }

    val activeSeries = remember(series, showNet, showAssets, showLiabilities, strings) {
        buildList {
            if (showNet) {
                add(
                    LineChartSeries(
                        label = strings.netWorthLineLabel,
                        color = ForestGreenPrimary,
                        values = series.points.map { it.netWorthCents },
                        fillArea = true
                    )
                )
            }
            if (showAssets) {
                add(
                    LineChartSeries(
                        label = strings.assetsLineLabel,
                        color = GoldenCoin,
                        values = series.points.map { it.assetsCents },
                        fillArea = !showNet
                    )
                )
            }
            if (showLiabilities) {
                add(
                    LineChartSeries(
                        label = strings.liabilitiesLineLabel,
                        color = ExpenseRed,
                        values = series.points.map { it.liabilitiesCents },
                        fillArea = !showNet && !showAssets
                    )
                )
            }
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ShowChart, contentDescription = null, tint = ForestGreenPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.netWorthTrendTitle,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                }

                val isUp = series.changeCents >= 0L
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = (if (isUp) IncomeGreen else ExpenseRed).copy(alpha = 0.14f)
                ) {
                    val deltaText = (if (isUp) "+" else "") + CurrencyUtils.formatCents(series.changeCents, baseCurrency, locale)
                    Text(
                        text = deltaText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isUp) IncomeGreen else ExpenseRed,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Toggleable Series Chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = showNet,
                    onClick = { if (!showNet || showAssets || showLiabilities) showNet = !showNet },
                    label = { Text(strings.netWorthLineLabel, fontSize = 11.sp) }
                )
                FilterChip(
                    selected = showAssets,
                    onClick = { if (!showAssets || showNet || showLiabilities) showAssets = !showAssets },
                    label = { Text(strings.assetsLineLabel, fontSize = 11.sp) }
                )
                FilterChip(
                    selected = showLiabilities,
                    onClick = { if (!showLiabilities || showNet || showAssets) showLiabilities = !showLiabilities },
                    label = { Text(strings.liabilitiesLineLabel, fontSize = 11.sp) }
                )
            }

            InteractiveAreaLineChart(
                shortLabels = series.points.map { it.shortLabel },
                detailLabels = series.points.map { it.detailLabel },
                seriesList = activeSeries,
                formatValue = { CurrencyUtils.formatCents(it, baseCurrency, locale) },
                touchHint = strings.touchChartHint
            )
        }
    }
}

@Composable
private fun MonthlyCashFlowCard(
    bars: List<MonthlyFlowPoint>,
    baseCurrency: String,
    locale: Locale,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.BarChart, contentDescription = null, tint = ForestGreenPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.monthlyComparisonHeader,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp
                )
            }

            InteractiveMonthlyFlowChart(
                bars = bars,
                incomeLabel = strings.incomeLabel,
                expenseLabel = strings.expensesLabel,
                netLabel = strings.netTrendLabel,
                formatAmount = { CurrencyUtils.formatCents(it, baseCurrency, locale) }
            )
        }
    }
}

@Composable
private fun CategoryModeSwitch(
    mode: Int,
    onModeChange: (Int) -> Unit,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = mode == 0,
            onClick = { onModeChange(0) },
            label = { Text(strings.categoryModeExpenses, fontWeight = FontWeight.SemiBold) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.TrendingDown, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.weight(1f)
        )
        FilterChip(
            selected = mode == 1,
            onClick = { onModeChange(1) },
            label = { Text(strings.categoryModeIncome, fontWeight = FontWeight.SemiBold) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CategoryDonutCard(
    items: List<CategoryBreakdownItem>,
    selectedCategoryId: String?,
    onSelectCategory: (String?) -> Unit,
    onOpenRegister: (String) -> Unit,
    baseCurrency: String,
    locale: Locale,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = strings.expensesBreakdownHeader,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.8.sp
            )

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(strings.noDataInPeriod, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                var categoryQuery by remember { mutableStateOf("") }
                val visibleCategories = remember(items, categoryQuery) {
                    if (categoryQuery.isBlank()) items
                    else items.filter { AccountSearchUtils.matchesText(categoryQuery, it.accountName) }
                }

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    InteractiveDonutChart(
                        items = visibleCategories.ifEmpty { items },
                        selectedAccountId = selectedCategoryId,
                        totalLabel = strings.totalLabel,
                        formatAmount = { CurrencyUtils.formatCents(it, baseCurrency, locale) },
                        onSelectAccount = onSelectCategory
                    )
                }

                if (items.size > 3) {
                    OutlinedTextField(
                        value = categoryQuery,
                        onValueChange = { categoryQuery = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (categoryQuery.isNotEmpty()) {
                                IconButton(onClick = { categoryQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = strings.clearFiltersButton, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        placeholder = { Text(strings.filterCategoriesPlaceholder, fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reports_category_search")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (visibleCategories.isEmpty()) {
                        Text(
                            text = strings.noMatchingAccounts,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    visibleCategories.forEach { item ->
                        val isSelected = item.accountId == selectedCategoryId
                        val color = parseColorSafe(item.colorHex)
                        Surface(
                            onClick = {
                                onSelectCategory(if (isSelected) null else item.accountId)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) color.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = if (isSelected) BorderStroke(1.2.dp, color) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = item.accountName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${item.transactionCount} ${strings.txnCountLabel} · Ø ${CurrencyUtils.formatCents(item.avgTxnCents, baseCurrency, locale)}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = CurrencyUtils.formatCents(item.amountCents, baseCurrency, locale),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "${(item.percentage * 100f).roundToInt()}%",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = color
                                        )
                                    }
                                }

                                // Proportional mini bar
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(item.percentage.coerceIn(0.02f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(color)
                                    )
                                }

                                if (isSelected) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        FilledTonalButton(
                                            onClick = { onOpenRegister(item.accountId) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.openRegisterButton, fontSize = 12.sp)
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
}

@Composable
private fun TopTransactionsCard(
    transactions: List<TopTransactionItem>,
    selectedCategoryName: String?,
    onClearFilter: () -> Unit,
    onOpenAccount: (String) -> Unit,
    baseCurrency: String,
    locale: Locale,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val dateFmt = remember(locale) { SimpleDateFormat("dd MMM yyyy", locale) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedCategoryName != null) {
                        "${strings.topTransactionsHeader} · $selectedCategoryName"
                    } else {
                        strings.topTransactionsHeader
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selectedCategoryName != null) {
                    Text(
                        text = strings.close,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ForestGreenPrimary,
                        modifier = Modifier.clickable { onClearFilter() }
                    )
                }
            }

            transactions.forEachIndexed { idx, txn ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAccount(txn.categoryAccountId) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = txn.title,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${txn.categoryName} · ${dateFmt.format(Date(txn.timestampMs))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = CurrencyUtils.formatCents(txn.amountBaseCents, baseCurrency, locale),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (txn.isIncome) IncomeGreen else ExpenseRed
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountInspectorCard(
    inspectableAccounts: List<Account>,
    selectedAccountId: String,
    report: AccountTimeSeriesReport?,
    baseCurrency: String,
    locale: Locale,
    strings: AppStrings,
    onSelectAccount: (String) -> Unit,
    onOpenRegister: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFmt = remember(locale) { SimpleDateFormat("dd MMM", locale) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.accountInspectorTitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp
                )
                if (report != null) {
                    FilledTonalButton(
                        onClick = { onOpenRegister(report.account.id) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("report_open_account_register")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.openRegisterButton, fontSize = 11.sp)
                    }
                }
            }

            if (inspectableAccounts.isNotEmpty()) {
                AccountDropdownPicker(
                    label = strings.selectAccountPrompt,
                    selectedAccountId = selectedAccountId,
                    accounts = inspectableAccounts,
                    onAccountSelected = onSelectAccount
                )
            }

            if (report == null) {
                Text(strings.noDataInPeriod, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val curr = report.account.currency
                val accentColor = parseColorSafe(report.account.colorHex)

                // Balance evolution chart in native currency
                InteractiveAreaLineChart(
                    shortLabels = report.points.map { it.shortLabel },
                    detailLabels = report.points.map { it.detailLabel },
                    seriesList = listOf(
                        LineChartSeries(
                            label = "${report.account.name} ($curr)",
                            color = accentColor,
                            values = report.points.map { it.balanceNativeCents },
                            fillArea = true
                        )
                    ),
                    formatValue = { CurrencyUtils.formatCents(it, curr, locale) },
                    touchHint = strings.touchChartHint
                )

                // KPI Grid: Start / End / Change
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiStatTile(
                        label = strings.periodStartLabel,
                        value = CurrencyUtils.formatCents(report.startBalanceNativeCents, curr, locale),
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatTile(
                        label = strings.periodEndLabel,
                        value = CurrencyUtils.formatCents(report.endBalanceNativeCents, curr, locale),
                        modifier = Modifier.weight(1f)
                    )
                    val isPos = report.deltaNativeCents >= 0L
                    KpiStatTile(
                        label = strings.periodChangeLabel,
                        value = (if (isPos) "+" else "") + CurrencyUtils.formatCents(report.deltaNativeCents, curr, locale),
                        subValue = report.deltaPct?.let { String.format(Locale.US, "%+.1f%%", it) },
                        valueColor = if (isPos) IncomeGreen else ExpenseRed,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Inflow / Outflow / Min-Max row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiStatTile(
                        label = strings.inflowLabel,
                        value = CurrencyUtils.formatCents(report.inflowNativeCents, curr, locale),
                        valueColor = IncomeGreen,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatTile(
                        label = strings.outflowLabel,
                        value = CurrencyUtils.formatCents(report.outflowNativeCents, curr, locale),
                        valueColor = ExpenseRed,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.minMaxLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${CurrencyUtils.formatCents(report.minNativeCents, curr, locale)}  →  ${CurrencyUtils.formatCents(report.maxNativeCents, curr, locale)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Recent activity inside period
                if (report.recentActivities.isEmpty()) {
                    Text(
                        text = strings.noAccountActivityInPeriod,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        report.recentActivities.take(6).forEach { act ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(act.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${dateFmt.format(Date(act.timestampMs))}${if (act.counterpartyName.isNotBlank()) " · ${act.counterpartyName}" else ""}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    val pos = act.deltaNativeCents >= 0L
                                    Text(
                                        text = (if (pos) "+" else "") + CurrencyUtils.formatCents(act.deltaNativeCents, curr, locale),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (pos) IncomeGreen else ExpenseRed
                                    )
                                    Text(
                                        text = CurrencyUtils.formatCents(act.runningBalanceNativeCents, curr, locale),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountMoversCard(
    movers: List<AccountMoverItem>,
    selectedAccountId: String,
    baseCurrency: String,
    locale: Locale,
    strings: AppStrings,
    onInspectAccount: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            var moverQuery by remember { mutableStateOf("") }
            val filteredMovers = remember(movers, moverQuery) {
                if (moverQuery.isBlank()) movers
                else movers.filter {
                    AccountSearchUtils.matchesText(
                        moverQuery,
                        it.accountName,
                        it.currency,
                        strings.accountTypeName(it.accountType)
                    )
                }
            }

            Text(
                text = strings.topAccountMoversHeader,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.8.sp
            )

            if (movers.size > 3) {
                OutlinedTextField(
                    value = moverQuery,
                    onValueChange = { moverQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (moverQuery.isNotEmpty()) {
                            IconButton(onClick = { moverQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = strings.clearFiltersButton, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    placeholder = { Text(strings.searchAccountsPlaceholder, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reports_movers_search")
                )
            }

            if (filteredMovers.isEmpty()) {
                Text(
                    text = strings.noMatchingAccounts,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            filteredMovers.forEach { mover ->
                val isSelected = mover.accountId == selectedAccountId
                val isPos = mover.deltaNativeCents >= 0L
                Surface(
                    onClick = { onInspectAccount(mover.accountId) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) ForestGreenPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = if (isSelected) BorderStroke(1.dp, ForestGreenPrimary) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mover.accountName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${strings.accountTypeName(mover.accountType)} · ${mover.currency} · ${mover.transactionCount} ${strings.txnCountLabel}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = (if (isPos) "+" else "") + CurrencyUtils.formatCents(mover.deltaNativeCents, mover.currency, locale),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (isPos) IncomeGreen else ExpenseRed
                            )
                            if (mover.currency != baseCurrency) {
                                Text(
                                    text = "≈ ${CurrencyUtils.formatCents(mover.deltaBaseCents, baseCurrency, locale)}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    text = CurrencyUtils.formatCents(mover.endBalanceNativeCents, mover.currency, locale),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceSheetHealthCard(
    report: CurrencyAllocationReport,
    baseCurrency: String,
    locale: Locale,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = ForestGreenPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.balanceSheetSnapshotHeader,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KpiStatTile(
                    label = strings.totalAssets,
                    value = CurrencyUtils.formatCents(report.totalAssetsBaseCents, baseCurrency, locale),
                    valueColor = IncomeGreen,
                    modifier = Modifier.weight(1f)
                )
                KpiStatTile(
                    label = strings.totalLiabilities,
                    value = CurrencyUtils.formatCents(report.totalLiabilitiesBaseCents, baseCurrency, locale),
                    valueColor = ExpenseRed,
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ForestGreenPrimary.copy(alpha = 0.1f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.netWorthFormula, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(
                        text = CurrencyUtils.formatCents(report.netWorthBaseCents, baseCurrency, locale),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = ForestGreenPrimary
                    )
                }
            }

            report.debtToAssetRatioPct?.let { ratio ->
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.debtToAssetRatioLabel, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = String.format(Locale.US, "%.1f%%", ratio),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (ratio <= 35f) IncomeGreen else if (ratio <= 65f) GoldenCoin else ExpenseRed
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((ratio / 100f).coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (ratio <= 35f) IncomeGreen else if (ratio <= 65f) GoldenCoin else ExpenseRed)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrencyAllocationCard(
    report: CurrencyAllocationReport,
    baseCurrency: String,
    locale: Locale,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = strings.currencyAllocationTitle,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.8.sp
            )

            if (report.slices.isEmpty()) {
                Text(strings.noDataInPeriod, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                CurrencyAllocationStackedBar(slices = report.slices)

                report.slices.forEach { slice ->
                    val color = parseColorSafe(slice.colorHex)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = slice.currencyCode,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = color.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "${(slice.shareOfAssetsPct * 100f).roundToInt()}%",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = color,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = CurrencyUtils.formatCents(slice.netNativeCents, slice.currencyCode, locale),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    if (slice.currencyCode != baseCurrency) {
                                        Text(
                                            text = "≈ ${CurrencyUtils.formatCents(slice.netBaseCents, baseCurrency, locale)}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${strings.assetsLineLabel}: ${CurrencyUtils.formatCents(slice.assetsNativeCents, slice.currencyCode, locale)}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = IncomeGreen
                                )
                                Text(
                                    text = "${strings.liabilitiesLineLabel}: ${CurrencyUtils.formatCents(slice.liabilitiesNativeCents, slice.currencyCode, locale)}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = ExpenseRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subValue: String? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subValue != null) {
                Text(
                    text = subValue,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = valueColor.copy(alpha = 0.85f)
                )
            }
        }
    }
}
