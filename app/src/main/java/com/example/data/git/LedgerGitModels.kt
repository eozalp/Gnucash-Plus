package com.example.data.git

import com.example.data.local.AccountEntity
import com.example.data.local.SplitEntity
import com.example.data.local.TransactionEntity
import com.example.data.repository.GnuCashRepository
import com.example.model.AccountType
import com.example.model.SplitType

enum class DiffOpKind {
    ADD,
    UPDATE,
    DELETE
}

enum class DiffEntityKind {
    ACCOUNT,
    TRANSACTION
}

enum class CommitOrigin {
    LOCAL_EDIT,
    IMPORT,
    SYNC_MERGE,
    REVERT,
    CHECKPOINT
}

data class TransactionSnapshot(
    val transaction: TransactionEntity,
    val splits: List<SplitEntity>
) {
    /**
     * Semantic equality ignores XML ordering, internal split UUID churn, and entry timestamps
     * so GnuCash Desktop re-serialization never causes false merge conflicts.
     */
    fun semanticallyEquals(other: TransactionSnapshot): Boolean {
        if (GnuCashRepository.toGnuCashGuid(transaction.id) != GnuCashRepository.toGnuCashGuid(other.transaction.id)) return false
        if (transaction.title.trim() != other.transaction.title.trim()) return false
        if ((transaction.timestamp / 1000L) != (other.transaction.timestamp / 1000L)) return false
        if (transaction.note.trim() != other.transaction.note.trim()) return false
        if (transaction.transactionNumber.trim() != other.transaction.transactionNumber.trim()) return false
        if (!transaction.currencyCode.equals(other.transaction.currencyCode, ignoreCase = true)) return false
        if (splits.size != other.splits.size) return false

        val leftNorm = splits.map { it.semanticTuple() }.sorted()
        val rightNorm = other.splits.map { it.semanticTuple() }.sorted()
        return leftNorm == rightNorm
    }

    private fun SplitEntity.semanticTuple(): String {
        val normAccId = GnuCashRepository.toGnuCashGuid(accountId)
        return "${normAccId}|${type.name}|${effectiveAmountMicros}|${effectiveValueMicros}|${currencyCode.uppercase()}|${memo.trim()}|${reconciledState}|${action.trim()}"
    }
}

data class LedgerStateSnapshot(
    val accounts: List<AccountEntity>,
    val transactions: List<TransactionEntity>,
    val splits: List<SplitEntity>
) {
    fun accountsById(): Map<String, AccountEntity> = accounts.associateBy { it.id }

    fun transactionSnapshotsById(): Map<String, TransactionSnapshot> {
        val splitsByTxn = splits.groupBy { it.transactionId }
        return transactions.associate { txn ->
            txn.id to TransactionSnapshot(txn, splitsByTxn[txn.id].orEmpty())
        }
    }
}

data class LedgerDiffOp(
    val entityKind: DiffEntityKind,
    val entityId: String,
    val opKind: DiffOpKind,
    val summaryLabel: String,
    val detailText: String = "",
    val beforeAccount: AccountEntity? = null,
    val afterAccount: AccountEntity? = null,
    val beforeTxn: TransactionSnapshot? = null,
    val afterTxn: TransactionSnapshot? = null
)

data class LedgerCommit(
    val hash: String,
    val parentHash: String,
    val timestampMs: Long,
    val origin: CommitOrigin,
    val message: String,
    val ops: List<LedgerDiffOp>,
    val isSyncedToFile: Boolean = false
) {
    val shortHash: String get() = hash.take(7)
}

data class GitRepoStats(
    val commitCount: Int = 0,
    val aheadCommitCount: Int = 0,
    val headHashShort: String = "",
    val syncedHashShort: String = "",
    val journalSizeBytes: Long = 0L,
    val chainValid: Boolean = true
)

enum class ConflictKind {
    BOTH_MODIFIED,
    LOCAL_EDITED_REMOTE_DELETED,
    REMOTE_EDITED_LOCAL_DELETED
}

data class ThreeWayConflict(
    val entityKind: DiffEntityKind,
    val entityId: String,
    val label: String,
    val conflictKind: ConflictKind,
    val localSummary: String,
    val remoteSummary: String
)

enum class MergeConflictStrategy {
    KEEP_LOCAL,
    KEEP_REMOTE
}

data class ThreeWayMergeResult(
    val mergedAccounts: List<AccountEntity>,
    val mergedTransactions: List<TransactionEntity>,
    val mergedSplits: List<SplitEntity>,
    val remoteAddedCount: Int,
    val remoteUpdatedCount: Int,
    val remoteDeletedCount: Int,
    val localKeptCount: Int,
    val localDeletesPreservedCount: Int,
    val conflicts: List<ThreeWayConflict>
) {
    val hasConflicts: Boolean get() = conflicts.isNotEmpty()
    val totalRemoteChanges: Int get() = remoteAddedCount + remoteUpdatedCount + remoteDeletedCount
}

private fun normalizeComparableColorHex(raw: String?): String? {
    val clean = raw?.trim()?.removePrefix("#")?.uppercase()?.takeIf { it.isNotBlank() } ?: return null
    return if (clean.length == 8 && clean.startsWith("FF")) clean.substring(2) else clean
}

internal fun AccountEntity.semanticallyEquals(other: AccountEntity): Boolean {
    val leftParent = parentId?.takeIf { it.isNotBlank() }?.let(GnuCashRepository::toGnuCashGuid)
    val rightParent = other.parentId?.takeIf { it.isNotBlank() }?.let(GnuCashRepository::toGnuCashGuid)
    return GnuCashRepository.toGnuCashGuid(id) == GnuCashRepository.toGnuCashGuid(other.id) &&
        name.trim() == other.name.trim() &&
        type == other.type &&
        leftParent == rightParent &&
        currency.equals(other.currency, ignoreCase = true) &&
        normalizeComparableColorHex(colorHex) == normalizeComparableColorHex(other.colorHex) &&
        description.trim() == other.description.trim() &&
        isPlaceholder == other.isPlaceholder &&
        isHidden == other.isHidden &&
        accountCode.trim() == other.accountCode.trim() &&
        isFavorite == other.isFavorite
}

internal fun Map<String, Any?>.optString(key: String, default: String = ""): String =
    when (val v = this[key]) {
        null -> default
        is String -> v
        else -> v.toString()
    }

internal fun Map<String, Any?>.optLong(key: String, default: Long = 0L): Long =
    when (val v = this[key]) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull() ?: default
        else -> default
    }

internal fun Map<String, Any?>.optInt(key: String, default: Int = 0): Int =
    when (val v = this[key]) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: default
        else -> default
    }

internal fun Map<String, Any?>.optBoolean(key: String, default: Boolean = false): Boolean =
    when (val v = this[key]) {
        is Boolean -> v
        is String -> v.equals("true", ignoreCase = true)
        else -> default
    }

@Suppress("UNCHECKED_CAST")
internal fun Map<String, Any?>.optObject(key: String): Map<String, Any?>? =
    this[key] as? Map<String, Any?>

@Suppress("UNCHECKED_CAST")
internal fun Map<String, Any?>.optList(key: String): List<Any?> =
    (this[key] as? List<Any?>).orEmpty()

internal object LedgerGitJson {

    fun opsToJsonString(ops: List<LedgerDiffOp>): String = stringify(ops.map { opToMap(it) })

    fun commitToJsonString(commit: LedgerCommit): String = stringify(commitToMap(commit))

    fun commitFromJsonString(json: String, isSynced: Boolean = false): LedgerCommit =
        commitFromMap(parseJsonObject(json), isSynced)

    fun stateSnapshotToJsonString(state: LedgerStateSnapshot): String =
        stringify(stateSnapshotToMap(state))

    fun stateSnapshotFromJsonString(json: String): LedgerStateSnapshot =
        stateSnapshotFromMap(parseJsonObject(json))

    @Suppress("UNCHECKED_CAST")
    fun parseJsonObject(json: String): Map<String, Any?> {
        val parsed = MiniJsonParser(json).parseValue()
        return (parsed as? Map<String, Any?>) ?: emptyMap()
    }

    fun stringify(value: Any?): String {
        val sb = StringBuilder(256)
        writeJson(value, sb)
        return sb.toString()
    }

    private fun accountToMap(a: AccountEntity): Map<String, Any?> = linkedMapOf<String, Any?>().apply {
        put("id", a.id)
        put("name", a.name)
        put("type", a.type.name)
        if (a.parentId != null) put("parentId", a.parentId)
        put("currency", a.currency)
        if (a.colorHex != null) put("colorHex", a.colorHex)
        if (a.description.isNotEmpty()) put("description", a.description)
        if (a.isPlaceholder) put("isPlaceholder", true)
        if (a.isHidden) put("isHidden", true)
        if (a.gnuCashType != null) put("gnuCashType", a.gnuCashType)
        if (a.accountCode.isNotEmpty()) put("accountCode", a.accountCode)
        if (a.commoditySpace != "CURRENCY") put("commoditySpace", a.commoditySpace)
        if (a.commodityScu != 100) put("commodityScu", a.commodityScu)
        if (a.isFavorite) put("isFavorite", true)
    }

    private fun accountFromMap(obj: Map<String, Any?>): AccountEntity = AccountEntity(
        id = obj.optString("id"),
        name = obj.optString("name", ""),
        type = runCatching { AccountType.valueOf(obj.optString("type", AccountType.ASSET.name)) }
            .getOrDefault(AccountType.ASSET),
        parentId = obj.optString("parentId", "").takeIf { it.isNotBlank() },
        currency = obj.optString("currency", "TRY"),
        colorHex = obj.optString("colorHex", "").takeIf { it.isNotBlank() },
        description = obj.optString("description", ""),
        isPlaceholder = obj.optBoolean("isPlaceholder", false),
        isHidden = obj.optBoolean("isHidden", false),
        gnuCashType = obj.optString("gnuCashType", "").takeIf { it.isNotBlank() },
        accountCode = obj.optString("accountCode", ""),
        commoditySpace = obj.optString("commoditySpace", "CURRENCY"),
        commodityScu = obj.optInt("commodityScu", 100),
        isFavorite = obj.optBoolean("isFavorite", false)
    )

    private fun txnToMap(t: TransactionEntity): Map<String, Any?> = linkedMapOf<String, Any?>().apply {
        put("id", t.id)
        put("title", t.title)
        put("timestamp", t.timestamp)
        if (t.note.isNotEmpty()) put("note", t.note)
        if (t.transactionNumber.isNotEmpty()) put("num", t.transactionNumber)
        put("currency", t.currencyCode)
        if (t.isRecurring) put("isRecurring", true)
        if (t.recurrenceRule != null) put("recurrenceRule", t.recurrenceRule)
        if (t.dateEntered != 0L) put("dateEntered", t.dateEntered)
    }

    private fun txnFromMap(obj: Map<String, Any?>): TransactionEntity = TransactionEntity(
        id = obj.optString("id"),
        title = obj.optString("title", ""),
        timestamp = obj.optLong("timestamp", 0L),
        note = obj.optString("note", ""),
        transactionNumber = obj.optString("num", ""),
        currencyCode = obj.optString("currency", "TRY"),
        isRecurring = obj.optBoolean("isRecurring", false),
        recurrenceRule = obj.optString("recurrenceRule", "").takeIf { it.isNotBlank() },
        dateEntered = obj.optLong("dateEntered", 0L)
    )

    private fun splitToMap(s: SplitEntity): Map<String, Any?> = linkedMapOf<String, Any?>().apply {
        put("id", s.id)
        put("txnId", s.transactionId)
        put("accId", s.accountId)
        put("amt", s.amountCents)
        put("type", s.type.name)
        put("curr", s.currencyCode)
        if (s.memo.isNotEmpty()) put("memo", s.memo)
        if (s.reconciledState != "n") put("rec", s.reconciledState)
        if (s.valueCents != s.amountCents) put("val", s.valueCents)
        if (s.action.isNotEmpty()) put("act", s.action)
        if (s.amountMicros > 0L && s.amountMicros != s.amountCents * 10_000L) put("amtM", s.amountMicros)
        if (s.valueMicros > 0L && s.valueMicros != s.valueCents * 10_000L) put("valM", s.valueMicros)
    }

    private fun splitFromMap(obj: Map<String, Any?>): SplitEntity {
        val amt = obj.optLong("amt", 0L)
        val value = obj.optLong("val", amt)
        return SplitEntity(
            id = obj.optString("id"),
            transactionId = obj.optString("txnId"),
            accountId = obj.optString("accId"),
            amountCents = amt,
            type = runCatching { SplitType.valueOf(obj.optString("type", SplitType.DEBIT.name)) }
                .getOrDefault(SplitType.DEBIT),
            currencyCode = obj.optString("curr", "TRY"),
            memo = obj.optString("memo", ""),
            reconciledState = obj.optString("rec", "n"),
            valueCents = value,
            action = obj.optString("act", ""),
            amountMicros = obj.optLong("amtM", amt * 10_000L),
            valueMicros = obj.optLong("valM", value * 10_000L)
        )
    }

    private fun txnSnapshotToMap(snap: TransactionSnapshot): Map<String, Any?> = linkedMapOf(
        "t" to txnToMap(snap.transaction),
        "s" to snap.splits.map { splitToMap(it) }
    )

    @Suppress("UNCHECKED_CAST")
    private fun txnSnapshotFromMap(obj: Map<String, Any?>): TransactionSnapshot {
        val txn = txnFromMap(obj.optObject("t").orEmpty())
        val splits = obj.optList("s").mapNotNull { (it as? Map<String, Any?>)?.let(::splitFromMap) }
        return TransactionSnapshot(txn, splits)
    }

    private fun opToMap(op: LedgerDiffOp): Map<String, Any?> = linkedMapOf<String, Any?>().apply {
        put("ek", op.entityKind.name)
        put("id", op.entityId)
        put("ok", op.opKind.name)
        put("lbl", op.summaryLabel)
        if (op.detailText.isNotEmpty()) put("dtl", op.detailText)
        op.beforeAccount?.let { put("ba", accountToMap(it)) }
        op.afterAccount?.let { put("aa", accountToMap(it)) }
        op.beforeTxn?.let { put("bt", txnSnapshotToMap(it)) }
        op.afterTxn?.let { put("at", txnSnapshotToMap(it)) }
    }

    private fun opFromMap(obj: Map<String, Any?>): LedgerDiffOp = LedgerDiffOp(
        entityKind = DiffEntityKind.valueOf(obj.optString("ek", DiffEntityKind.TRANSACTION.name)),
        entityId = obj.optString("id"),
        opKind = DiffOpKind.valueOf(obj.optString("ok", DiffOpKind.UPDATE.name)),
        summaryLabel = obj.optString("lbl", ""),
        detailText = obj.optString("dtl", ""),
        beforeAccount = obj.optObject("ba")?.let(::accountFromMap),
        afterAccount = obj.optObject("aa")?.let(::accountFromMap),
        beforeTxn = obj.optObject("bt")?.let(::txnSnapshotFromMap),
        afterTxn = obj.optObject("at")?.let(::txnSnapshotFromMap)
    )

    private fun commitToMap(commit: LedgerCommit): Map<String, Any?> = linkedMapOf(
        "h" to commit.hash,
        "p" to commit.parentHash,
        "ts" to commit.timestampMs,
        "o" to commit.origin.name,
        "m" to commit.message,
        "ops" to commit.ops.map { opToMap(it) }
    )

    @Suppress("UNCHECKED_CAST")
    private fun commitFromMap(obj: Map<String, Any?>, isSynced: Boolean = false): LedgerCommit {
        val ops = obj.optList("ops").mapNotNull { (it as? Map<String, Any?>)?.let(::opFromMap) }
        return LedgerCommit(
            hash = obj.optString("h"),
            parentHash = obj.optString("p", ""),
            timestampMs = obj.optLong("ts", 0L),
            origin = runCatching { CommitOrigin.valueOf(obj.optString("o", CommitOrigin.LOCAL_EDIT.name)) }
                .getOrDefault(CommitOrigin.LOCAL_EDIT),
            message = obj.optString("m", ""),
            ops = ops,
            isSyncedToFile = isSynced
        )
    }

    private fun stateSnapshotToMap(state: LedgerStateSnapshot): Map<String, Any?> = linkedMapOf(
        "a" to state.accounts.map { accountToMap(it) },
        "t" to state.transactions.map { txnToMap(it) },
        "s" to state.splits.map { splitToMap(it) }
    )

    @Suppress("UNCHECKED_CAST")
    private fun stateSnapshotFromMap(obj: Map<String, Any?>): LedgerStateSnapshot {
        val accounts = obj.optList("a").mapNotNull { (it as? Map<String, Any?>)?.let(::accountFromMap) }
        val txns = obj.optList("t").mapNotNull { (it as? Map<String, Any?>)?.let(::txnFromMap) }
        val splits = obj.optList("s").mapNotNull { (it as? Map<String, Any?>)?.let(::splitFromMap) }
        return LedgerStateSnapshot(accounts, txns, splits)
    }

    private fun writeJson(value: Any?, sb: StringBuilder) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Number -> sb.append(value.toString())
            is String -> writeEscapedString(value, sb)
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) sb.append(',')
                    first = false
                    writeEscapedString(k.toString(), sb)
                    sb.append(':')
                    writeJson(v, sb)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var first = true
                for (item in value) {
                    if (!first) sb.append(',')
                    first = false
                    writeJson(item, sb)
                }
                sb.append(']')
            }
            else -> writeEscapedString(value.toString(), sb)
        }
    }

    private fun writeEscapedString(s: String, sb: StringBuilder) {
        sb.append('"')
        for (i in 0 until s.length) {
            when (val ch = s[i]) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
    }

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { pos += 4; true }
                'f' -> { pos += 5; false }
                'n' -> { pos += 4; null }
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // '{'
            skipWs()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWs()
                val key = parseString()
                skipWs()
                if (pos < src.length && src[pos] == ':') pos++
                val value = parseValue()
                map[key] = value
                skipWs()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else {
                    if (pos < src.length && src[pos] == '}') pos++
                    break
                }
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++ // '['
            skipWs()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWs()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else {
                    if (pos < src.length && src[pos] == ']') pos++
                    break
                }
            }
            return list
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                if (ch == '"') break
                if (ch == '\\' && pos < src.length) {
                    when (val esc = src[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> if (pos + 4 <= src.length) {
                            val hex = src.substring(pos, pos + 4)
                            pos += 4
                            hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun parseNumber(): Number {
            val start = pos
            var isFloat = false
            while (pos < src.length) {
                val ch = src[pos]
                if (ch in '0'..'9' || ch == '-' || ch == '+') {
                    pos++
                } else if (ch == '.' || ch == 'e' || ch == 'E') {
                    isFloat = true
                    pos++
                } else {
                    break
                }
            }
            val token = src.substring(start, pos)
            return if (isFloat) {
                token.toDoubleOrNull() ?: 0.0
            } else {
                token.toLongOrNull() ?: 0L
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos] <= ' ') pos++
        }
    }
}
