package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mcp.McpAccessPolicy
import com.example.mcp.McpActionStatus
import com.example.mcp.McpAuditEntry
import com.example.mcp.McpAuditOutcome
import com.example.mcp.McpBindMode
import com.example.mcp.McpCapability
import com.example.mcp.McpPendingAction
import com.example.mcp.McpSafetyPreset
import com.example.mcp.McpServerConfig
import com.example.mcp.McpServerRuntimeState
import com.example.ui.i18n.AppLanguage
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.util.DateFormatUtils

@Composable
internal fun McpPermissionsTabContent(
    config: McpServerConfig,
    baseCurrency: String,
    isTr: Boolean,
    onApplyPreset: (McpSafetyPreset) -> Unit,
    onSetPolicy: (McpCapability, McpAccessPolicy) -> Unit,
    onSetAutoAcceptCapCents: (Long) -> Unit,
    onSetProtectHiddenAccounts: (Boolean) -> Unit,
    onSetPauseWhenAppLocked: (Boolean) -> Unit
) {
    val activePreset = remember(config.policies) { config.detectPreset() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Safety Preset Strip
        McpSectionCard(
            title = if (isTr) "Güvenlik Profili" else "Safety Preset",
            subtitle = if (isTr) {
                "Tek dokunuşla ajan izin şablonu seçin veya aşağıdan her yetkiyi ayrı ayarlayın."
            } else {
                "Choose a quick agent trust preset or fine-tune each capability below."
            }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val presets = listOf(
                    McpSafetyPreset.READ_ONLY to (if (isTr) "Salt Okunur" else "Read-Only"),
                    McpSafetyPreset.HUMAN_REVIEW to (if (isTr) "İnsan Onayı" else "Human Review"),
                    McpSafetyPreset.TRUSTED_AUTO to (if (isTr) "Otomatik Kabul" else "Auto-Accept"),
                    McpSafetyPreset.CUSTOM to (if (isTr) "Özel" else "Custom")
                )
                presets.forEach { (preset, label) ->
                    val selected = activePreset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { if (preset != McpSafetyPreset.CUSTOM) onApplyPreset(preset) },
                        enabled = preset != McpSafetyPreset.CUSTOM || selected,
                        label = { Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ForestGreenPrimary.copy(alpha = 0.20f),
                            selectedLabelColor = ForestGreenPrimary,
                            selectedLeadingIconColor = ForestGreenPrimary
                        ),
                        modifier = Modifier.testTag("mcp_preset_${preset.name.lowercase()}")
                    )
                }
            }
        }

        // Write & Mutation Capabilities (3-way: Deny / Human Review / Auto-Accept)
        McpSectionCard(
            title = if (isTr) "Yazma & İşlem İzinleri" else "Write & Mutation Permissions",
            subtitle = if (isTr) {
                "Ajan işlemlerini tamamen engelleyin, insan onayına bekletin veya doğrudan kabul edin."
            } else {
                "Block agent writes, hold them for Human Review, or Auto-Accept directly."
            }
        ) {
            val writeCaps = McpCapability.entries.filter { it.isWrite }
            writeCaps.forEachIndexed { idx, cap ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
                McpCapabilityRow(
                    capability = cap,
                    policy = config.policyFor(cap),
                    isTr = isTr,
                    onSelectPolicy = { onSetPolicy(cap, it) }
                )
            }
        }

        // Read Capabilities (2-way: Deny / Allow)
        McpSectionCard(
            title = if (isTr) "Okuma İzinleri" else "Read Permissions",
            subtitle = if (isTr) {
                "Ajanların hangi defter verilerini görebileceğini sınırlayın."
            } else {
                "Control which ledger data external agents are allowed to inspect."
            }
        ) {
            val readCaps = McpCapability.entries.filterNot { it.isWrite }
            readCaps.forEachIndexed { idx, cap ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
                McpCapabilityRow(
                    capability = cap,
                    policy = config.policyFor(cap),
                    isTr = isTr,
                    onSelectPolicy = { onSetPolicy(cap, it) }
                )
            }
        }

        // Safety Guardrails Card
        McpSectionCard(
            title = if (isTr) "Ek Güvenlik Kalkanları" else "Safety Guardrails",
            subtitle = if (isTr) {
                "Otomatik kabul açıkken bile yüksek tutarları ve gizli hesapları koruyun."
            } else {
                "Extra protections even when Auto-Accept is enabled."
            }
        ) {
            // Auto-accept cap
            val capText = if (config.autoAcceptMaxAmountCents == 0L) {
                if (isTr) "Sınırsız" else "Unlimited"
            } else {
                "${config.autoAcceptMaxAmountCents / 100} $baseCurrency"
            }
            Text(
                text = if (isTr) {
                    "Otomatik Kabul Tutar Limiti: $capText"
                } else {
                    "Auto-Accept Amount Limit: $capText"
                },
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp
            )
            Text(
                text = if (isTr) {
                    "Bu tutarı aşan işlemler Otomatik Kabul modunda bile İnsan Onayına düşer."
                } else {
                    "Transactions above this threshold are automatically escalated to Human Review."
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val capOptions = listOf(
                    50_000L to "500",
                    250_000L to "2.5K",
                    500_000L to "5K",
                    1_000_000L to "10K",
                    0L to (if (isTr) "Sınırsız" else "No Cap")
                )
                capOptions.forEach { (cents, label) ->
                    FilterChip(
                        selected = config.autoAcceptMaxAmountCents == cents,
                        onClick = { onSetAutoAcceptCapCents(cents) },
                        label = { Text(label, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily) },
                        modifier = Modifier.testTag("mcp_cap_$cents")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            McpSwitchRow(
                title = if (isTr) "Gizli Hesapları Koru" else "Protect Hidden Accounts",
                subtitle = if (isTr) {
                    "Gizli olarak işaretlenmiş hesaplar ajanlara gösterilmez ve yazılamaz."
                } else {
                    "Accounts marked hidden are invisible and blocked from MCP agents."
                },
                checked = config.protectHiddenAccounts,
                onCheckedChange = onSetProtectHiddenAccounts,
                testTag = "mcp_switch_protect_hidden"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            McpSwitchRow(
                title = if (isTr) "Uygulama Kilitliyken Duraklat" else "Pause When App Is Locked",
                subtitle = if (isTr) {
                    "PIN kilidi aktifken tüm MCP isteklerini reddeder."
                } else {
                    "Rejects all MCP requests while the PIN lock screen is active."
                },
                checked = config.pauseWhenAppLocked,
                onCheckedChange = onSetPauseWhenAppLocked,
                testTag = "mcp_switch_pause_locked"
            )
        }
    }
}

@Composable
private fun McpCapabilityRow(
    capability: McpCapability,
    policy: McpAccessPolicy,
    isTr: Boolean,
    onSelectPolicy: (McpAccessPolicy) -> Unit
) {
    val (title, desc) = capabilityCopy(capability, isTr)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Text(
                        text = title,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp
                    )
                    if (capability.isDestructive) {
                        Surface(
                            color = ExpenseRed.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (isTr) "Kritik" else "Critical",
                                color = ExpenseRed,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = desc,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            capability.allowedPolicies().forEach { option ->
                val selected = policy == option
                val accent = when (option) {
                    McpAccessPolicy.DENY -> ExpenseRed
                    McpAccessPolicy.REQUIRE_REVIEW -> GnuCashOrange
                    McpAccessPolicy.AUTO_ACCEPT -> IncomeGreen
                }
                val label = when (option) {
                    McpAccessPolicy.DENY -> if (isTr) "Engelle" else "Deny"
                    McpAccessPolicy.REQUIRE_REVIEW -> if (isTr) "İnsan Onayı" else "Review"
                    McpAccessPolicy.AUTO_ACCEPT -> if (capability.isWrite) {
                        if (isTr) "Otomatik" else "Auto-Accept"
                    } else {
                        if (isTr) "İzin Ver" else "Allow"
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        width = if (selected) 1.3.dp else 1.dp,
                        color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectPolicy(option) }
                        .testTag("mcp_policy_${capability.id}_${option.wireName}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun McpReviewQueueTabContent(
    actions: List<McpPendingAction>,
    isTr: Boolean,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onApproveAll: () -> Unit,
    onRejectAll: () -> Unit,
    onClearResolved: () -> Unit
) {
    val pending = remember(actions) { actions.filter { it.status == McpActionStatus.PENDING } }
    val resolved = remember(actions) { actions.filter { it.status != McpActionStatus.PENDING } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (pending.isEmpty()) {
            McpSectionCard(
                title = if (isTr) "Bekleyen Ajan İşlemi Yok" else "No Pending Agent Actions",
                subtitle = if (isTr) {
                    "İnsan Onayı gerektiren ajan istekleri burada görünür. Onaylamadığınız hiçbir işlem deftere yazılmaz."
                } else {
                    "Agent actions requiring Human Review appear here. Nothing touches your ledger until you approve."
                }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GppGood,
                        contentDescription = null,
                        tint = IncomeGreen,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = if (isTr) {
                            "Yukarıdaki 'Test Ajanı' düğmesiyle insan onayı akışını hemen deneyebilirsiniz."
                        } else {
                            "Use the 'Test Agent' button above to try the Human Review workflow right away."
                        },
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            if (pending.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onApproveAll,
                        colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mcp_approve_all_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTr) "Tümünü Onayla (${pending.size})" else "Approve All (${pending.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = onRejectAll,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mcp_reject_all_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = ExpenseRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTr) "Tümünü Reddet" else "Reject All",
                            color = ExpenseRed,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            pending.forEach { action ->
                McpPendingActionCard(
                    action = action,
                    isTr = isTr,
                    onApprove = { onApprove(action.id) },
                    onReject = { onReject(action.id) }
                )
            }
        }

        if (resolved.isNotEmpty()) {
            McpSectionCard(
                title = if (isTr) "Son İncelenenler (${resolved.size})" else "Recently Reviewed (${resolved.size})",
                trailing = {
                    TextButton(
                        onClick = onClearResolved,
                        modifier = Modifier.testTag("mcp_clear_resolved_button")
                    ) {
                        Text(if (isTr) "Temizle" else "Clear", fontSize = 12.sp)
                    }
                }
            ) {
                resolved.take(15).forEachIndexed { idx, item ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    val (tint, label) = when (item.status) {
                        McpActionStatus.APPROVED -> IncomeGreen to (if (isTr) "Onaylandı" else "Approved")
                        McpActionStatus.REJECTED -> ExpenseRed to (if (isTr) "Reddedildi" else "Rejected")
                        McpActionStatus.FAILED -> GnuCashOrange to (if (isTr) "Hata" else "Failed")
                        McpActionStatus.PENDING -> GnuCashOrange to (if (isTr) "Bekliyor" else "Pending")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(tint)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.summary, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${item.toolName} · ${item.resolutionNote ?: label}",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(label, color = tint, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun McpPendingActionCard(
    action: McpPendingAction,
    isTr: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    var showJson by remember(action.id) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.2.dp, GnuCashOrange.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mcp_pending_card_${action.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = GnuCashOrange.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = action.toolName,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = GnuCashOrange,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = DateFormatUtils.formatAbsoluteDateTime(
                        action.createdAtMs,
                        if (isTr) AppLanguage.TURKISH else AppLanguage.ENGLISH
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = action.summary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            action.detailLines.forEach { line ->
                Text(
                    text = line,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.HourglassTop, contentDescription = null, tint = GnuCashOrange, modifier = Modifier.size(14.dp))
                Text(
                    text = "${action.clientLabel} · ${action.escalationReason ?: if (isTr) "İnsan onayı bekleniyor" else "Awaiting human review"}",
                    fontSize = 11.5.sp,
                    color = GnuCashOrange,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            TextButton(
                onClick = { showJson = !showJson },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showJson) {
                        if (isTr) "JSON yükünü gizle" else "Hide JSON payload"
                    } else {
                        if (isTr) "JSON yükünü incele" else "Inspect JSON payload"
                    },
                    fontSize = 12.sp
                )
            }

            AnimatedVisibility(visible = showJson) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = action.argumentsJson,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onReject,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("mcp_reject_${action.id}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = ExpenseRed, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isTr) "Reddet" else "Reject", color = ExpenseRed, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onApprove,
                    colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("mcp_approve_${action.id}")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isTr) "Onayla" else "Approve", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun McpConnectTabContent(
    config: McpServerConfig,
    runtime: McpServerRuntimeState,
    notificationsGranted: Boolean,
    batteryUnrestricted: Boolean,
    isTr: Boolean,
    onSetBindMode: (McpBindMode) -> Unit,
    onSetPort: (Int) -> Unit,
    onSetKeepAwakeWithWakeLock: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRotateToken: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    var showToken by remember { mutableStateOf(false) }
    var portInput by remember(config.port) { mutableStateOf(config.port.toString()) }
    val endpointUrl = runtime.primaryEndpointUrl(config.bindMode)
    val maskedToken = remember(config.bearerToken) {
        if (config.bearerToken.length > 14) {
            "${config.bearerToken.take(10)}••••••••••••${config.bearerToken.takeLast(4)}"
        } else {
            "••••••••••••"
        }
    }
    val clientConfigJson = remember(endpointUrl, config.bearerToken) {
        """
        {
          "mcpServers": {
            "gnucash-pocket-plus": {
              "type": "streamable-http",
              "url": "$endpointUrl",
              "headers": {
                "Authorization": "Bearer ${config.bearerToken}"
              }
            }
          }
        }
        """.trimIndent()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Background Keep-Awake & Persistent Notification Card
        McpSectionCard(
            title = if (isTr) "Arka Planda Uyanık Tutma" else "Background Keep-Awake",
            subtitle = if (isTr) {
                "Android'in MCP sunucusunu arka planda kapatmasını önler ve bildirim çubuğunda kalıcı uyarı gösterir."
            } else {
                "Prevents Android from killing the MCP server in the background and shows a persistent notification."
            }
        ) {
            // Persistent Foreground Service Notification row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = if (notificationsGranted) IncomeGreen else GnuCashOrange,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTr) "Kalıcı Sunucu Bildirimi" else "Persistent Server Notification",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp
                    )
                    Text(
                        text = if (notificationsGranted) {
                            if (isTr) "Sunucu açıkken bildirim çubuğunda durum ve tek dokunuşla Durdur düğmesi görünür."
                            else "Shows live status and a one-tap Stop action in the status bar while running."
                        } else {
                            if (isTr) "Bildirim izni kapalı. Kalıcı uyarıyı görmek için bildirim izni verin."
                            else "Notification permission is off. Grant permission to see the persistent warning."
                        },
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!notificationsGranted) {
                    OutlinedButton(
                        onClick = onRequestNotificationPermission,
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("mcp_grant_notif_button")
                    ) {
                        Text(if (isTr) "İzin Ver" else "Allow", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = IncomeGreen.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (isTr) "Aktif" else "Ready",
                            color = IncomeGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // CPU & Wi-Fi WakeLock toggle
            McpSwitchRow(
                title = if (isTr) "CPU & Wi-Fi Uyanık Kilidi (WakeLock)" else "CPU & Wi-Fi WakeLock",
                subtitle = if (isTr) {
                    "Ekran kapansa bile işlemciyi ve Wi-Fi bağlantısını uyanık tutar. Sunucu durdurulunca otomatik bırakılır."
                } else {
                    "Keeps CPU (and Wi-Fi in LAN mode) awake while the screen is off. Released automatically when stopped."
                },
                checked = config.keepAwakeWithWakeLock,
                onCheckedChange = onSetKeepAwakeWithWakeLock,
                testTag = "mcp_switch_wakelock"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Battery Optimization Exemption Row (Play-policy compliant settings shortcut)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.BatteryChargingFull,
                    contentDescription = null,
                    tint = if (batteryUnrestricted) IncomeGreen else GnuCashOrange,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTr) "Pil Optimizasyonu (Doze)" else "Battery Optimization (Doze)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp
                    )
                    Text(
                        text = if (batteryUnrestricted) {
                            if (isTr) "Kısıtlama yok — Android arka planda sunucuyu uykuya almaz."
                            else "Unrestricted — Android will not throttle the server in Doze mode."
                        } else {
                            if (isTr) "Uzun süreli bağlantılar için pil ayarlarından uygulamayı 'Kısıtlama Yok' yapın."
                            else "Set this app to 'Unrestricted' in battery settings for long-lived agent sessions."
                        },
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenBatterySettings,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (batteryUnrestricted) IncomeGreen.copy(alpha = 0.55f) else GnuCashOrange.copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("mcp_battery_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.BatteryChargingFull,
                    contentDescription = null,
                    tint = if (batteryUnrestricted) IncomeGreen else GnuCashOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (batteryUnrestricted) {
                        if (isTr) "Pil Kısıtlaması Kapalı (Ayarları Aç)" else "Battery Unrestricted (Open Settings)"
                    } else {
                        if (isTr) "Pil Optimizasyonu Ayarlarını Aç" else "Open Battery Optimization Settings"
                    },
                    color = if (batteryUnrestricted) IncomeGreen else GnuCashOrange,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp
                )
            }
        }

        // Network Bind Scope
        McpSectionCard(
            title = if (isTr) "Ağ Erişim Kapsamı" else "Network Bind Scope",
            subtitle = if (isTr) {
                "Varsayılan olarak yalnızca bu cihaz (127.0.0.1) dinlenir."
            } else {
                "Defaults to localhost-only (127.0.0.1) for maximum safety."
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val loopSelected = config.bindMode == McpBindMode.LOOPBACK_ONLY
                val lanSelected = config.bindMode == McpBindMode.LAN_WIFI
                FilterChip(
                    selected = loopSelected,
                    onClick = { onSetBindMode(McpBindMode.LOOPBACK_ONLY) },
                    label = { Text(if (isTr) "Bu Cihaz (127.0.0.1)" else "Loopback (127.0.0.1)", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mcp_bind_loopback")
                )
                FilterChip(
                    selected = lanSelected,
                    onClick = { onSetBindMode(McpBindMode.LAN_WIFI) },
                    label = { Text(if (isTr) "Wi-Fi / LAN" else "Wi-Fi / LAN", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mcp_bind_lan")
                )
            }

            if (config.bindMode == McpBindMode.LAN_WIFI) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = GnuCashOrange.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, GnuCashOrange.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = GnuCashOrange, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (isTr) {
                                "LAN modu yerel Wi-Fi ağında HTTP (şifresiz) dinler. Yalnızca güvendiğiniz özel Wi-Fi ağlarında kullanın ve Bearer token'ınızı gizli tutun."
                            } else {
                                "LAN mode listens over local HTTP on your Wi-Fi network. Use only on trusted private Wi-Fi networks and keep your Bearer token private."
                            },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Port setting
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = portInput,
                    onValueChange = { raw -> portInput = raw.filter { it.isDigit() }.take(5) },
                    label = { Text("Port (1024-65535)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mcp_port_input")
                )
                val parsedPort = portInput.toIntOrNull()
                val validPort = parsedPort != null && parsedPort in McpServerConfig.MIN_PORT..McpServerConfig.MAX_PORT
                Button(
                    onClick = { if (parsedPort != null) onSetPort(parsedPort) },
                    enabled = validPort && parsedPort != config.port,
                    colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("mcp_apply_port_button")
                ) {
                    Text(if (isTr) "Uygula" else "Apply", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Bearer Token Authentication Card
        McpSectionCard(
            title = if (isTr) "Bearer Kimlik Doğrulama Token'ı" else "Bearer Auth Token",
            subtitle = if (isTr) {
                "Her /mcp çağrısında Authorization: Bearer başlığı zorunludur (sabit zamanlı doğrulama)."
            } else {
                "Required in Authorization: Bearer header on every /mcp call (constant-time verified)."
            }
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = ForestGreenPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (showToken) config.bearerToken else maskedToken,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { showToken = !showToken },
                        modifier = Modifier.testTag("mcp_toggle_token_visibility")
                    ) {
                        Icon(
                            imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (isTr) "Token Göster/Gizle" else "Reveal Token"
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onCopyText(
                            config.bearerToken,
                            if (isTr) "Bearer token kopyalandı" else "Bearer token copied"
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mcp_copy_token_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isTr) "Kopyala" else "Copy", fontSize = 12.5.sp)
                }
                OutlinedButton(
                    onClick = onRotateToken,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mcp_rotate_token_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isTr) "Token Yenile" else "Rotate Token", fontSize = 12.5.sp)
                }
            }
        }

        // Client Config JSON Card
        McpSectionCard(
            title = if (isTr) "MCP İstemci Yapılandırması" else "MCP Client Config",
            subtitle = if (isTr) {
                "Claude Desktop, Cursor, OpenClaw veya özel MCP ajanlarına yapıştırın."
            } else {
                "Paste into Claude Desktop, Cursor, or any Streamable HTTP MCP client."
            }
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (showToken) {
                        clientConfigJson
                    } else {
                        clientConfigJson.replace(config.bearerToken, maskedToken)
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
            if (config.bindMode == McpBindMode.LOOPBACK_ONLY) {
                Text(
                    text = "USB / ADB: adb forward tcp:${config.port} tcp:${config.port}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = {
                    onCopyText(
                        clientConfigJson,
                        if (isTr) "MCP JSON yapılandırması kopyalandı" else "MCP JSON config copied"
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mcp_copy_json_config_button")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isTr) "JSON Yapılandırmasını Kopyala" else "Copy Client JSON Config", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun McpAuditLogTabContent(
    entries: List<McpAuditEntry>,
    isTr: Boolean,
    onClearLog: () -> Unit
) {
    McpSectionCard(
        title = if (isTr) "Ajan Aktivite Günlüğü (${entries.size})" else "Agent Activity Audit (${entries.size})",
        subtitle = if (isTr) {
            "Tüm MCP çağrıları, reddedilen izinler ve insan onayları burada izlenir."
        } else {
            "Every MCP call, permission block, and human review decision is logged here."
        },
        trailing = if (entries.isNotEmpty()) {
            {
                IconButton(
                    onClick = onClearLog,
                    modifier = Modifier.testTag("mcp_clear_audit_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = if (isTr) "Günlüğü Temizle" else "Clear Audit Log"
                    )
                }
            }
        } else null
    ) {
        if (entries.isEmpty()) {
            Text(
                text = if (isTr) "Henüz MCP çağrısı kaydedilmedi." else "No MCP activity recorded yet.",
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            entries.forEachIndexed { idx, entry ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                val (icon, tint, tag) = when (entry.outcome) {
                    McpAuditOutcome.EXECUTED -> Triple(Icons.Default.CheckCircle, IncomeGreen, if (isTr) "Çalıştı" else "OK")
                    McpAuditOutcome.QUEUED_FOR_REVIEW -> Triple(Icons.Default.HourglassTop, GnuCashOrange, if (isTr) "Onayda" else "Review")
                    McpAuditOutcome.APPROVED -> Triple(Icons.Default.Check, IncomeGreen, if (isTr) "Onaylı" else "Approved")
                    McpAuditOutcome.REJECTED -> Triple(Icons.Default.Close, ExpenseRed, if (isTr) "Red" else "Rejected")
                    McpAuditOutcome.DENIED_PERMISSION -> Triple(Icons.Default.Block, ExpenseRed, if (isTr) "İzin Yok" else "Denied")
                    McpAuditOutcome.DENIED_AUTH -> Triple(Icons.Default.Lock, ExpenseRed, if (isTr) "Yetkisiz" else "401")
                    McpAuditOutcome.RATE_LIMITED -> Triple(Icons.Default.Shield, GnuCashOrange, "429")
                    McpAuditOutcome.ERROR -> Triple(Icons.Default.WarningAmber, ExpenseRed, if (isTr) "Hata" else "Error")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.toolName ?: entry.method,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = tag,
                                color = tint,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = entry.summary,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${entry.clientLabel} · ${DateFormatUtils.formatAbsoluteDateTime(entry.timestampMs, if (isTr) AppLanguage.TURKISH else AppLanguage.ENGLISH)}",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun McpSectionCard(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun McpSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
            Text(text = subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun capabilityCopy(cap: McpCapability, isTr: Boolean): Pair<String, String> = when (cap) {
    McpCapability.READ_ACCOUNTS -> if (isTr) {
        "Hesapları & Bakiyeleri Oku" to "Hesap ağacı, para birimleri ve bakiyeleri listeler"
    } else {
        "Read Accounts & Balances" to "List chart of accounts, currencies, and balances"
    }
    McpCapability.READ_TRANSACTIONS -> if (isTr) {
        "İşlemleri Ara & Oku" to "Defter işlemlerini ve bölünmüş kayıtları sorgular"
    } else {
        "Read & Search Transactions" to "Search transactions and inspect double-entry splits"
    }
    McpCapability.READ_REPORTS -> if (isTr) {
        "Özet Rapor & Kurları Oku" to "Net değer, toplam varlık/borç ve döviz kurlarını okur"
    } else {
        "Read Reports & FX Rates" to "Inspect net worth, assets, liabilities, and exchange rates"
    }
    McpCapability.READ_SCHEDULED -> if (isTr) {
        "Planlı İşlemleri Oku" to "Yinelenen planlı işlem şablonlarını listeler"
    } else {
        "Read Scheduled Actions" to "List configured recurring transaction templates"
    }
    McpCapability.CREATE_TRANSACTION -> if (isTr) {
        "Yeni İşlem Oluştur" to "Çift taraflı dengeli yeni gelir/gider/transfer ekler"
    } else {
        "Create Transactions" to "Record new balanced double-entry transactions"
    }
    McpCapability.UPDATE_TRANSACTION -> if (isTr) {
        "İşlem Güncelle & Mutabakat" to "Açıklama, not veya mutabakat durumunu (n/c/y) düzenler"
    } else {
        "Update & Reconcile Transactions" to "Edit description, notes, or reconciled state (n/c/y)"
    }
    McpCapability.DELETE_TRANSACTION -> if (isTr) {
        "İşlem Sil" to "Mevcut bir işlemi ve kayıtlarını kalıcı olarak siler"
    } else {
        "Delete Transactions" to "Permanently remove a transaction and its splits"
    }
    McpCapability.MANAGE_ACCOUNTS -> if (isTr) {
        "Hesap Oluştur / Sil" to "Hesap planı yapısında yeni hesap açar veya siler"
    } else {
        "Manage Accounts" to "Create new accounts or delete leaf accounts"
    }
}
