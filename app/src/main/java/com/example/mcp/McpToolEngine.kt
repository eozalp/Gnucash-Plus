package com.example.mcp

import com.example.model.Account
import com.example.model.AccountType
import com.example.model.ScheduledTransaction
import com.example.model.SupportedCurrencies
import com.example.model.TransactionWithSplits
import com.example.ui.util.CurrencyUtils
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

/**
 * Abstraction bridging the MCP server to the active GnuCash ledger repository/ViewModel.
 */
interface McpLedgerBridge {
    fun getActiveBookName(): String
    fun getBaseCurrency(): String
    fun getLedgerCurrency(): String
    fun isAppLocked(): Boolean
    fun getAccounts(): List<Account>
    fun getAccountFullPathMap(): Map<String, String>
    fun getTransactions(): List<TransactionWithSplits>
    fun getScheduledTransactions(): List<ScheduledTransaction>
    fun getRatesMap(): Map<String, Double>
    fun getTotalAssetsCents(): Long
    fun getTotalLiabilitiesCents(): Long
    fun getNetWorthCents(): Long
    suspend fun createSimpleTransaction(
        title: String,
        timestampMs: Long,
        note: String,
        fromAccountId: String,
        toAccountId: String,
        amountCents: Long,
        currencyCode: String,
        transactionNumber: String
    ): String
    suspend fun updateTransaction(txn: TransactionWithSplits)
    suspend fun updateSplitReconciledState(splitId: String, state: String)
    suspend fun deleteTransaction(transactionId: String): Boolean
    suspend fun createAccount(account: Account): String
    suspend fun deleteAccount(accountId: String): String
}

/**
 * Result of executing or dispatching a JSON-RPC 2.0 MCP message.
 */
data class McpRpcDispatchResult(
    val responseJson: String?, // null for JSON-RPC notifications (HTTP 202)
    val isNotification: Boolean = false
)

/**
 * Core Model Context Protocol (MCP 2025-03-26) JSON-RPC 2.0 dispatcher with:
 * - Granular per-capability permissions (DENY / REQUIRE_REVIEW / AUTO_ACCEPT)
 * - Automatic Human Review escalation when an AUTO_ACCEPT transaction exceeds the safety cap
 * - Hidden account protection and app-lock pause enforcement
 * - Re-validated human approval / rejection execution
 */
class McpToolEngine(
    private val store: McpStore,
    private val bridge: McpLedgerBridge
) {

    suspend fun handleJsonRpc(
        rawBody: String,
        clientLabel: String = "MCP Client"
    ): McpRpcDispatchResult {
        val req = runCatching { McpJsonObj.parse(rawBody) }.getOrNull()
            ?: return McpRpcDispatchResult(
                responseJson = jsonRpcError(null, -32700, "Parse error: invalid JSON")
            )

        val jsonrpc = req.optString("jsonrpc", "")
        val method = req.optString("method", "")
        val hasId = req.has("id") && !req.isNull("id")
        val id: Any? = if (hasId) req.getRaw("id") else null

        if (jsonrpc != "2.0" || method.isBlank()) {
            return McpRpcDispatchResult(
                responseJson = jsonRpcError(id, -32600, "Invalid Request: expected JSON-RPC 2.0 with method")
            )
        }

        // JSON-RPC notifications have no id and expect no response body (HTTP 202).
        if (!hasId) {
            if (method == "notifications/initialized") {
                store.recordAudit(
                    method = method,
                    clientLabel = clientLabel,
                    outcome = McpAuditOutcome.EXECUTED,
                    summary = "Agent session initialized"
                )
            }
            return McpRpcDispatchResult(responseJson = null, isNotification = true)
        }

        val config = store.config.value
        if (config.pauseWhenAppLocked && bridge.isAppLocked() && method != "ping") {
            store.recordAudit(
                method = method,
                clientLabel = clientLabel,
                outcome = McpAuditOutcome.DENIED_PERMISSION,
                summary = "Blocked while app is PIN-locked"
            )
            return McpRpcDispatchResult(
                responseJson = jsonRpcError(id, -32004, "App is currently locked. Unlock GnuCash Pocket Plus to resume MCP access.")
            )
        }

        val params = req.optObject("params") ?: McpJsonObj()

        return when (method) {
            "initialize" -> {
                val clientName = params.optObject("clientInfo")?.optString("name", "")?.takeIf { it.isNotBlank() }
                    ?: clientLabel
                store.recordAudit(
                    method = method,
                    clientLabel = clientName,
                    outcome = McpAuditOutcome.EXECUTED,
                    summary = "Handshake completed ($PROTOCOL_VERSION)"
                )
                val result = McpJsonObj().apply {
                    put("protocolVersion", PROTOCOL_VERSION)
                    put(
                        "capabilities",
                        McpJsonObj().apply {
                            put("tools", McpJsonObj().put("listChanged", true))
                            put("resources", McpJsonObj().put("subscribe", false).put("listChanged", false))
                        }
                    )
                    put(
                        "serverInfo",
                        McpJsonObj().apply {
                            put("name", SERVER_NAME)
                            put("version", SERVER_VERSION)
                        }
                    )
                    put(
                        "instructions",
                        "GnuCash Pocket Plus embedded double-entry ledger MCP server. Write actions may return status='pending_human_review' with an actionId; poll get_action_status or wait for human approval."
                    )
                }
                McpRpcDispatchResult(jsonRpcResult(id, result))
            }

            "ping" -> McpRpcDispatchResult(jsonRpcResult(id, McpJsonObj()))

            "tools/list" -> {
                val toolsArr = McpToolSchemas.toMcpToolsJson(config)
                McpRpcDispatchResult(jsonRpcResult(id, McpJsonObj().put("tools", toolsArr)))
            }

            "tools/call" -> {
                val toolName = params.optString("name", "").trim()
                val args = params.optObject("arguments") ?: McpJsonObj()
                val response = handleToolCall(id, toolName, args, config, clientLabel)
                McpRpcDispatchResult(response)
            }

            "resources/list" -> {
                val resources = McpJsonArr()
                if (config.policyFor(McpCapability.READ_REPORTS) != McpAccessPolicy.DENY) {
                    resources.add(
                        resourceJson(
                            uri = "gnucash://ledger/overview",
                            name = "Ledger Financial Overview",
                            description = "Active book metadata, net worth, total assets, and liabilities."
                        )
                    )
                }
                if (config.policyFor(McpCapability.READ_ACCOUNTS) != McpAccessPolicy.DENY) {
                    resources.add(
                        resourceJson(
                            uri = "gnucash://ledger/accounts",
                            name = "Chart of Accounts",
                            description = "Hierarchical account list with balances."
                        )
                    )
                }
                resources.add(
                    resourceJson(
                        uri = "gnucash://ledger/permissions",
                        name = "Active MCP Permissions",
                        description = "Current granular capability policies and safety limits."
                    )
                )
                McpRpcDispatchResult(jsonRpcResult(id, McpJsonObj().put("resources", resources)))
            }

            "resources/read" -> {
                val uri = params.optString("uri", "").trim()
                McpRpcDispatchResult(handleResourceRead(id, uri, config, clientLabel))
            }

            else -> McpRpcDispatchResult(
                jsonRpcError(id, -32601, "Method not found: $method")
            )
        }
    }

    private suspend fun handleToolCall(
        id: Any?,
        toolName: String,
        args: McpJsonObj,
        config: McpServerConfig,
        clientLabel: String
    ): String {
        val descriptor = McpToolSchemas.descriptorFor(toolName)
            ?: return jsonRpcError(id, -32602, "Unknown tool: $toolName")

        val cap = descriptor.capability
        val policy = cap?.let { config.policyFor(it) } ?: McpAccessPolicy.AUTO_ACCEPT
        if (policy == McpAccessPolicy.DENY) {
            store.recordAudit(
                method = "tools/call",
                toolName = toolName,
                clientLabel = clientLabel,
                outcome = McpAuditOutcome.DENIED_PERMISSION,
                summary = "Blocked by granular permission (${cap?.id})"
            )
            return jsonRpcError(
                id,
                -32003,
                "Permission denied: capability '${cap?.id}' is disabled in GnuCash Pocket Plus MCP settings."
            )
        }

        return try {
            when (toolName) {
                "list_accounts" -> executeListAccounts(id, args, config, clientLabel)
                "get_account_balance" -> executeGetAccountBalance(id, args, config, clientLabel)
                "list_transactions" -> executeListTransactions(id, args, config, clientLabel)
                "get_financial_summary" -> executeGetFinancialSummary(id, clientLabel)
                "get_exchange_rates" -> executeGetExchangeRates(id, clientLabel)
                "list_scheduled_transactions" -> executeListScheduled(id, clientLabel)
                "get_action_status" -> executeGetActionStatus(id, args, clientLabel)
                "create_transaction" -> handleCreateTransaction(id, args, config, policy, clientLabel)
                "update_transaction" -> handleUpdateTransaction(id, args, config, policy, clientLabel)
                "delete_transaction" -> handleDeleteTransaction(id, args, config, policy, clientLabel)
                "create_account" -> handleCreateAccount(id, args, config, policy, clientLabel)
                "delete_account" -> handleDeleteAccount(id, args, config, policy, clientLabel)
                else -> jsonRpcError(id, -32602, "Unsupported tool: $toolName")
            }
        } catch (e: IllegalArgumentException) {
            store.recordAudit(
                method = "tools/call",
                toolName = toolName,
                clientLabel = clientLabel,
                outcome = McpAuditOutcome.ERROR,
                summary = e.message ?: "Invalid arguments"
            )
            toolErrorResult(id, e.message ?: "Invalid arguments")
        } catch (e: Exception) {
            store.recordAudit(
                method = "tools/call",
                toolName = toolName,
                clientLabel = clientLabel,
                outcome = McpAuditOutcome.ERROR,
                summary = e.message ?: "Execution failed"
            )
            toolErrorResult(id, "Execution error: ${e.message ?: "unexpected failure"}")
        }
    }

    // --- READ TOOLS ---

    private fun visibleAccounts(config: McpServerConfig): List<Account> {
        val all = bridge.getAccounts()
        return if (config.protectHiddenAccounts) all.filterNot { it.isHidden } else all
    }

    private fun resolveAccount(query: String, config: McpServerConfig): Account? {
        val needle = query.trim()
        if (needle.isEmpty()) return null
        val accounts = visibleAccounts(config)
        val pathMap = bridge.getAccountFullPathMap()
        accounts.firstOrNull { it.id == needle }?.let { return it }
        accounts.firstOrNull { pathMap[it.id].equals(needle, ignoreCase = true) }?.let { return it }
        val byName = accounts.filter { it.name.equals(needle, ignoreCase = true) }
        return if (byName.size == 1) byName.first() else null
    }

    private fun executeListAccounts(
        id: Any?,
        args: McpJsonObj,
        config: McpServerConfig,
        clientLabel: String
    ): String {
        val typeFilter = args.optString("type", "").trim().uppercase(Locale.US)
        val query = args.optString("query", "").trim().lowercase(Locale.US)
        val includePlaceholders = args.optBoolean("includePlaceholders", true)
        val pathMap = bridge.getAccountFullPathMap()
        val baseCurrency = bridge.getBaseCurrency()

        val filtered = visibleAccounts(config).filter { acc ->
            if (!includePlaceholders && acc.isPlaceholder) return@filter false
            if (typeFilter.isNotEmpty() && !acc.type.name.equals(typeFilter, ignoreCase = true)) return@filter false
            if (query.isNotEmpty()) {
                val path = (pathMap[acc.id] ?: acc.name).lowercase(Locale.US)
                if (!path.contains(query) && !acc.name.lowercase(Locale.US).contains(query)) return@filter false
            }
            true
        }

        val arr = McpJsonArr()
        for (acc in filtered) {
            arr.add(
                McpJsonObj().apply {
                    put("id", acc.id)
                    put("name", acc.name)
                    put("fullPath", pathMap[acc.id] ?: acc.name)
                    put("type", acc.type.name)
                    put("currency", acc.currency)
                    put("isPlaceholder", acc.isPlaceholder)
                    put("balance", acc.totalBalanceCents / 100.0)
                    put("balanceBase", acc.totalBalanceBaseCents / 100.0)
                    put("baseCurrency", baseCurrency)
                }
            )
        }
        val payload = McpJsonObj().apply {
            put("book", bridge.getActiveBookName())
            put("count", filtered.size)
            put("accounts", arr)
        }
        store.recordAudit("tools/call", "list_accounts", clientLabel, McpAuditOutcome.EXECUTED, "Returned ${filtered.size} accounts")
        return toolSuccessResult(id, payload)
    }

    private fun executeGetAccountBalance(
        id: Any?,
        args: McpJsonObj,
        config: McpServerConfig,
        clientLabel: String
    ): String {
        val query = args.optString("account", "").trim()
        val acc = resolveAccount(query, config)
            ?: throw IllegalArgumentException("Account not found or hidden: '$query'")
        val path = bridge.getAccountFullPathMap()[acc.id] ?: acc.name
        val payload = McpJsonObj().apply {
            put("id", acc.id)
            put("name", acc.name)
            put("fullPath", path)
            put("type", acc.type.name)
            put("currency", acc.currency)
            put("directBalance", acc.directBalanceCents / 100.0)
            put("totalBalance", acc.totalBalanceCents / 100.0)
            put("totalBalanceBase", acc.totalBalanceBaseCents / 100.0)
            put("baseCurrency", bridge.getBaseCurrency())
        }
        store.recordAudit("tools/call", "get_account_balance", clientLabel, McpAuditOutcome.EXECUTED, "Read balance for $path")
        return toolSuccessResult(id, payload)
    }

    private fun executeListTransactions(
        id: Any?,
        args: McpJsonObj,
        config: McpServerConfig,
        clientLabel: String
    ): String {
        val query = args.optString("query", "").trim().lowercase(Locale.US)
        val accountParam = args.optString("account", "").trim()
        val fromMs = if (args.has("fromTimestampMs") && !args.isNull("fromTimestampMs")) args.optLong("fromTimestampMs") else null
        val toMs = if (args.has("toTimestampMs") && !args.isNull("toTimestampMs")) args.optLong("toTimestampMs") else null
        val limit = args.optInt("limit", 25).coerceIn(1, 100)

        val visibleIds = visibleAccounts(config).mapTo(HashSet()) { it.id }
        val pathMap = bridge.getAccountFullPathMap()
        val accountFilterId = if (accountParam.isNotEmpty()) {
            resolveAccount(accountParam, config)?.id
                ?: throw IllegalArgumentException("Account not found or hidden: '$accountParam'")
        } else null

        val matching = bridge.getTransactions()
            .asSequence()
            .filter { txn ->
                if (config.protectHiddenAccounts && txn.splits.any { it.accountId !in visibleIds }) {
                    return@filter false
                }
                if (accountFilterId != null && txn.splits.none { it.accountId == accountFilterId }) return@filter false
                if (fromMs != null && txn.timestamp < fromMs) return@filter false
                if (toMs != null && txn.timestamp > toMs) return@filter false
                if (query.isNotEmpty()) {
                    val textHit = txn.title.lowercase(Locale.US).contains(query) ||
                        txn.note.lowercase(Locale.US).contains(query) ||
                        txn.splits.any { (pathMap[it.accountId] ?: "").lowercase(Locale.US).contains(query) }
                    if (!textHit) return@filter false
                }
                true
            }
            .take(limit)
            .toList()

        val arr = McpJsonArr()
        for (txn in matching) {
            val splitsArr = McpJsonArr()
            for (s in txn.splits) {
                splitsArr.add(
                    McpJsonObj().apply {
                        put("id", s.id)
                        put("accountId", s.accountId)
                        put("accountPath", pathMap[s.accountId] ?: s.accountId)
                        put("type", s.type.name)
                        put("amount", s.amountCents / 100.0)
                        put("currency", s.currencyCode)
                        put("reconciledState", s.reconciledState)
                    }
                )
            }
            arr.add(
                McpJsonObj().apply {
                    put("id", txn.id)
                    put("title", txn.title)
                    put("timestampMs", txn.timestamp)
                    put("currency", txn.currencyCode)
                    put("amount", txn.totalAmountCents / 100.0)
                    put("note", txn.note)
                    put("transactionNumber", txn.transactionNumber)
                    put("splits", splitsArr)
                }
            )
        }

        val payload = McpJsonObj().apply {
            put("count", matching.size)
            put("transactions", arr)
        }
        store.recordAudit("tools/call", "list_transactions", clientLabel, McpAuditOutcome.EXECUTED, "Returned ${matching.size} transactions")
        return toolSuccessResult(id, payload)
    }

    private fun executeGetFinancialSummary(id: Any?, clientLabel: String): String {
        val base = bridge.getBaseCurrency()
        val payload = McpJsonObj().apply {
            put("book", bridge.getActiveBookName())
            put("baseCurrency", base)
            put("ledgerCurrency", bridge.getLedgerCurrency())
            put("totalAssets", bridge.getTotalAssetsCents() / 100.0)
            put("totalLiabilities", bridge.getTotalLiabilitiesCents() / 100.0)
            put("netWorth", bridge.getNetWorthCents() / 100.0)
            put("accountCount", bridge.getAccounts().size)
            put("transactionCount", bridge.getTransactions().size)
        }
        store.recordAudit("tools/call", "get_financial_summary", clientLabel, McpAuditOutcome.EXECUTED, "Read financial summary ($base)")
        return toolSuccessResult(id, payload)
    }

    private fun executeGetExchangeRates(id: Any?, clientLabel: String): String {
        val ratesObj = McpJsonObj()
        bridge.getRatesMap().forEach { (code, rate) -> ratesObj.put(code, rate) }
        val payload = McpJsonObj().apply {
            put("ledgerCurrency", bridge.getLedgerCurrency())
            put("baseCurrency", bridge.getBaseCurrency())
            put("ratesToBase", ratesObj)
        }
        store.recordAudit("tools/call", "get_exchange_rates", clientLabel, McpAuditOutcome.EXECUTED, "Read exchange rates")
        return toolSuccessResult(id, payload)
    }

    private fun executeListScheduled(id: Any?, clientLabel: String): String {
        val pathMap = bridge.getAccountFullPathMap()
        val arr = McpJsonArr()
        val list = bridge.getScheduledTransactions()
        for (s in list) {
            arr.add(
                McpJsonObj().apply {
                    put("id", s.id)
                    put("title", s.templateTitle)
                    put("amount", s.amountCents / 100.0)
                    put("currency", s.currencyCode)
                    put("fromAccount", pathMap[s.fromAccountId] ?: s.fromAccountId)
                    put("toAccount", pathMap[s.toAccountId] ?: s.toAccountId)
                    put("frequency", s.frequency.name)
                    put("nextRunDateMs", s.nextRunDate)
                    put("isEnabled", s.isEnabled)
                }
            )
        }
        val payload = McpJsonObj().apply {
            put("count", list.size)
            put("scheduledTransactions", arr)
        }
        store.recordAudit("tools/call", "list_scheduled_transactions", clientLabel, McpAuditOutcome.EXECUTED, "Returned ${list.size} scheduled items")
        return toolSuccessResult(id, payload)
    }

    private fun executeGetActionStatus(id: Any?, args: McpJsonObj, clientLabel: String): String {
        val actionId = args.optString("actionId", "").trim()
        if (actionId.isEmpty()) throw IllegalArgumentException("actionId is required")
        val action = store.getActionById(actionId)
            ?: throw IllegalArgumentException("No queued action found for actionId='$actionId'")
        val payload = McpJsonObj().apply {
            put("actionId", action.id)
            put("toolName", action.toolName)
            put("status", action.status.wireName)
            put("summary", action.summary)
            put("createdAtMs", action.createdAtMs)
            if (action.resolvedAtMs != null) put("resolvedAtMs", action.resolvedAtMs)
            if (action.resolutionNote != null) put("resolutionNote", action.resolutionNote)
        }
        store.recordAudit("tools/call", "get_action_status", clientLabel, McpAuditOutcome.EXECUTED, "Checked status: ${action.status.wireName}")
        return toolSuccessResult(id, payload)
    }

    // --- WRITE TOOLS (SUPPORTING HUMAN REVIEW OR AUTO-ACCEPT) ---

    private suspend fun handleCreateTransaction(
        id: Any?,
        args: McpJsonObj,
        config: McpServerConfig,
        policy: McpAccessPolicy,
        clientLabel: String
    ): String {
        val title = args.optString("title", "").trim().take(160)
        if (title.isEmpty()) throw IllegalArgumentException("title is required")
        val rawAmount = args.optDouble("amount", Double.NaN)
        if (!rawAmount.isFinite() || rawAmount <= 0.0 || rawAmount > MAX_SINGLE_TXN_UNITS) {
            throw IllegalArgumentException("amount must be a positive finite number")
        }
        val amountCents = (rawAmount * 100.0).roundToLong()
        if (amountCents <= 0L) throw IllegalArgumentException("amount must be at least 0.01")

        val fromQuery = args.optString("fromAccount", "").trim()
        val toQuery = args.optString("toAccount", "").trim()
        val fromAcc = resolveAccount(fromQuery, config)
            ?: throw IllegalArgumentException("Source account not found or hidden: '$fromQuery'")
        val toAcc = resolveAccount(toQuery, config)
            ?: throw IllegalArgumentException("Destination account not found or hidden: '$toQuery'")
        if (fromAcc.id == toAcc.id) throw IllegalArgumentException("fromAccount and toAccount must differ")
        if (fromAcc.isPlaceholder || toAcc.isPlaceholder) {
            throw IllegalArgumentException("Cannot post transactions directly to placeholder accounts")
        }

        val currency = SupportedCurrencies.normalizeCode(
            args.optString("currency", "").ifBlank { bridge.getLedgerCurrency() }
        )
        val note = args.optString("note", "").trim().take(400)
        val txnNumber = args.optString("transactionNumber", "").trim().take(40)
        val timestampMs = args.optLong("timestampMs", System.currentTimeMillis())
            .takeIf { it > 0L } ?: System.currentTimeMillis()

        val pathMap = bridge.getAccountFullPathMap()
        val fromPath = pathMap[fromAcc.id] ?: fromAcc.name
        val toPath = pathMap[toAcc.id] ?: toAcc.name
        val baseCurrency = bridge.getBaseCurrency()
        val amountBaseCents = CurrencyUtils.convertCents(amountCents, currency, baseCurrency, bridge.getRatesMap())

        val capExceeded = policy == McpAccessPolicy.AUTO_ACCEPT &&
            config.autoAcceptMaxAmountCents > 0L &&
            amountBaseCents > config.autoAcceptMaxAmountCents

        val normalizedArgs = McpJsonObj().apply {
            put("title", title)
            put("amountCents", amountCents)
            put("currency", currency)
            put("fromAccountId", fromAcc.id)
            put("toAccountId", toAcc.id)
            put("note", note)
            put("transactionNumber", txnNumber)
            put("timestampMs", timestampMs)
        }

        val formattedAmt = String.format(Locale.US, "%.2f %s", amountCents / 100.0, currency)
        val summary = "$title · $formattedAmt"

        if (policy == McpAccessPolicy.REQUIRE_REVIEW || capExceeded) {
            val reason = if (capExceeded) {
                val capStr = String.format(Locale.US, "%.2f %s", config.autoAcceptMaxAmountCents / 100.0, baseCurrency)
                "Auto-accept limit exceeded (max $capStr)"
            } else {
                "Policy requires human review"
            }
            val action = McpPendingAction(
                id = UUID.randomUUID().toString(),
                toolName = "create_transaction",
                capability = McpCapability.CREATE_TRANSACTION,
                clientLabel = clientLabel,
                summary = summary,
                detailLines = listOf(
                    "$fromPath → $toPath",
                    if (note.isNotBlank()) "Note: $note" else "Double-entry transfer"
                ),
                amountCents = amountCents,
                currencyCode = currency,
                escalationReason = reason,
                argumentsJson = normalizedArgs.toJsonString(),
                createdAtMs = System.currentTimeMillis()
            )
            store.enqueuePendingAction(action)
            store.recordAudit("tools/call", "create_transaction", clientLabel, McpAuditOutcome.QUEUED_FOR_REVIEW, "$summary ($reason)")
            return queuedForReviewResult(id, action)
        }

        val createdId = bridge.createSimpleTransaction(
            title = title,
            timestampMs = timestampMs,
            note = note,
            fromAccountId = fromAcc.id,
            toAccountId = toAcc.id,
            amountCents = amountCents,
            currencyCode = currency,
            transactionNumber = txnNumber
        )
        store.recordAudit("tools/call", "create_transaction", clientLabel, McpAuditOutcome.EXECUTED, "Auto-accepted: $summary")
        val payload = McpJsonObj().apply {
            put("status", "executed")
            put("transactionId", createdId)
            put("summary", summary)
            put("fromAccount", fromPath)
            put("toAccount", toPath)
        }
        return toolSuccessResult(id, payload)
    }

    private suspend fun handleUpdateTransaction(
        id: Any?,
        args: McpJsonObj,
        config: McpServerConfig,
        policy: McpAccessPolicy,
        clientLabel: String
    ): String {
        val txnId = args.optString("transactionId", "").trim()
        if (txnId.isEmpty()) throw IllegalArgumentException("transactionId is required")
        val existing = bridge.getTransactions().firstOrNull { it.id == txnId }
            ?: throw IllegalArgumentException("Transaction not found: '$txnId'")

        val visibleIds = visibleAccounts(config).mapTo(HashSet()) { it.id }
        if (config.protectHiddenAccounts && existing.splits.any { it.accountId !in visibleIds }) {
            throw IllegalArgumentException("Transaction involves a protected hidden account")
        }

        val newTitle = if (args.has("title") && !args.isNull("title")) args.optString("title").trim().take(160) else existing.title
        val newNote = if (args.has("note") && !args.isNull("note")) args.optString("note").trim().take(400) else existing.note
        val newNum = if (args.has("transactionNumber") && !args.isNull("transactionNumber")) args.optString("transactionNumber").trim().take(40) else existing.transactionNumber
        val reconciled = args.optString("reconciledState", "").trim().lowercase(Locale.US)
        if (reconciled.isNotEmpty() && reconciled !in setOf("n", "c", "y")) {
            throw IllegalArgumentException("reconciledState must be 'n', 'c', or 'y'")
        }

        val normalizedArgs = McpJsonObj().apply {
            put("transactionId", txnId)
            put("title", newTitle)
            put("note", newNote)
            put("transactionNumber", newNum)
            if (reconciled.isNotEmpty()) put("reconciledState", reconciled)
        }
        val summary = "Update: $newTitle"

        if (policy == McpAccessPolicy.REQUIRE_REVIEW) {
            val action = McpPendingAction(
                id = UUID.randomUUID().toString(),
                toolName = "update_transaction",
                capability = McpCapability.UPDATE_TRANSACTION,
                clientLabel = clientLabel,
                summary = summary,
                detailLines = buildList {
                    if (newTitle != existing.title) add("Title: ${existing.title} → $newTitle")
                    if (newNote != existing.note) add("Note updated")
                    if (reconciled.isNotEmpty()) add("Reconciled state → $reconciled")
                }.ifEmpty { listOf("Metadata update on $txnId") },
                amountCents = existing.totalAmountCents,
                currencyCode = existing.currencyCode,
                escalationReason = "Policy requires human review",
                argumentsJson = normalizedArgs.toJsonString(),
                createdAtMs = System.currentTimeMillis()
            )
            store.enqueuePendingAction(action)
            store.recordAudit("tools/call", "update_transaction", clientLabel, McpAuditOutcome.QUEUED_FOR_REVIEW, summary)
            return queuedForReviewResult(id, action)
        }

        applyUpdateTransaction(normalizedArgs)
        store.recordAudit("tools/call", "update_transaction", clientLabel, McpAuditOutcome.EXECUTED, "Auto-accepted: $summary")
        return toolSuccessResult(
            id,
            McpJsonObj().apply {
                put("status", "executed")
                put("transactionId", txnId)
                put("summary", summary)
            }
        )
    }

    private suspend fun handleDeleteTransaction(
        id: Any?,
        args: McpJsonObj,
        config: McpServerConfig,
        policy: McpAccessPolicy,
        clientLabel: String
    ): String {
        val txnId = args.optString("transactionId", "").trim()
        if (txnId.isEmpty()) throw IllegalArgumentException("transactionId is required")
        val existing = bridge.getTransactions().firstOrNull { it.id == txnId }
            ?: throw IllegalArgumentException("Transaction not found: '$txnId'")

        val visibleIds = visibleAccounts(config).mapTo(HashSet()) { it.id }
        if (config.protectHiddenAccounts && existing.splits.any { it.accountId !in visibleIds }) {
            throw IllegalArgumentException("Transaction involves a protected hidden account")
        }

        val summary = "Delete: ${existing.title}"
        val normalizedArgs = McpJsonObj().put("transactionId", txnId)

        if (policy == McpAccessPolicy.REQUIRE_REVIEW) {
            val action = McpPendingAction(
                id = UUID.randomUUID().toString(),
                toolName = "delete_transaction",
                capability = McpCapability.DELETE_TRANSACTION,
                clientLabel = clientLabel,
                summary = summary,
                detailLines = listOf(
                    "Amount: ${String.format(Locale.US, "%.2f %s", existing.totalAmountCents / 100.0, existing.currencyCode)}",
                    "ID: $txnId"
                ),
                amountCents = existing.totalAmountCents,
                currencyCode = existing.currencyCode,
                escalationReason = "Destructive action requires human review",
                argumentsJson = normalizedArgs.toJsonString(),
                createdAtMs = System.currentTimeMillis()
            )
            store.enqueuePendingAction(action)
            store.recordAudit("tools/call", "delete_transaction", clientLabel, McpAuditOutcome.QUEUED_FOR_REVIEW, summary)
            return queuedForReviewResult(id, action)
        }

        bridge.deleteTransaction(txnId)
        store.recordAudit("tools/call", "delete_transaction", clientLabel, McpAuditOutcome.EXECUTED, "Auto-accepted: $summary")
        return toolSuccessResult(
            id,
            McpJsonObj().apply {
                put("status", "executed")
                put("deletedTransactionId", txnId)
            }
        )
    }

    private suspend fun handleCreateAccount(
        id: Any?,
        args: McpJsonObj,
        config: McpServerConfig,
        policy: McpAccessPolicy,
        clientLabel: String
    ): String {
        val name = args.optString("name", "").trim().take(120)
        if (name.isEmpty()) throw IllegalArgumentException("Account name is required")
        val typeRaw = args.optString("type", "").trim().uppercase(Locale.US)
        val accountType = AccountType.entries.firstOrNull { it.name == typeRaw }
            ?: throw IllegalArgumentException("Invalid account type '$typeRaw'. Use ASSET, LIABILITY, INCOME, EXPENSE, or EQUITY.")
        val currency = SupportedCurrencies.normalizeCode(
            args.optString("currency", "").ifBlank { bridge.getLedgerCurrency() }
        )
        val parentParam = args.optString("parentAccount", "").trim()
        val parentAcc = if (parentParam.isNotEmpty()) {
            resolveAccount(parentParam, config)
                ?: throw IllegalArgumentException("Parent account not found: '$parentParam'")
        } else null
        val description = args.optString("description", "").trim().take(240)
        val isPlaceholder = args.optBoolean("isPlaceholder", false)

        val normalizedArgs = McpJsonObj().apply {
            put("name", name)
            put("type", accountType.name)
            put("currency", currency)
            if (parentAcc != null) put("parentId", parentAcc.id)
            put("description", description)
            put("isPlaceholder", isPlaceholder)
        }
        val summary = "Create account: $name ($currency)"

        if (policy == McpAccessPolicy.REQUIRE_REVIEW) {
            val action = McpPendingAction(
                id = UUID.randomUUID().toString(),
                toolName = "create_account",
                capability = McpCapability.MANAGE_ACCOUNTS,
                clientLabel = clientLabel,
                summary = summary,
                detailLines = listOf(
                    "Type: ${accountType.name}${if (isPlaceholder) " (Placeholder)" else ""}",
                    "Parent: ${parentAcc?.name ?: "Root"}"
                ),
                currencyCode = currency,
                escalationReason = "Account structure change requires human review",
                argumentsJson = normalizedArgs.toJsonString(),
                createdAtMs = System.currentTimeMillis()
            )
            store.enqueuePendingAction(action)
            store.recordAudit("tools/call", "create_account", clientLabel, McpAuditOutcome.QUEUED_FOR_REVIEW, summary)
            return queuedForReviewResult(id, action)
        }

        val createdId = applyCreateAccount(normalizedArgs)
        store.recordAudit("tools/call", "create_account", clientLabel, McpAuditOutcome.EXECUTED, "Auto-accepted: $summary")
        return toolSuccessResult(
            id,
            McpJsonObj().apply {
                put("status", "executed")
                put("accountId", createdId)
                put("summary", summary)
            }
        )
    }

    private suspend fun handleDeleteAccount(
        id: Any?,
        args: McpJsonObj,
        config: McpServerConfig,
        policy: McpAccessPolicy,
        clientLabel: String
    ): String {
        val query = args.optString("account", "").trim()
        val acc = resolveAccount(query, config)
            ?: throw IllegalArgumentException("Account not found or hidden: '$query'")
        val path = bridge.getAccountFullPathMap()[acc.id] ?: acc.name
        val normalizedArgs = McpJsonObj().put("accountId", acc.id)
        val summary = "Delete account: $path"

        if (policy == McpAccessPolicy.REQUIRE_REVIEW) {
            val action = McpPendingAction(
                id = UUID.randomUUID().toString(),
                toolName = "delete_account",
                capability = McpCapability.MANAGE_ACCOUNTS,
                clientLabel = clientLabel,
                summary = summary,
                detailLines = listOf("Account ID: ${acc.id}", "Currency: ${acc.currency}"),
                currencyCode = acc.currency,
                escalationReason = "Destructive account deletion requires human review",
                argumentsJson = normalizedArgs.toJsonString(),
                createdAtMs = System.currentTimeMillis()
            )
            store.enqueuePendingAction(action)
            store.recordAudit("tools/call", "delete_account", clientLabel, McpAuditOutcome.QUEUED_FOR_REVIEW, summary)
            return queuedForReviewResult(id, action)
        }

        val outcome = bridge.deleteAccount(acc.id)
        if (outcome != "deleted") {
            throw IllegalArgumentException("Account could not be deleted: $outcome")
        }
        store.recordAudit("tools/call", "delete_account", clientLabel, McpAuditOutcome.EXECUTED, "Auto-accepted: $summary")
        return toolSuccessResult(
            id,
            McpJsonObj().apply {
                put("status", "executed")
                put("deletedAccountId", acc.id)
            }
        )
    }

    // --- HUMAN REVIEW APPROVAL & REJECTION ---

    suspend fun approvePendingAction(actionId: String): Result<String> {
        val action = store.getActionById(actionId)
            ?: return Result.failure(IllegalArgumentException("Pending action not found"))
        if (action.status != McpActionStatus.PENDING) {
            return Result.failure(IllegalStateException("Action is already ${action.status.wireName}"))
        }
        return runCatching {
            val args = McpJsonObj.parse(action.argumentsJson)
            val note = when (action.toolName) {
                "create_transaction" -> {
                    val createdId = bridge.createSimpleTransaction(
                        title = args.getString("title"),
                        timestampMs = args.optLong("timestampMs", System.currentTimeMillis()),
                        note = args.optString("note", ""),
                        fromAccountId = args.getString("fromAccountId"),
                        toAccountId = args.getString("toAccountId"),
                        amountCents = args.getLong("amountCents"),
                        currencyCode = args.optString("currency", bridge.getLedgerCurrency()),
                        transactionNumber = args.optString("transactionNumber", "")
                    )
                    "Approved & created txn $createdId"
                }
                "update_transaction" -> {
                    applyUpdateTransaction(args)
                    "Approved & updated transaction"
                }
                "delete_transaction" -> {
                    bridge.deleteTransaction(args.getString("transactionId"))
                    "Approved & deleted transaction"
                }
                "create_account" -> {
                    val createdId = applyCreateAccount(args)
                    "Approved & created account $createdId"
                }
                "delete_account" -> {
                    val res = bridge.deleteAccount(args.getString("accountId"))
                    if (res != "deleted") throw IllegalStateException("Delete blocked: $res")
                    "Approved & deleted account"
                }
                else -> throw IllegalArgumentException("Unsupported staged tool: ${action.toolName}")
            }
            store.updatePendingActionStatus(actionId, McpActionStatus.APPROVED, note)
            store.recordAudit(
                method = "human_review/approve",
                toolName = action.toolName,
                clientLabel = action.clientLabel,
                outcome = McpAuditOutcome.APPROVED,
                summary = "Approved: ${action.summary}"
            )
            note
        }.onFailure { err ->
            store.updatePendingActionStatus(actionId, McpActionStatus.FAILED, err.message ?: "Execution failed")
            store.recordAudit(
                method = "human_review/approve",
                toolName = action.toolName,
                clientLabel = action.clientLabel,
                outcome = McpAuditOutcome.ERROR,
                summary = "Approval failed: ${err.message}"
            )
        }
    }

    fun rejectPendingAction(actionId: String, reason: String = "Rejected by user"): Boolean {
        val action = store.getActionById(actionId) ?: return false
        if (action.status != McpActionStatus.PENDING) return false
        store.updatePendingActionStatus(actionId, McpActionStatus.REJECTED, reason)
        store.recordAudit(
            method = "human_review/reject",
            toolName = action.toolName,
            clientLabel = action.clientLabel,
            outcome = McpAuditOutcome.REJECTED,
            summary = "Rejected: ${action.summary}"
        )
        return true
    }

    // --- HELPERS ---

    private suspend fun applyUpdateTransaction(args: McpJsonObj) {
        val txnId = args.getString("transactionId")
        val existing = bridge.getTransactions().firstOrNull { it.id == txnId }
            ?: throw IllegalArgumentException("Transaction no longer exists: $txnId")
        val updated = existing.copy(
            title = args.optString("title", existing.title),
            note = args.optString("note", existing.note),
            transactionNumber = args.optString("transactionNumber", existing.transactionNumber)
        )
        bridge.updateTransaction(updated)
        val reconciled = args.optString("reconciledState", "")
        if (reconciled in setOf("n", "c", "y")) {
            for (split in existing.splits) {
                bridge.updateSplitReconciledState(split.id, reconciled)
            }
        }
    }

    private suspend fun applyCreateAccount(args: McpJsonObj): String {
        val type = AccountType.valueOf(args.getString("type"))
        val account = Account(
            id = "",
            name = args.getString("name"),
            type = type,
            parentId = args.optString("parentId", "").takeIf { it.isNotBlank() },
            currency = args.optString("currency", bridge.getLedgerCurrency()),
            description = args.optString("description", ""),
            isPlaceholder = args.optBoolean("isPlaceholder", false)
        )
        return bridge.createAccount(account)
    }

    private fun handleResourceRead(
        id: Any?,
        uri: String,
        config: McpServerConfig,
        clientLabel: String
    ): String {
        val jsonText = when (uri) {
            "gnucash://ledger/overview" -> {
                if (config.policyFor(McpCapability.READ_REPORTS) == McpAccessPolicy.DENY) {
                    return jsonRpcError(id, -32003, "Permission denied for resource $uri")
                }
                McpJsonObj().apply {
                    put("book", bridge.getActiveBookName())
                    put("baseCurrency", bridge.getBaseCurrency())
                    put("netWorth", bridge.getNetWorthCents() / 100.0)
                    put("totalAssets", bridge.getTotalAssetsCents() / 100.0)
                    put("totalLiabilities", bridge.getTotalLiabilitiesCents() / 100.0)
                }.toJsonString(2)
            }
            "gnucash://ledger/accounts" -> {
                if (config.policyFor(McpCapability.READ_ACCOUNTS) == McpAccessPolicy.DENY) {
                    return jsonRpcError(id, -32003, "Permission denied for resource $uri")
                }
                val pathMap = bridge.getAccountFullPathMap()
                val arr = McpJsonArr()
                visibleAccounts(config).forEach { acc ->
                    arr.add(
                        McpJsonObj().apply {
                            put("id", acc.id)
                            put("fullPath", pathMap[acc.id] ?: acc.name)
                            put("type", acc.type.name)
                            put("currency", acc.currency)
                            put("balance", acc.totalBalanceCents / 100.0)
                        }
                    )
                }
                McpJsonObj().put("accounts", arr).toJsonString(2)
            }
            "gnucash://ledger/permissions" -> {
                val policiesObj = McpJsonObj()
                McpCapability.entries.forEach { cap ->
                    policiesObj.put(cap.id, config.policyFor(cap).wireName)
                }
                McpJsonObj().apply {
                    put("preset", config.detectPreset().name)
                    put("autoAcceptMaxAmountBase", config.autoAcceptMaxAmountCents / 100.0)
                    put("protectHiddenAccounts", config.protectHiddenAccounts)
                    put("policies", policiesObj)
                }.toJsonString(2)
            }
            else -> return jsonRpcError(id, -32002, "Resource not found: $uri")
        }

        store.recordAudit("resources/read", uri, clientLabel, McpAuditOutcome.EXECUTED, "Read $uri")
        val contentItem = McpJsonObj().apply {
            put("uri", uri)
            put("mimeType", "application/json")
            put("text", jsonText)
        }
        return jsonRpcResult(id, McpJsonObj().put("contents", McpJsonArr().add(contentItem)))
    }

    private fun resourceJson(uri: String, name: String, description: String): McpJsonObj =
        McpJsonObj().apply {
            put("uri", uri)
            put("name", name)
            put("description", description)
            put("mimeType", "application/json")
        }

    private fun queuedForReviewResult(id: Any?, action: McpPendingAction): String {
        val payload = McpJsonObj().apply {
            put("status", "pending_human_review")
            put("actionId", action.id)
            put("toolName", action.toolName)
            put("summary", action.summary)
            put("reason", action.escalationReason ?: "Human approval required")
            put("message", "Action staged for human approval in GnuCash Pocket Plus. Poll get_action_status with this actionId.")
        }
        return toolSuccessResult(id, payload)
    }

    private fun toolSuccessResult(id: Any?, payload: McpJsonObj): String {
        val result = McpJsonObj().apply {
            put(
                "content",
                McpJsonArr().add(
                    McpJsonObj().apply {
                        put("type", "text")
                        put("text", payload.toJsonString(2))
                    }
                )
            )
            put("structuredContent", payload)
            put("isError", false)
        }
        return jsonRpcResult(id, result)
    }

    private fun toolErrorResult(id: Any?, message: String): String {
        val result = McpJsonObj().apply {
            put(
                "content",
                McpJsonArr().add(
                    McpJsonObj().apply {
                        put("type", "text")
                        put("text", message)
                    }
                )
            )
            put("isError", true)
        }
        return jsonRpcResult(id, result)
    }

    private fun jsonRpcResult(id: Any?, result: McpJsonObj): String =
        McpJsonObj().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("result", result)
        }.toJsonString()

    private fun jsonRpcError(id: Any?, code: Int, message: String): String =
        McpJsonObj().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put(
                "error",
                McpJsonObj().apply {
                    put("code", code)
                    put("message", message)
                }
            )
        }.toJsonString()

    companion object {
        const val PROTOCOL_VERSION = "2025-03-26"
        const val SERVER_NAME = "gnucash-pocket-plus-mcp"
        const val SERVER_VERSION = "1.0.0"
        private const val MAX_SINGLE_TXN_UNITS = 10_000_000_000.0
    }
}
