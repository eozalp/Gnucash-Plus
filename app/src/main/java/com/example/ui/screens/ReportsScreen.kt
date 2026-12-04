package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Surface
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.DeepVaultBright
import com.example.ui.theme.DeepVaultDark
import com.example.ui.theme.DeepVaultMid
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.util.CurrencyUtils
import com.example.ui.viewmodel.CategoryExpense
import com.example.ui.viewmodel.MonthlyBar
import com.example.ui.viewmodel.ReportPeriod

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    currentPeriod: ReportPeriod,
    onPeriodSelected: (ReportPeriod) -> Unit,
    periodIncome: Long,
    periodExpenses: Long,
    categoryExpenses: List<CategoryExpense>,
    monthlyBars: List<MonthlyBar>,
    totalAssets: Long,
    totalLiabilities: Long,
    netWorth: Long,
    baseCurrency: String,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val netCashFlow = periodIncome - periodExpenses

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${strings.allConvertedToPrefix} $baseCurrency",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportPeriod.entries.forEach { period ->
                    val label = when (period) {
                        ReportPeriod.THIS_MONTH -> strings.periodThisMonth
                        ReportPeriod.LAST_MONTH -> strings.periodLastMonth
                        ReportPeriod.THIS_YEAR -> strings.periodThisYear
                        ReportPeriod.ALL_TIME -> strings.periodAllTime
                    }
                    FilterChip(
                        selected = currentPeriod == period,
                        onClick = { onPeriodSelected(period) },
                        label = { Text(label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ForestGreenPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("period_${period.name}")
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = DeepVaultDark),
                border = BorderStroke(1.2.dp, GoldShimmer.copy(alpha = 0.4f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cash_flow_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(listOf(DeepVaultDark, DeepVaultMid, DeepVaultBright))
                        )
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.netCashFlowHeader} ($baseCurrency)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldShimmer,
                            letterSpacing = 0.9.sp
                        )
                        Icon(Icons.Default.ShowChart, contentDescription = null, tint = GoldShimmer)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = CurrencyUtils.formatCents(netCashFlow, baseCurrency, strings.language.locale),
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                        color = if (netCashFlow >= 0) Color.White else Color(0xFFFFB4B2)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.11f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(strings.totalIncome, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    CurrencyUtils.formatCents(periodIncome, baseCurrency, strings.language.locale),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF7AF2C4),
                                    fontSize = 16.sp
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.11f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(strings.totalExpenses, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    CurrencyUtils.formatCents(periodExpenses, baseCurrency, strings.language.locale),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFB4B2),
                                    fontSize = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_breakdown_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.expensesBreakdownHeader,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )
                        Icon(Icons.Default.PieChart, contentDescription = null, tint = ForestGreenPrimary)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (categoryExpenses.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(strings.noExpensesInPeriod, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            DonutChart(
                                categoryExpenses = categoryExpenses,
                                modifier = Modifier.size(190.dp)
                            )

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(strings.totalLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    CurrencyUtils.formatCents(periodExpenses, baseCurrency, strings.language.locale),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            categoryExpenses.forEach { cat ->
                                val color = runCatching { Color(android.graphics.Color.parseColor(cat.colorHex)) }.getOrDefault(ForestGreenPrimary)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = cat.accountName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${(cat.percentage * 100).toInt()}% · ",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = CurrencyUtils.formatCents(cat.amountCents, baseCurrency, strings.language.locale),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("monthly_comparison_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = strings.monthlyComparisonHeader,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    MonthlyComparisonBarChart(
                        monthlyBars = monthlyBars,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(IncomeGreen))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.incomeLabel, style = MaterialTheme.typography.bodySmall)

                        Spacer(modifier = Modifier.width(16.dp))

                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(ExpenseRed))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.expensesLabel, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "${strings.balanceSheetSnapshotHeader} ($baseCurrency)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.totalAssets)
                        Text(CurrencyUtils.formatCents(totalAssets, baseCurrency, strings.language.locale), fontWeight = FontWeight.Bold, color = ForestGreenPrimary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.totalLiabilities)
                        Text(CurrencyUtils.formatCents(totalLiabilities, baseCurrency, strings.language.locale), fontWeight = FontWeight.Bold, color = ExpenseRed)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.netWorthFormula, fontWeight = FontWeight.Bold)
                        Text(CurrencyUtils.formatCents(netWorth, baseCurrency, strings.language.locale), fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

@Composable
fun DonutChart(
    categoryExpenses: List<CategoryExpense>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        var startAngle = -90f
        val strokeWidth = 28.dp.toPx()
        val diameter = size.minDimension - strokeWidth
        val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
        val arcSize = Size(diameter, diameter)

        categoryExpenses.forEach { cat ->
            val sweep = (cat.percentage * 360f).coerceAtLeast(2f)
            val color = runCatching { Color(android.graphics.Color.parseColor(cat.colorHex)) }.getOrDefault(ForestGreenPrimary)

            drawArc(
                color = color,
                startAngle = startAngle,
                sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            startAngle += sweep
        }
    }
}

@Composable
fun MonthlyComparisonBarChart(
    monthlyBars: List<MonthlyBar>,
    modifier: Modifier = Modifier
) {
    val maxVal = monthlyBars.maxOfOrNull { maxOf(it.incomeCents, it.expenseCents) }?.takeIf { it > 0 } ?: 100000L

    Canvas(modifier = modifier) {
        if (monthlyBars.isEmpty()) return@Canvas
        val barGroupWidth = size.width / monthlyBars.size
        val barWidth = 14.dp.toPx()
        val chartHeight = size.height - 30.dp.toPx()

        monthlyBars.forEachIndexed { index, bar ->
            val groupCenterX = (index * barGroupWidth) + (barGroupWidth / 2)

            val incomeHeight = (bar.incomeCents.toFloat() / maxVal) * chartHeight
            val expenseHeight = (bar.expenseCents.toFloat() / maxVal) * chartHeight

            drawRoundRect(
                color = IncomeGreen,
                topLeft = Offset(groupCenterX - barWidth - 2.dp.toPx(), chartHeight - incomeHeight),
                size = Size(barWidth, incomeHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
            )

            drawRoundRect(
                color = ExpenseRed,
                topLeft = Offset(groupCenterX + 2.dp.toPx(), chartHeight - expenseHeight),
                size = Size(barWidth, expenseHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        monthlyBars.forEach { bar ->
            Text(
                text = bar.monthName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
