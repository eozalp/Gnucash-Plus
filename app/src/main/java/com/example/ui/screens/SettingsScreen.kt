package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.backup.BackupSnapshot
import com.example.data.backup.LedgerIntegrityReport
import com.example.data.git.GitRepoStats
import com.example.data.local.LedgerBook
import com.example.data.local.LinkedStorageKind
import com.example.model.CurrencyInfo
import com.example.model.ExchangeRate
import com.example.model.SupportedCurrencies
import com.example.ui.dialogs.CreateCurrencySheet
import com.example.ui.dialogs.ManualExchangeRatesSheet
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GnuCashDarkCardElevated
import com.example.ui.theme.GnuCashDarkDivider
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.util.CurrencyUtils
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    activeBook: LedgerBook,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    ledgerCurrency: String,
    viewCurrency: String,
    onViewCurrencyChange: (String) -> Unit,
    inputCurrency: String,
    onInputCurrencyChange: (String) -> Unit,
    allCurrencies: List<CurrencyInfo>,
    ratesMap: Map<String, Double>,
    exchangeRates: List<ExchangeRate>,
    onUpdateManualRatesRelativeToLedger: (Map<String, Double>) -> Unit,
    onCreateCustomCurrency: (code: String, symbol: String, name: String, rateToLedger: Double) -> Result<CurrencyInfo>,
    onDeleteCustomCurrency: (String) -> Unit,
    isFetchingLiveRates: Boolean = false,
    lastFxSyncInfo: String? = null,
    fxSyncError: String? = null,
    onFetchLiveRates: () -> Unit = {},
    onOpenAiDiagnostics: () -> Unit = {},
    onOpenFilePicker: () -> Unit,
    onOpenExportDialog: () -> Unit,
    onSaveToLinkedDrive: () -> Unit,
    onReloadFromLinkedDrive: () -> Unit,
    onUnlinkDriveFile: () -> Unit,
    isAutoSyncing: Boolean = false,
    autoSyncError: String? = null,
    onToggleAutoSync: (Boolean) -> Unit = {},
    localBackups: List<BackupSnapshot> = emptyList(),
    integrityReport: LedgerIntegrityReport? = null,
    isBackupBusy: Boolean = false,
    onCreateManualBackup: () -> Unit = {},
    onOpenLocalBackups: () -> Unit = {},
    gitStats: GitRepoStats = GitRepoStats(),
    onOpenGitHistory: () -> Unit = {},
    hasPin: Boolean,
    onSetPin: (String?) -> Unit,
    onResetData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTr = currentLanguage == AppLanguage.TURKISH
    val context = LocalContext.current

    var showPinDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showRatesDialog by remember { mutableStateOf(false) }
    var showCreateCurrencyDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Network-Transparent Mounted Ledger File Card (Local / Drive / Nextcloud / CX File Explorer SMB-WebDAV)
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isTr) "BAĞLI DEFTER DOSYASI (YEREL / AĞ / BULUT)" else "MOUNTED LEDGER FILE (LOCAL / NETWORK / CLOUD)",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                val compactButtonPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (activeBook.isLinkedToFile) {
                        val syncStamp = remember(activeBook.lastSyncedAt, currentLanguage) {
                            if (activeBook.lastSyncedAt > 0L) {
                                SimpleDateFormat("dd MMM HH:mm", strings.language.locale)
                                    .format(Date(activeBook.lastSyncedAt))
                            } else ""
                        }
                        val (storageIcon, storageBadge) = when (activeBook.storageKind) {
                            LinkedStorageKind.LOCAL_DEVICE -> Icons.Default.PhoneAndroid to (if (isTr) "Cihaz" else "Device")
                            LinkedStorageKind.GOOGLE_DRIVE -> Icons.Default.CloudDone to "Google Drive"
                            LinkedStorageKind.NETWORK_MOUNT -> Icons.Default.Lan to (if (isTr) "Ağ / Mount" else "Network Mount")
                            LinkedStorageKind.CLOUD_PROVIDER -> Icons.Default.CloudDone to (if (isTr) "Bulut" else "Cloud")
                            LinkedStorageKind.UNKNOWN -> Icons.Default.FolderOpen to (if (isTr) "Dosya" else "File")
                        }
                        val statusColor = when {
                            !autoSyncError.isNullOrBlank() -> ExpenseRed
                            isAutoSyncing -> Color(0xFF42A5F5)
                            activeBook.hasUnsyncedChanges -> GnuCashOrange
                            else -> IncomeGreen
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isAutoSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF42A5F5)
                                    )
                                } else {
                                    Icon(
                                        imageVector = storageIcon,
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = activeBook.linkedFileName ?: "ledger.gnucash",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            color = statusColor.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = storageBadge,
                                                color = statusColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = when {
                                            isAutoSyncing ->
                                                if (isTr) "Dosyaya otomatik kaydediliyor…" else "Auto-saving to mounted file…"
                                            activeBook.hasUnsyncedChanges ->
                                                if (isTr) "Kaydedilmemiş yerel değişiklikler var" else "Unsaved local changes"
                                            syncStamp.isNotBlank() ->
                                                if (isTr) "Güncel · $syncStamp" else "Synced · $syncStamp"
                                            else ->
                                                if (isTr) "Bağlı GnuCash dosyası" else "Mounted GnuCash file"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = statusColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onUnlinkDriveFile,
                                modifier = Modifier.testTag("settings_unlink_drive")
                            ) {
                                Icon(
                                    Icons.Default.LinkOff,
                                    contentDescription = if (isTr) "Bağlantıyı Kaldır" else "Unmount",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (!autoSyncError.isNullOrBlank()) {
                            Surface(
                                color = ExpenseRed.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = autoSyncError,
                                    fontSize = 11.sp,
                                    color = Color(0xFFFFCDD2),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // Transparent Auto-Save Switch (Local / Drive / CX File Explorer SMB-WebDAV-SFTP)
                        Surface(
                            color = GnuCashDarkCardElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GnuCashDarkDivider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isTr) "Otomatik Kaydet (Şeffaf Senkron)" else "Auto-Save to Mounted File",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isTr) {
                                            "Değişiklikleri bağlı dosyaya arka planda güvenle yazar"
                                        } else {
                                            "Silently writes edits back with conflict protection"
                                        },
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = activeBook.autoSyncEnabled,
                                    onCheckedChange = onToggleAutoSync,
                                    modifier = Modifier.testTag("settings_auto_sync_switch")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onSaveToLinkedDrive,
                                colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = compactButtonPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_save_to_drive")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isTr) "Kaydet" else "Save",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onReloadFromLinkedDrive,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = compactButtonPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_reload_from_drive")
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isTr) "Yenile" else "Reload",
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (isTr) {
                                "Cihaz, Google Drive, Nextcloud veya CX File Explorer (SMB/WebDAV/SFTP) üzerindeki herhangi bir .gnucash dosyasını şeffaf olarak bağlayıp doğrudan düzenleyin."
                            } else {
                                "Mount any .gnucash file from Device, Google Drive, Nextcloud, or CX File Explorer (SMB/WebDAV/SFTP) and edit it transparently."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenFilePicker,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = compactButtonPadding,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_gnucash_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTr) "Dosya Bağla" else "Mount File",
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenExportDialog,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = compactButtonPadding,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_button")
                        ) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTr) "Dışa Aktar" else "Export",
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 1b. Data Safety, Integrity & Rolling Local Backups
        item {
            Text(
                text = if (isTr) "VERİ GÜVENLİĞİ VE YEREL YEDEKLER" else "DATA SAFETY & LOCAL BACKUPS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val healthy = integrityReport?.isHealthy != false
                    val statusTint = if (healthy) IncomeGreen else GnuCashOrange
                    val latestBackupStamp = remember(localBackups.firstOrNull()?.timestampMs, currentLanguage) {
                        localBackups.firstOrNull()?.let { snap ->
                            SimpleDateFormat("dd MMM HH:mm", strings.language.locale)
                                .format(Date(snap.timestampMs))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (healthy) Icons.Default.VerifiedUser else Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val titleLine = if (integrityReport != null) {
                                if (healthy) {
                                    if (isTr) "Defter Sağlıklı · ${integrityReport.accountCount} hesap · ${integrityReport.transactionCount} işlem"
                                    else "Healthy · ${integrityReport.accountCount} accounts · ${integrityReport.transactionCount} txns"
                                } else {
                                    if (isTr) "Bütünlük Uyarısı (${integrityReport.unbalancedTransactionCount} dengesiz · ${integrityReport.orphanedSplitCount} yetim)"
                                    else "Integrity Alert (${integrityReport.unbalancedTransactionCount} unbalanced · ${integrityReport.orphanedSplitCount} orphaned)"
                                }
                            } else {
                                if (isTr) "Otomatik Koruma Aktif" else "Automatic Protection Active"
                            }
                            Text(
                                text = titleLine,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitleLine = if (localBackups.isNotEmpty() && latestBackupStamp != null) {
                                if (isTr) "${localBackups.size} doğrulanmış yerel yedek · Son: $latestBackupStamp"
                                else "${localBackups.size} verified local snapshots · Latest: $latestBackupStamp"
                            } else {
                                if (isTr) "Dosya kaydı, içe aktarma ve günlük otomatik yedekleme açık"
                                else "Auto-snapshots before file save, import & daily"
                            }
                            Text(
                                text = subtitleLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (healthy) MaterialTheme.colorScheme.onSurfaceVariant else GnuCashOrange
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onCreateManualBackup,
                            enabled = !isBackupBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_backup_now")
                        ) {
                            if (isBackupBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTr) "Yedekle" else "Backup",
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenLocalBackups,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_backups")
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTr) "Yedekler (${localBackups.size})" else "Restore (${localBackups.size})",
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Git-style Semantic Diff Trail row (lightweight commit log + 1-tap revert)
                    val journalKb = if (gitStats.journalSizeBytes < 1024L) {
                        "${gitStats.journalSizeBytes} B"
                    } else {
                        String.format(java.util.Locale.US, "%.1f KB", gitStats.journalSizeBytes / 1024.0)
                    }
                    Surface(
                        color = GnuCashDarkCardElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GnuCashDarkDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenGitHistory() }
                            .testTag("settings_open_git_history")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountTree,
                                contentDescription = null,
                                tint = if (gitStats.chainValid) IncomeGreen else GnuCashOrange,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (isTr) "Değişiklik Günlüğü (Diff Trail)" else "Diff Trail (Git Log)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (activeBook.isLinkedToFile && gitStats.aheadCommitCount > 0) {
                                        Surface(
                                            color = GnuCashOrange.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "+${gitStats.aheadCommitCount}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = GnuCashOrange,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = buildString {
                                        if (gitStats.headHashShort.isNotBlank()) {
                                            append("#${gitStats.headHashShort} · ")
                                        }
                                        append(
                                            if (isTr) "${gitStats.commitCount} kayıt · $journalKb"
                                            else "${gitStats.commitCount} commits · $journalKb"
                                        )
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. Language Preferences
        item {
            Text(
                text = strings.preferencesHeader,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = ForestGreenPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.languageLabel, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = currentLanguage == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang.nativeLabel) },
                                modifier = Modifier.testTag("lang_${lang.code}")
                            )
                        }
                    }
                }
            }
        }

        // 3. Currencies (Locked Ledger Currency + Independent View & Input Currencies + Manual Rates)
        item {
            Text(
                text = if (isTr) "PARA BİRİMLERİ VE DÖVİZ KURLARI" else "CURRENCIES & EXCHANGE RATES",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // 3a. Locked Ledger Default Currency
                    val ledgerInfo = SupportedCurrencies.byCode(ledgerCurrency)
                    Surface(
                        color = GnuCashDarkCardElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GnuCashDarkDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_ledger_currency_locked")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = GnuCashOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = if (isTr) "Defter Para Birimi (Kilitli)" else "Ledger Default Currency (Locked)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = if (isTr) {
                                            "Defter başına bir kez belirlenir · GnuCash uyumlu"
                                        } else {
                                            "Set once per ledger book · GnuCash compatible"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                color = GnuCashOrange.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, GnuCashOrange.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "${ledgerInfo.code} (${ledgerInfo.symbol.trim()})",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = GnuCashOrange,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // 3b. View Currency Dropdown (Read-time auto conversion)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Visibility, contentDescription = null, tint = ForestGreenPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isTr) "Görüntüleme Para Birimi" else "View Currency",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        var viewExpanded by remember { mutableStateOf(false) }
                        val viewInfo = SupportedCurrencies.byCode(viewCurrency)
                        val viewDisplay = "${viewInfo.code} (${viewInfo.symbol.trim()}) - ${
                            if (isTr) viewInfo.nameTr else viewInfo.nameEn
                        }"

                        ExposedDropdownMenuBox(
                            expanded = viewExpanded,
                            onExpandedChange = { viewExpanded = !viewExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = viewDisplay,
                                onValueChange = {},
                                readOnly = true,
                                supportingText = {
                                    Text(
                                        text = if (isTr) {
                                            "Okurken tüm bakiyeler ve raporlar otomatik çevrilir"
                                        } else {
                                            "Balances & reports automatically convert on read"
                                        },
                                        fontSize = 11.sp
                                    )
                                },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = viewExpanded) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                    .fillMaxWidth()
                                    .testTag("settings_view_currency")
                            )
                            ExposedDropdownMenu(
                                expanded = viewExpanded,
                                onDismissRequest = { viewExpanded = false }
                            ) {
                                allCurrencies.forEach { curr ->
                                    val customSuffix = if (curr.isCustom) {
                                        if (isTr) " · Özel" else " · Custom"
                                    } else ""
                                    val label = "${curr.code} (${curr.symbol.trim()}) - ${
                                        if (isTr) curr.nameTr else curr.nameEn
                                    }$customSuffix"
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            onViewCurrencyChange(curr.code)
                                            viewExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 3c. Input Currency Dropdown (Write-time auto conversion)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Edit, contentDescription = null, tint = GnuCashOrange, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isTr) "Giriş Para Birimi" else "Input Currency",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        var inputExpanded by remember { mutableStateOf(false) }
                        val inputInfo = SupportedCurrencies.byCode(inputCurrency)
                        val inputDisplay = "${inputInfo.code} (${inputInfo.symbol.trim()}) - ${
                            if (isTr) inputInfo.nameTr else inputInfo.nameEn
                        }"

                        ExposedDropdownMenuBox(
                            expanded = inputExpanded,
                            onExpandedChange = { inputExpanded = !inputExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = inputDisplay,
                                onValueChange = {},
                                readOnly = true,
                                supportingText = {
                                    Text(
                                        text = if (isTr) {
                                            "Girilen tutarlar kaydedilirken hesabın para birimine otomatik çevrilir"
                                        } else {
                                            "Entered amounts automatically convert to account currency on save"
                                        },
                                        fontSize = 11.sp
                                    )
                                },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = inputExpanded) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                    .fillMaxWidth()
                                    .testTag("settings_input_currency")
                            )
                            ExposedDropdownMenu(
                                expanded = inputExpanded,
                                onDismissRequest = { inputExpanded = false }
                            ) {
                                allCurrencies.forEach { curr ->
                                    val customSuffix = if (curr.isCustom) {
                                        if (isTr) " · Özel" else " · Custom"
                                    } else ""
                                    val label = "${curr.code} (${curr.symbol.trim()}) - ${
                                        if (isTr) curr.nameTr else curr.nameEn
                                    }$customSuffix"
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            onInputCurrencyChange(curr.code)
                                            inputExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = GnuCashDarkDivider, thickness = 0.75.dp)

                    // 3d. Exchange Rates relative to locked ledgerCurrency + Custom Currency Manager
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.CurrencyExchange, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.exchangeRatesHeader, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        TextButton(
                            onClick = { showRatesDialog = true },
                            modifier = Modifier.testTag("edit_rates_button")
                        ) {
                            Text(strings.editRatesButton, color = GnuCashOrange, fontWeight = FontWeight.Bold)
                        }
                    }

                    val quotedCurrencies = allCurrencies.filterNot {
                        it.code.equals(ledgerCurrency, ignoreCase = true)
                    }
                    quotedCurrencies.forEach { curr ->
                        val relRate = CurrencyUtils.rateRelativeTo(curr.code, ledgerCurrency, ratesMap)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "1 ${curr.code}",
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                                if (curr.isCustom) {
                                    Surface(
                                        color = GnuCashOrange.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (isTr) "Özel" else "Custom",
                                            color = GnuCashOrange,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = CurrencyUtils.formatRate(relRate, ledgerCurrency, strings.language.locale),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = ForestGreenPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showCreateCurrencyDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_custom_currency_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isTr) "Birim Ekle" else "New Currency",
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onFetchLiveRates,
                            enabled = !isFetchingLiveRates,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fetch_live_rates_button")
                        ) {
                            if (isFetchingLiveRates) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isTr) "Güncelleniyor" else "Updating",
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isTr) "Canlı Kur" else "Live Rates",
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (!lastFxSyncInfo.isNullOrBlank()) {
                        Text(
                            text = "✓ $lastFxSyncInfo",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = IncomeGreen
                        )
                    }
                    if (!fxSyncError.isNullOrBlank()) {
                        Text(text = fxSyncError, style = MaterialTheme.typography.labelSmall, color = ExpenseRed)
                    }
                }
            }
        }

        // 4. Smart Input Settings & Security
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenAiDiagnostics() }
                            .padding(vertical = 4.dp)
                            .testTag("open_ai_diagnostics_card"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Memory, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.aiDiagnosticsNavTitle, fontWeight = FontWeight.Bold)
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.passcodeProtection, fontWeight = FontWeight.Bold)
                        }
                        Switch(
                            checked = hasPin,
                            onCheckedChange = { enable ->
                                if (enable) showPinDialog = true else onSetPin(null)
                            },
                            modifier = Modifier.testTag("pin_lock_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, tint = ExpenseRed)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.resetLedgerTitle, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = { showResetConfirm = true },
                            modifier = Modifier.testTag("reset_data_button")
                        ) {
                            Text(strings.resetButton, color = ExpenseRed)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(48.dp)) }
    }

    if (showRatesDialog) {
        ManualExchangeRatesSheet(
            ledgerCurrency = ledgerCurrency,
            allCurrencies = allCurrencies,
            ratesMap = ratesMap,
            onSaveRatesRelativeToLedger = onUpdateManualRatesRelativeToLedger,
            onDeleteCustomCurrency = onDeleteCustomCurrency,
            onOpenCreateCurrency = {
                showRatesDialog = false
                showCreateCurrencyDialog = true
            },
            onDismiss = { showRatesDialog = false }
        )
    }

    if (showCreateCurrencyDialog) {
        CreateCurrencySheet(
            ledgerCurrency = ledgerCurrency,
            existingCodes = allCurrencies.map { it.code }.toSet(),
            onCreateCurrency = onCreateCustomCurrency,
            onDismiss = { showCreateCurrencyDialog = false }
        )
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        com.example.ui.components.AlvetakBottomSheet(
            onDismissRequest = { showPinDialog = false },
            title = strings.setPinTitle,
            titleIcon = Icons.Default.Lock,
            titleIconTint = GnuCashOrange,
            scrollable = true,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { showPinDialog = false }) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (pinInput.length == 4) {
                                onSetPin(pinInput)
                                showPinDialog = false
                            }
                        },
                        enabled = pinInput.length == 4,
                        colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(strings.savePin, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(strings.setPinDesc, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE0E0E0))
            OutlinedTextField(
                value = pinInput,
                onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinInput = it },
                label = { Text("PIN") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showResetConfirm) {
        com.example.ui.components.AlvetakBottomSheet(
            onDismissRequest = { showResetConfirm = false },
            title = strings.resetConfirmTitle,
            titleIcon = Icons.Default.RestartAlt,
            titleIconTint = ExpenseRed,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = { showResetConfirm = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            onResetData()
                            showResetConfirm = false
                            Toast.makeText(context, strings.resetToast, Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.resetButton, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(strings.resetConfirmBody, color = Color(0xFFE0E0E0), fontSize = 14.sp)
        }
    }
}
