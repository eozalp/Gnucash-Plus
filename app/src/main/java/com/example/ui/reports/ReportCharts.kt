package com.example.ui.reports

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class LineChartSeries(
    val label: String,
    val color: Color,
    val values: List<Long>,
    val fillArea: Boolean = false
)

/**
 * Interactive multi-series Canvas line & area chart with tap + drag crosshair scrubbing.
 * Displays exact date and series values in a sleek callout strip above the canvas.
 */
@Composable
fun InteractiveAreaLineChart(
    shortLabels: List<String>,
    detailLabels: List<String>,
    seriesList: List<LineChartSeries>,
    formatValue: (Long) -> String,
    touchHint: String,
    modifier: Modifier = Modifier
) {
    val pointCount = shortLabels.size
    if (pointCount < 2 || seriesList.isEmpty()) return

    var selectedIndex by remember(shortLabels, seriesList) { mutableIntStateOf(pointCount - 1) }
    val safeIdx = selectedIndex.coerceIn(0, pointCount - 1)

    val allValues = remember(seriesList) { seriesList.flatMap { it.values } }
    val rawMin = allValues.minOrNull() ?: 0L
    val rawMax = allValues.maxOrNull() ?: 100L
    val span = max(rawMax - rawMin, 100L)
    val paddedMin = rawMin - (span * 0.12).toLong()
    val paddedMax = rawMax + (span * 0.14).toLong()
    val rangeSpan = max(paddedMax - paddedMin, 1L).toFloat()

    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val zeroColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val surfaceBg = MaterialTheme.colorScheme.surface

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Live interactive scrub callout strip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = detailLabels.getOrElse(safeIdx) { shortLabels[safeIdx] },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = touchHint,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    seriesList.forEach { s ->
                        val v = s.values.getOrElse(safeIdx) { 0L }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(s.color)
                            )
                            Column {
                                Text(
                                    text = s.label,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatValue(v),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Scrubbable Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(pointCount) {
                        detectTapGestures { offset ->
                            val padX = 12.dp.toPx()
                            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                            val frac = ((offset.x - padX) / usableW).coerceIn(0f, 1f)
                            selectedIndex = (frac * (pointCount - 1)).roundToInt().coerceIn(0, pointCount - 1)
                        }
                    }
                    .pointerInput(pointCount) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val padX = 12.dp.toPx()
                            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                            val frac = ((change.position.x - padX) / usableW).coerceIn(0f, 1f)
                            selectedIndex = (frac * (pointCount - 1)).roundToInt().coerceIn(0, pointCount - 1)
                        }
                    }
                    .drawWithCache {
                        val padLeft = 10.dp.toPx()
                        val padRight = 10.dp.toPx()
                        val padTop = 12.dp.toPx()
                        val padBottom = 12.dp.toPx()
                        val chartW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                        val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                        val gridStrokeW = 1.dp.toPx()
                        val zeroStrokeW = 1.4.dp.toPx()
                        val crosshairStrokeW = 1.5.dp.toPx()
                        val haloRadius = 10.dp.toPx()
                        val outerDotRadius = 5.5.dp.toPx()
                        val innerDotRadius = 4.dp.toPx()

                        fun xFor(i: Int): Float = padLeft + (i.toFloat() / (pointCount - 1).toFloat()) * chartW
                        fun yFor(value: Long): Float {
                            val norm = (value - paddedMin).toFloat() / rangeSpan
                            return padTop + chartH * (1f - norm.coerceIn(0f, 1f))
                        }

                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        val crosshairDashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                        data class CachedSeriesDraw(
                            val series: LineChartSeries,
                            val strokePath: Path,
                            val strokeStyle: Stroke,
                            val areaPath: Path?,
                            val areaBrush: Brush?
                        )

                        val cachedSeries = seriesList.mapNotNull { series ->
                            if (series.values.size < 2) return@mapNotNull null
                            val coords = series.values.mapIndexed { idx, v -> Offset(xFor(idx), yFor(v)) }
                            val strokePath = Path().apply {
                                moveTo(coords.first().x, coords.first().y)
                                for (i in 1 until coords.size) {
                                    val prev = coords[i - 1]
                                    val curr = coords[i]
                                    val midX = (prev.x + curr.x) * 0.5f
                                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                                }
                            }
                            val areaPath = if (series.fillArea) {
                                Path().apply {
                                    addPath(strokePath)
                                    lineTo(coords.last().x, padTop + chartH)
                                    lineTo(coords.first().x, padTop + chartH)
                                    close()
                                }
                            } else {
                                null
                            }
                            val areaBrush = if (series.fillArea) {
                                Brush.verticalGradient(
                                    colors = listOf(
                                        series.color.copy(alpha = 0.28f),
                                        series.color.copy(alpha = 0.02f)
                                    ),
                                    startY = padTop,
                                    endY = padTop + chartH
                                )
                            } else {
                                null
                            }
                            CachedSeriesDraw(
                                series = series,
                                strokePath = strokePath,
                                strokeStyle = Stroke(
                                    width = if (series.fillArea) 2.8.dp.toPx() else 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                ),
                                areaPath = areaPath,
                                areaBrush = areaBrush
                            )
                        }

                        val hasZeroBaseline = paddedMin < 0L && paddedMax > 0L
                        val zeroY = if (hasZeroBaseline) yFor(0L) else 0f

                        onDrawBehind {
                            // Horizontal dashed gridlines
                            for (step in 0..3) {
                                val gy = padTop + chartH * (step / 3f)
                                drawLine(
                                    color = gridColor,
                                    start = Offset(padLeft, gy),
                                    end = Offset(size.width - padRight, gy),
                                    strokeWidth = gridStrokeW,
                                    pathEffect = dashEffect
                                )
                            }

                            // Emphasized Zero Baseline if 0 is inside visible range
                            if (hasZeroBaseline) {
                                drawLine(
                                    color = zeroColor,
                                    start = Offset(padLeft, zeroY),
                                    end = Offset(size.width - padRight, zeroY),
                                    strokeWidth = zeroStrokeW
                                )
                            }

                            // Draw cached series paths
                            for (item in cachedSeries) {
                                if (item.areaPath != null && item.areaBrush != null) {
                                    drawPath(path = item.areaPath, brush = item.areaBrush)
                                }
                                drawPath(
                                    path = item.strokePath,
                                    color = item.series.color,
                                    style = item.strokeStyle
                                )
                            }

                            // Crosshair vertical guide at selectedIndex
                            val activeX = xFor(safeIdx)
                            drawLine(
                                color = ForestGreenPrimary.copy(alpha = 0.55f),
                                start = Offset(activeX, padTop),
                                end = Offset(activeX, padTop + chartH),
                                strokeWidth = crosshairStrokeW,
                                pathEffect = crosshairDashEffect
                            )

                            // Active point halos & markers
                            for (series in seriesList) {
                                val v = series.values.getOrElse(safeIdx) { 0L }
                                val pt = Offset(activeX, yFor(v))
                                drawCircle(
                                    color = series.color.copy(alpha = 0.22f),
                                    radius = haloRadius,
                                    center = pt
                                )
                                drawCircle(
                                    color = surfaceBg,
                                    radius = outerDotRadius,
                                    center = pt
                                )
                                drawCircle(
                                    color = series.color,
                                    radius = innerDotRadius,
                                    center = pt
                                )
                            }
                        }
                    }
            )
        }

        // Clean sparse X-axis labels (start, mid, end)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val midIdx = (pointCount - 1) / 2
            val labelIndices = listOf(0, midIdx, pointCount - 1).distinct()
            labelIndices.forEach { idx ->
                Text(
                    text = shortLabels[idx],
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = if (idx == safeIdx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (idx == safeIdx) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

/**
 * Interactive Donut Chart supporting direct tap-on-slice selection.
 */
@Composable
fun InteractiveDonutChart(
    items: List<CategoryBreakdownItem>,
    selectedAccountId: String?,
    totalLabel: String,
    formatAmount: (Long) -> String,
    onSelectAccount: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalCents = remember(items) { items.sumOf { it.amountCents } }
    val selectedItem = remember(items, selectedAccountId) {
        items.firstOrNull { it.accountId == selectedAccountId }
    }

    // Precompute sweep angle ranges for hit-testing
    val sliceAngles = remember(items) {
        var currentStart = -90f
        items.map { item ->
            val sweep = (item.percentage * 360f).coerceAtLeast(2f)
            val entry = Triple(item, currentStart, sweep)
            currentStart += sweep
            entry
        }
    }

    Box(
        modifier = modifier.size(216.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(sliceAngles, selectedAccountId) {
                    detectTapGestures { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = hypot(dx, dy)
                        val radius = min(cx, cy)
                        if (dist < radius * 0.38f) {
                            onSelectAccount(null)
                            return@detectTapGestures
                        }
                        if (dist > radius) return@detectTapGestures

                        var angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                        // Normalize to [-90, 270) to match our startAngle = -90f
                        if (angleDeg < -90f) angleDeg += 360f

                        val hit = sliceAngles.firstOrNull { (_, start, sweep) ->
                            angleDeg >= start && angleDeg <= start + sweep
                        }?.first
                        if (hit != null) {
                            val nextId = if (hit.accountId == selectedAccountId) null else hit.accountId
                            onSelectAccount(nextId)
                        }
                    }
                }
        ) {
            val baseStroke = 28.dp.toPx()
            val selectedStroke = 34.dp.toPx()
            val inset = selectedStroke / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            sliceAngles.forEach { (item, startAngle, sweepAngle) ->
                val isSelected = item.accountId == selectedAccountId
                val isDimmed = selectedAccountId != null && !isSelected
                val baseColor = parseColorSafe(item.colorHex)
                val color = if (isDimmed) baseColor.copy(alpha = 0.28f) else baseColor
                val gap = if (sliceAngles.size > 1) 2.2f else 0f

                drawArc(
                    color = color,
                    startAngle = startAngle + gap / 2f,
                    sweepAngle = (sweepAngle - gap).coerceAtLeast(1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(
                        width = if (isSelected) selectedStroke else baseStroke,
                        cap = StrokeCap.Butt
                    )
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 36.dp)
        ) {
            Text(
                text = selectedItem?.accountName ?: totalLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatAmount(selectedItem?.amountCents ?: totalCents),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            if (selectedItem != null) {
                Text(
                    text = "${(selectedItem.percentage * 100f).roundToInt()}%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = parseColorSafe(selectedItem.colorHex)
                )
            }
        }
    }
}

/**
 * Interactive grouped Monthly Income vs Expense bars with a Gold Net-Flow trend line overlay.
 * Tap any month column to highlight and inspect its exact numbers.
 */
@Composable
fun InteractiveMonthlyFlowChart(
    bars: List<MonthlyFlowPoint>,
    incomeLabel: String,
    expenseLabel: String,
    netLabel: String,
    formatAmount: (Long) -> String,
    modifier: Modifier = Modifier
) {
    if (bars.isEmpty()) return

    var selectedIdx by remember(bars) { mutableIntStateOf(bars.lastIndex) }
    val safeIdx = selectedIdx.coerceIn(0, bars.lastIndex)
    val activeBar = bars[safeIdx]

    val maxBarVal = remember(bars) {
        bars.maxOf { max(it.incomeCents, it.expenseCents) }.coerceAtLeast(100L)
    }
    val hasYearSuffix = remember(bars) { bars.any { it.shortLabel.contains("'") } }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
    val scrollState = rememberScrollState()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Fixed selected-month readout banner (stays pinned while horizontally scrolling bars)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeBar.fullLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (bars.size > 6) {
                        Text(
                            text = "↔ ${safeIdx + 1}/${bars.size}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                val financeColors = LocalFinanceColors.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricMini(incomeLabel, formatAmount(activeBar.incomeCents), financeColors.income)
                    MetricMini(expenseLabel, formatAmount(activeBar.expenseCents), financeColors.expense)
                    MetricMini(
                        netLabel,
                        (if (activeBar.netCents >= 0) "+" else "") + formatAmount(activeBar.netCents),
                        if (activeBar.netCents >= 0) financeColors.income else financeColors.expense
                    )
                }
            }
        }

        // Horizontally scrollable chart + aligned month labels when range exceeds viewport
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val minSlotWidth = if (hasYearSuffix) 58.dp else 52.dp
            val neededWidth = minSlotWidth * bars.size
            val isScrollable = neededWidth > maxWidth
            val chartWidth = if (isScrollable) neededWidth else maxWidth

            LaunchedEffect(bars, isScrollable) {
                if (isScrollable) {
                    scrollState.scrollTo(scrollState.maxValue)
                } else {
                    scrollState.scrollTo(0)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isScrollable) Modifier.horizontalScroll(scrollState) else Modifier)
            ) {
                Column(
                    modifier = Modifier.width(chartWidth),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Interactive Canvas for bars + gold net-flow overlay
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .pointerInput(bars.size) {
                                detectTapGestures { offset ->
                                    val slotW = size.width.toFloat() / bars.size.toFloat()
                                    selectedIdx = (offset.x / slotW).toInt().coerceIn(0, bars.lastIndex)
                                }
                            }
                    ) {
                        val padTop = 10.dp.toPx()
                        val padBottom = 6.dp.toPx()
                        val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                        val slotW = size.width / bars.size.toFloat()

                        // Gridlines
                        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        for (i in 0..3) {
                            val y = padTop + chartH * (i / 3f)
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dash
                            )
                        }

                        val netPoints = ArrayList<Offset>(bars.size)
                        val minNet = bars.minOf { it.netCents }.coerceAtMost(0L)
                        val maxNet = bars.maxOf { it.netCents }.coerceAtLeast(maxBarVal / 2L)
                        val netSpan = max(maxNet - minNet, 100L).toFloat()

                        bars.forEachIndexed { idx, bar ->
                            val slotLeft = idx * slotW
                            val centerX = slotLeft + slotW / 2f
                            val highlightW = min(slotW - 4.dp.toPx(), 92.dp.toPx()).coerceAtLeast(4f)
                            if (idx == safeIdx) {
                                drawRoundRect(
                                    color = highlightBg,
                                    topLeft = Offset(centerX - highlightW / 2f, padTop - 4.dp.toPx()),
                                    size = Size(highlightW, chartH + 8.dp.toPx()),
                                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                )
                            }

                            val maxBarWidth = if (bars.size <= 2) 22.dp.toPx() else 14.dp.toPx()
                            val barW = (slotW * 0.34f).coerceIn(6.dp.toPx(), maxBarWidth)
                            val gap = if (bars.size <= 2) 6.dp.toPx() else 2.5.dp.toPx()

                            val incH = ((bar.incomeCents.toFloat() / maxBarVal.toFloat()) * chartH).coerceAtLeast(if (bar.incomeCents > 0) 3.dp.toPx() else 0f)
                            val expH = ((bar.expenseCents.toFloat() / maxBarVal.toFloat()) * chartH).coerceAtLeast(if (bar.expenseCents > 0) 3.dp.toPx() else 0f)

                            val alpha = if (idx == safeIdx) 1f else 0.72f
                            if (incH > 0f) {
                                drawRoundRect(
                                    color = IncomeGreen.copy(alpha = alpha),
                                    topLeft = Offset(centerX - barW - gap / 2f, padTop + chartH - incH),
                                    size = Size(barW, incH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }
                            if (expH > 0f) {
                                drawRoundRect(
                                    color = ExpenseRed.copy(alpha = alpha),
                                    topLeft = Offset(centerX + gap / 2f, padTop + chartH - expH),
                                    size = Size(barW, expH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }

                            val normNet = ((bar.netCents - minNet).toFloat() / netSpan).coerceIn(0f, 1f)
                            val netY = padTop + chartH * (1f - normNet * 0.85f - 0.08f)
                            netPoints.add(Offset(centerX, netY))
                        }

                        // Gold Net-Flow Overlay Line + Points
                        if (netPoints.size >= 2) {
                            val path = Path().apply {
                                moveTo(netPoints.first().x, netPoints.first().y)
                                for (i in 1 until netPoints.size) {
                                    val prev = netPoints[i - 1]
                                    val curr = netPoints[i]
                                    val midX = (prev.x + curr.x) * 0.5f
                                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = GoldenCoin,
                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                        netPoints.forEachIndexed { idx, pt ->
                            drawCircle(
                                color = GoldenCoin,
                                radius = if (idx == safeIdx) 5.dp.toPx() else 3.dp.toPx(),
                                center = pt
                            )
                        }
                    }

                    // Tappable month labels aligned 1:1 with chart columns
                    Row(modifier = Modifier.fillMaxWidth()) {
                        bars.forEachIndexed { idx, bar ->
                            val isSelected = idx == safeIdx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedIdx = idx }
                                    .padding(vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = bar.shortLabel,
                                    fontSize = if (hasYearSuffix) 10.sp else 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) ForestGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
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
fun CurrencyAllocationStackedBar(
    slices: List<CurrencySlice>,
    modifier: Modifier = Modifier
) {
    val positiveSlices = slices.filter { it.shareOfAssetsPct > 0.005f }
    if (positiveSlices.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        positiveSlices.forEach { slice ->
            Box(
                modifier = Modifier
                    .weight(slice.shareOfAssetsPct.coerceAtLeast(0.02f))
                    .fillMaxSize()
                    .background(parseColorSafe(slice.colorHex))
            )
        }
    }
}

@Composable
private fun MetricMini(label: String, value: String, color: Color) {
    Column {
        Text(
            text = label,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

fun parseColorSafe(hex: String?): Color {
    if (hex.isNullOrBlank()) return ForestGreenPrimary
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        ForestGreenPrimary
    }
}
