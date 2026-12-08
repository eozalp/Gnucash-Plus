package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.SmartAutocompleteResult
import com.example.ai.SmartLedgerParser
import com.example.ai.SmartParseResult
import com.example.model.Account
import com.example.model.PendingAiProposal
import com.example.model.VoiceMemo
import com.example.model.VoiceMemoStatus
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.components.AlvetakMotion
import com.example.ui.components.ConfirmProposalWidget
import com.example.ui.components.SmartEntryDock
import com.example.ui.components.tactilePress
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TransferBlue
import com.example.ui.util.CurrencyUtils
import com.example.ui.viewmodel.AutoRecordedToast

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTurkish = strings.language == AppLanguage.TURKISH

    var draftToInsert by remember { mutableStateOf<String?>(null) }
    var showSyntaxSheet by remember { mutableStateOf(false) }
    var memoToDelete by remember { mutableStateOf<VoiceMemo?>(null) }
    var proposalToDeny by remember { mutableStateOf<PendingAiProposal?>(null) }
    var confirmBatchDenySelected by remember { mutableStateOf<Boolean?>(null) }

    val pendingMemosCount = remember(voiceMemos) {
        voiceMemos.count { it.status == VoiceMemoStatus.PENDING }
    }
    val activeRetryMemos = remember(voiceMemos) {
        voiceMemos.filter { it.status != VoiceMemoStatus.PROCESSED }
    }
    val usableAccounts = remember(flatAccounts) { flatAccounts.filter { !it.isPlaceholder } }
    val accountMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }

    val hasUpperContent = lastAutoRecordedBanner != null ||
        pendingProposals.isNotEmpty() ||
        activeRetryMemos.isNotEmpty()

    val activeUndoBannerSlot: (@Composable () -> Unit)? = lastAutoRecordedBanner?.let { banner ->
        {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GnuCashGreen.copy(alpha = 0.18f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_recorded_undo_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "⚡ ${strings.autoRecordedBannerPrefix} (${(banner.confidence * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = IncomeGreen
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${banner.title} · ${
                                CurrencyUtils.formatCents(
                                    banner.amountCents,
                                    banner.currencyCode,
                                    strings.language.locale
                                )
                            }",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (banner.fromAccountName.isNotBlank() && banner.toAccountName.isNotBlank()) {
                            Text(
                                text = "${banner.fromAccountName} ➔ ${banner.toAccountName}",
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

    // Placed before SmartEntryDock so SmartEntryDock's calculator BackHandler intercepts first when calc is open.
    BackHandler(enabled = !showSyntaxSheet) {
        onBack()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GnuCashGreen)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .tactilePress(0.90f)
                            .testTag("smart_input_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isTurkish) "Geri" else "Back",
                            tint = Color.White
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.titleVoiceAi,
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (pendingProposals.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = pendingProposals.size.toString(),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { showSyntaxSheet = true },
                        modifier = Modifier
                            .tactilePress(0.90f)
                            .testTag("toggle_syntax_guide_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Code,
                            contentDescription = if (isTurkish) "Kısayol Rehberi" else "Syntax Guide",
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = onOpenParserSettings,
                        modifier = Modifier
                            .tactilePress(0.90f)
                            .testTag("open_parser_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = if (isTurkish) "Ayrıştırıcı Ayarları" else "Parser Settings",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        SmartEntryDock(
            accountMap = accountMap,
            externalDraftText = draftToInsert,
            focusTrigger = focusInputTrigger,
            pendingProposalsCount = pendingProposals.size,
            activeUndoBanner = activeUndoBannerSlot,
            onExternalDraftConsumed = { draftToInsert = null },
            onPreviewParse = onPreviewParse,
            onSuggest = onSuggest,
            onSubmitEntry = onAddVoiceMemo,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Instant Auto-Record Undo Banner
                if (activeUndoBannerSlot != null) {
                    item(key = "auto_recorded_undo_banner") {
                        Box(modifier = Modifier.animateItem(placementSpec = AlvetakMotion.itemPlacementSpring())) {
                            activeUndoBannerSlot()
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

                    // Sleek Elevated Batch Summary Card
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
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("batch_total_summary_card")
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isTurkish)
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
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IncomeGreen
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
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = GnuCashGreen,
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .height(48.dp)
                                            .tactilePress(0.95f)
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
                                            confirmBatchDenySelected = selectedCount in 1 until pendingProposals.size
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = ExpenseRed.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .weight(0.95f)
                                            .height(48.dp)
                                            .tactilePress(0.95f)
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
                            onDeny = { proposalToDeny = proposal },
                            modifier = Modifier.animateItem(placementSpec = AlvetakMotion.itemPlacementSpring())
                        )
                    }
                }

                // 3. ONLY ACTIVE FAILED/PENDING RETRY ITEMS
                if (activeRetryMemos.isNotEmpty()) {
                    item {
                        SectionLabelRow(
                            title = if (pendingMemosCount > 0) {
                                "${strings.dailyVoiceQueueHeader} · ${String.format(strings.pendingCountFormat, pendingMemosCount)}"
                            } else {
                                "${strings.dailyVoiceQueueHeader} (${activeRetryMemos.size})"
                            },
                            accentColor = ExpenseRed
                        )
                    }
                    items(activeRetryMemos, key = { it.id }) { memo ->
                        VoiceMemoQueueItem(
                            memo = memo,
                            onRetry = { onRetryFailedMemo(memo) },
                            onDelete = { memoToDelete = memo }
                        )
                    }
                } else if (!hasUpperContent) {
                    item {
                        VoiceStudioEmptyCard(
                            title = strings.emptyVoiceQueueTitle,
                            subtitle = strings.emptyVoiceQueueSubtitle,
                            isTurkish = isTurkish,
                            onOpenGuide = { showSyntaxSheet = true }
                        )
                    }
                }
            }
        }
    }

    memoToDelete?.let { memo ->
        AlvetakBottomSheet(
            onDismissRequest = { memoToDelete = null },
            title = if (isTurkish) "Girişi Sil" else "Delete Entry",
            titleIcon = Icons.Default.Delete,
            titleIconTint = ExpenseRed,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = { memoToDelete = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            onDeleteVoiceMemo(memo.id)
                            memoToDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.delete, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(
                text = if (isTurkish) {
                    "\"${memo.text}\" kaydını silmek istediğinizden emin misiniz?"
                } else {
                    "Are you sure you want to delete \"${memo.text}\"?"
                },
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    }

    proposalToDeny?.let { proposal ->
        AlvetakBottomSheet(
            onDismissRequest = { proposalToDeny = null },
            title = if (isTurkish) "Öneriyi Reddet" else "Discard Proposal",
            titleIcon = Icons.Default.Close,
            titleIconTint = ExpenseRed,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = { proposalToDeny = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            onDenyProposal(proposal.id)
                            proposalToDeny = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTurkish) "Reddet" else "Discard", fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(
                text = if (isTurkish) {
                    "\"${proposal.title}\" önerisini reddetmek istediğinizden emin misiniz?"
                } else {
                    "Are you sure you want to discard \"${proposal.title}\"?"
                },
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    }

    confirmBatchDenySelected?.let { onlySelected ->
        val count = if (onlySelected) pendingProposals.count { it.isSelected } else pendingProposals.size
        AlvetakBottomSheet(
            onDismissRequest = { confirmBatchDenySelected = null },
            title = if (isTurkish) "Önerileri Reddet" else "Discard Proposals",
            titleIcon = Icons.Default.Close,
            titleIconTint = ExpenseRed,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = { confirmBatchDenySelected = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            if (onlySelected) onDenySelected() else onDenyAll()
                            confirmBatchDenySelected = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTurkish) "Evet, Reddet" else "Discard", fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(
                text = if (isTurkish) {
                    "$count bekleyen öneriyi reddetmek istediğinizden emin misiniz?"
                } else {
                    "Are you sure you want to discard $count pending proposals?"
                },
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    }

    if (showSyntaxSheet) {
        val examples = remember(strings.language) { SmartLedgerParser.examplesFor(strings.language) }
        AlvetakBottomSheet(
            onDismissRequest = { showSyntaxSheet = false },
            title = if (isTurkish) "Kısayol Rehberi" else "Syntax Guide",
            subtitle = if (merchantRulesCount > 0) {
                if (isTurkish) "$merchantRulesCount öğrenilen kural aktif" else "$merchantRulesCount learned rules active"
            } else null,
            titleIcon = Icons.Default.Code,
            titleIconTint = MaterialTheme.colorScheme.primary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val legend = if (isTurkish) {
                    listOf(
                        Triple("@", "Kaynak", TransferBlue),
                        Triple("->", "Akış", MaterialTheme.colorScheme.primary),
                        Triple("#", "Hedef", IncomeGreen),
                        Triple("+", "Böl", MaterialTheme.colorScheme.primary),
                        Triple(":", "Yeni Kaynak", TransferBlue),
                        Triple(">", "Alt hesap", MaterialTheme.colorScheme.primary),
                        Triple("?", "Kalan", MaterialTheme.colorScheme.primary),
                        Triple("^", "Tarih", TransferBlue),
                        Triple("/", "Açıklama", GnuCashOrange),
                        Triple("//", "Not", MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                } else {
                    listOf(
                        Triple("@", "From", TransferBlue),
                        Triple("->", "Flow", MaterialTheme.colorScheme.primary),
                        Triple("#", "To", IncomeGreen),
                        Triple("+", "Split", MaterialTheme.colorScheme.primary),
                        Triple(":", "Next Source", TransferBlue),
                        Triple(">", "Path", MaterialTheme.colorScheme.primary),
                        Triple("?", "Rest", MaterialTheme.colorScheme.primary),
                        Triple("^", "Date", TransferBlue),
                        Triple("/", "Description", GnuCashOrange),
                        Triple("//", "Note", MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    legend.forEach { (sym, label, tint) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = sym,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tint
                                )
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Text(
                    text = if (isTurkish) "Denemek için bir örneğe dokun:" else "Tap any example to try it:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                examples.forEach { ex ->
                    Surface(
                        onClick = {
                            draftToInsert = ex.syntax
                            showSyntaxSheet = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun SectionLabelRow(
    title: String,
    accentColor: Color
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
    isTurkish: Boolean,
    onOpenGuide: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(GnuCashGreen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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
                onClick = onOpenGuide,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.testTag("empty_open_syntax_guide_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isTurkish) {
                            "2000 @kaynak -> 850 #hedef + ? #hedef2 : @kaynak2 -> 300 #hedef"
                        } else {
                            "2000 @from -> 850 #to + ? #to2 : @from2 -> 300 #to"
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
        VoiceMemoStatus.PENDING -> GnuCashOrange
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
