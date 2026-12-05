package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.GiantWakePolicy
import com.example.ai.ImportedModelInfo
import com.example.ai.LlmBackendChoice
import com.example.ai.LlmEngineState
import com.example.ai.VoiceCaptureController
import com.example.model.Account
import com.example.model.PendingAiProposal
import com.example.model.VoiceMemo
import com.example.model.VoiceMemoStatus
import com.example.ui.components.ConfirmProposalWidget
import com.example.ui.components.PushToTalkDock
import com.example.ui.dialogs.HuggingFaceModelsDialog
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
import com.example.ui.util.CurrencyUtils
import com.example.ui.viewmodel.AutoRecordedToast

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAiScreen(
    llmState: LlmEngineState,
    importedModel: ImportedModelInfo?,
    llmBackend: LlmBackendChoice,
    savedHfToken: String = "",
    onSaveHfToken: (String) -> Unit = {},
    fastBrainEnabled: Boolean = true,
    onToggleFastBrain: (Boolean) -> Unit = {},
    giantWakePolicy: GiantWakePolicy = GiantWakePolicy.MANUAL_BATCH,
    merchantRulesCount: Int = 0,
    lastAutoRecordedBanner: AutoRecordedToast? = null,
    onUndoLastAutoRecorded: () -> Unit = {},
    onDismissAutoRecordedBanner: () -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    voiceMemos: List<VoiceMemo>,
    pendingProposals: List<PendingAiProposal>,
    flatAccounts: List<Account>,
    ratesMap: Map<String, Double>,
    baseCurrency: String,
    onImportModelUri: (Uri) -> Unit,
    onDownloadHfModel: (downloadUrl: String, fileName: String, hfToken: String?) -> Unit,
    onCancelModelTransfer: () -> Unit,
    onRemoveModel: () -> Unit,
    onSetLlmBackend: (LlmBackendChoice) -> Unit,
    onAddVoiceMemo: (String) -> Unit,
    onDeleteVoiceMemo: (String) -> Unit,
    onRetryFailedMemo: (VoiceMemo) -> Unit,
    onClearProcessedMemos: () -> Unit,
    onWakeAndProcess: () -> Unit,
    onPutToSleep: () -> Unit,
    onUpdateProposal: (PendingAiProposal) -> Unit,
    onToggleProposalSelection: (PendingAiProposal) -> Unit,
    onAcceptProposal: (PendingAiProposal) -> Unit,
    onDenyProposal: (String) -> Unit,
    onAcceptSelected: () -> Unit,
    onDenySelected: () -> Unit,
    onAcceptAll: () -> Unit,
    onDenyAll: () -> Unit,
    autoStartVoiceTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportModelUri(uri)
    }

    val voiceController = remember(context) {
        VoiceCaptureController(context) { transcript ->
            onAddVoiceMemo(transcript)
        }
    }
    DisposableEffect(voiceController) {
        onDispose { voiceController.destroy() }
    }
    val voiceState by voiceController.state.collectAsStateWithLifecycle()

    var isHandsFreeSession by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isHandsFreeSession = true
            voiceController.startListening(strings.language.bcp47)
        } else {
            Toast.makeText(context, strings.micPermissionNeeded, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(autoStartVoiceTrigger) {
        if (autoStartVoiceTrigger > 0) {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                isHandsFreeSession = true
                voiceController.startListening(strings.language.bcp47)
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    LaunchedEffect(voiceState.isListening, voiceState.isFinalizing) {
        if (!voiceState.isListening && !voiceState.isFinalizing) {
            isHandsFreeSession = false
        }
    }

    val pendingMemosCount = remember(voiceMemos) {
        voiceMemos.count { it.status == VoiceMemoStatus.PENDING }
    }
    val processedMemosCount = remember(voiceMemos) {
        voiceMemos.count { it.status == VoiceMemoStatus.PROCESSED }
    }
    val usableAccounts = remember(flatAccounts) { flatAccounts.filter { !it.isPlaceholder } }
    val accountMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }

    var showHfDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 0. Hybrid Brain Status Ribbon (Fast Brain ON/OFF + Learned Memory + Giant Policy)
            item {
                Surface(
                    onClick = onOpenAiSettings,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (fastBrainEnabled) MaterialTheme.colorScheme.outlineVariant
                        else ForestGreenPrimary.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hybrid_brain_ribbon")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (fastBrainEnabled) Icons.Default.Bolt else Icons.Default.Memory,
                                contentDescription = null,
                                tint = if (fastBrainEnabled) GoldenCoin else ForestGreenPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (fastBrainEnabled) {
                                    "${strings.fastBrainBadge} · ${strings.learnedMemoryBadgePrefix} $merchantRulesCount"
                                } else {
                                    strings.fastBrainDisabledBadge
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (fastBrainEnabled) ForestGreenPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                onClick = { onToggleFastBrain(!fastBrainEnabled) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (fastBrainEnabled) {
                                    GoldenCoin.copy(alpha = 0.2f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.testTag("voice_ribbon_fast_brain_toggle")
                            ) {
                                Text(
                                    text = if (fastBrainEnabled) "⚡ ON" else "⚡ OFF",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (fastBrainEnabled) ForestGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = strings.titleAiDiagnostics,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 0b. Instant Auto-Record Undo Banner
            if (lastAutoRecordedBanner != null) {
                item(key = "auto_recorded_undo_banner") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = IncomeGreen.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.45f)),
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
                                    text = "⚡ ${strings.autoRecordedBannerPrefix} (${(lastAutoRecordedBanner.confidence * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = IncomeGreen
                                )
                                Text(
                                    text = "${lastAutoRecordedBanner.title} · ${
                                        CurrencyUtils.formatCents(
                                            lastAutoRecordedBanner.amountCents,
                                            lastAutoRecordedBanner.currencyCode,
                                            strings.language.locale
                                        )
                                    }",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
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
                                    Icon(Icons.Default.Close, contentDescription = strings.close, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 1. Reimagined Local LLM Engine Hero Card
            item {
                LocalLlmStatusCard(
                    llmState = llmState,
                    importedModel = importedModel,
                    llmBackend = llmBackend,
                    pendingMemosCount = pendingMemosCount,
                    onPickModel = { modelPickerLauncher.launch(arrayOf("*/*")) },
                    onOpenHfCatalog = { showHfDialog = true },
                    onCancelTransfer = onCancelModelTransfer,
                    onRemoveModel = onRemoveModel,
                    onSetBackend = onSetLlmBackend,
                    onWakeAndProcess = onWakeAndProcess,
                    onPutToSleep = onPutToSleep
                )
            }

            // 2. CONFIRM WIDGETS SECTION (AI Proposals)
            if (pendingProposals.isNotEmpty()) {
                item {
                    SectionLabelRow(
                        title = "${strings.confirmWidgetsHeader} (${pendingProposals.size})",
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                }

                // Batch Review Ribbon with Live Grand Total & Per-Source Breakdown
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
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("batch_total_summary_card")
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (strings.language == com.example.ui.i18n.AppLanguage.TURKISH)
                                            "TOPLAM (${activeBatch.size} işlem)"
                                        else
                                            "TOTAL (${activeBatch.size} items)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (perSourceBreakdown.isNotBlank()) {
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
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = totalSummaryText,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (selectedCount in 1 until pendingProposals.size) onAcceptSelected()
                                        else onAcceptAll()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ForestGreenPrimary,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .height(46.dp)
                                        .testTag("batch_accept_button")
                                ) {
                                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (selectedCount in 1 until pendingProposals.size)
                                            "${strings.acceptSelected} ($selectedCount)"
                                        else
                                            "${strings.acceptAll} (${pendingProposals.size})",
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (selectedCount in 1 until pendingProposals.size) onDenySelected()
                                        else onDenyAll()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ExpenseRed),
                                    border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .height(46.dp)
                                        .testTag("batch_deny_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (selectedCount in 1 until pendingProposals.size)
                                            "${strings.denySelected} ($selectedCount)"
                                        else
                                            strings.denyAll
                                    )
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

            // 3. DAILY VOICE QUEUE SECTION
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabelRow(
                        title = "${strings.dailyVoiceQueueHeader} · ${String.format(strings.pendingCountFormat, pendingMemosCount)}",
                        accentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (processedMemosCount > 0) {
                        TextButton(onClick = onClearProcessedMemos) {
                            Text(strings.clearProcessedMemos, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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

        // Pinned Ergonomic Bottom Push-Speak-Release Cockpit
        PushToTalkDock(
            voiceState = voiceState,
            isHandsFreeSession = isHandsFreeSession,
            canWakeAi = llmState is LlmEngineState.Sleeping && importedModel != null,
            pendingMemosCount = pendingMemosCount,
            onCheckPermissionAndStart = {
                val hasPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPerm) {
                    isHandsFreeSession = false
                    voiceController.startListening(strings.language.bcp47)
                    true
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    false
                }
            },
            onReleaseDone = { voiceController.finishOnRelease() },
            onCancelListening = { voiceController.cancelListening() },
            onClearSavedBanner = { voiceController.clearSavedBanner() },
            onAddManualMemo = onAddVoiceMemo,
            onWakeAndProcess = onWakeAndProcess
        )
    }

    if (showHfDialog) {
        HuggingFaceModelsDialog(
            savedHfToken = savedHfToken,
            onSaveHfToken = onSaveHfToken,
            onDismiss = { showHfDialog = false },
            onDirectDownload = onDownloadHfModel
        )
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
                .width(4.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor)
        )
        Text(
            text = title,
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
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .border(2.dp, GoldenCoin.copy(alpha = 0.6f), CircleShape)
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
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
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
private fun LocalLlmStatusCard(
    llmState: LlmEngineState,
    importedModel: ImportedModelInfo?,
    llmBackend: LlmBackendChoice,
    pendingMemosCount: Int,
    onPickModel: () -> Unit,
    onOpenHfCatalog: () -> Unit,
    onCancelTransfer: () -> Unit,
    onRemoveModel: () -> Unit,
    onSetBackend: (LlmBackendChoice) -> Unit,
    onWakeAndProcess: () -> Unit,
    onPutToSleep: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isDarkHero = llmState is LlmEngineState.WakingUp || llmState is LlmEngineState.Processing
    val isBusy = isDarkHero || llmState is LlmEngineState.Importing

    val cardShape = RoundedCornerShape(24.dp)

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = when (llmState) {
                is LlmEngineState.Error -> MaterialTheme.colorScheme.errorContainer
                is LlmEngineState.WakingUp, is LlmEngineState.Processing -> DeepVaultDark
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = when (llmState) {
                is LlmEngineState.Error -> ExpenseRed.copy(alpha = 0.4f)
                is LlmEngineState.WakingUp, is LlmEngineState.Processing -> GoldShimmer.copy(alpha = 0.45f)
                is LlmEngineState.NoModel -> GoldenCoin.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDarkHero) 6.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_llm_status_card")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (isDarkHero) {
                Image(
                    painter = painterResource(id = R.drawable.img_vault_hero_bg_1796403067071),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            scaleX = 1.26f
                            scaleY = 1.26f
                            alpha = 0.45f
                        }
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    DeepVaultDark.copy(alpha = 0.85f),
                                    DeepVaultMid.copy(alpha = 0.58f),
                                    DeepVaultBright.copy(alpha = 0.45f)
                                )
                            )
                        )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val primaryTextColor = if (isDarkHero) Color.White else MaterialTheme.colorScheme.onSurface
                val secondaryTextColor = if (isDarkHero) Color.White.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        val statusIcon = when (llmState) {
                            is LlmEngineState.NoModel -> Icons.Default.CloudDownload
                            is LlmEngineState.Importing -> Icons.Default.Memory
                            is LlmEngineState.Sleeping -> Icons.Default.Bedtime
                            is LlmEngineState.WakingUp, is LlmEngineState.Processing -> Icons.Default.AutoAwesome
                            is LlmEngineState.Error -> Icons.Default.ErrorOutline
                        }
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    when {
                                        isDarkHero -> GoldShimmer.copy(alpha = 0.22f)
                                        llmState is LlmEngineState.Error -> ExpenseRed.copy(alpha = 0.16f)
                                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = when {
                                    isDarkHero -> GoldShimmer
                                    llmState is LlmEngineState.Error -> ExpenseRed
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (llmState) {
                                    is LlmEngineState.NoModel -> strings.llmStatusNoModel
                                    is LlmEngineState.Importing -> strings.llmStatusImporting
                                    is LlmEngineState.Sleeping -> strings.llmStatusSleeping
                                    is LlmEngineState.WakingUp -> strings.llmStatusWakingUp
                                    is LlmEngineState.Processing -> "${strings.llmStatusProcessing} (${llmState.currentIndex}/${llmState.totalCount})"
                                    is LlmEngineState.Error -> strings.llmStatusError
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = primaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (importedModel != null) {
                                Text(
                                    text = "${importedModel.fileName} · ${importedModel.sizeReadable}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = secondaryTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Compact segmented CPU / GPU toggle pill
                    if (importedModel != null && !isBusy) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(modifier = Modifier.padding(3.dp)) {
                                LlmBackendChoice.entries.forEach { choice ->
                                    val selected = llmBackend == choice
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (selected) ForestGreenPrimary else Color.Transparent)
                                            .clickable { onSetBackend(choice) }
                                            .padding(horizontal = 9.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = choice.label,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                when (llmState) {
                    is LlmEngineState.NoModel -> {
                        Text(
                            text = strings.llmNoModelHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryTextColor
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenHfCatalog,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("open_hf_models_button")
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.hfModelsButton, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onPickModel,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("import_llm_model_button")
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = strings.llmImportButton, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    is LlmEngineState.Importing -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = llmState.fileName,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${(llmState.progress * 100).toInt()}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { llmState.progress },
                            color = ForestGreenPrimary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = onCancelTransfer,
                                modifier = Modifier.testTag("cancel_model_download_button")
                            ) {
                                Text(strings.hfCancelDownload, color = ExpenseRed, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    is LlmEngineState.Sleeping -> {
                        Text(
                            text = strings.llmSleepingSubtext,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryTextColor
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onWakeAndProcess,
                                enabled = pendingMemosCount > 0,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("wake_process_ai_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${strings.llmWakeAndProcess} ($pendingMemosCount)",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = onOpenHfCatalog,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("sleeping_hf_models_button")
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = strings.hfModelsButton, modifier = Modifier.size(18.dp))
                            }

                            OutlinedButton(
                                onClick = onPickModel,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("replace_model_button")
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = strings.llmReplaceModelButton, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    is LlmEngineState.WakingUp -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = GoldShimmer,
                                    strokeWidth = 2.5.dp
                                )
                                Text(
                                    text = "${strings.llmLoadedBackend}: ${llmBackend.label}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = secondaryTextColor
                                )
                            }
                            OutlinedButton(
                                onClick = onPutToSleep,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f))
                            ) {
                                Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.llmPutToSleep, fontSize = 12.sp)
                            }
                        }
                    }

                    is LlmEngineState.Processing -> {
                        Text(
                            text = "“${llmState.currentMemoText}”",
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = secondaryTextColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = {
                                if (llmState.totalCount > 0) llmState.currentIndex.toFloat() / llmState.totalCount.toFloat()
                                else 0f
                            },
                            color = GoldShimmer,
                            trackColor = Color.White.copy(alpha = 0.22f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = onPutToSleep,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f))
                            ) {
                                Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.llmPutToSleep, fontSize = 12.sp)
                            }
                        }
                    }

                    is LlmEngineState.Error -> {
                        Text(
                            text = llmState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenHfCatalog,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Hugging Face", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onPickModel,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = strings.llmReplaceModelButton, modifier = Modifier.size(16.dp))
                            }
                            if (importedModel != null) {
                                TextButton(onClick = onRemoveModel) {
                                    Text(strings.delete, color = ExpenseRed, fontSize = 12.sp)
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

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    .size(10.dp)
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
                        shape = RoundedCornerShape(8.dp),
                        color = statusColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = statusLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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
                    val isGiantEscalation = memo.status == VoiceMemoStatus.PENDING
                    if (isGiantEscalation) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = GoldenCoin.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "🧠 ${strings.waitingForGiantBadge}: ${memo.errorMessage}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        Text(
                            text = memo.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = ExpenseRed
                        )
                    }
                }
            }

            if (memo.status == VoiceMemoStatus.FAILED) {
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
