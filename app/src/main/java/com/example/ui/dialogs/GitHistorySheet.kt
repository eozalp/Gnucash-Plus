package com.example.ui.dialogs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import com.example.data.git.CommitOrigin
import com.example.data.git.DiffEntityKind
import com.example.data.git.DiffOpKind
import com.example.data.git.GitRepoStats
import com.example.data.git.LedgerCommit
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashDarkBg
import com.example.ui.theme.GnuCashDarkCard
import com.example.ui.theme.GnuCashDarkDivider
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.TransferBlue
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHistorySheet(
    bookName: String,
    commits: List<LedgerCommit>,
    stats: GitRepoStats,
    isLinkedToFile: Boolean,
    onRevertCommit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    var expandedHash by remember { mutableStateOf<String?>(null) }
    var confirmingRevertHash by remember { mutableStateOf<String?>(null) }

    val dateFormat = remember(strings.language) {
        SimpleDateFormat("dd MMM · HH:mm:ss", strings.language.locale)
    }

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "Değişiklik Günlüğü · $bookName" else "Diff Trail · $bookName",
        titleIcon = Icons.Default.AccountTree,
        titleIconTint = IncomeGreen,
        scrollable = true,
        footer = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isTr) "Kapat" else "Close",
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    ) {
        // Git-style repository status banner (HEAD, size in KB, SHA-256 chain integrity)
        val chainColor = if (stats.chainValid) IncomeGreen else ExpenseRed
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = chainColor.copy(alpha = 0.11f),
            border = BorderStroke(1.dp, chainColor.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("git_stats_banner")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (stats.chainValid) Icons.Default.VerifiedUser else Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = chainColor,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (stats.headHashShort.isNotBlank()) "HEAD #${stats.headHashShort}" else "HEAD —",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isLinkedToFile && stats.aheadCommitCount > 0) {
                            Surface(
                                color = GnuCashOrange.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (isTr) "+${stats.aheadCommitCount} yerel" else "+${stats.aheadCommitCount} ahead",
                                    color = GnuCashOrange,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    val sizeStr = formatJournalSize(stats.journalSizeBytes)
                    val detail = if (isTr) {
                        "${stats.commitCount} kayıt · $sizeStr · ${if (stats.chainValid) "SHA-256 zinciri sağlam" else "Zincir uyarısı"}"
                    } else {
                        "${stats.commitCount} commits · $sizeStr · ${if (stats.chainValid) "SHA-256 chain valid" else "Chain warning"}"
                    }
                    Text(
                        text = detail,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Text(
            text = if (isTr) {
                "Her işlem ve hesap düzenlemesi yalnızca fark (delta) olarak kaydedilir. Bir kayda dokunarak detayını görebilir veya tek dokunuşla geri alabilirsiniz."
            } else {
                "Every edit is stored as a tiny semantic delta (GUID-based). Tap any commit to inspect the diff or revert it cleanly."
            },
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (commits.isEmpty()) {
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
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = if (isTr) "Henüz değişiklik kaydı yok" else "No diff commits yet",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp
                    )
                    Text(
                        text = if (isTr) "Yeni bir işlem eklediğinizde veya düzenlediğinizde burada anında görünür."
                        else "Add or edit a transaction to see semantic commits recorded instantly.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                commits.forEach { commit ->
                    val isExpanded = expandedHash == commit.hash
                    val isConfirmingRevert = confirmingRevertHash == commit.hash
                    val nodeColor = when (commit.origin) {
                        CommitOrigin.LOCAL_EDIT -> IncomeGreen
                        CommitOrigin.SYNC_MERGE -> TransferBlue
                        CommitOrigin.REVERT -> GnuCashOrange
                        CommitOrigin.IMPORT, CommitOrigin.CHECKPOINT -> Color(0xFF90A4AE)
                    }
                    val canRevert = commit.ops.isNotEmpty()

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, if (isExpanded) nodeColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                expandedHash = if (isExpanded) null else commit.hash
                                confirmingRevertHash = null
                            }
                            .testTag("git_commit_${commit.shortHash}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(nodeColor)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = commit.message,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "#${commit.shortHash}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = nodeColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = dateFormat.format(Date(commit.timestampMs)),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (isLinkedToFile && commit.isSyncedToFile) {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = if (isTr) "Dosyayla senkronize" else "Synced to file",
                                        tint = IncomeGreen.copy(alpha = 0.85f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else if (commit.origin == CommitOrigin.SYNC_MERGE) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = TransferBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier.padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    commit.ops.forEach { op ->
                                        val (badgeChar, badgeCol) = when (op.opKind) {
                                            DiffOpKind.ADD -> "+" to IncomeGreen
                                            DiffOpKind.UPDATE -> "~" to GnuCashOrange
                                            DiffOpKind.DELETE -> "-" to ExpenseRed
                                        }
                                        val kindLabel = when (op.entityKind) {
                                            DiffEntityKind.ACCOUNT -> if (isTr) "Hesap" else "Account"
                                            DiffEntityKind.TRANSACTION -> if (isTr) "İşlem" else "Txn"
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = badgeCol.copy(alpha = 0.2f)
                                                ) {
                                                    Text(
                                                        text = badgeChar,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = badgeCol,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "$kindLabel · ${op.summaryLabel}",
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (op.detailText.isNotBlank()) {
                                                        Text(
                                                            text = op.detailText,
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (canRevert) {
                                        if (!isConfirmingRevert) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                OutlinedButton(
                                                    onClick = { confirmingRevertHash = commit.hash },
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, GnuCashOrange.copy(alpha = 0.65f)),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    modifier = Modifier.testTag("revert_commit_${commit.shortHash}")
                                                ) {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.Undo,
                                                        contentDescription = null,
                                                        tint = GnuCashOrange,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = if (isTr) "Geri Al (Revert)" else "Revert Commit",
                                                        color = GnuCashOrange,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                TextButton(onClick = { confirmingRevertHash = null }) {
                                                    Text(if (isTr) "Vazgeç" else "Cancel", fontSize = 12.sp)
                                                }
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Button(
                                                    onClick = {
                                                        confirmingRevertHash = null
                                                        expandedHash = null
                                                        onRevertCommit(commit.hash)
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = GnuCashGreen,
                                                        contentColor = Color.White
                                                    ),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    modifier = Modifier.testTag("confirm_revert_${commit.shortHash}")
                                                ) {
                                                    Text(
                                                        text = if (isTr) "Onayla ve Geri Al" else "Confirm Revert",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        softWrap = false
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
}

private fun formatJournalSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
