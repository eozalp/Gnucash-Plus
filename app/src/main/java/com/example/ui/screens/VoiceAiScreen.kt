package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ImportedModelInfo
import com.example.ai.LlmBackendChoice
import com.example.ai.LlmEngineState
import com.example.ai.VoiceCaptureController
import com.example.model.Account
import com.example.model.PendingAiProposal
import com.example.model.SupportedCurrencies
import com.example.model.VoiceMemo
import com.example.model.VoiceMemoStatus
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.runtime.LaunchedEffect
import com.example.ui.components.PushToTalkDock
import com.example.ui.dialogs.AccountDropdownPicker
import com.example.ui.dialogs.HuggingFaceModelsDialog
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.ForestGreenSecondary
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import com.example.ui.util.CurrencyUtils
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAiScreen(
    llmState: LlmEngineState,
    importedModel: ImportedModelInfo?,
    llmBackend: LlmBackendChoice,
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

    // SAF Model Importer (zero storage permissions needed!)
    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportModelUri(uri)
        }
    }

    // SpeechRecognizer controller bound to composable lifecycle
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

    // Runtime RECORD_AUDIO permission flow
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

    // Auto-start voice capture when launched directly from the Android Home Screen Widget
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

    // Reset hands-free flag once listening finishes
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Local LLM Wake/Sleep Engine Card
            item {
                Spacer(modifier = Modifier.height(8.dp))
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
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.confirmWidgetsHeader} (${pendingProposals.size})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ForestGreenPrimary,
                    letterSpacing = 0.8.sp
                )
            }
        }

        if (pendingProposals.isNotEmpty()) {
            // Batch Actions Bar
            item {
                val selectedCount = pendingProposals.count { it.isSelected }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = ForestGreenPrimary.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                if (selectedCount in 1 until pendingProposals.size) onAcceptSelected()
                                else onAcceptAll()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary),
                            modifier = Modifier.testTag("batch_accept_button")
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (selectedCount in 1 until pendingProposals.size)
                                    "${strings.acceptSelected} ($selectedCount)"
                                else
                                    "${strings.acceptAll} (${pendingProposals.size})"
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (selectedCount in 1 until pendingProposals.size) onDenySelected()
                                else onDenyAll()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ExpenseRed),
                            border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("batch_deny_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (selectedCount in 1 until pendingProposals.size)
                                    "${strings.denySelected} ($selectedCount)"
                                else
                                    strings.denyAll
                            )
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
        } else {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = ForestGreenPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = strings.noProposalsHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 4. DAILY VOICE QUEUE SECTION
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.dailyVoiceQueueHeader} (${String.format(strings.pendingCountFormat, pendingMemosCount)})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp
                )
                if (processedMemosCount > 0) {
                    TextButton(onClick = onClearProcessedMemos) {
                        Text(strings.clearProcessedMemos, fontSize = 12.sp)
                    }
                }
            }
        }

        if (voiceMemos.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(strings.emptyVoiceQueueTitle, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            strings.emptyVoiceQueueSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // Pinned Ergonomic Bottom Push-Speak-Release Dock (always under your thumb!)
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
            onDismiss = { showHfDialog = false },
            onDirectDownload = onDownloadHfModel
        )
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
    val isBusy = llmState is LlmEngineState.WakingUp || llmState is LlmEngineState.Processing || llmState is LlmEngineState.Importing

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = when (llmState) {
                is LlmEngineState.NoModel -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                is LlmEngineState.Error -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                is LlmEngineState.WakingUp, is LlmEngineState.Processing -> ForestGreenPrimary
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_llm_status_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val isDarkHero = llmState is LlmEngineState.WakingUp || llmState is LlmEngineState.Processing
            val primaryTextColor = if (isDarkHero) Color.White else MaterialTheme.colorScheme.onSurface
            val secondaryTextColor = if (isDarkHero) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant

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
                    val statusIcon = when (llmState) {
                        is LlmEngineState.NoModel -> Icons.Default.FolderOpen
                        is LlmEngineState.Importing -> Icons.Default.Memory
                        is LlmEngineState.Sleeping -> Icons.Default.Bedtime
                        is LlmEngineState.WakingUp, is LlmEngineState.Processing -> Icons.Default.AutoAwesome
                        is LlmEngineState.Error -> Icons.Default.ErrorOutline
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isDarkHero) Color.White.copy(alpha = 0.2f)
                                else ForestGreenPrimary.copy(alpha = 0.14f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = if (isDarkHero) GoldenCoin else ForestGreenPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column {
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
                            color = primaryTextColor
                        )
                        if (importedModel != null) {
                            Text(
                                text = "${importedModel.fileName} · ${importedModel.sizeReadable}",
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryTextColor,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (importedModel != null && !isBusy) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        LlmBackendChoice.entries.forEach { choice ->
                            FilterChip(
                                selected = llmBackend == choice,
                                onClick = { onSetBackend(choice) },
                                label = { Text(choice.label, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }

            // State-specific details & controls
            when (llmState) {
                is LlmEngineState.NoModel -> {
                    Text(
                        text = strings.llmNoModelHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor
                    )
                    Button(
                        onClick = onPickModel,
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_llm_model_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.llmImportButton)
                    }
                    OutlinedButton(
                        onClick = onOpenHfCatalog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_hf_models_button")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.hfModelsButton)
                    }
                }

                is LlmEngineState.Importing -> {
                    Text(
                        text = "${llmState.fileName} (${(llmState.progress * 100).toInt()}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor
                    )
                    LinearProgressIndicator(
                        progress = { llmState.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                    )
                    TextButton(
                        onClick = onCancelTransfer,
                        modifier = Modifier.testTag("cancel_model_download_button")
                    ) {
                        Text(strings.hfCancelDownload, color = ExpenseRed)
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onWakeAndProcess,
                            enabled = pendingMemosCount > 0,
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("wake_process_ai_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("${strings.llmWakeAndProcess} ($pendingMemosCount)")
                        }

                        OutlinedButton(
                            onClick = onPickModel,
                            modifier = Modifier.testTag("replace_model_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = strings.llmReplaceModelButton, modifier = Modifier.size(18.dp))
                        }

                        OutlinedButton(
                            onClick = onOpenHfCatalog,
                            modifier = Modifier.testTag("sleeping_hf_models_button")
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = strings.hfModelsButton, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                is LlmEngineState.WakingUp -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = GoldenCoin,
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = "${strings.llmLoadedBackend}: ${llmBackend.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryTextColor
                        )
                    }
                    OutlinedButton(
                        onClick = onPutToSleep,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.llmPutToSleep)
                    }
                }

                is LlmEngineState.Processing -> {
                    Text(
                        text = "“${llmState.currentMemoText}”",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = secondaryTextColor,
                        maxLines = 2
                    )
                    LinearProgressIndicator(
                        progress = {
                            if (llmState.totalCount > 0) llmState.currentIndex.toFloat() / llmState.totalCount.toFloat()
                            else 0f
                        },
                        color = GoldenCoin,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                    )
                    OutlinedButton(
                        onClick = onPutToSleep,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.llmPutToSleep)
                    }
                }

                is LlmEngineState.Error -> {
                    Text(
                        text = llmState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onPickModel,
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary)
                        ) {
                            Text(strings.llmReplaceModelButton)
                        }
                        OutlinedButton(onClick = onOpenHfCatalog) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("HF")
                        }
                        if (importedModel != null) {
                            TextButton(onClick = onPutToSleep) {
                                Text(strings.llmPutToSleep)
                            }
                            TextButton(onClick = onRemoveModel) {
                                Text(strings.llmRemoveModelButton, color = ExpenseRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfirmProposalWidget(
    proposal: PendingAiProposal,
    usableAccounts: List<Account>,
    accountMap: Map<String, Account>,
    ratesMap: Map<String, Double>,
    baseCurrency: String,
    onToggleSelect: () -> Unit,
    onUpdateProposal: (PendingAiProposal) -> Unit,
    onAccept: () -> Unit,
    onDeny: () -> Unit
) {
    val strings = LocalAppStrings.current
    var isEditing by remember(proposal.id) { mutableStateOf(false) }

    val fromAcc = accountMap[proposal.fromAccountId]
    val toAcc = accountMap[proposal.toAccountId]

    // Inline editor fields
    var editTitle by remember(proposal.id, proposal.title) { mutableStateOf(proposal.title) }
    var editAmount by remember(proposal.id, proposal.amountCents) {
        mutableStateOf(String.format(Locale.US, "%.2f", proposal.amountCents / 100.0))
    }
    var editCurrency by remember(proposal.id, proposal.currencyCode) { mutableStateOf(proposal.currencyCode) }
    var editFromId by remember(proposal.id, proposal.fromAccountId) { mutableStateOf(proposal.fromAccountId) }
    var editToId by remember(proposal.id, proposal.toAccountId) { mutableStateOf(proposal.toAccountId) }
    var editNote by remember(proposal.id, proposal.note) { mutableStateOf(proposal.note) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (proposal.isSelected) 1.5.dp else 1.dp,
            color = if (proposal.isSelected) ForestGreenPrimary else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confirm_widget_${proposal.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: Checkbox + Title + Amount + Confidence
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = proposal.isSelected,
                    onCheckedChange = { onToggleSelect() },
                    modifier = Modifier.testTag("proposal_checkbox_${proposal.id}")
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = proposal.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ForestGreenPrimary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "${strings.confidenceLabel}: ${(proposal.confidence * 100).toInt()}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ForestGreenPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = CurrencyUtils.formatCents(
                            proposal.amountCents,
                            proposal.currencyCode,
                            strings.language.locale
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = ForestGreenPrimary
                    )
                    if (!proposal.currencyCode.equals(baseCurrency, ignoreCase = true)) {
                        val convertedBase = CurrencyUtils.convertCents(
                            proposal.amountCents,
                            proposal.currencyCode,
                            baseCurrency,
                            ratesMap
                        )
                        Text(
                            text = "≈ ${CurrencyUtils.formatCents(convertedBase, baseCurrency, strings.language.locale)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Original spoken quote
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${strings.originalVoiceLabel} “${proposal.sourceText}”",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (proposal.reasoning.isNotBlank()) {
                        Text(
                            text = "${strings.aiReasoningLabel} ${proposal.reasoning}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Proposed Double-Entry Account Mapping
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fromAcc?.let { "${it.name} (${it.currency})" } ?: proposal.fromAccountId,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = ExpenseRed
                    )
                    Text("Credit (-)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(" ➔ ", fontWeight = FontWeight.Bold, color = ForestGreenPrimary)
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(
                        text = toAcc?.let { "${it.name} (${it.currency})" } ?: proposal.toAccountId,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = IncomeGreen
                    )
                    Text("Debit (+)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Inline Edit Expansion
            AnimatedVisibility(visible = isEditing) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider()

                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text(strings.titlePayeeLabel) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = editAmount,
                        onValueChange = { str ->
                            if (str.all { it.isDigit() || it == '.' || it == ',' }) {
                                editAmount = str
                            }
                        },
                        label = { Text("${strings.amountLabel} (${SupportedCurrencies.symbolFor(editCurrency)})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    // Currency Chips
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SupportedCurrencies.ALL.forEach { curr ->
                            FilterChip(
                                selected = editCurrency == curr.code,
                                onClick = { editCurrency = curr.code },
                                label = { Text("${curr.code} (${curr.symbol.trim()})", fontSize = 11.sp) }
                            )
                        }
                    }

                    AccountDropdownPicker(
                        label = strings.fromAccountLabel,
                        selectedAccountId = editFromId,
                        accounts = usableAccounts,
                        onAccountSelected = { editFromId = it }
                    )

                    AccountDropdownPicker(
                        label = strings.toAccountLabel,
                        selectedAccountId = editToId,
                        accounts = usableAccounts,
                        onAccountSelected = { editToId = it }
                    )

                    OutlinedTextField(
                        value = editNote,
                        onValueChange = { editNote = it },
                        label = { Text(strings.memoNoteLabel) },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2
                    )
                }
            }

            // Individual Actions Row: Deny / Edit Inline / Accept
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDeny,
                    modifier = Modifier.testTag("deny_proposal_${proposal.id}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = ExpenseRed, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.deny, color = ExpenseRed)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            if (isEditing) {
                                val parsed = editAmount.replace(',', '.').toDoubleOrNull() ?: 0.0
                                val updatedCents = (parsed * 100.0).roundToLong().coerceAtLeast(0L)
                                onUpdateProposal(
                                    proposal.copy(
                                        title = editTitle.trim().ifBlank { proposal.title },
                                        amountCents = updatedCents,
                                        currencyCode = editCurrency,
                                        fromAccountId = editFromId,
                                        toAccountId = editToId,
                                        note = editNote.trim()
                                    )
                                )
                            }
                            isEditing = !isEditing
                        },
                        modifier = Modifier.testTag("edit_proposal_${proposal.id}")
                    ) {
                        Icon(
                            if (isEditing) Icons.Default.Check else Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isEditing) strings.doneEditing else strings.editInline)
                    }

                    Button(
                        onClick = {
                            if (isEditing) {
                                val parsed = editAmount.replace(',', '.').toDoubleOrNull() ?: 0.0
                                val updatedCents = (parsed * 100.0).roundToLong().coerceAtLeast(0L)
                                val updated = proposal.copy(
                                    title = editTitle.trim().ifBlank { proposal.title },
                                    amountCents = updatedCents,
                                    currencyCode = editCurrency,
                                    fromAccountId = editFromId,
                                    toAccountId = editToId,
                                    note = editNote.trim()
                                )
                                onUpdateProposal(updated)
                                isEditing = false
                            }
                            onAccept()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary),
                        modifier = Modifier.testTag("accept_proposal_${proposal.id}")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.accept)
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
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_memo_${memo.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = memo.text,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusColor.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = statusLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = CurrencyUtils.formatDateTime(memo.createdAt, strings.language.locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!memo.errorMessage.isNullOrBlank()) {
                    Text(
                        text = memo.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = ExpenseRed
                    )
                }
            }

            if (memo.status == VoiceMemoStatus.FAILED) {
                IconButton(onClick = onRetry) {
                    Icon(Icons.Default.Refresh, contentDescription = "Retry", tint = ForestGreenPrimary)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
