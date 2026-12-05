package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.SmartAutocompleteResult
import com.example.ai.SmartLedgerParser
import com.example.ai.SmartParseResult
import com.example.model.Account
import com.example.model.PendingAiProposal
import com.example.model.VoiceMemo
import com.example.model.VoiceMemoStatus
import com.example.ui.components.ConfirmProposalWidget
import com.example.ui.components.SmartEntryDock
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.util.CurrencyUtils
import com.example.ui.viewmodel.AutoRecordedToast

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAiScreen(
    merchantRulesCount: Int = 0,
    lastAutoRecordedBanner: AutoRecordedToast? = null,
    onUndoLastAutoRecorded: () -> Unit = {},
    onDismissAutoRecordedBanner: () -> Unit = {},
    onOpenParserSettings: () -> Unit = {},
    onPreviewParse: (String) -> SmartParseResult? = { null },
    onSuggest: (String, Int) -> SmartAutocompleteResult = { _, _ -> SmartAutocompleteResult() },
    voiceMemos: List<VoiceMemo>,
    pendingProposals: List<PendingAiProposal>,
    flatAccounts: List<Account>,
    ratesMap: Map<String, Double>,
    baseCurrency: String,
    onAddVoiceMemo: (String) -> Unit,
    onDeleteVoiceMemo: (String) -> Unit,
    onRetryFailedMemo: (VoiceMemo) -> Unit,
    onClearProcessedMemos: () -> Unit,
    onUpdateProposal: (PendingAiProposal) -> Unit,
    onToggleProposalSelection: (PendingAiProposal) -> Unit,
    onAcceptProposal: (PendingAiProposal) -> Unit,
    onDenyProposal: (String) -> Unit,
    onAcceptSelected: () -> Unit,
    onDenySelected: () -> Unit,
    onAcceptAll: () -> Unit,
    onDenyAll: () -> Unit,
    focusInputTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current

    var draftToInsert by remember { mutableStateOf<String?>(null) }
    var syntaxGuideExpanded by remember { mutableStateOf(false) }

    val pendingMemosCount = remember(voiceMemos) {
        voiceMemos.count { it.status == VoiceMemoStatus.PENDING }
    }
    val processedMemosCount = remember(voiceMemos) {
        voiceMemos.count { it.status == VoiceMemoStatus.PROCESSED }
    }
    val usableAccounts = remember(flatAccounts) { flatAccounts.filter { !it.isPlaceholder } }
    val accountMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Ultra-Clean Collapsible Syntax Studio Bar
            item {
                SmartSyntaxStudioCard(
                    merchantRulesCount = merchantRulesCount,
                    expanded = syntaxGuideExpanded,
                    onToggleExpand = { syntaxGuideExpanded = !syntaxGuideExpanded },
                    onOpenSettings = onOpenParserSettings,
                    onSelectExample = { example ->
                        draftToInsert = example
                        syntaxGuideExpanded = false
                    }
                )
            }

            // 1b. Instant Auto-Record Undo Banner
            if (lastAutoRecordedBanner != null) {
                item(key = "auto_recorded_undo_banner") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auto_recorded_undo_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "⚡ ${strings.autoRecordedBannerPrefix} (${(lastAutoRecordedBanner.confidence * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${lastAutoRecordedBanner.title} · ${
                                        CurrencyUtils.formatCents(
                                            lastAutoRecordedBanner.amountCents,
                                            lastAutoRecordedBanner.currencyCode,
                                            strings.language.locale
                                        )
                                    }",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (lastAutoRecordedBanner.fromAccountName.isNotBlank() && lastAutoRecordedBanner.toAccountName.isNotBlank()) {
                                    Text(
                                        text = "${lastAutoRecordedBanner.fromAccountName} ➔ ${lastAutoRecordedBanner.toAccountName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = onUndoLastAutoRecorded,
                                    modifier = Modifier.testTag("auto_record_undo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = strings.undoButton,
                                        tint = ExpenseRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.undoButton, color = ExpenseRed, fontWeight = FontWeight.Bold)
                                }
                                IconButton(
                                    onClick = onDismissAutoRecordedBanner,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = strings.close,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. CONFIRM PROPOSALS SECTION
            if (pendingProposals.isNotEmpty()) {
                item {
                    SectionLabelRow(
                        title = "${strings.confirmWidgetsHeader} (${pendingProposals.size})",
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                }

                // Sleek Elevated Batch Summary Card (Borderless Tonal Depth)
                item {
                    val activeBatch = remember(pendingProposals) {
                        val sel = pendingProposals.filter { it.isSelected }
                        sel.ifEmpty { pendingProposals }
                    }
                    val selectedCount = pendingProposals.count { it.isSelected }
                    val totalsByCurrency = remember(activeBatch) {
                        activeBatch.groupBy { it.currencyCode }
                            .mapValues { (_, list) -> list.sumOf { it.amountCents } }
                    }
                    val totalSummaryText = remember(totalsByCurrency, strings.language) {
                        totalsByCurrency.entries.joinToString(" + ") { (cur, cents) ->
                            CurrencyUtils.formatCents(cents, cur, strings.language.locale)
                        }
                    }
                    val perSourceBreakdown = remember(activeBatch, accountMap, strings.language) {
                        val grouped = activeBatch.groupBy { it.fromAccountId to it.currencyCode }
                        if (grouped.size >= 2) {
                            grouped.entries.joinToString("  ·  ") { (key, list) ->
                                val (accId, cur) = key
                                val accName = accountMap[accId]?.name ?: accId
                                val sum = list.sumOf { it.amountCents }
                                "$accName: ${CurrencyUtils.formatCents(sum, cur, strings.language.locale)}"
                            }
                        } else {
                            ""
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("batch_total_summary_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (strings.language == AppLanguage.TURKISH)
                                            "TOPLAM · ${activeBatch.size} İŞLEM"
                                        else
                                            "TOTAL · ${activeBatch.size} ITEMS",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (perSourceBreakdown.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = perSourceBreakdown,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = totalSummaryText,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (selectedCount in 1 until pendingProposals.size) onAcceptSelected()
                                        else onAcceptAll()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .height(48.dp)
                                        .testTag("batch_accept_button")
                                ) {
                                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (selectedCount in 1 until pendingProposals.size)
                                            "${strings.acceptSelected} ($selectedCount)"
                                        else
                                            "${strings.acceptAll} (${pendingProposals.size})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Surface(
                                    onClick = {
                                        if (selectedCount in 1 until pendingProposals.size) onDenySelected()
                                        else onDenyAll()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = ExpenseRed.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .height(48.dp)
                                        .testTag("batch_deny_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = null,
                                            tint = ExpenseRed,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = if (selectedCount in 1 until pendingProposals.size)
                                                "${strings.denySelected} ($selectedCount)"
                                            else
                                                strings.denyAll,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            color = ExpenseRed,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                items(pendingProposals, key = { it.id }) { proposal ->
                    ConfirmProposalWidget(
                        proposal = proposal,
                        usableAccounts = usableAccounts,
                        accountMap = accountMap,
                        ratesMap = ratesMap,
                        baseCurrency = baseCurrency,
                        onToggleSelect = { onToggleProposalSelection(proposal) },
                        onUpdateProposal = onUpdateProposal,
                        onAccept = { onAcceptProposal(proposal) },
                        onDeny = { onDenyProposal(proposal.id) }
                    )
                }
            }

            // 3. RECENT ENTRIES HISTORY
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabelRow(
                        title = if (pendingMemosCount > 0) {
                            "${strings.dailyVoiceQueueHeader} · ${String.format(strings.pendingCountFormat, pendingMemosCount)}"
                        } else {
                            "${strings.dailyVoiceQueueHeader} (${voiceMemos.size})"
                        },
                        accentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (processedMemosCount > 0) {
                        TextButton(onClick = onClearProcessedMemos) {
                            Text(
                                text = strings.clearProcessedMemos,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (voiceMemos.isEmpty()) {
                item {
                    VoiceStudioEmptyCard(
                        title = strings.emptyVoiceQueueTitle,
                        subtitle = strings.emptyVoiceQueueSubtitle,
                        hint = strings.noProposalsHint
                    )
                }
            } else {
                items(voiceMemos, key = { it.id }) { memo ->
                    VoiceMemoQueueItem(
                        memo = memo,
                        onRetry = { onRetryFailedMemo(memo) },
                        onDelete = { onDeleteVoiceMemo(memo.id) }
                    )
                }
            }
        }

        // Pinned Floating Command Deck
        SmartEntryDock(
            accountMap = accountMap,
            externalDraftText = draftToInsert,
            focusTrigger = focusInputTrigger,
            onExternalDraftConsumed = { draftToInsert = null },
            onPreviewParse = onPreviewParse,
            onSuggest = onSuggest,
            onSubmitEntry = onAddVoiceMemo
        )
    }
}

@Composable
private fun SmartSyntaxStudioCard(
    merchantRulesCount: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectExample: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val isTurkish = strings.language == AppLanguage.TURKISH
    val examples = remember(strings.language) { SmartLedgerParser.examplesFor(strings.language) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("smart_syntax_studio_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = strings.fastBrainBadge,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${strings.learnedMemoryBadgePrefix} $merchantRulesCount · 0 ms",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = onToggleExpand,
                        shape = RoundedCornerShape(10.dp),
                        color = if (expanded) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier.testTag("toggle_syntax_guide_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isTurkish) "Rehber" else "Syntax",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("open_parser_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = strings.titleAiDiagnostics,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isTurkish) {
                                "@ kaynak  ·  -> akış  ·  # hedef  ·  + böl  ·  > alt  ·  ? kalan  ·  ^ tarih  ·  // not"
                            } else {
                                "@ from  ·  -> flow  ·  # to  ·  + split  ·  > path  ·  ? rest  ·  ^ date  ·  // note"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }

                    Text(
                        text = if (isTurkish) "Denemek için bir örneğe dokun:" else "Tap any example to try it:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    examples.forEach { ex ->
                        Surface(
                            onClick = { onSelectExample(ex.syntax) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = ex.syntax,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (isTurkish) ex.descTr else ex.descEn,
                                    style = MaterialTheme.typography.labelSmall,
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
private fun SectionLabelRow(
    title: String,
    accentColor: androidx.compose.ui.graphics.Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(13.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor)
        )
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            letterSpacing = 0.9.sp
        )
    }
}

@Composable
private fun VoiceStudioEmptyCard(
    title: String,
    subtitle: String,
    hint: String
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_voice_orb_art_1796403071617),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            ) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun VoiceMemoQueueItem(
    memo: VoiceMemo,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColor = when (memo.status) {
        VoiceMemoStatus.PENDING -> GoldenCoin
        VoiceMemoStatus.PROCESSED -> IncomeGreen
        VoiceMemoStatus.FAILED -> ExpenseRed
    }
    val statusLabel = when (memo.status) {
        VoiceMemoStatus.PENDING -> strings.statusPending
        VoiceMemoStatus.PROCESSED -> strings.statusProcessed
        VoiceMemoStatus.FAILED -> strings.statusFailed
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_memo_${memo.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = memo.text,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = statusLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = CurrencyUtils.formatDateTime(memo.createdAt, strings.language.locale),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!memo.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = memo.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = ExpenseRed
                    )
                }
            }

            if (memo.status == VoiceMemoStatus.FAILED || memo.status == VoiceMemoStatus.PENDING) {
                IconButton(onClick = onRetry) {
                    Icon(Icons.Default.Refresh, contentDescription = "Retry", tint = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
