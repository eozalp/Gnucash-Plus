package com.example.mcp

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

/**
 * Persistent storage for Embedded MCP Server configuration, bearer token,
 * pending human-review queue, and bounded activity audit trail.
 *
 * Works with either Android [SharedPreferences] or in-memory state (for pure JVM unit tests).
 */
class McpStore(
    private val prefs: SharedPreferences? = null
) {
    private val lock = Any()
    private val secureRandom = SecureRandom()

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<McpServerConfig> = _config.asStateFlow()

    private val _pendingActions = MutableStateFlow(loadPendingActions())
    val pendingActions: StateFlow<List<McpPendingAction>> = _pendingActions.asStateFlow()

    private val _auditLog = MutableStateFlow(loadAuditLog())
    val auditLog: StateFlow<List<McpAuditEntry>> = _auditLog.asStateFlow()

    fun updateConfig(transform: (McpServerConfig) -> McpServerConfig): McpServerConfig {
        synchronized(lock) {
            val current = _config.value
            val updated = transform(current).let { cfg ->
                val validPort = cfg.port.coerceIn(McpServerConfig.MIN_PORT, McpServerConfig.MAX_PORT)
                val token = cfg.bearerToken.ifBlank { generateSecureToken() }
                val cap = cfg.autoAcceptMaxAmountCents.coerceAtLeast(0L)
                cfg.copy(port = validPort, bearerToken = token, autoAcceptMaxAmountCents = cap)
            }
            _config.value = updated
            saveConfig(updated)
            return updated
        }
    }

    fun rotateBearerToken(): String {
        val newToken = generateSecureToken()
        updateConfig { it.copy(bearerToken = newToken) }
        return newToken
    }

    fun enqueuePendingAction(action: McpPendingAction) {
        synchronized(lock) {
            val next = (listOf(action) + _pendingActions.value).take(MAX_PENDING_ACTIONS)
            _pendingActions.value = next
            savePendingActions(next)
        }
    }

    fun getActionById(actionId: String): McpPendingAction? {
        synchronized(lock) {
            return _pendingActions.value.firstOrNull { it.id == actionId }
        }
    }

    fun updatePendingActionStatus(
        actionId: String,
        status: McpActionStatus,
        resolutionNote: String? = null
    ): McpPendingAction? {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            var updatedItem: McpPendingAction? = null
            val next = _pendingActions.value.map { item ->
                if (item.id == actionId) {
                    val copy = item.copy(
                        status = status,
                        resolvedAtMs = now,
                        resolutionNote = resolutionNote
                    )
                    updatedItem = copy
                    copy
                } else {
                    item
                }
            }
            _pendingActions.value = next
            savePendingActions(next)
            return updatedItem
        }
    }

    fun clearResolvedActions() {
        synchronized(lock) {
            val next = _pendingActions.value.filter { it.status == McpActionStatus.PENDING }
            _pendingActions.value = next
            savePendingActions(next)
        }
    }

    fun recordAudit(
        method: String,
        toolName: String? = null,
        clientLabel: String,
        outcome: McpAuditOutcome,
        summary: String
    ) {
        synchronized(lock) {
            val entry = McpAuditEntry(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                method = method,
                toolName = toolName,
                clientLabel = clientLabel.take(64),
                outcome = outcome,
                summary = summary.take(240)
            )
            val next = (listOf(entry) + _auditLog.value).take(MAX_AUDIT_ENTRIES)
            _auditLog.value = next
            saveAuditLog(next)
        }
    }

    fun clearAuditLog() {
        synchronized(lock) {
            _auditLog.value = emptyList()
            saveAuditLog(emptyList())
        }
    }

    fun generateSecureToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        return "gpp_mcp_$encoded"
    }

    private fun loadConfig(): McpServerConfig {
        val raw = prefs?.getString(KEY_CONFIG_JSON, null)
        if (raw.isNullOrBlank()) {
            val initial = McpServerConfig(bearerToken = generateSecureToken())
            saveConfig(initial)
            return initial
        }
        return runCatching {
            val obj = McpJsonObj.parse(raw)
            val policiesObj = obj.optObject("policies")
            val policies = McpCapability.entries.associateWith { cap ->
                val rawPolicy = policiesObj?.optString(cap.id, "")?.takeIf { it.isNotBlank() }
                val parsed = if (rawPolicy != null) McpAccessPolicy.fromWireName(rawPolicy) else cap.defaultPolicy
                if (parsed in cap.allowedPolicies()) parsed else cap.defaultPolicy
            }
            val token = obj.optString("bearerToken", "").ifBlank { generateSecureToken() }
            McpServerConfig(
                enabled = obj.optBoolean("enabled", false),
                port = obj.optInt("port", McpServerConfig.DEFAULT_PORT)
                    .coerceIn(McpServerConfig.MIN_PORT, McpServerConfig.MAX_PORT),
                bindMode = McpBindMode.fromWireName(obj.optString("bindMode", "loopback")),
                bearerToken = token,
                policies = policies,
                autoAcceptMaxAmountCents = obj.optLong(
                    "autoAcceptMaxAmountCents",
                    McpServerConfig.DEFAULT_AUTO_ACCEPT_CAP_CENTS
                ).coerceAtLeast(0L),
                protectHiddenAccounts = obj.optBoolean("protectHiddenAccounts", true),
                pauseWhenAppLocked = obj.optBoolean("pauseWhenAppLocked", true),
                keepAwakeWithWakeLock = obj.optBoolean("keepAwakeWithWakeLock", true)
            )
        }.getOrElse {
            val fallback = McpServerConfig(bearerToken = generateSecureToken())
            saveConfig(fallback)
            fallback
        }
    }

    private fun saveConfig(config: McpServerConfig) {
        val p = prefs ?: return
        val policiesObj = McpJsonObj()
        config.policies.forEach { (cap, pol) ->
            policiesObj.put(cap.id, pol.wireName)
        }
        val root = McpJsonObj().apply {
            put("enabled", config.enabled)
            put("port", config.port)
            put("bindMode", config.bindMode.wireName)
            put("bearerToken", config.bearerToken)
            put("policies", policiesObj)
            put("autoAcceptMaxAmountCents", config.autoAcceptMaxAmountCents)
            put("protectHiddenAccounts", config.protectHiddenAccounts)
            put("pauseWhenAppLocked", config.pauseWhenAppLocked)
            put("keepAwakeWithWakeLock", config.keepAwakeWithWakeLock)
        }
        p.edit().putString(KEY_CONFIG_JSON, root.toJsonString()).apply()
    }

    private fun loadPendingActions(): List<McpPendingAction> {
        val raw = prefs?.getString(KEY_PENDING_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = McpJsonArr.parse(raw)
            buildList(arr.size) {
                for (i in 0 until arr.size) {
                    val obj = arr.optObject(i) ?: continue
                    val cap = McpCapability.fromId(obj.optString("capability")) ?: continue
                    val detailsArr = obj.optArray("detailLines")
                    val details = buildList {
                        if (detailsArr != null) {
                            for (j in 0 until detailsArr.size) {
                                add(detailsArr.optString(j, ""))
                            }
                        }
                    }
                    add(
                        McpPendingAction(
                            id = obj.optString("id"),
                            toolName = obj.optString("toolName"),
                            capability = cap,
                            clientLabel = obj.optString("clientLabel", "MCP Agent"),
                            summary = obj.optString("summary", ""),
                            detailLines = details,
                            amountCents = if (obj.has("amountCents") && !obj.isNull("amountCents")) obj.optLong("amountCents") else null,
                            currencyCode = obj.optString("currencyCode", "").takeIf { it.isNotBlank() },
                            escalationReason = obj.optString("escalationReason", "").takeIf { it.isNotBlank() },
                            argumentsJson = obj.optString("argumentsJson", "{}"),
                            createdAtMs = obj.optLong("createdAtMs", 0L),
                            status = McpActionStatus.fromWireName(obj.optString("status", "pending")),
                            resolvedAtMs = if (obj.has("resolvedAtMs") && !obj.isNull("resolvedAtMs")) obj.optLong("resolvedAtMs") else null,
                            resolutionNote = obj.optString("resolutionNote", "").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun savePendingActions(list: List<McpPendingAction>) {
        val p = prefs ?: return
        val arr = McpJsonArr()
        list.take(MAX_PENDING_ACTIONS).forEach { item ->
            val details = McpJsonArr()
            item.detailLines.forEach { details.add(it) }
            arr.add(
                McpJsonObj().apply {
                    put("id", item.id)
                    put("toolName", item.toolName)
                    put("capability", item.capability.id)
                    put("clientLabel", item.clientLabel)
                    put("summary", item.summary)
                    put("detailLines", details)
                    if (item.amountCents != null) put("amountCents", item.amountCents)
                    if (item.currencyCode != null) put("currencyCode", item.currencyCode)
                    if (item.escalationReason != null) put("escalationReason", item.escalationReason)
                    put("argumentsJson", item.argumentsJson)
                    put("createdAtMs", item.createdAtMs)
                    put("status", item.status.wireName)
                    if (item.resolvedAtMs != null) put("resolvedAtMs", item.resolvedAtMs)
                    if (item.resolutionNote != null) put("resolutionNote", item.resolutionNote)
                }
            )
        }
        p.edit().putString(KEY_PENDING_JSON, arr.toJsonString()).apply()
    }

    private fun loadAuditLog(): List<McpAuditEntry> {
        val raw = prefs?.getString(KEY_AUDIT_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = McpJsonArr.parse(raw)
            buildList(arr.size) {
                for (i in 0 until arr.size) {
                    val obj = arr.optObject(i) ?: continue
                    add(
                        McpAuditEntry(
                            id = obj.optString("id"),
                            timestampMs = obj.optLong("timestampMs", 0L),
                            method = obj.optString("method"),
                            toolName = obj.optString("toolName", "").takeIf { it.isNotBlank() },
                            clientLabel = obj.optString("clientLabel", "MCP Agent"),
                            outcome = McpAuditOutcome.fromWireName(obj.optString("outcome")),
                            summary = obj.optString("summary", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveAuditLog(list: List<McpAuditEntry>) {
        val p = prefs ?: return
        val arr = McpJsonArr()
        list.take(MAX_AUDIT_ENTRIES).forEach { entry ->
            arr.add(
                McpJsonObj().apply {
                    put("id", entry.id)
                    put("timestampMs", entry.timestampMs)
                    put("method", entry.method)
                    if (entry.toolName != null) put("toolName", entry.toolName)
                    put("clientLabel", entry.clientLabel)
                    put("outcome", entry.outcome.wireName)
                    put("summary", entry.summary)
                }
            )
        }
        p.edit().putString(KEY_AUDIT_JSON, arr.toJsonString()).apply()
    }

    companion object {
        private const val KEY_CONFIG_JSON = "mcp_server_config_v1"
        private const val KEY_PENDING_JSON = "mcp_pending_actions_v1"
        private const val KEY_AUDIT_JSON = "mcp_audit_log_v1"
        private const val MAX_PENDING_ACTIONS = 100
        private const val MAX_AUDIT_ENTRIES = 200
    }
}
