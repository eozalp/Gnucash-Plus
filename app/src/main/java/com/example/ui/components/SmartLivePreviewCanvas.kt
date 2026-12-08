package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.InlineMathEvaluation
import com.example.ai.SmartLedgerParser
import com.example.ai.SmartParseResult
import com.example.model.Account
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TransferBlue
import com.example.ui.theme.accountTypeChipAccent
import com.example.ui.util.CurrencyUtils

internal enum class PreviewPickerMode { NONE, SOURCE, TARGET, DATE }

/**
 * Full-canvas Live Preview occupying the entire upper viewport above the Smart Entry command deck.
 * Displays real-time parsed totals, interactive account/date pickers, per-source breakdowns,
 * and every split leg expanded without artificial height caps or clipping.
 */
@Composable
internal fun SmartLivePreviewCanvas(
    preview: SmartParseResult?,
    rawInput: String,
    activeMath: InlineMathEvaluation?,
    accountMap: Map<String, Account>,
    quickSources: List<Account>,
    quickTargets: List<Account>,
    pickerMode: PreviewPickerMode,
    isTurkish: Boolean,
    pendingProposalsCount: Int = 0,
    topBanner: (@Composable () -> Unit)? = null,
    onTogglePicker: (PreviewPickerMode) -> Unit,
    onPickSourceAccount: (Account) -> Unit,
    onPickTargetAccount: (Account) -> Unit,
    onSwapFlow: (String?, String?) -> Unit,
    onPickDateToken: (String?) -> Unit,
    onOpenCalendarPicker: () -> Unit,
    onEvaluateMath: () -> Unit,
    onAppendBudgetRemainder: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val hasValidParse = preview != null && preview.isSuccess
    val mathList = preview?.mathEvaluations.orEmpty()
    val shownMath = activeMath ?: mathList.lastOrNull()
    val primaryAccent = IncomeGreen
    val dateAccent = TransferBlue

    val avgConfidence = if (hasValidParse) {
        preview!!.proposals.map { it.confidence }.average().toFloat()
    } else 0f
    val highConfidence = avgConfidence >= 0.85f

    val (_, explicitDesc, _) = remember(rawInput) {
        SmartLedgerParser.extractDescriptionAndNote(rawInput)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("live_parse_preview_pill"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (topBanner != null) {
            topBanner()
        }

        if (hasValidParse) {
            val proposals = preview!!.proposals
            val totalsByCurrency = remember(proposals) {
                proposals
                    .groupBy { it.currencyCode }
                    .mapValues { (_, list) -> list.sumOf { it.amountCents } }
            }
            val totalText = remember(totalsByCurrency, strings.language) {
                totalsByCurrency.entries.joinToString(" + ") { (cur, cents) ->
                    CurrencyUtils.formatCents(cents, cur, strings.language.locale)
                }
            }
            val sourceSubtotals = remember(proposals, accountMap) {
                val grouped = proposals.groupBy { it.fromAccountId to it.currencyCode }
                if (grouped.size >= 2) {
                    grouped.entries.map { (key, list) ->
                        val (accId, cur) = key
                        val acc = accountMap[accId]
                        Triple(acc, list.sumOf { it.amountCents }, cur)
                    }
                } else {
                    emptyList()
                }
            }

            // 1. Hero Summary Card (Total + Status + Interactive Date/Math/Desc/Note Pills + Picker Drawer)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(primaryAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = primaryAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = if (proposals.size == 1) {
                                        if (isTurkish) "Canlı Önizleme" else "Live Preview"
                                    } else {
                                        if (isTurkish) "${proposals.size} bölünmüş işlem" else "${proposals.size} split legs"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val confPct = (avgConfidence * 100).toInt()
                                Text(
                                    text = if (highConfidence) {
                                        if (isTurkish) "✓ $confPct% eşleşme" else "✓ $confPct% match"
                                    } else {
                                        if (isTurkish) "⚠ $confPct% kontrol et" else "⚠ $confPct% review"
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (highConfidence) primaryAccent else GnuCashOrange
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = totalText,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccent,
                            maxLines = 1
                        )
                    }

                    // Interactive Meta Row: Date + Inline Math + Explicit Description + Note
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val dateText = preview.resolvedDate?.label(strings.language)
                            ?: if (isTurkish) "Bugün" else "Today"
                        Surface(
                            onClick = { onTogglePicker(PreviewPickerMode.DATE) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (preview.resolvedDate != null || pickerMode == PreviewPickerMode.DATE) {
                                dateAccent.copy(alpha = 0.20f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            modifier = Modifier.testTag("preview_date_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = null,
                                    tint = dateAccent,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "$dateText ▾",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (shownMath != null) {
                            Surface(
                                onClick = onEvaluateMath,
                                shape = RoundedCornerShape(9.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.testTag("preview_math_collapse_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Calculate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "${shownMath.expression} = ${shownMath.formattedResult}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        val budgetRem = preview.budgetRemainder
                        if (budgetRem != null && budgetRem.remainingCents != 0L) {
                            if (budgetRem.remainingCents > 0L) {
                                Surface(
                                    onClick = onAppendBudgetRemainder,
                                    shape = RoundedCornerShape(9.dp),
                                    color = GnuCashOrange.copy(alpha = 0.20f),
                                    modifier = Modifier.testTag("preview_budget_remainder_chip")
                                ) {
                                    Text(
                                        text = "+ ? ${if (isTurkish) "Kalan" else "Rest"} ${
                                            CurrencyUtils.formatCents(
                                                budgetRem.remainingCents,
                                                budgetRem.currencyCode,
                                                strings.language.locale
                                            )
                                        }",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GnuCashOrange,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = ExpenseRed.copy(alpha = 0.18f),
                                    modifier = Modifier.testTag("preview_budget_over_chip")
                                ) {
                                    Text(
                                        text = "⚠ +${
                                            CurrencyUtils.formatCents(
                                                -budgetRem.remainingCents,
                                                budgetRem.currencyCode,
                                                strings.language.locale
                                            )
                                        } ${if (isTurkish) "fazla" else "over"}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ExpenseRed,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        val firstProposal = proposals.firstOrNull()
                        val firstTargetName = firstProposal?.toAccountId?.let { accountMap[it]?.name }
                        val displayDesc = explicitDesc
                            ?: firstProposal?.title?.takeIf {
                                proposals.size == 1 &&
                                    it.isNotBlank() &&
                                    !it.equals(firstTargetName, ignoreCase = true) &&
                                    !it.contains('>') &&
                                    !it.contains("->") &&
                                    !it.contains("<-")
                            }
                        if (!displayDesc.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = GnuCashOrange.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "/",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = GnuCashOrange
                                    )
                                    Text(
                                        text = displayDesc,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 180.dp)
                                    )
                                }
                            }
                        }

                        val noteText = firstProposal?.note.orEmpty()
                        if (noteText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = "// $noteText",
                                    fontSize = 11.sp,
                                    fontStyle = FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .widthIn(max = 180.dp)
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Per-Source Subtotals when 2+ sources are mixed on one entry
                    if (sourceSubtotals.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            sourceSubtotals.forEach { (sourceAcc, sumCents, cur) ->
                                val sourceColor = sourceAcc?.let { accountTypeChipAccent(it.type) } ?: dateAccent
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = sourceColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, sourceColor.copy(alpha = 0.30f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(sourceColor)
                                        )
                                        Text(
                                            text = sourceAcc?.name ?: "?",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 128.dp)
                                        )
                                        Text(
                                            text = CurrencyUtils.formatCents(sumCents, cur, strings.language.locale),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = sourceColor
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Inline Quick Picker Drawer (Source / Target / Date)
                    AnimatedVisibility(visible = pickerMode != PreviewPickerMode.NONE) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            when (pickerMode) {
                                PreviewPickerMode.SOURCE -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        quickSources.forEach { acc ->
                                            val typeColor = accountTypeChipAccent(acc.type)
                                            Surface(
                                                onClick = { onPickSourceAccount(acc) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = typeColor.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, typeColor.copy(alpha = 0.36f)),
                                                modifier = Modifier.widthIn(max = 172.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(typeColor)
                                                    )
                                                    Text(
                                                        text = "@${acc.name}",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                PreviewPickerMode.TARGET -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        quickTargets.forEach { acc ->
                                            val typeColor = accountTypeChipAccent(acc.type)
                                            Surface(
                                                onClick = { onPickTargetAccount(acc) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = typeColor.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, typeColor.copy(alpha = 0.36f)),
                                                modifier = Modifier.widthIn(max = 172.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(typeColor)
                                                    )
                                                    Text(
                                                        text = "#${acc.name}",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                PreviewPickerMode.DATE -> {
                                    val presets = if (isTurkish) {
                                        listOf(null to "Bugün", "^dün" to "Dün", "^-2g" to "-2 Gün", "^-3g" to "-3 Gün", "^-7g" to "-1 Hafta")
                                    } else {
                                        listOf(null to "Today", "^yesterday" to "Yesterday", "^-2d" to "-2 Days", "^-3d" to "-3 Days", "^-7d" to "-1 Week")
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            onClick = onOpenCalendarPicker,
                                            shape = RoundedCornerShape(10.dp),
                                            color = dateAccent.copy(alpha = 0.24f),
                                            modifier = Modifier.testTag("preview_open_calendar_picker_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DateRange,
                                                    contentDescription = null,
                                                    tint = dateAccent,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = if (isTurkish) "Tarih Seç..." else "Pick Date...",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = dateAccent
                                                )
                                            }
                                        }
                                        presets.forEach { (tok, label) ->
                                            Surface(
                                                onClick = { onPickDateToken(tok) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = dateAccent.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = label,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                PreviewPickerMode.NONE -> Unit
                            }
                        }
                    }
                }
            }

            // 2. Single-Leg Spacious Flow Card OR Multi-Leg Full Breakdown Cards (NEVER COLLAPSED!)
            if (proposals.size == 1) {
                val p = proposals.first()
                val fromAcc = accountMap[p.fromAccountId]
                val toAcc = accountMap[p.toAccountId]
                val fromName = fromAcc?.name ?: "?"
                val toName = toAcc?.name ?: "?"
                val fromParentName = fromAcc?.parentId?.let { accountMap[it]?.name }
                val toParentName = toAcc?.parentId?.let { accountMap[it]?.name }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isTurkish) "PARA AKIŞI" else "FLOW",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (p.reasoning.isNotBlank()) {
                                Text(
                                    text = p.reasoning,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 200.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Interactive FROM Account Card
                            val fromTypeColor = fromAcc?.let { accountTypeChipAccent(it.type) } ?: dateAccent
                            Surface(
                                onClick = { onTogglePicker(PreviewPickerMode.SOURCE) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (pickerMode == PreviewPickerMode.SOURCE) {
                                    fromTypeColor.copy(alpha = 0.22f)
                                } else {
                                    fromTypeColor.copy(alpha = 0.10f)
                                },
                                border = BorderStroke(
                                    width = if (pickerMode == PreviewPickerMode.SOURCE) 1.5.dp else 1.dp,
                                    color = fromTypeColor.copy(alpha = if (pickerMode == PreviewPickerMode.SOURCE) 0.65f else 0.30f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("preview_pick_source_pill")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(fromTypeColor)
                                        )
                                        Text(
                                            text = if (isTurkish) "@ KAYNAK ▾" else "@ FROM ▾",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp,
                                            color = fromTypeColor
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = fromName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!fromParentName.isNullOrBlank()) {
                                        Text(
                                            text = fromParentName,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // 1-Tap Swap Flow Direction Button
                            Surface(
                                onClick = { onSwapFlow(fromName, toName) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("preview_swap_direction_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.SwapHoriz,
                                        contentDescription = if (isTurkish) "Yönü Değiştir" else "Swap Flow",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            // Interactive TO Account Card
                            val toTypeColor = toAcc?.let { accountTypeChipAccent(it.type) } ?: IncomeGreen
                            Surface(
                                onClick = { onTogglePicker(PreviewPickerMode.TARGET) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (pickerMode == PreviewPickerMode.TARGET) {
                                    toTypeColor.copy(alpha = 0.22f)
                                } else {
                                    toTypeColor.copy(alpha = 0.10f)
                                },
                                border = BorderStroke(
                                    width = if (pickerMode == PreviewPickerMode.TARGET) 1.5.dp else 1.dp,
                                    color = toTypeColor.copy(alpha = if (pickerMode == PreviewPickerMode.TARGET) 0.65f else 0.30f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("preview_pick_target_pill")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(toTypeColor)
                                        )
                                        Text(
                                            text = if (isTurkish) "# HEDEF ▾" else "# TO ▾",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp,
                                            color = toTypeColor
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = toName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!toParentName.isNullOrBlank()) {
                                        Text(
                                            text = toParentName,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Multi-Split Legs: Every single leg shown cleanly with share bars & amounts
                val grandSumCents = proposals.sumOf { it.amountCents }.coerceAtLeast(1L)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    proposals.forEachIndexed { index, p ->
                        val fromAcc = accountMap[p.fromAccountId]
                        val toAcc = accountMap[p.toAccountId]
                        val fromName = fromAcc?.name ?: "?"
                        val toName = toAcc?.name ?: "?"
                        val legFromColor = fromAcc?.let { accountTypeChipAccent(it.type) } ?: dateAccent
                        val legToColor = toAcc?.let { accountTypeChipAccent(it.type) } ?: MaterialTheme.colorScheme.onSurface
                        val shareFraction = (p.amountCents.toFloat() / grandSumCents.toFloat()).coerceIn(0f, 1f)
                        val pct = (shareFraction * 100f).toInt()
                        val legCustomDesc = p.title.takeIf { title ->
                            title.isNotBlank() &&
                                !title.equals(toName, ignoreCase = true) &&
                                !title.contains('>') &&
                                !title.contains("->") &&
                                !title.contains("<-") &&
                                !title.startsWith("@") &&
                                !title.startsWith("#")
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = buildAnnotatedString {
                                                withStyle(
                                                    SpanStyle(
                                                        color = legFromColor,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                ) {
                                                    append(fromName)
                                                }
                                                withStyle(
                                                    SpanStyle(
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                ) {
                                                    append("  ➔  ")
                                                }
                                                withStyle(
                                                    SpanStyle(
                                                        color = legToColor,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                ) {
                                                    append(toName)
                                                }
                                            },
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!legCustomDesc.isNullOrBlank()) {
                                            Text(
                                                text = if (explicitDesc != null) "/ $legCustomDesc" else legCustomDesc,
                                                fontSize = 11.sp,
                                                color = if (explicitDesc != null) GnuCashOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (p.note.isNotBlank() && proposals.any { it.note != p.note }) {
                                            Text(
                                                text = "// ${p.note}",
                                                fontSize = 10.sp,
                                                fontStyle = FontStyle.Italic,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = CurrencyUtils.formatCents(p.amountCents, p.currencyCode, strings.language.locale),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryAccent,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "$pct%",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Subtle visual weight bar along bottom of each split leg
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(shareFraction.coerceAtLeast(0.02f))
                                            .fillMaxHeight()
                                            .background(primaryAccent.copy(alpha = 0.72f))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Incomplete draft (e.g., user typed `@Banka -> Market` without amount yet)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (shownMath != null) Icons.Default.Calculate else Icons.Default.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (shownMath != null) {
                                    "${shownMath.expression} = ${shownMath.formattedResult}"
                                } else if (isTurkish) {
                                    "Tutar ekleyin"
                                } else {
                                    "Add an amount"
                                },
                                fontFamily = if (shownMath != null) JetBrainsMonoFontFamily else null,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isTurkish) {
                                    "Örn. 450 #market · 2000 @banka -> 850 #elektrik + ? #kira · : yeni kaynak"
                                } else {
                                    "e.g. 450 #groceries · 2000 @bank -> 850 #power + ? #rent · : next source"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (shownMath != null) {
                        Surface(
                            onClick = onEvaluateMath,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.testTag("preview_math_collapse_pill")
                        ) {
                            Text(
                                text = if (isTurkish) {
                                    "Sonucu uygula: ${shownMath.formattedResult}"
                                } else {
                                    "Apply result: ${shownMath.formattedResult}"
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        if (pendingProposalsCount > 0) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isTurkish) {
                        "Bekleyen $pendingProposalsCount öneri taslak temizlendiğinde görünür"
                    } else {
                        "$pendingProposalsCount pending proposals will show when draft is cleared"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}
