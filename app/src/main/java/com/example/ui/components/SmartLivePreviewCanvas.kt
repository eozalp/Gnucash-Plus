package com.example.ui.components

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
 * Dense Live Preview occupying the upper viewport above the Smart Entry dock.
 * Uses single-row horizontal strips for meta pills and inline pickers so vertical height
 * is preserved for split rows and totals without vertical scrolling.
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
        val firstBlock = SmartLedgerParser.splitMajorFlowBlocks(rawInput).firstOrNull()?.first ?: rawInput
        SmartLedgerParser.extractDescriptionAndNote(firstBlock)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("live_parse_preview_pill"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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

            // 1. Compact Unified Summary Card: Status + Total + Wrapping Meta Chips + Wrapping Inline Picker
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Top Row: Match badge + Count + Date pill + Total Amount
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            val confPct = (avgConfidence * 100).toInt()
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = (if (highConfidence) primaryAccent else GnuCashOrange).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = if (highConfidence) "✓ $confPct%" else "⚠ $confPct%",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (highConfidence) primaryAccent else GnuCashOrange,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            val distinctDayKeys = remember(proposals) {
                                proposals.map { com.example.ui.util.DateFormatUtils.localDayIntKey(it.createdAt) }.distinct()
                            }
                            val hasMultipleDates = distinctDayKeys.size > 1
                            val dateText = when {
                                hasMultipleDates -> if (isTurkish) "${distinctDayKeys.size} tarih" else "${distinctDayKeys.size} dates"
                                preview.resolvedDate != null -> preview.resolvedDate.label(strings.language)
                                else -> if (isTurkish) "Bugün" else "Today"
                            }
                            Surface(
                                onClick = { onTogglePicker(PreviewPickerMode.DATE) },
                                shape = RoundedCornerShape(6.dp),
                                color = if (hasMultipleDates || preview.resolvedDate != null || pickerMode == PreviewPickerMode.DATE) {
                                    dateAccent.copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                modifier = Modifier.testTag("preview_date_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        tint = dateAccent,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = "$dateText ▾",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }

                            if (proposals.size > 1) {
                                Text(
                                    text = if (isTurkish) "${proposals.size} kalem" else "${proposals.size} legs",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Text(
                            text = totalText,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccent,
                            maxLines = 1
                        )
                    }

                    // Secondary Wrapping Chips: Inline Math, Budget Remainder, Explicit Desc, Shared Note, Per-Source Subtotals
                    val firstProposal = proposals.firstOrNull()
                    val displayDesc = explicitDesc
                        ?: firstProposal?.title?.takeIf { proposals.size == 1 && it.isNotBlank() }
                    val distinctNotes = proposals.map { it.note.trim() }.filter { it.isNotBlank() }.distinct()
                    val hasSharedNote = distinctNotes.size == 1 && proposals.all { it.note.trim() == distinctNotes.first() }
                    val noteText = if (proposals.size == 1) {
                        firstProposal?.note.orEmpty()
                    } else if (hasSharedNote) {
                        distinctNotes.first()
                    } else {
                        ""
                    }
                    val budgetRem = preview.budgetRemainder
                    val hasSecondaryChips = shownMath != null ||
                        (budgetRem != null && budgetRem.remainingCents != 0L) ||
                        !displayDesc.isNullOrBlank() ||
                        noteText.isNotBlank() ||
                        sourceSubtotals.isNotEmpty()

                    if (hasSecondaryChips) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (shownMath != null) {
                                Surface(
                                    onClick = onEvaluateMath,
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.testTag("preview_math_collapse_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Calculate,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = "${shownMath.expression} = ${shownMath.formattedResult}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }

                            if (budgetRem != null && budgetRem.remainingCents != 0L) {
                                if (budgetRem.remainingCents > 0L) {
                                    Surface(
                                        onClick = onAppendBudgetRemainder,
                                        shape = RoundedCornerShape(6.dp),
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
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GnuCashOrange,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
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
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ExpenseRed,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            if (!displayDesc.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = GnuCashOrange.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "/ $displayDesc",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = GnuCashOrange,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .widthIn(max = 180.dp)
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            if (noteText.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                                ) {
                                    Text(
                                        text = "// $noteText",
                                        fontSize = 10.sp,
                                        fontStyle = FontStyle.Italic,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .widthIn(max = 180.dp)
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            sourceSubtotals.forEach { (sourceAcc, sumCents, cur) ->
                                val sourceColor = sourceAcc?.let { accountTypeChipAccent(it.type) } ?: dateAccent
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = sourceColor.copy(alpha = 0.14f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(sourceColor)
                                        )
                                        Text(
                                            text = "${sourceAcc?.name ?: "?"}: ${CurrencyUtils.formatCents(sumCents, cur, strings.language.locale)}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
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

                    // Inline Single-Row Horizontal Quick Picker (Source / Target / Date — preserves vertical height!)
                    if (pickerMode != PreviewPickerMode.NONE) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        when (pickerMode) {
                            PreviewPickerMode.SOURCE -> {
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    items(items = quickSources, key = { it.id }) { acc ->
                                        val typeColor = accountTypeChipAccent(acc.type)
                                        Surface(
                                            onClick = { onPickSourceAccount(acc) },
                                            shape = RoundedCornerShape(7.dp),
                                            color = typeColor.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, typeColor.copy(alpha = 0.36f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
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
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    items(items = quickTargets, key = { it.id }) { acc ->
                                        val typeColor = accountTypeChipAccent(acc.type)
                                        Surface(
                                            onClick = { onPickTargetAccount(acc) },
                                            shape = RoundedCornerShape(7.dp),
                                            color = typeColor.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, typeColor.copy(alpha = 0.36f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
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
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        onClick = onOpenCalendarPicker,
                                        shape = RoundedCornerShape(7.dp),
                                        color = dateAccent.copy(alpha = 0.24f),
                                        modifier = Modifier.testTag("preview_open_calendar_picker_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DateRange,
                                                contentDescription = null,
                                                tint = dateAccent,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = if (isTurkish) "Takvim..." else "Calendar...",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = dateAccent
                                            )
                                        }
                                    }
                                    presets.forEach { (tok, label) ->
                                        Surface(
                                            onClick = { onPickDateToken(tok) },
                                            shape = RoundedCornerShape(7.dp),
                                            color = dateAccent.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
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

            // 2. Compact Single-Leg Flow Row OR Ultra-Dense Multi-Split Table
            if (proposals.size == 1) {
                val p = proposals.first()
                val fromAcc = accountMap[p.fromAccountId]
                val toAcc = accountMap[p.toAccountId]
                val fromName = fromAcc?.name ?: "?"
                val toName = toAcc?.name ?: "?"
                val fromParentName = fromAcc?.parentId?.let { accountMap[it]?.name }
                val toParentName = toAcc?.parentId?.let { accountMap[it]?.name }
                val fromTypeColor = fromAcc?.let { accountTypeChipAccent(it.type) } ?: dateAccent
                val toTypeColor = toAcc?.let { accountTypeChipAccent(it.type) } ?: IncomeGreen

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = { onTogglePicker(PreviewPickerMode.SOURCE) },
                        shape = RoundedCornerShape(8.dp),
                        color = fromTypeColor.copy(alpha = if (pickerMode == PreviewPickerMode.SOURCE) 0.24f else 0.12f),
                        border = BorderStroke(
                            width = if (pickerMode == PreviewPickerMode.SOURCE) 1.5.dp else 1.dp,
                            color = fromTypeColor.copy(alpha = if (pickerMode == PreviewPickerMode.SOURCE) 0.7f else 0.32f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("preview_pick_source_pill")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (isTurkish) "@ KAYNAK ▾" else "@ FROM ▾",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = fromTypeColor
                            )
                            Text(
                                text = if (!fromParentName.isNullOrBlank()) "$fromParentName › $fromName" else fromName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        onClick = { onSwapFlow(fromName, toName) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("preview_swap_direction_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = if (isTurkish) "Yönü Değiştir" else "Swap Flow",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = { onTogglePicker(PreviewPickerMode.TARGET) },
                        shape = RoundedCornerShape(8.dp),
                        color = toTypeColor.copy(alpha = if (pickerMode == PreviewPickerMode.TARGET) 0.24f else 0.12f),
                        border = BorderStroke(
                            width = if (pickerMode == PreviewPickerMode.TARGET) 1.5.dp else 1.dp,
                            color = toTypeColor.copy(alpha = if (pickerMode == PreviewPickerMode.TARGET) 0.7f else 0.32f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("preview_pick_target_pill")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (isTurkish) "# HEDEF ▾" else "# TO ▾",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = toTypeColor
                            )
                            Text(
                                text = if (!toParentName.isNullOrBlank()) "$toParentName › $toName" else toName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                // Ultra-Dense Multi-Split Table: 5-6 legs fit simultaneously without scrolling!
                val grandSumCents = proposals.sumOf { it.amountCents }.coerceAtLeast(1L)
                val distinctMultiNotes = proposals.map { it.note.trim() }.filter { it.isNotBlank() }.distinct()
                val hasSharedNote = distinctMultiNotes.size == 1 && proposals.all { it.note.trim() == distinctMultiNotes.first() }
                val showPerRowDates = proposals.map { com.example.ui.util.DateFormatUtils.localDayIntKey(it.createdAt) }.distinct().size > 1
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        proposals.forEachIndexed { index, p ->
                            if (index > 0) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                            val fromAcc = accountMap[p.fromAccountId]
                            val toAcc = accountMap[p.toAccountId]
                            val fromName = fromAcc?.name ?: "?"
                            val toName = toAcc?.name ?: "?"
                            val legFromColor = fromAcc?.let { accountTypeChipAccent(it.type) } ?: dateAccent
                            val legToColor = toAcc?.let { accountTypeChipAccent(it.type) } ?: MaterialTheme.colorScheme.onSurface
                            val shareFraction = (p.amountCents.toFloat() / grandSumCents.toFloat()).coerceIn(0f, 1f)
                            val pct = (shareFraction * 100f).toInt()
                            val legCustomDesc = p.title.trim().takeIf { it.isNotBlank() }
                            val legCustomNote = if (!hasSharedNote) p.note.trim().takeIf { it.isNotBlank() } else null

                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${index + 1}.",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = buildAnnotatedString {
                                                withStyle(SpanStyle(color = legFromColor, fontWeight = FontWeight.SemiBold)) {
                                                    append(fromName)
                                                }
                                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                                    append(" → ")
                                                }
                                                withStyle(SpanStyle(color = legToColor, fontWeight = FontWeight.Bold)) {
                                                    append(toName)
                                                }
                                                if (!legCustomDesc.isNullOrBlank()) {
                                                    withStyle(SpanStyle(color = GnuCashOrange, fontWeight = FontWeight.Normal)) {
                                                        append(" / $legCustomDesc")
                                                    }
                                                }
                                                if (!legCustomNote.isNullOrBlank()) {
                                                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Normal)) {
                                                        append(" // $legCustomNote")
                                                    }
                                                }
                                            },
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (showPerRowDates) {
                                        val rowDateLabel = com.example.ui.util.DateFormatUtils.formatRelativeShortDate(
                                            timestampMs = p.createdAt,
                                            language = strings.language
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = dateAccent.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = rowDateLabel,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = dateAccent,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = "$pct%",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = CurrencyUtils.formatCents(p.amountCents, p.currencyCode, strings.language.locale),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = primaryAccent,
                                        maxLines = 1
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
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
            // Compact Incomplete Draft Hint (single sleek bar — zero wasted vertical space)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (shownMath != null) Icons.Default.Calculate else Icons.Default.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (shownMath != null) {
                                "${shownMath.expression} = ${shownMath.formattedResult}"
                            } else if (isTurkish) {
                                "Tutar ekleyin  ·  örn: 450 #market  veya  @banka -> 850 #elektrik + ? #kira"
                            } else {
                                "Add amount  ·  e.g. 450 #groceries  or  @bank -> 850 #power + ? #rent"
                            },
                            fontFamily = if (shownMath != null) JetBrainsMonoFontFamily else null,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (shownMath != null) {
                        Surface(
                            onClick = onEvaluateMath,
                            shape = RoundedCornerShape(7.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.testTag("preview_math_collapse_pill")
                        ) {
                            Text(
                                text = "= ${shownMath.formattedResult}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        if (pendingProposalsCount > 0) {
            Text(
                text = if (isTurkish) {
                    "• Bekleyen $pendingProposalsCount öneri taslak temizlendiğinde görünür"
                } else {
                    "• $pendingProposalsCount pending proposals shown when draft is cleared"
                },
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}
