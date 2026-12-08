package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.SmartAutocompleteResult
import com.example.ai.SmartLedgerParser
import com.example.ai.SmartParseResult
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.PendingAiProposal
import com.example.model.VoiceMemo
import com.example.model.VoiceMemoStatus
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.components.ConfirmProposalWidget
import com.example.ui.components.SmartEntryDock
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TransferBlue
import com.example.ui.theme.accountTypeChipAccent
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
    var autoSwitchKeyboard by rememberSaveable { mutableStateOf(true) }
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
    val usableAccounts = remember(flatAccounts) { flatAccounts.filter { !it.isPlaceholder && !it.isHidden } }
    val accountMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }

    val quickStartSources = remember(usableAccounts) {
        usableAccounts
            .filter { it.type == AccountType.ASSET || it.type == AccountType.LIABILITY }
            .sortedWith(compareByDescending<Account> { it.isFavorite }.thenBy { it.name.lowercase() })
    }
    val quickStartTargets = remember(usableAccounts) {
        usableAccounts
            .filter { it.type == AccountType.EXPENSE || it.type == AccountType.INCOME }
            .sortedWith(
                compareByDescending<Account> { it.isFavorite }
                    .thenBy { if (it.type == AccountType.EXPENSE) 0 else 1 }
                    .thenBy { it.name.lowercase() }
            )
    }

    val hasUpperContent = lastAutoRecordedBanner != null ||
        pendingProposals.isNotEmpty() ||
        activeRetryMemos.isNotEmpty()

    val activeUndoBannerSlot: (@Composable () -> Unit)? = lastAutoRecordedBanner?.let { banner ->
        {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = GnuCashGreen.copy(alpha = 0.18f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_recorded_undo_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val bannerHeadline = banner.title.ifBlank {
                            if (banner.fromAccountName.isNotBlank() && banner.toAccountName.isNotBlank()) {
                                "${banner.fromAccountName} → ${banner.toAccountName}"
                            } else {
                                banner.toAccountName.ifBlank { banner.fromAccountName }
                            }
                        }
                        Text(
                            text = "⚡ $bannerHeadline · ${
                                CurrencyUtils.formatCents(
                                    banner.amountCents,
                                    banner.currencyCode,
                                    strings.language.locale
                                )
                            }",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (banner.title.isNotBlank() && banner.fromAccountName.isNotBlank() && banner.toAccountName.isNotBlank()) {
                            Text(
                                text = "${banner.fromAccountName} → ${banner.toAccountName} (${(banner.confidence * 100).toInt()}%)",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onUndoLastAutoRecorded,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("auto_record_undo_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = strings.undoButton,
                                tint = ExpenseRed,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(strings.undoButton, color = ExpenseRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = onDismissAutoRecordedBanner,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = strings.close,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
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
                        .height(46.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("smart_input_back_button")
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
                            .padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = strings.titleVoiceAi,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (pendingProposals.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = GnuCashOrange
                            ) {
                                Text(
                                    text = pendingProposals.size.toString(),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    // Always-visible Auto-Keyboard Toggle right in the TopBar (zero wasted space in operator grid!)
                    Surface(
                        onClick = { autoSwitchKeyboard = !autoSwitchKeyboard },
                        shape = RoundedCornerShape(8.dp),
                        color = if (autoSwitchKeyboard) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.18f),
                        modifier = Modifier.testTag("auto_keyboard_toggle_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = if (isTurkish) "Otomatik Klavye" else "Auto Keyboard",
                                tint = if (autoSwitchKeyboard) GnuCashOrange else Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isTurkish) "Oto" else "Auto",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (autoSwitchKeyboard) Color.White else Color.White.copy(alpha = 0.65f)
                            )
                        }
                    }

                    IconButton(
                        onClick = { showSyntaxSheet = true },
                        modifier = Modifier.testTag("toggle_syntax_guide_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Code,
                            contentDescription = if (isTurkish) "Kısayol Rehberi" else "Syntax Guide",
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = onOpenParserSettings,
                        modifier = Modifier.testTag("open_parser_settings_button")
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
            autoSwitchKeyboard = autoSwitchKeyboard,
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
                    .padding(horizontal = 10.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. Instant Auto-Record Undo Banner
                if (activeUndoBannerSlot != null) {
                    item(key = "auto_recorded_undo_banner", contentType = "undo_banner") {
                        activeUndoBannerSlot()
                    }
                }

                // 2. CONFIRM PROPOSALS SECTION (Ultra-Compact Batch Bar + Dense Cards)
                if (pendingProposals.isNotEmpty()) {
                    item(key = "batch_total_summary", contentType = "batch_summary") {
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

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("batch_total_summary_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isTurkish) {
                                            "BEKLEYEN · ${activeBatch.size} İŞLEM"
                                        } else {
                                            "PENDING · ${activeBatch.size} ITEMS"
                                        },
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = totalSummaryText,
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IncomeGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (selectedCount in 1 until pendingProposals.size) onAcceptSelected()
                                        else onAcceptAll()
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = GnuCashGreen,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .testTag("batch_accept_button")
                                ) {
                                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (selectedCount in 1 until pendingProposals.size) {
                                            "${strings.acceptSelected} ($selectedCount)"
                                        } else {
                                            "${strings.acceptAll} (${pendingProposals.size})"
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }

                                Surface(
                                    onClick = {
                                        confirmBatchDenySelected = selectedCount in 1 until pendingProposals.size
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = ExpenseRed.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("batch_deny_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = strings.denyAll,
                                            tint = ExpenseRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(
                        items = pendingProposals,
                        key = { it.id },
                        contentType = { "confirm_proposal" }
                    ) { proposal ->
                        ConfirmProposalWidget(
                            proposal = proposal,
                            usableAccounts = usableAccounts,
                            accountMap = accountMap,
                            ratesMap = ratesMap,
                            baseCurrency = baseCurrency,
                            onToggleSelect = { onToggleProposalSelection(proposal) },
                            onUpdateProposal = onUpdateProposal,
                            onAccept = { onAcceptProposal(proposal) },
                            onDeny = { proposalToDeny = proposal }
                        )
                    }
                }

                // 3. ONLY ACTIVE FAILED/PENDING RETRY ITEMS
                if (activeRetryMemos.isNotEmpty()) {
                    item(key = "retry_header", contentType = "section_header") {
                        SectionLabelRow(
                            title = if (pendingMemosCount > 0) {
                                "${strings.dailyVoiceQueueHeader} · ${String.format(strings.pendingCountFormat, pendingMemosCount)}"
                            } else {
                                "${strings.dailyVoiceQueueHeader} (${activeRetryMemos.size})"
                            },
                            accentColor = ExpenseRed
                        )
                    }
                    items(
                        items = activeRetryMemos,
                        key = { it.id },
                        contentType = { "retry_memo" }
                    ) { memo ->
                        VoiceMemoQueueItem(
                            memo = memo,
                            onRetry = { onRetryFailedMemo(memo) },
                            onDelete = { memoToDelete = memo }
                        )
                    }
                } else if (!hasUpperContent) {
                    // Zero-Scroll Quick-Start Panel: 1-tap color-coded accounts + instant syntax examples (nothing hidden!)
                    item(key = "smart_quick_start_panel", contentType = "quick_start") {
                        SmartQuickStartPanel(
                            quickSources = quickStartSources,
                            quickTargets = quickStartTargets,
                            isTurkish = isTurkish,
                            onInsertDraft = { draftToInsert = it }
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
                        shape = RoundedCornerShape(10.dp),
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
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTurkish) "Reddet" else "Discard", fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            val proposalLabel = proposal.title.ifBlank {
                val fromN = accountMap[proposal.fromAccountId]?.name ?: ""
                val toN = accountMap[proposal.toAccountId]?.name ?: ""
                if (fromN.isNotBlank() && toN.isNotBlank()) "$fromN → $toN" else toN.ifBlank { fromN }
            }
            Text(
                text = if (isTurkish) {
                    "\"$proposalLabel\" önerisini reddetmek istediğinizden emin misiniz?"
                } else {
                    "Are you sure you want to discard \"$proposalLabel\"?"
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
                        shape = RoundedCornerShape(10.dp),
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
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    legend.forEach { (sym, label, tint) ->
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = sym,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tint
                                )
                                Text(
                                    text = label,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                examples.forEach { ex ->
                    Surface(
                        onClick = {
                            draftToInsert = ex.syntax
                            showSyntaxSheet = false
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = ex.syntax,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isTurkish) ex.descTr else ex.descEn,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

/**
 * Compact Quick-Start Panel shown in the idle upper viewport.
 * Uses sleek single-row horizontal strips for all source accounts, all target accounts,
 * and 1-tap syntax templates so the entire panel fits vertically even with the keyboard open.
 */
@Composable
private fun SmartQuickStartPanel(
    quickSources: List<Account>,
    quickTargets: List<Account>,
    isTurkish: Boolean,
    onInsertDraft: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (quickSources.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isTurkish) "KAYNAKTAN BAŞLA (@)" else "START FROM SOURCE (@)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(items = quickSources, key = { "qs_${it.id}" }) { acc ->
                        val accent = accountTypeChipAccent(acc.type)
                        val token = if (acc.name.contains(' ')) "@\"${acc.name}\" -> " else "@${acc.name} -> "
                        Surface(
                            onClick = { onInsertDraft(token) },
                            shape = RoundedCornerShape(7.dp),
                            color = accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = acc.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        if (quickTargets.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isTurkish) "HIZLI HEDEF (#)" else "QUICK TARGET (#)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(items = quickTargets, key = { "qt_${it.id}" }) { acc ->
                        val accent = accountTypeChipAccent(acc.type)
                        val token = if (acc.name.contains(' ')) "#\"${acc.name}\" " else "#${acc.name} "
                        Surface(
                            onClick = { onInsertDraft(token) },
                            shape = RoundedCornerShape(7.dp),
                            color = accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = acc.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        val starters = if (isTurkish) {
            listOf(
                "450 #market" to "Hızlı harcama",
                "2000 @banka -> 850 #elektrik + ? #kira" to "Böl + Kalan (?)",
                "@nakit -> 120 #kahve : @kart -> 300 #market" to "Çoklu kaynak (:)"
            )
        } else {
            listOf(
                "450 #groceries" to "Quick expense",
                "2000 @bank -> 850 #power + ? #rent" to "Split + Rest (?)",
                "@cash -> 120 #coffee : @card -> 300 #groceries" to "Multi-source (:)"
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (isTurkish) "ÖRNEK FORMÜLLER (DOKUN & DENE)" else "EXAMPLES (TAP TO TRY)",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(items = starters, key = { it.first }) { (formula, desc) ->
                    Surface(
                        onClick = { onInsertDraft(formula) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = desc,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = formula,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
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
    accentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(12.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor)
        )
        Text(
            text = title.uppercase(),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            letterSpacing = 0.8.sp
        )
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
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_memo_${memo.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = memo.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = statusColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = statusLabel,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = CurrencyUtils.formatDateTime(memo.createdAt, strings.language.locale),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!memo.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = memo.errorMessage,
                        fontSize = 10.5.sp,
                        color = ExpenseRed,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (memo.status == VoiceMemoStatus.FAILED) {
                IconButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("retry_memo_${memo.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = if (strings.language == AppLanguage.TURKISH) "Tekrar dene" else "Retry",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("delete_memo_${memo.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = strings.delete,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
