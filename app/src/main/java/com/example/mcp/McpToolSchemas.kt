package com.example.mcp

/**
 * MCP Tool definitions and JSON Schema builders for GnuCash Pocket Plus.
 * Tools are dynamically filtered based on the user's granular [McpServerConfig].
 */
object McpToolSchemas {

    data class ToolDescriptor(
        val name: String,
        val capability: McpCapability?, // null = always available utility tool (e.g., get_action_status)
        val description: String,
        val readOnly: Boolean,
        val destructive: Boolean,
        val idempotent: Boolean,
        val inputSchema: McpJsonObj
    )

    val ALL_TOOLS: List<ToolDescriptor> = listOf(
        ToolDescriptor(
            name = "list_accounts",
            capability = McpCapability.READ_ACCOUNTS,
            description = "List ledger accounts with IDs, full hierarchical paths, types, currencies, and rolled-up balances.",
            readOnly = true,
            destructive = false,
            idempotent = true,
            inputSchema = schema(
                properties = mapOf(
                    "type" to prop("string", "Optional filter: ASSET, LIABILITY, INCOME, EXPENSE, EQUITY"),
                    "query" to prop("string", "Optional case-insensitive name or path substring filter"),
                    "includePlaceholders" to prop("boolean", "Include placeholder/folder accounts (default true)")
                )
            )
        ),
        ToolDescriptor(
            name = "get_account_balance",
            capability = McpCapability.READ_ACCOUNTS,
            description = "Get direct and rolled-up balances (native and base currency) for a specific account by ID or full path.",
            readOnly = true,
            destructive = false,
            idempotent = true,
            inputSchema = schema(
                properties = mapOf(
                    "account" to prop("string", "Account ID, full path (e.g. Assets:Checking), or unique account name")
                ),
                required = listOf("account")
            )
        ),
        ToolDescriptor(
            name = "list_transactions",
            capability = McpCapability.READ_TRANSACTIONS,
            description = "Search and paginate ledger transactions with their double-entry splits.",
            readOnly = true,
            destructive = false,
            idempotent = true,
            inputSchema = schema(
                properties = mapOf(
                    "query" to prop("string", "Optional description, note, or account search query"),
                    "account" to prop("string", "Optional account ID or path to filter transactions"),
                    "fromTimestampMs" to prop("integer", "Optional start epoch milliseconds (inclusive)"),
                    "toTimestampMs" to prop("integer", "Optional end epoch milliseconds (inclusive)"),
                    "limit" to prop("integer", "Max results to return (1..100, default 25)")
                )
            )
        ),
        ToolDescriptor(
            name = "get_financial_summary",
            capability = McpCapability.READ_REPORTS,
            description = "Get high-level financial pulse: net worth, total assets, total liabilities, active book name, and base currency.",
            readOnly = true,
            destructive = false,
            idempotent = true,
            inputSchema = schema(properties = emptyMap())
        ),
        ToolDescriptor(
            name = "get_exchange_rates",
            capability = McpCapability.READ_REPORTS,
            description = "Get current exchange rates relative to the ledger currency.",
            readOnly = true,
            destructive = false,
            idempotent = true,
            inputSchema = schema(properties = emptyMap())
        ),
        ToolDescriptor(
            name = "list_scheduled_transactions",
            capability = McpCapability.READ_SCHEDULED,
            description = "List recurring/scheduled transactions configured in the ledger.",
            readOnly = true,
            destructive = false,
            idempotent = true,
            inputSchema = schema(properties = emptyMap())
        ),
        ToolDescriptor(
            name = "create_transaction",
            capability = McpCapability.CREATE_TRANSACTION,
            description = "Create a balanced double-entry transaction moving money from a source account to a destination account.",
            readOnly = false,
            destructive = false,
            idempotent = false,
            inputSchema = schema(
                properties = mapOf(
                    "title" to prop("string", "Transaction description / payee (e.g. Migros Market)"),
                    "amount" to prop("number", "Positive decimal amount (e.g. 245.50)"),
                    "currency" to prop("string", "Optional 3-letter currency code (defaults to ledger currency)"),
                    "fromAccount" to prop("string", "Source account ID, full path, or unique name"),
                    "toAccount" to prop("string", "Destination account ID, full path, or unique name"),
                    "note" to prop("string", "Optional memo or note"),
                    "transactionNumber" to prop("string", "Optional check/reference number"),
                    "timestampMs" to prop("integer", "Optional epoch milliseconds (defaults to now)")
                ),
                required = listOf("title", "amount", "fromAccount", "toAccount")
            )
        ),
        ToolDescriptor(
            name = "update_transaction",
            capability = McpCapability.UPDATE_TRANSACTION,
            description = "Update an existing transaction's title, note, number, or reconciled state.",
            readOnly = false,
            destructive = false,
            idempotent = true,
            inputSchema = schema(
                properties = mapOf(
                    "transactionId" to prop("string", "ID of the transaction to update"),
                    "title" to prop("string", "Optional updated description"),
                    "note" to prop("string", "Optional updated note"),
                    "transactionNumber" to prop("string", "Optional updated reference number"),
                    "reconciledState" to prop("string", "Optional split reconciled flag: n (new), c (cleared), y (reconciled)")
                ),
                required = listOf("transactionId")
            )
        ),
        ToolDescriptor(
            name = "delete_transaction",
            capability = McpCapability.DELETE_TRANSACTION,
            description = "Permanently delete a transaction and its splits by ID.",
            readOnly = false,
            destructive = true,
            idempotent = false,
            inputSchema = schema(
                properties = mapOf(
                    "transactionId" to prop("string", "ID of the transaction to delete")
                ),
                required = listOf("transactionId")
            )
        ),
        ToolDescriptor(
            name = "create_account",
            capability = McpCapability.MANAGE_ACCOUNTS,
            description = "Create a new ledger account under an optional parent account.",
            readOnly = false,
            destructive = false,
            idempotent = false,
            inputSchema = schema(
                properties = mapOf(
                    "name" to prop("string", "Account name"),
                    "type" to prop("string", "ASSET, LIABILITY, INCOME, EXPENSE, or EQUITY"),
                    "currency" to prop("string", "Optional currency code (defaults to ledger currency)"),
                    "parentAccount" to prop("string", "Optional parent account ID or path"),
                    "description" to prop("string", "Optional account description"),
                    "isPlaceholder" to prop("boolean", "Whether this is a folder/placeholder account (default false)")
                ),
                required = listOf("name", "type")
            )
        ),
        ToolDescriptor(
            name = "delete_account",
            capability = McpCapability.MANAGE_ACCOUNTS,
            description = "Delete a leaf account (blocked if it has sub-accounts).",
            readOnly = false,
            destructive = true,
            idempotent = false,
            inputSchema = schema(
                properties = mapOf(
                    "account" to prop("string", "Account ID, full path, or unique name")
                ),
                required = listOf("account")
            )
        ),
        ToolDescriptor(
            name = "get_action_status",
            capability = null,
            description = "Check whether a previously queued Human Review action was approved, rejected, or is still pending.",
            readOnly = true,
            destructive = false,
            idempotent = true,
            inputSchema = schema(
                properties = mapOf(
                    "actionId" to prop("string", "The approval actionId returned when a tool call was queued for human review")
                ),
                required = listOf("actionId")
            )
        )
    )

    fun toMcpToolsJson(config: McpServerConfig): McpJsonArr {
        val arr = McpJsonArr()
        for (tool in ALL_TOOLS) {
            val policy = tool.capability?.let { config.policyFor(it) } ?: McpAccessPolicy.AUTO_ACCEPT
            if (policy == McpAccessPolicy.DENY) continue
            val policyTag = when (policy) {
                McpAccessPolicy.REQUIRE_REVIEW -> " [Requires Human Review]"
                McpAccessPolicy.AUTO_ACCEPT -> if (tool.capability?.isWrite == true) " [Auto-Accept]" else ""
                McpAccessPolicy.DENY -> ""
            }
            arr.add(
                McpJsonObj().apply {
                    put("name", tool.name)
                    put("description", tool.description + policyTag)
                    put("inputSchema", tool.inputSchema)
                    put(
                        "annotations",
                        McpJsonObj().apply {
                            put("readOnlyHint", tool.readOnly)
                            put("destructiveHint", tool.destructive)
                            put("idempotentHint", tool.idempotent)
                            put("openWorldHint", false)
                        }
                    )
                }
            )
        }
        return arr
    }

    fun descriptorFor(name: String): ToolDescriptor? =
        ALL_TOOLS.firstOrNull { it.name == name }

    private fun prop(type: String, description: String): McpJsonObj =
        McpJsonObj().apply {
            put("type", type)
            put("description", description)
        }

    private fun schema(
        properties: Map<String, McpJsonObj>,
        required: List<String> = emptyList()
    ): McpJsonObj {
        val propsObj = McpJsonObj()
        properties.forEach { (k, v) -> propsObj.put(k, v) }
        return McpJsonObj().apply {
            put("type", "object")
            put("properties", propsObj)
            if (required.isNotEmpty()) {
                val reqArr = McpJsonArr()
                required.forEach { reqArr.add(it) }
                put("required", reqArr)
            }
            put("additionalProperties", false)
        }
    }
}
