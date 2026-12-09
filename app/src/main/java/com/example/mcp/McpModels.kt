package com.example.mcp

import androidx.compose.runtime.Immutable

/**
 * Granular execution policy for each MCP capability.
 */
enum class McpAccessPolicy(val wireName: String) {
    /** Capability is completely blocked and hidden from agents. */
    DENY("deny"),
    /** Agent calls are validated and held in the Human Review queue until the user approves or rejects. */
    REQUIRE_REVIEW("require_review"),
    /** Agent calls execute directly against the ledger (still subject to amount cap & double-entry checks). */
    AUTO_ACCEPT("auto_accept");

    companion object {
        fun fromWireName(value: String?): McpAccessPolicy =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: DENY
    }
}

/**
 * Fine-grained capabilities that an external MCP agent can be granted or denied.
 */
enum class McpCapability(
    val id: String,
    val isWrite: Boolean,
    val isDestructive: Boolean,
    val defaultPolicy: McpAccessPolicy
) {
    READ_ACCOUNTS(
        id = "read_accounts",
        isWrite = false,
        isDestructive = false,
        defaultPolicy = McpAccessPolicy.AUTO_ACCEPT
    ),
    READ_TRANSACTIONS(
        id = "read_transactions",
        isWrite = false,
        isDestructive = false,
        defaultPolicy = McpAccessPolicy.AUTO_ACCEPT
    ),
    READ_REPORTS(
        id = "read_reports",
        isWrite = false,
        isDestructive = false,
        defaultPolicy = McpAccessPolicy.AUTO_ACCEPT
    ),
    READ_SCHEDULED(
        id = "read_scheduled",
        isWrite = false,
        isDestructive = false,
        defaultPolicy = McpAccessPolicy.AUTO_ACCEPT
    ),
    CREATE_TRANSACTION(
        id = "create_transaction",
        isWrite = true,
        isDestructive = false,
        defaultPolicy = McpAccessPolicy.REQUIRE_REVIEW
    ),
    UPDATE_TRANSACTION(
        id = "update_transaction",
        isWrite = true,
        isDestructive = false,
        defaultPolicy = McpAccessPolicy.REQUIRE_REVIEW
    ),
    DELETE_TRANSACTION(
        id = "delete_transaction",
        isWrite = true,
        isDestructive = true,
        defaultPolicy = McpAccessPolicy.DENY
    ),
    MANAGE_ACCOUNTS(
        id = "manage_accounts",
        isWrite = true,
        isDestructive = true,
        defaultPolicy = McpAccessPolicy.DENY
    );

    /**
     * Read capabilities only toggle between DENY and AUTO_ACCEPT;
     * write capabilities support DENY, REQUIRE_REVIEW, and AUTO_ACCEPT.
     */
    fun allowedPolicies(): List<McpAccessPolicy> = if (isWrite) {
        listOf(McpAccessPolicy.DENY, McpAccessPolicy.REQUIRE_REVIEW, McpAccessPolicy.AUTO_ACCEPT)
    } else {
        listOf(McpAccessPolicy.DENY, McpAccessPolicy.AUTO_ACCEPT)
    }

    companion object {
        fun fromId(id: String?): McpCapability? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }

        fun defaultPolicyMap(): Map<McpCapability, McpAccessPolicy> =
            entries.associateWith { it.defaultPolicy }
    }
}

enum class McpSafetyPreset {
    READ_ONLY,
    HUMAN_REVIEW,
    TRUSTED_AUTO,
    CUSTOM
}

enum class McpBindMode(val wireName: String, val bindHost: String) {
    /** Localhost only (127.0.0.1) — safest for on-device agents or adb port forwarding. */
    LOOPBACK_ONLY("loopback", "127.0.0.1"),
    /** Local Wi-Fi / LAN interface (0.0.0.0) — allows trusted agents on the same network. */
    LAN_WIFI("lan", "0.0.0.0");

    companion object {
        fun fromWireName(value: String?): McpBindMode =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: LOOPBACK_ONLY
    }
}

@Immutable
data class McpServerConfig(
    val enabled: Boolean = false,
    val port: Int = DEFAULT_PORT,
    val bindMode: McpBindMode = McpBindMode.LOOPBACK_ONLY,
    val bearerToken: String = "",
    val policies: Map<McpCapability, McpAccessPolicy> = McpCapability.defaultPolicyMap(),
    /**
     * Even when a write capability is set to AUTO_ACCEPT, any transaction whose base-currency
     * amount exceeds this cap is automatically escalated to Human Review. 0 = unlimited.
     */
    val autoAcceptMaxAmountCents: Long = DEFAULT_AUTO_ACCEPT_CAP_CENTS,
    val protectHiddenAccounts: Boolean = true,
    val pauseWhenAppLocked: Boolean = true,
    val keepAwakeWithWakeLock: Boolean = true
) {
    fun policyFor(capability: McpCapability): McpAccessPolicy =
        policies[capability] ?: capability.defaultPolicy

    fun detectPreset(): McpSafetyPreset {
        val readOnlyMatch = McpCapability.entries.all { cap ->
            val p = policyFor(cap)
            if (cap.isWrite) p == McpAccessPolicy.DENY else p == McpAccessPolicy.AUTO_ACCEPT
        }
        if (readOnlyMatch) return McpSafetyPreset.READ_ONLY

        val reviewMatch = McpCapability.entries.all { cap ->
            policyFor(cap) == cap.defaultPolicy
        }
        if (reviewMatch) return McpSafetyPreset.HUMAN_REVIEW

        val trustedMatch = McpCapability.entries.all { cap ->
            val p = policyFor(cap)
            when (cap) {
                McpCapability.READ_ACCOUNTS,
                McpCapability.READ_TRANSACTIONS,
                McpCapability.READ_REPORTS,
                McpCapability.READ_SCHEDULED,
                McpCapability.CREATE_TRANSACTION,
                McpCapability.UPDATE_TRANSACTION -> p == McpAccessPolicy.AUTO_ACCEPT
                McpCapability.DELETE_TRANSACTION,
                McpCapability.MANAGE_ACCOUNTS -> p == McpAccessPolicy.REQUIRE_REVIEW
            }
        }
        if (trustedMatch) return McpSafetyPreset.TRUSTED_AUTO

        return McpSafetyPreset.CUSTOM
    }

    fun withPreset(preset: McpSafetyPreset): McpServerConfig {
        val next = when (preset) {
            McpSafetyPreset.READ_ONLY -> McpCapability.entries.associateWith { cap ->
                if (cap.isWrite) McpAccessPolicy.DENY else McpAccessPolicy.AUTO_ACCEPT
            }
            McpSafetyPreset.HUMAN_REVIEW -> McpCapability.defaultPolicyMap()
            McpSafetyPreset.TRUSTED_AUTO -> McpCapability.entries.associateWith { cap ->
                when (cap) {
                    McpCapability.READ_ACCOUNTS,
                    McpCapability.READ_TRANSACTIONS,
                    McpCapability.READ_REPORTS,
                    McpCapability.READ_SCHEDULED,
                    McpCapability.CREATE_TRANSACTION,
                    McpCapability.UPDATE_TRANSACTION -> McpAccessPolicy.AUTO_ACCEPT
                    McpCapability.DELETE_TRANSACTION,
                    McpCapability.MANAGE_ACCOUNTS -> McpAccessPolicy.REQUIRE_REVIEW
                }
            }
            McpSafetyPreset.CUSTOM -> policies
        }
        return copy(policies = next)
    }

    companion object {
        const val DEFAULT_PORT = 8765
        const val MIN_PORT = 1024
        const val MAX_PORT = 65535
        const val DEFAULT_AUTO_ACCEPT_CAP_CENTS = 500_000L // 5,000.00 in base currency
    }
}

enum class McpActionStatus(val wireName: String) {
    PENDING("pending"),
    APPROVED("approved"),
    REJECTED("rejected"),
    FAILED("failed");

    companion object {
        fun fromWireName(value: String?): McpActionStatus =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: PENDING
    }
}

@Immutable
data class McpPendingAction(
    val id: String,
    val toolName: String,
    val capability: McpCapability,
    val clientLabel: String,
    val summary: String,
    val detailLines: List<String> = emptyList(),
    val amountCents: Long? = null,
    val currencyCode: String? = null,
    val escalationReason: String? = null,
    val argumentsJson: String,
    val createdAtMs: Long,
    val status: McpActionStatus = McpActionStatus.PENDING,
    val resolvedAtMs: Long? = null,
    val resolutionNote: String? = null
)

enum class McpAuditOutcome(val wireName: String) {
    EXECUTED("executed"),
    QUEUED_FOR_REVIEW("queued_for_review"),
    APPROVED("approved"),
    REJECTED("rejected"),
    DENIED_PERMISSION("denied_permission"),
    DENIED_AUTH("denied_auth"),
    RATE_LIMITED("rate_limited"),
    ERROR("error");

    companion object {
        fun fromWireName(value: String?): McpAuditOutcome =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: ERROR
    }
}

@Immutable
data class McpAuditEntry(
    val id: String,
    val timestampMs: Long,
    val method: String,
    val toolName: String? = null,
    val clientLabel: String,
    val outcome: McpAuditOutcome,
    val summary: String
)

@Immutable
data class McpServerRuntimeState(
    val isRunning: Boolean = false,
    val boundAddress: String = "127.0.0.1",
    val boundPort: Int = McpServerConfig.DEFAULT_PORT,
    val lanIpAddress: String? = null,
    val activeSessionsCount: Int = 0,
    val totalRequestsHandled: Long = 0L,
    val lastError: String? = null,
    val startedAtMs: Long? = null,
    val foregroundServiceActive: Boolean = false,
    val wakeLockHeld: Boolean = false
) {
    fun primaryEndpointUrl(bindMode: McpBindMode): String {
        val host = when {
            bindMode == McpBindMode.LAN_WIFI && !lanIpAddress.isNullOrBlank() -> lanIpAddress
            else -> "127.0.0.1"
        }
        return "http://$host:$boundPort/mcp"
    }
}
