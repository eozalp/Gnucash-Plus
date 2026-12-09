package com.example

import com.example.mcp.EmbeddedMcpHttpServer
import com.example.mcp.McpAccessPolicy
import com.example.mcp.McpActionStatus
import com.example.mcp.McpBindMode
import com.example.mcp.McpCapability
import com.example.mcp.McpJsonObj
import com.example.mcp.McpLedgerBridge
import com.example.mcp.McpSafetyPreset
import com.example.mcp.McpStore
import com.example.mcp.McpToolEngine
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.ScheduledTransaction
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.TransactionWithSplits
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID

class McpServerUnitTest {

    private class FakeLedgerBridge : McpLedgerBridge {
        var locked: Boolean = false
        val accountStore = mutableListOf(
            Account(
                id = "acc_bank",
                name = "Ziraat",
                type = AccountType.ASSET,
                currency = "TRY",
                directBalanceCents = 1_000_000L,
                totalBalanceCents = 1_000_000L,
                totalBalanceBaseCents = 1_000_000L
            ),
            Account(
                id = "acc_food",
                name = "Market",
                type = AccountType.EXPENSE,
                currency = "TRY",
                directBalanceCents = 50_000L,
                totalBalanceCents = 50_000L,
                totalBalanceBaseCents = 50_000L
            ),
            Account(
                id = "acc_secret",
                name = "Secret Vault",
                type = AccountType.ASSET,
                currency = "TRY",
                isHidden = true,
                directBalanceCents = 9_999_900L,
                totalBalanceCents = 9_999_900L,
                totalBalanceBaseCents = 9_999_900L
            )
        )
        val transactionStore = mutableListOf<TransactionWithSplits>()

        override fun getActiveBookName(): String = "Test Book"
        override fun getBaseCurrency(): String = "TRY"
        override fun getLedgerCurrency(): String = "TRY"
        override fun isAppLocked(): Boolean = locked
        override fun getAccounts(): List<Account> = accountStore.toList()
        override fun getAccountFullPathMap(): Map<String, String> = mapOf(
            "acc_bank" to "Varlık:Ziraat",
            "acc_food" to "Gider:Market",
            "acc_secret" to "Varlık:Secret Vault"
        )
        override fun getTransactions(): List<TransactionWithSplits> = transactionStore.toList()
        override fun getScheduledTransactions(): List<ScheduledTransaction> = emptyList()
        override fun getRatesMap(): Map<String, Double> = mapOf("TRY" to 1.0, "USD" to 35.0)
        override fun getTotalAssetsCents(): Long = 1_000_000L
        override fun getTotalLiabilitiesCents(): Long = 0L
        override fun getNetWorthCents(): Long = 1_000_000L

        override suspend fun createSimpleTransaction(
            title: String,
            timestampMs: Long,
            note: String,
            fromAccountId: String,
            toAccountId: String,
            amountCents: Long,
            currencyCode: String,
            transactionNumber: String
        ): String {
            val id = "txn_${UUID.randomUUID().toString().take(8)}"
            transactionStore.add(
                TransactionWithSplits(
                    id = id,
                    title = title,
                    timestamp = timestampMs,
                    note = note,
                    transactionNumber = transactionNumber,
                    currencyCode = currencyCode,
                    splits = listOf(
                        Split(id = "${id}_c", transactionId = id, accountId = fromAccountId, amountCents = amountCents, type = SplitType.CREDIT, currencyCode = currencyCode, valueCents = amountCents),
                        Split(id = "${id}_d", transactionId = id, accountId = toAccountId, amountCents = amountCents, type = SplitType.DEBIT, currencyCode = currencyCode, valueCents = amountCents)
                    )
                )
            )
            return id
        }

        override suspend fun updateTransaction(txn: TransactionWithSplits) {
            val idx = transactionStore.indexOfFirst { it.id == txn.id }
            if (idx >= 0) transactionStore[idx] = txn
        }

        override suspend fun updateSplitReconciledState(splitId: String, state: String) {
            for (i in transactionStore.indices) {
                val t = transactionStore[i]
                if (t.splits.any { it.id == splitId }) {
                    transactionStore[i] = t.copy(
                        splits = t.splits.map { if (it.id == splitId) it.copy(reconciledState = state) else it }
                    )
                }
            }
        }

        override suspend fun deleteTransaction(transactionId: String): Boolean {
            return transactionStore.removeAll { it.id == transactionId }
        }

        override suspend fun createAccount(account: Account): String {
            val id = "acc_${UUID.randomUUID().toString().take(6)}"
            accountStore.add(account.copy(id = id))
            return id
        }

        override suspend fun deleteAccount(accountId: String): String {
            return if (accountStore.removeAll { it.id == accountId }) "deleted" else "not_found"
        }
    }

    private fun rpcCall(method: String, params: McpJsonObj = McpJsonObj(), id: Int = 1): String =
        McpJsonObj().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }.toJsonString()

    private fun toolCall(name: String, args: McpJsonObj, id: Int = 1): String =
        rpcCall("tools/call", McpJsonObj().put("name", name).put("arguments", args), id)

    @Test
    fun mcp_initialize_and_dynamic_tools_list_respects_granular_permissions() = runBlocking {
        val store = McpStore(null)
        val bridge = FakeLedgerBridge()
        val engine = McpToolEngine(store, bridge)

        // Initialize handshake
        val initRes = McpJsonObj.parse(engine.handleJsonRpc(rpcCall("initialize")).responseJson!!)
        assertEquals(McpToolEngine.PROTOCOL_VERSION, initRes.getObject("result").getString("protocolVersion"))

        // Read-only preset should hide all write tools from tools/list
        store.updateConfig { it.withPreset(McpSafetyPreset.READ_ONLY) }
        val readOnlyTools = McpJsonObj.parse(engine.handleJsonRpc(rpcCall("tools/list")).responseJson!!)
            .getObject("result")
            .getArray("tools")
        val readOnlyNames = (0 until readOnlyTools.size).map { readOnlyTools.getObject(it).getString("name") }
        assertTrue("list_accounts" in readOnlyNames)
        assertFalse("create_transaction" in readOnlyNames)
        assertFalse("delete_transaction" in readOnlyNames)

        // Calling denied tool directly returns -32003 Permission denied
        val deniedRes = McpJsonObj.parse(
            engine.handleJsonRpc(
                toolCall(
                    "create_transaction",
                    McpJsonObj()
                        .put("title", "Blocked Coffee")
                        .put("amount", 50.0)
                        .put("fromAccount", "Varlık:Ziraat")
                        .put("toAccount", "Gider:Market")
                )
            ).responseJson!!
        )
        assertEquals(-32003, deniedRes.getObject("error").getInt("code"))
        assertEquals(0, bridge.transactionStore.size)
    }

    @Test
    fun mcp_human_review_queues_action_and_only_commits_after_approval() = runBlocking {
        val store = McpStore(null)
        val bridge = FakeLedgerBridge()
        val engine = McpToolEngine(store, bridge)

        // Default preset is HUMAN_REVIEW (CREATE_TRANSACTION = REQUIRE_REVIEW)
        val callRes = McpJsonObj.parse(
            engine.handleJsonRpc(
                toolCall(
                    "create_transaction",
                    McpJsonObj()
                        .put("title", "Migros Alışveriş")
                        .put("amount", 320.50)
                        .put("fromAccount", "Varlık:Ziraat")
                        .put("toAccount", "Gider:Market")
                )
            ).responseJson!!
        )
        val structured = callRes.getObject("result").getObject("structuredContent")
        assertEquals("pending_human_review", structured.getString("status"))
        val actionId = structured.getString("actionId")
        assertNotNull(actionId)
        assertEquals("Ledger must remain untouched before human approval", 0, bridge.transactionStore.size)

        // Agent checks status -> pending
        val statusPending = McpJsonObj.parse(
            engine.handleJsonRpc(toolCall("get_action_status", McpJsonObj().put("actionId", actionId))).responseJson!!
        ).getObject("result").getObject("structuredContent")
        assertEquals("pending", statusPending.getString("status"))

        // Human approves -> transaction committed to ledger!
        val approval = engine.approvePendingAction(actionId)
        assertTrue(approval.isSuccess)
        assertEquals(1, bridge.transactionStore.size)
        assertEquals("Migros Alışveriş", bridge.transactionStore.first().title)
        assertEquals(32_050L, bridge.transactionStore.first().totalAmountCents)

        // Agent checks status -> approved
        val statusApproved = McpJsonObj.parse(
            engine.handleJsonRpc(toolCall("get_action_status", McpJsonObj().put("actionId", actionId))).responseJson!!
        ).getObject("result").getObject("structuredContent")
        assertEquals("approved", statusApproved.getString("status"))
    }

    @Test
    fun mcp_auto_accept_executes_within_cap_and_escalates_above_cap() = runBlocking {
        val store = McpStore(null)
        store.updateConfig {
            it.copy(
                policies = it.policies + (McpCapability.CREATE_TRANSACTION to McpAccessPolicy.AUTO_ACCEPT),
                autoAcceptMaxAmountCents = 100_000L // 1,000 TRY cap
            )
        }
        val bridge = FakeLedgerBridge()
        val engine = McpToolEngine(store, bridge)

        // 250 TRY <= 1,000 TRY cap -> executes directly!
        val directRes = McpJsonObj.parse(
            engine.handleJsonRpc(
                toolCall(
                    "create_transaction",
                    McpJsonObj()
                        .put("title", "Kahve")
                        .put("amount", 250.0)
                        .put("fromAccount", "acc_bank")
                        .put("toAccount", "acc_food")
                )
            ).responseJson!!
        ).getObject("result").getObject("structuredContent")
        assertEquals("executed", directRes.getString("status"))
        assertEquals(1, bridge.transactionStore.size)

        // 2,500 TRY > 1,000 TRY cap -> automatically escalated to Human Review!
        val escalatedRes = McpJsonObj.parse(
            engine.handleJsonRpc(
                toolCall(
                    "create_transaction",
                    McpJsonObj()
                        .put("title", "Laptop")
                        .put("amount", 2500.0)
                        .put("fromAccount", "acc_bank")
                        .put("toAccount", "acc_food")
                )
            ).responseJson!!
        ).getObject("result").getObject("structuredContent")
        assertEquals("pending_human_review", escalatedRes.getString("status"))
        assertEquals(1, bridge.transactionStore.size)
        val escalatedId = escalatedRes.getString("actionId")

        // Human rejects -> stays unposted
        assertTrue(engine.rejectPendingAction(escalatedId, "Too expensive"))
        assertEquals(1, bridge.transactionStore.size)
        assertEquals(McpActionStatus.REJECTED, store.getActionById(escalatedId)?.status)
    }

    @Test
    fun mcp_protects_hidden_accounts_and_respects_app_lock() = runBlocking {
        val store = McpStore(null)
        val bridge = FakeLedgerBridge()
        val engine = McpToolEngine(store, bridge)

        // Hidden account must be omitted from list_accounts
        val accRes = McpJsonObj.parse(
            engine.handleJsonRpc(toolCall("list_accounts", McpJsonObj())).responseJson!!
        ).getObject("result").getObject("structuredContent")
        assertEquals(2, accRes.getInt("count"))

        // Locked app blocks MCP tool calls when pauseWhenAppLocked = true
        bridge.locked = true
        val lockedRes = McpJsonObj.parse(
            engine.handleJsonRpc(toolCall("list_accounts", McpJsonObj())).responseJson!!
        )
        assertEquals(-32004, lockedRes.getObject("error").getInt("code"))
    }

    @Test
    fun embedded_http_server_enforces_bearer_auth_origin_and_serves_mcp_json_rpc() {
        val freePort = ServerSocket(0).use { it.localPort }
        val store = McpStore(null)
        val config = store.updateConfig {
            it.copy(enabled = true, port = freePort, bindMode = McpBindMode.LOOPBACK_ONLY)
        }
        val bridge = FakeLedgerBridge()
        val engine = McpToolEngine(store, bridge)
        val server = EmbeddedMcpHttpServer(store, engine)
        val startResult = server.start(config)
        assertTrue(startResult.isSuccess)

        try {
            // 1. Missing Bearer token -> 401 Unauthorized
            val unauth = postJson(port = freePort, body = rpcCall("ping"), token = null)
            assertEquals(401, unauth.first)

            // 2. Wrong Bearer token -> 401 Unauthorized
            val wrongAuth = postJson(port = freePort, body = rpcCall("ping"), token = "wrong_token")
            assertEquals(401, wrongAuth.first)

            // 3. Cross-origin browser header -> 403 Forbidden
            val crossOrigin = postJson(
                port = freePort,
                body = rpcCall("ping"),
                token = config.bearerToken,
                origin = "https://evil.example.com"
            )
            assertEquals(403, crossOrigin.first)

            // 4. Untrusted Host header (DNS rebinding) -> 403 Forbidden
            val badHost = postJson(
                port = freePort,
                body = rpcCall("ping"),
                token = config.bearerToken,
                hostHeader = "evil.example.com:$freePort"
            )
            assertEquals(403, badHost.first)

            // 5. Valid Bearer token -> 200 OK JSON-RPC response
            val ok = postJson(port = freePort, body = rpcCall("initialize"), token = config.bearerToken)
            assertEquals(200, ok.first)
            val parsed = McpJsonObj.parse(ok.second)
            assertEquals(McpToolEngine.SERVER_NAME, parsed.getObject("result").getObject("serverInfo").getString("name"))

            // 6. Keep-awake config default + foreground/wakelock runtime status tracking
            assertTrue(store.config.value.keepAwakeWithWakeLock)
            server.updateBackgroundStatus(foregroundServiceActive = true, wakeLockHeld = true)
            assertTrue(server.runtimeState.value.foregroundServiceActive)
            assertTrue(server.runtimeState.value.wakeLockHeld)

            store.updateConfig { it.copy(keepAwakeWithWakeLock = false) }
            assertFalse(store.config.value.keepAwakeWithWakeLock)
            server.updateBackgroundStatus(foregroundServiceActive = true, wakeLockHeld = false)
            assertTrue(server.runtimeState.value.foregroundServiceActive)
            assertFalse(server.runtimeState.value.wakeLockHeld)
        } finally {
            server.stop()
        }
    }

    private fun postJson(
        port: Int,
        body: String,
        token: String?,
        origin: String? = null,
        hostHeader: String = "127.0.0.1:$port"
    ): Pair<Int, String> {
        val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
        java.net.Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 5000
            val req = buildString {
                append("POST /mcp HTTP/1.1\r\n")
                append("Host: ").append(hostHeader).append("\r\n")
                append("Content-Type: application/json\r\n")
                append("Content-Length: ").append(bodyBytes.size).append("\r\n")
                if (token != null) append("Authorization: Bearer ").append(token).append("\r\n")
                if (origin != null) append("Origin: ").append(origin).append("\r\n")
                append("Connection: close\r\n\r\n")
            }
            val out = sock.getOutputStream()
            out.write(req.toByteArray(StandardCharsets.ISO_8859_1))
            out.write(bodyBytes)
            out.flush()

            val raw = BufferedReader(InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8)).use { it.readText() }
            val parts = raw.split("\r\n\r\n", limit = 2)
            val statusLine = parts[0].lineSequence().firstOrNull().orEmpty()
            val statusCode = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: -1
            val respBody = parts.getOrNull(1).orEmpty()
            return statusCode to respBody
        }
    }
}
