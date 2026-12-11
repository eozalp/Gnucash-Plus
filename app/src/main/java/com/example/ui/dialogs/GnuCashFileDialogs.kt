package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.importexport.ImportPhase
import com.example.data.local.LedgerBook
import com.example.data.repository.ExportFormat
import com.example.data.repository.ExportPhase
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashDarkBg
import com.example.ui.theme.GnuCashDarkCard
import com.example.ui.theme.GnuCashDarkDivider
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.LedgerExportState
import com.example.ui.viewmodel.LedgerImportState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenGnuCashFileDialog(
    fileName: String,
    activeBookName: String,
    onOpenAsLinkedBook: () -> Unit,
    onReplaceCurrentBook: () -> Unit,
    onMergeIntoCurrentBook: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "GnuCash Dosyasını Aç" else "Open GnuCash File",
        titleIcon = Icons.Default.FolderOpen,
        titleIconTint = MaterialTheme.colorScheme.primary,
        scrollable = true
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = fileName,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }

        Card(
            onClick = onOpenAsLinkedBook,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_file_as_linked_book")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (isTr) "Bağlı Defter Olarak Aç (Önerilen)" else "Mount as Linked Book (Recommended)",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (isTr) {
                        "Ayrı bir defter olarak bağlar (Cihaz, Drive, Nextcloud veya CX File Explorer SMB/WebDAV). Değişiklikler otomatik olarak dosyaya kaydedilir."
                    } else {
                        "Mounts as its own book (Device, Drive, Nextcloud, or CX File Explorer SMB/WebDAV) with transparent auto-save back to the file."
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
        }

        var confirmReplaceExpanded by remember { mutableStateOf(false) }
        var replaceApproved by remember { mutableStateOf(false) }

        Card(
            onClick = {
                confirmReplaceExpanded = !confirmReplaceExpanded
                if (!confirmReplaceExpanded) replaceApproved = false
            },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(
                1.dp,
                if (confirmReplaceExpanded) ExpenseRed.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_file_replace_book")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column {
                    Text(
                        text = if (isTr) "Mevcut Defterin Üzerine Yaz ($activeBookName)" else "Replace \"$activeBookName\" & Link",
                        fontWeight = FontWeight.SemiBold,
                        color = if (confirmReplaceExpanded) ExpenseRed else MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = if (isTr) "Aktif defteri temizler, bu dosyayı yükler ve bağlar." else "Replaces active book contents and links to this file.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (confirmReplaceExpanded) {
                    com.example.ui.components.DangerApprovalBox(
                        warningTitle = if (isTr) "Dikkat: Mevcut Defter Değiştirilecek" else "Warning: Active Book Will Be Replaced",
                        consequences = if (isTr) listOf(
                            "\"$activeBookName\" içindeki tüm hesaplar, işlemler, planlı kayıtlar ve kurlar bu dosyadaki kayıtlarla değiştirilecek.",
                            "İşlemden önce otomatik bir yerel güvenlik yedeği (PRE_IMPORT) alınır."
                        ) else listOf(
                            "All accounts, transactions, scheduled entries, and rates in \"$activeBookName\" will be replaced by this file.",
                            "An automatic local safety backup (PRE_IMPORT) is saved first."
                        ),
                        approvalLabel = if (isTr) "Mevcut defterin üzerine yazılmasını onaylıyorum" else "I understand and approve replacing the current book",
                        approved = replaceApproved,
                        onApprovedChange = { replaceApproved = it }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {
                            confirmReplaceExpanded = false
                            replaceApproved = false
                        }) {
                            Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onReplaceCurrentBook,
                            enabled = replaceApproved,
                            colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("confirm_open_file_replace_book")
                        ) {
                            Text(if (isTr) "Onayla ve Değiştir" else "Confirm Replace", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Card(
            onClick = onMergeIntoCurrentBook,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_file_merge_book")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (isTr) "Mevcut Defterle Birleştir" else "Merge into Current Book",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (isTr) "Mevcut kayıtları silmeden hesap ve işlemleri ekler." else "Appends accounts and transactions without erasing current data.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ExportGnuCashDialog(
    activeBook: LedgerBook,
    lastExportTimestampMs: Long,
    newTransactionsSinceLastExport: Int,
    onSaveToLinkedDrive: () -> Unit,
    onLaunchSaveAs: (format: ExportFormat, incrementalOnly: Boolean) -> Unit,
    onShareInteractiveHtml: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    var selectedFormat by remember { mutableStateOf(ExportFormat.GNUCASH_GZIP) }
    var incrementalOnly by remember { mutableStateOf(false) }

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "Kaydet / Dışa Aktar" else "Save / Export Ledger",
        titleIcon = Icons.Default.CloudUpload,
        titleIconTint = MaterialTheme.colorScheme.primary,
        scrollable = true
    ) {
        if (activeBook.isLinkedToFile) {
            Button(
                onClick = {
                    onDismiss()
                    onSaveToLinkedDrive()
                },
                colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("export_save_to_linked_drive")
            ) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isTr) {
                        "Bağlı Dosyaya Kaydet (${activeBook.linkedFileName ?: "Dosya"})"
                    } else {
                        "Save to ${activeBook.linkedFileName ?: "Mounted File"}"
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            text = if (isTr) "Format (GnuCash Masaüstü & Android uyumlu)" else "Format (100% GnuCash Desktop & Android compatible)",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ExportFormat.entries.forEach { fmt ->
                FilterChip(
                    selected = selectedFormat == fmt,
                    onClick = { selectedFormat = fmt },
                    colors = chipColors,
                    label = { Text(fmt.shortLabel, fontSize = 12.sp) },
                    modifier = Modifier.testTag("export_format_${fmt.name.lowercase()}")
                )
            }
        }

        if (lastExportTimestampMs > 0L) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !incrementalOnly,
                    onClick = { incrementalOnly = false },
                    colors = chipColors,
                    label = { Text(strings.exportScopeFull, fontSize = 12.sp) },
                    modifier = Modifier.testTag("export_scope_full")
                )
                FilterChip(
                    selected = incrementalOnly,
                    onClick = { incrementalOnly = true },
                    colors = chipColors,
                    label = { Text("${strings.exportScopeIncremental} ($newTransactionsSinceLastExport)", fontSize = 12.sp) },
                    modifier = Modifier.testTag("export_scope_incremental")
                )
            }
        }

        Button(
            onClick = {
                onDismiss()
                onShareInteractiveHtml()
            },
            colors = ButtonDefaults.buttonColors(containerColor = GnuCashOrange, contentColor = Color.White),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("export_share_interactive_html_button")
        ) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isTr) "İnteraktif Raporu Paylaş (.html)" else "Share Interactive Ledger (.html)",
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        OutlinedButton(
            onClick = {
                onDismiss()
                onLaunchSaveAs(selectedFormat, incrementalOnly)
            },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("export_save_to_file_button")
        ) {
            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isTr) "Cihaz / Ağ / Bulut'a Kaydet..." else "Save to Device / Network / Cloud...",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerTransferProgressDialogs(
    ledgerImportState: LedgerImportState,
    ledgerExportState: LedgerExportState,
    onClearImportState: () -> Unit,
    onClearExportState: () -> Unit,
    onSaveCopyToDrive: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH

    when (val state = ledgerImportState) {
        is LedgerImportState.Idle -> Unit
        is LedgerImportState.Importing -> {
            val pct = (state.progress * 100f).toInt().coerceIn(0, 100)
            val phaseLabel = when (state.phase) {
                ImportPhase.READING -> strings.importPhaseReading
                ImportPhase.PARSING -> strings.importPhaseParsing
                ImportPhase.SAVING -> strings.importPhaseSaving
            }
            val elapsedSec = String.format(Locale.US, "%.1f", state.elapsedMs / 1000.0)
            AlertDialog(
                onDismissRequest = {},
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.importLedgerTitle, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            text = "$pct%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(phaseLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0.02f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                        val countsLine = if (isTr) {
                            "${state.accountsCount} hesap · ${state.transactionsCount} işlem · ${state.splitsCount} kayıt"
                        } else {
                            "${state.accountsCount} accounts · ${state.transactionsCount} txns · ${state.splitsCount} splits"
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(countsLine, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${elapsedSec}s", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                confirmButton = {}
            )
        }
        is LedgerImportState.Success -> {
            val s = state.summary
            val durStr = formatDuration(s.durationMs, strings.language)
            val summaryText = if (isTr) {
                "Format: ${s.formatLabel}\n• Hesaplar: ${s.accountsImported}\n• İşlemler: ${s.transactionsImported}\n• Kayıtlar: ${s.splitsImported}\n• Süre: $durStr"
            } else {
                "Format: ${s.formatLabel}\n• Accounts: ${s.accountsImported}\n• Transactions: ${s.transactionsImported}\n• Splits: ${s.splitsImported}\n• Duration: $durStr"
            }
            AlvetakBottomSheet(
                onDismissRequest = onClearImportState,
                title = strings.importSuccessTitle,
                titleIcon = Icons.Default.CheckCircle,
                titleIconTint = IncomeGreen,
                footer = {
                    Button(
                        onClick = onClearImportState,
                        colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(strings.close, fontWeight = FontWeight.Bold)
                    }
                }
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = summaryText,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
        is LedgerImportState.Error -> {
            AlvetakBottomSheet(
                onDismissRequest = onClearImportState,
                title = strings.importFailedTitle,
                titleIcon = Icons.Default.FolderOpen,
                titleIconTint = ExpenseRed,
                footer = {
                    Button(
                        onClick = onClearImportState,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(strings.close, fontWeight = FontWeight.Bold)
                    }
                }
            ) {
                Text(state.message, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
            }
        }
    }

    when (val exp = ledgerExportState) {
        is LedgerExportState.Idle -> Unit
        is LedgerExportState.Exporting -> {
            val pct = (exp.progress * 100f).toInt().coerceIn(0, 100)
            val phaseLabel = when (exp.phase) {
                ExportPhase.LOADING -> strings.exportPhaseLoading
                ExportPhase.WRITING -> strings.exportPhaseWriting
                ExportPhase.FINALIZING -> strings.exportPhaseFinalizing
            }
            val elapsedSec = String.format(Locale.US, "%.1f", exp.elapsedMs / 1000.0)
            AlertDialog(
                onDismissRequest = {},
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(exp.format.shortLabel, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("$pct%", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(phaseLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        LinearProgressIndicator(
                            progress = { exp.progress.coerceIn(0.02f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (exp.totalItems > 0) "${exp.itemsWritten} / ${exp.totalItems}" else "...",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text("${elapsedSec}s", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                confirmButton = {}
            )
        }
        is LedgerExportState.Success -> {
            val s = exp.summary
            val sizeStr = formatByteSize(s.bytesWritten)
            val durStr = formatDuration(s.durationMs, strings.language)
            val summaryText = if (isTr) {
                "Format: ${s.format.shortLabel}\n• Hesaplar: ${s.accountsExported}\n• İşlemler: ${s.transactionsExported}\n• Boyut: $sizeStr · $durStr"
            } else {
                "Format: ${s.format.shortLabel}\n• Accounts: ${s.accountsExported}\n• Transactions: ${s.transactionsExported}\n• Size: $sizeStr · $durStr"
            }
            AlvetakBottomSheet(
                onDismissRequest = onClearExportState,
                title = strings.exportSuccessTitle,
                titleIcon = Icons.Default.CheckCircle,
                titleIconTint = IncomeGreen,
                footer = {
                    Button(
                        onClick = onClearExportState,
                        colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(strings.close, fontWeight = FontWeight.Bold)
                    }
                }
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = summaryText,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
        is LedgerExportState.Error -> {
            AlvetakBottomSheet(
                onDismissRequest = onClearExportState,
                title = strings.exportFailedTitle,
                titleIcon = Icons.Default.CloudUpload,
                titleIconTint = ExpenseRed,
                footer = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = onClearExportState,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = strings.close,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (exp.needsSaveAs) {
                            Button(
                                onClick = {
                                    onClearExportState()
                                    onSaveCopyToDrive()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1.4f)
                            ) {
                                Text(
                                    text = if (isTr) "Kopya Kaydet" else "Save Copy",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            ) {
                Text(exp.message, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
            }
        }
    }
}

private fun formatDuration(durationMs: Long, language: AppLanguage): String {
    return if (durationMs < 1000L) {
        "${durationMs} ms"
    } else {
        val sec = String.format(Locale.US, "%.2f", durationMs / 1000.0)
        if (language == AppLanguage.TURKISH) "$sec sn" else "${sec}s"
    }
}

private fun formatByteSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
