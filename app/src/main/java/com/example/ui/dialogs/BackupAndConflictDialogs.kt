package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.backup.BackupSnapshot
import com.example.data.backup.BackupTrigger
import com.example.data.backup.LedgerIntegrityReport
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
import com.example.ui.theme.TransferBlue
import com.example.ui.viewmodel.DriveSaveConflict
import com.example.ui.viewmodel.ReloadGuardPrompt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalBackupsSheet(
    bookName: String,
    snapshots: List<BackupSnapshot>,
    integrityReport: LedgerIntegrityReport?,
    isBackupBusy: Boolean,
    onCreateBackupNow: () -> Unit,
    onRestoreSnapshot: (BackupSnapshot) -> Unit,
    onDeleteSnapshot: (BackupSnapshot) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    var confirmingRestorePath by remember { mutableStateOf<String?>(null) }
    var confirmingDeletePath by remember { mutableStateOf<String?>(null) }

    val dateFormat = remember(strings.language) {
        SimpleDateFormat("dd MMM yyyy · HH:mm", strings.language.locale)
    }

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "Yerel Yedekler · $bookName" else "Local Backups · $bookName",
        titleIcon = Icons.Default.History,
        titleIconTint = IncomeGreen,
        scrollable = true,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isTr) "Kapat" else "Close",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onCreateBackupNow,
                    enabled = !isBackupBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GnuCashGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.5f)
                        .testTag("create_backup_now_button")
                ) {
                    if (isBackupBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    } else {
                        Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = if (isTr) "Şimdi Yedekle" else "Backup Now",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    ) {
        // Ledger Integrity Banner
        integrityReport?.let { report ->
            val healthy = report.isHealthy
            val accent = if (healthy) IncomeGreen else GnuCashOrange
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (healthy) Icons.Default.VerifiedUser else Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (healthy) {
                                if (isTr) "Defter Bütünlüğü Sağlıklı" else "Ledger Integrity Healthy"
                            } else {
                                if (isTr) "Bütünlük Uyarısı Tespit Edildi" else "Integrity Warning Detected"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val statsLine = if (isTr) {
                            "${report.accountCount} hesap · ${report.transactionCount} işlem · ${report.splitCount} kalem"
                        } else {
                            "${report.accountCount} accounts · ${report.transactionCount} transactions · ${report.splitCount} splits"
                        }
                        Text(
                            text = statsLine,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!healthy) {
                            val issues = buildList {
                                if (report.unbalancedTransactionCount > 0) {
                                    add(
                                        if (isTr) "${report.unbalancedTransactionCount} dengesiz işlem"
                                        else "${report.unbalancedTransactionCount} unbalanced txn"
                                    )
                                }
                                if (report.orphanedSplitCount > 0) {
                                    add(
                                        if (isTr) "${report.orphanedSplitCount} yetim kalem"
                                        else "${report.orphanedSplitCount} orphaned split"
                                    )
                                }
                            }.joinToString(" · ")
                            if (issues.isNotBlank()) {
                                Text(
                                    text = issues,
                                    fontSize = 11.sp,
                                    color = GnuCashOrange,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = if (isTr) {
                "Bağlı dosya kaydı, içe aktarma, sıfırlama öncesi ve günde bir kez doğrulanmış GZIP .gnucash yedekleri otomatik alınır (son 20 kopya saklanır)."
            } else {
                "Verified GZIP .gnucash snapshots are captured automatically before mounted file saves, imports, resets, and daily (up to 20 snapshots kept per book)."
            },
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (snapshots.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = if (isTr) "Henüz yerel yedek yok" else "No local snapshots yet",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp
                    )
                    Text(
                        text = if (isTr) "İlk doğrulanmış yedeği oluşturmak için aşağıdan 'Şimdi Yedekle' butonuna dokunun."
                        else "Tap 'Backup Now' below to create your first verified snapshot.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                snapshots.forEach { snap ->
                    val isConfirming = confirmingRestorePath == snap.file.absolutePath
                    val isConfirmingDelete = confirmingDeletePath == snap.file.absolutePath
                    val badgeColor = when (snap.trigger) {
                        BackupTrigger.MANUAL -> IncomeGreen
                        BackupTrigger.PRE_DRIVE_SAVE -> TransferBlue
                        BackupTrigger.EXTERNAL_DRIVE_COPY -> GnuCashOrange
                        BackupTrigger.PRE_IMPORT, BackupTrigger.PRE_RESET, BackupTrigger.PRE_DELETE_BOOK -> GnuCashOrange
                        BackupTrigger.DAILY_AUTO -> Color(0xFF90A4AE)
                    }

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(
                            1.dp,
                            when {
                                isConfirmingDelete -> ExpenseRed
                                isConfirming -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = badgeColor.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                text = triggerLabel(snap.trigger, isTr),
                                                color = badgeColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = dateFormat.format(Date(snap.timestampMs)),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val detailText = buildString {
                                        if (snap.accountsCount > 0 || snap.transactionsCount > 0) {
                                            append(
                                                if (isTr) "${snap.accountsCount} hesap · ${snap.transactionsCount} işlem · "
                                                else "${snap.accountsCount} acc · ${snap.transactionsCount} txn · "
                                            )
                                        }
                                        append(formatSnapshotBytes(snap.sizeBytes))
                                        if (snap.sha256Short.isNotBlank()) {
                                            append(" · #${snap.sha256Short}")
                                        }
                                    }
                                    Text(
                                        text = detailText,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(
                                        onClick = {
                                            confirmingDeletePath = null
                                            confirmingRestorePath = if (isConfirming) null else snap.file.absolutePath
                                        },
                                        modifier = Modifier.testTag("restore_snapshot_${snap.sha256Short}")
                                    ) {
                                        Icon(
                                            Icons.Default.Restore,
                                            contentDescription = if (isTr) "Geri Yükle" else "Restore",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isTr) "Yükle" else "Restore",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            confirmingRestorePath = null
                                            confirmingDeletePath = if (isConfirmingDelete) null else snap.file.absolutePath
                                        },
                                        modifier = Modifier.testTag("delete_snapshot_${snap.sha256Short}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = if (isTr) "Yedeği Sil" else "Delete Backup",
                                            tint = if (isConfirmingDelete) ExpenseRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (isConfirming) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (isTr) {
                                                "Mevcut durum otomatik yedeklenip bu kopyaya geri dönülecek. Devam edilsin mi?"
                                            } else {
                                                "Current state will be auto-backed up first before restoring this snapshot. Continue?"
                                            },
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TextButton(onClick = { confirmingRestorePath = null }) {
                                                Text(if (isTr) "Vazgeç" else "Cancel", fontSize = 12.sp)
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Button(
                                                onClick = {
                                                    confirmingRestorePath = null
                                                    onDismiss()
                                                    onRestoreSnapshot(snap)
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = GnuCashGreen,
                                                    contentColor = Color.White
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.testTag("confirm_restore_snapshot")
                                            ) {
                                                Text(
                                                    text = if (isTr) "Geri Yükle" else "Confirm Restore",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (isConfirmingDelete) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ExpenseRed.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (isTr) {
                                                "Bu yerel yedeği kalıcı olarak silmek istediğinizden emin misiniz?"
                                            } else {
                                                "Are you sure you want to permanently delete this local snapshot?"
                                            },
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TextButton(onClick = { confirmingDeletePath = null }) {
                                                Text(if (isTr) "Vazgeç" else "Cancel", fontSize = 12.sp)
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Button(
                                                onClick = {
                                                    confirmingDeletePath = null
                                                    onDeleteSnapshot(snap)
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = ExpenseRed,
                                                    contentColor = Color.White
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.testTag("confirm_delete_snapshot_${snap.sha256Short}")
                                            ) {
                                                Text(
                                                    text = if (isTr) "Evet, Sil" else "Delete",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReloadGuardSheet(
    prompt: ReloadGuardPrompt,
    onSaveLocalFirst: () -> Unit,
    onMergeWithFile: () -> Unit,
    onDiscardAndReload: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "Kaydedilmemiş Yerel Değişiklikler" else "Unsaved Local Changes",
        titleIcon = Icons.Default.WarningAmber,
        titleIconTint = GnuCashOrange,
        scrollable = true
    ) {
        Text(
            text = if (isTr) {
                "Doğrudan yenilemek cihazda yaptığınız son değişikliklerin üzerine yazar. Veri kaybetmeden devam etmek için bir yöntem seçin:"
            } else {
                "Reloading directly will overwrite your unsaved local edits. Choose how to proceed without losing data:"
            },
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface
        )

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = prompt.fileName,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }

        // Option 1: Save Local Changes to Mounted File First (Recommended)
        Card(
            onClick = onSaveLocalFirst,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reload_guard_save_first")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTr) "Önce Değişiklikleri Kaydet (Önerilen)" else "Save Local Changes First (Recommended)",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isTr) {
                            "Yerel kayıtlarınızı bağlı dosyaya yazar. Dosya dışarıdan değiştiyse çakışma koruması devreye girer."
                        } else {
                            "Writes your local edits to the mounted file first. Conflict protection guards external changes."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // Option 2: Merge with Mounted File (Zero Data Loss)
        Card(
            onClick = onMergeWithFile,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, TransferBlue.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reload_guard_merge")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, tint = TransferBlue, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTr) "Dosyayla Birleştir (Veri Kaybı Yok)" else "Merge with File (No Data Loss)",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isTr) {
                            "Yerel işlemlerinizi koruyarak bağlı dosyadaki yeni hesap ve işlemleri ekler."
                        } else {
                            "Keeps all your local entries and adds new accounts & transactions from the mounted file."
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Option 3: Discard Local & Reload (Explicit consequence warning + approval)
        var confirmDiscardExpanded by remember { mutableStateOf(false) }
        var discardApproved by remember { mutableStateOf(false) }
        Card(
            onClick = {
                confirmDiscardExpanded = !confirmDiscardExpanded
                if (!confirmDiscardExpanded) discardApproved = false
            },
            colors = CardDefaults.cardColors(containerColor = ExpenseRed.copy(alpha = 0.10f)),
            border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reload_guard_discard")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, tint = ExpenseRed, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isTr) "Yerel Değişiklikleri At ve Yenile" else "Discard Local & Reload",
                            fontWeight = FontWeight.SemiBold,
                            color = ExpenseRed,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isTr) {
                                "Önce yerel güvenlik yedeği alır, ardından bağlı dosyanın içeriğini yeniden yükler."
                            } else {
                                "Takes an automatic local backup first, then reloads the mounted file from scratch."
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (confirmDiscardExpanded) {
                    com.example.ui.components.DangerApprovalBox(
                        warningTitle = if (isTr) "Dikkat: Kaydedilmemiş Yerel Değişiklikler Silinecek" else "Warning: Unsaved Local Changes Will Be Discarded",
                        consequences = if (isTr) listOf(
                            "Son eşitlemeden sonra bu telefonda girdiğiniz tüm yeni işlemler ve düzenlemeler aktif defterden kaldırılacak.",
                            "Önce Yerel Yedekler altına otomatik bir güvenlik kopyası alınır."
                        ) else listOf(
                            "All new transactions and edits made on this phone since the last sync will be removed from the active book.",
                            "An automatic safety copy is saved under Local Backups first."
                        ),
                        approvalLabel = if (isTr) "Yerel değişikliklerin atılmasını onaylıyorum" else "I understand and approve discarding local edits",
                        approved = discardApproved,
                        onApprovedChange = { discardApproved = it }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {
                            confirmDiscardExpanded = false
                            discardApproved = false
                        }) {
                            Text(if (isTr) "Vazgeç" else "Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onDiscardAndReload,
                            enabled = discardApproved,
                            colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("confirm_reload_guard_discard")
                        ) {
                            Text(if (isTr) "Onayla ve Yenile" else "Confirm Discard", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriveConflictDialog(
    conflict: DriveSaveConflict,
    onMergeWithFile: () -> Unit,
    onMergeKeepRemote: () -> Unit = onMergeWithFile,
    onMergeWithPerItemChoices: ((Map<String, com.example.data.git.MergeConflictStrategy>) -> Unit)? = null,
    onSaveAsNewCopy: () -> Unit,
    onReloadFromDrive: () -> Unit,
    onOverwriteAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val perItemSelections = remember(conflict.bookId, conflict.remoteSha256Short, conflict.threeWayConflicts.size) {
        androidx.compose.runtime.mutableStateMapOf<String, com.example.data.git.MergeConflictStrategy>().apply {
            conflict.threeWayConflicts.forEach { item ->
                put(item.entityId, com.example.data.git.MergeConflictStrategy.KEEP_LOCAL)
            }
        }
    }

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "Bağlı Dosya Çakışması" else "Mounted File Conflict",
        titleIcon = Icons.Default.WarningAmber,
        titleIconTint = GnuCashOrange,
        scrollable = true
    ) {
        Text(
            text = if (conflict.threeWayConflicts.isNotEmpty()) {
                if (isTr) {
                    "3-yönlü birleştirmede ${conflict.threeWayConflicts.size} kayıt her iki tarafta farklı düzenlenmiş. Her satır için Telefon veya Dosya sürümünü seçebilirsiniz:"
                } else {
                    "3-way merge found ${conflict.threeWayConflicts.size} record(s) edited differently on both sides. Pick Phone or File for each item below:"
                }
            } else {
                if (isTr) {
                    "Bağlı dosya son senkronizasyondan sonra başka bir cihazda güncellenmiş. Veri kaybını önlemek için nasıl birleştireceğinizi seçin."
                } else {
                    "This mounted file was modified externally since your last sync. Choose how to merge without losing data."
                }
            },
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface
        )

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = conflict.fileName,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = GnuCashOrange,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val expectedSize = if (conflict.localSizeBytes > 0L) " (${formatSnapshotBytes(conflict.localSizeBytes)})" else ""
                val remoteSize = if (conflict.remoteSizeBytes > 0L) " (${formatSnapshotBytes(conflict.remoteSizeBytes)})" else ""
                Text(
                    text = if (isTr) {
                        "Beklenen: #${conflict.expectedSha256Short}$expectedSize  →  Dosya: #${conflict.remoteSha256Short}$remoteSize"
                    } else {
                        "Expected: #${conflict.expectedSha256Short}$expectedSize  →  File: #${conflict.remoteSha256Short}$remoteSize"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (conflict.threeWayConflicts.isNotEmpty()) {
                    if (conflict.threeWayConflicts.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    conflict.threeWayConflicts.forEach {
                                        perItemSelections[it.entityId] = com.example.data.git.MergeConflictStrategy.KEEP_LOCAL
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (isTr) "Tümü Telefon" else "All Phone",
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    conflict.threeWayConflicts.forEach {
                                        perItemSelections[it.entityId] = com.example.data.git.MergeConflictStrategy.KEEP_REMOTE
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (isTr) "Tümü Dosya" else "All File",
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    conflict.threeWayConflicts.take(12).forEach { item ->
                        val chosen = perItemSelections[item.entityId] ?: com.example.data.git.MergeConflictStrategy.KEEP_LOCAL
                        val isLocal = chosen == com.example.data.git.MergeConflictStrategy.KEEP_LOCAL
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = item.label.ifBlank { item.entityId.take(8) },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            perItemSelections[item.entityId] = com.example.data.git.MergeConflictStrategy.KEEP_LOCAL
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isLocal) GnuCashGreen.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isLocal) IncomeGreen else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("conflict_pick_local_${item.entityId.take(8)}")
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = if (isTr) "Telefon" else "Phone",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isLocal) IncomeGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = item.localSummary,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            perItemSelections[item.entityId] = com.example.data.git.MergeConflictStrategy.KEEP_REMOTE
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (!isLocal) TransferBlue.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (!isLocal) TransferBlue else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("conflict_pick_remote_${item.entityId.take(8)}")
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = if (isTr) "Dosya" else "File",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (!isLocal) TransferBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = item.remoteSummary,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (conflict.threeWayConflicts.size > 12) {
                        Text(
                            text = if (isTr) "+${conflict.threeWayConflicts.size - 12} diğer çakışma (varsayılan: Telefon)" else "+${conflict.threeWayConflicts.size - 12} more (default: Phone)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Option 1: Apply 3-Way Merge (with per-item selections if conflicts exist)
        Card(
            onClick = {
                if (conflict.threeWayConflicts.isNotEmpty() && onMergeWithPerItemChoices != null) {
                    onMergeWithPerItemChoices(perItemSelections.toMap())
                } else {
                    onMergeWithFile()
                }
            },
            colors = CardDefaults.cardColors(containerColor = GnuCashGreen.copy(alpha = 0.22f)),
            border = BorderStroke(1.dp, GnuCashGreen),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("conflict_merge_both")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, tint = IncomeGreen, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (conflict.threeWayConflicts.isNotEmpty()) {
                            if (isTr) "Seçilenlerle 3-Yönlü Birleştir (Önerilen)" else "Apply Selected 3-Way Merge (Recommended)"
                        } else {
                            if (isTr) "3-Yönlü Birleştir (Önerilen)" else "3-Way Merge Both (Recommended)"
                        },
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (conflict.threeWayConflicts.isNotEmpty()) {
                            val localCount = perItemSelections.values.count { it == com.example.data.git.MergeConflictStrategy.KEEP_LOCAL }
                            val remoteCount = perItemSelections.values.count { it == com.example.data.git.MergeConflictStrategy.KEEP_REMOTE }
                            if (isTr) "Benzersiz kayıtlar ve silmeler korunur · Çakışmalar: $localCount Telefon, $remoteCount Dosya."
                            else "Preserves all unique edits & deletions · Collisions: $localCount Phone, $remoteCount File."
                        } else {
                            if (isTr) "Tüm benzersiz kayıtları ve yerel silmeleri korur; otomatik birleştirip dosyaya yazar."
                            else "Combines all edits & preserves local deletions; writes converged result cleanly."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (conflict.threeWayConflicts.isNotEmpty() && onMergeWithPerItemChoices == null) {
            Card(
                onClick = onMergeKeepRemote,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, TransferBlue.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("conflict_merge_keep_remote")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, tint = TransferBlue, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isTr) "3-Yönlü Birleştir · Dosya Öncelikli" else "3-Way Merge · Keep File Version",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isTr) "Her iki taraftaki yeni kayıtları birleştirir; çakışan satırlarda bağlı dosyadaki halini seçer."
                            else "Combines both sides' entries; keeps the mounted file's version on colliding items.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Option 2: Save as New Copy
        Card(
            onClick = onSaveAsNewCopy,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("conflict_save_new_copy")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = IncomeGreen, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTr) "Yeni Kopya Olarak Kaydet" else "Save as New Copy",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isTr) "Güncel dosyaya dokunmaz; telefonunuzdaki kayıtları ayrı bir dosya olarak kaydeder."
                        else "Leaves the newer file untouched and saves your mobile changes as a separate file.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Option 3: Reload Newer File
        Card(
            onClick = onReloadFromDrive,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("conflict_reload_remote")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Sync, contentDescription = null, tint = TransferBlue, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTr) "Dışarıdaki Güncel Dosyayı Yükle" else "Reload Newer File",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isTr) "Önce telefonunuzdaki defterin yerel yedeğini alır, sonra dışarıdaki güncel dosyayı açar."
                        else "Auto-saves a local backup of your phone's changes first, then loads the newer file.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Option 4: Overwrite Mounted File Anyway (Explicit consequence warning + approval)
        var confirmOverwriteExpanded by remember { mutableStateOf(false) }
        var overwriteApproved by remember { mutableStateOf(false) }
        Card(
            onClick = {
                confirmOverwriteExpanded = !confirmOverwriteExpanded
                if (!confirmOverwriteExpanded) overwriteApproved = false
            },
            colors = CardDefaults.cardColors(containerColor = ExpenseRed.copy(alpha = 0.10f)),
            border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("conflict_force_overwrite")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = ExpenseRed, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isTr) "Yine de Dosyanın Üzerine Yaz" else "Overwrite File Anyway",
                            fontWeight = FontWeight.SemiBold,
                            color = ExpenseRed,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isTr) "Üzerine yazmadan önce hem dışarıdaki eski sürümün hem de telefonunuzun yerel güvenlik kopyasını saklar."
                            else "Saves local safety copies of BOTH the current remote file and your local book before overwriting.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (confirmOverwriteExpanded) {
                    com.example.ui.components.DangerApprovalBox(
                        warningTitle = if (isTr) "Dikkat: Dışarıdaki Değişikliklerin Üzerine Yazılacak" else "Warning: Remote File Changes Will Be Overwritten",
                        consequences = if (isTr) listOf(
                            "Masaüstü GnuCash veya başka bir cihazda bu dosyaya yapılan son değişiklikler telefondaki sürümle ezilecek.",
                            "Önce hem uzak dosyanın hem de yerel defterin güvenlik kopyası Yerel Yedekler'e kaydedilir."
                        ) else listOf(
                            "Recent changes made in Desktop GnuCash or another device will be overwritten by your phone's version.",
                            "Safety copies of both the remote file and your local book are saved under Local Backups first."
                        ),
                        approvalLabel = if (isTr) "Uzak dosyanın üzerine yazılmasını onaylıyorum" else "I understand and approve overwriting the remote file",
                        approved = overwriteApproved,
                        onApprovedChange = { overwriteApproved = it }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {
                            confirmOverwriteExpanded = false
                            overwriteApproved = false
                        }) {
                            Text(if (isTr) "Vazgeç" else "Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onOverwriteAnyway,
                            enabled = overwriteApproved,
                            colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("confirm_conflict_force_overwrite")
                        ) {
                            Text(if (isTr) "Onayla ve Üzerine Yaz" else "Confirm Overwrite", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private fun triggerLabel(trigger: BackupTrigger, isTr: Boolean): String {
    return when (trigger) {
        BackupTrigger.MANUAL -> if (isTr) "Manuel" else "Manual"
        BackupTrigger.DAILY_AUTO -> if (isTr) "Günlük Oto" else "Auto Daily"
        BackupTrigger.PRE_DRIVE_SAVE -> if (isTr) "Kayıt Öncesi" else "Pre-Save"
        BackupTrigger.PRE_IMPORT -> if (isTr) "İçe Aktarma Öncesi" else "Pre-Import"
        BackupTrigger.PRE_RESET -> if (isTr) "Sıfırlama Öncesi" else "Pre-Reset"
        BackupTrigger.PRE_DELETE_BOOK -> if (isTr) "Silme Öncesi" else "Pre-Delete"
        BackupTrigger.EXTERNAL_DRIVE_COPY -> if (isTr) "Dış Kopya" else "External Copy"
    }
}

private fun formatSnapshotBytes(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
