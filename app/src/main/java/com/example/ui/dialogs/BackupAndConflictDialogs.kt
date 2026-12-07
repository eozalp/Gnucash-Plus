package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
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
import com.example.ui.viewmodel.DriveSaveConflict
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
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isTr) "Kapat" else "Close")
                }
                Button(
                    onClick = onCreateBackupNow,
                    enabled = !isBackupBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GnuCashGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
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
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = if (isTr) "Şimdi Yedekle" else "Backup Now",
                        fontWeight = FontWeight.Bold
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
                            color = Color.White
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
                            color = Color(0xFFBDBDBD)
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
                "Drive kaydı, içe aktarma, sıfırlama öncesi ve günde bir kez doğrulanmış GZIP .gnucash yedekleri otomatik alınır (son 20 kopya saklanır)."
            } else {
                "Verified GZIP .gnucash snapshots are captured automatically before Drive saves, imports, resets, and daily (up to 20 snapshots kept per book)."
            },
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (snapshots.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = GnuCashDarkBg,
                border = BorderStroke(1.dp, GnuCashDarkDivider),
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
                        color = Color.White,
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
                    val badgeColor = when (snap.trigger) {
                        BackupTrigger.MANUAL -> IncomeGreen
                        BackupTrigger.PRE_DRIVE_SAVE -> Color(0xFF42A5F5)
                        BackupTrigger.EXTERNAL_DRIVE_COPY -> GnuCashOrange
                        BackupTrigger.PRE_IMPORT, BackupTrigger.PRE_RESET, BackupTrigger.PRE_DELETE_BOOK -> GnuCashOrange
                        BackupTrigger.DAILY_AUTO -> Color(0xFF90A4AE)
                    }

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = GnuCashDarkCard),
                        border = BorderStroke(
                            1.dp,
                            if (isConfirming) GnuCashOrange else GnuCashDarkDivider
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
                                            color = Color.White,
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
                                            confirmingRestorePath = if (isConfirming) null else snap.file.absolutePath
                                        },
                                        modifier = Modifier.testTag("restore_snapshot_${snap.sha256Short}")
                                    ) {
                                        Icon(
                                            Icons.Default.Restore,
                                            contentDescription = if (isTr) "Geri Yükle" else "Restore",
                                            tint = GnuCashOrange,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isTr) "Yükle" else "Restore",
                                            color = GnuCashOrange,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteSnapshot(snap) },
                                        modifier = Modifier.testTag("delete_snapshot_${snap.sha256Short}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = if (isTr) "Yedeği Sil" else "Delete Backup",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (isConfirming) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = GnuCashDarkBg,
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
                                            color = Color(0xFFE0E0E0)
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
                                                    containerColor = GnuCashOrange,
                                                    contentColor = Color.Black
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
    onSaveAsNewCopy: () -> Unit,
    onReloadFromDrive: () -> Unit,
    onOverwriteAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "Google Drive Dosyası Değişmiş" else "Drive File Changed Externally",
        titleIcon = Icons.Default.WarningAmber,
        titleIconTint = GnuCashOrange,
        scrollable = true
    ) {
        Text(
            text = if (isTr) {
                "Bağlı dosya son senkronizasyondan sonra başka bir cihazda (ör. GnuCash Masaüstü) güncellenmiş. Veri kaybını önlemek için üzerine yazma durduruldu."
            } else {
                "This linked file was modified outside this app (e.g., GnuCash Desktop) since your last sync. Saving was paused to prevent overwriting newer edits."
            },
            fontSize = 13.sp,
            color = Color(0xFFE0E0E0)
        )

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = GnuCashDarkBg,
            border = BorderStroke(1.dp, GnuCashDarkDivider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                        "Beklenen: #${conflict.expectedSha256Short}$expectedSize  →  Drive: #${conflict.remoteSha256Short}$remoteSize"
                    } else {
                        "Expected: #${conflict.expectedSha256Short}$expectedSize  →  Drive: #${conflict.remoteSha256Short}$remoteSize"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Option 1: Save as New Copy (Recommended)
        Card(
            onClick = onSaveAsNewCopy,
            colors = CardDefaults.cardColors(containerColor = GnuCashGreen.copy(alpha = 0.22f)),
            border = BorderStroke(1.dp, GnuCashGreen),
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
                        text = if (isTr) "Yeni Kopya Olarak Kaydet (Önerilen)" else "Save as New Copy (Recommended)",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isTr) "Drive'daki güncel dosyaya dokunmaz; telefonunuzdaki kayıtları ayrı bir dosya olarak Drive'a kaydeder."
                        else "Leaves the newer Drive file untouched and saves your mobile changes as a separate file.",
                        fontSize = 12.sp,
                        color = Color(0xFFC8E6C9)
                    )
                }
            }
        }

        // Option 2: Reload Newer Drive File
        Card(
            onClick = onReloadFromDrive,
            colors = CardDefaults.cardColors(containerColor = GnuCashDarkCard),
            border = BorderStroke(1.dp, GnuCashDarkDivider),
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
                Icon(Icons.Default.Sync, contentDescription = null, tint = Color(0xFF42A5F5), modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTr) "Drive'daki Güncel Dosyayı Yükle" else "Reload Newer Drive File",
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isTr) "Önce telefonunuzdaki defterin yedeğini yerel olarak alır, sonra Drive'daki güncel dosyayı açar."
                        else "Auto-saves a local backup of your phone's changes first, then loads the newer Drive file.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Option 3: Overwrite Drive File Anyway
        Card(
            onClick = onOverwriteAnyway,
            colors = CardDefaults.cardColors(containerColor = ExpenseRed.copy(alpha = 0.12f)),
            border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("conflict_force_overwrite")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = ExpenseRed, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTr) "Yine de Drive Üzerine Yaz" else "Overwrite Drive File Anyway",
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFFCDD2),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isTr) "Üzerine yazmadan önce hem Drive'daki eski sürümün hem de telefonunuzun yerel güvenlik kopyasını saklar."
                        else "Saves local safety copies of BOTH the current Drive file and your local book before overwriting.",
                        fontSize = 11.sp,
                        color = Color(0xFFEF9A9A)
                    )
                }
            }
        }
    }
}

private fun triggerLabel(trigger: BackupTrigger, isTr: Boolean): String {
    return when (trigger) {
        BackupTrigger.MANUAL -> if (isTr) "Manuel" else "Manual"
        BackupTrigger.DAILY_AUTO -> if (isTr) "Günlük Oto" else "Auto Daily"
        BackupTrigger.PRE_DRIVE_SAVE -> if (isTr) "Drive Öncesi" else "Pre-Drive"
        BackupTrigger.PRE_IMPORT -> if (isTr) "İçe Aktarma Öncesi" else "Pre-Import"
        BackupTrigger.PRE_RESET -> if (isTr) "Sıfırlama Öncesi" else "Pre-Reset"
        BackupTrigger.PRE_DELETE_BOOK -> if (isTr) "Silme Öncesi" else "Pre-Delete"
        BackupTrigger.EXTERNAL_DRIVE_COPY -> if (isTr) "Drive Kopyası" else "Drive Copy"
    }
}

private fun formatSnapshotBytes(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
