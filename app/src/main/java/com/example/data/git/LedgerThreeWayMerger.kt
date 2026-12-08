package com.example.data.git

import com.example.data.local.AccountEntity
import com.example.data.local.SplitEntity
import com.example.data.local.TransactionEntity
import com.example.data.repository.GnuCashRepository
import com.example.model.SplitType
import java.util.Locale

/**
 * Deterministic, GUID-based 3-Way Semantic Merger (Git merge for GnuCash ledgers).
 *
 * Given:
 * - [base]   : Common ancestor state from the last synced mounted file
 * - [local]  : Current state on this phone
 * - [remote] : Current state parsed from the mounted `.gnucash` file (e.g., edited on GnuCash Desktop)
 * - [localUnpushedCommits]: Chronological local diff trail since the last sync (explicit tombstones!)
 *
 * Behavior:
 * 1. Remote adds/edits Txn A + Local adds/edits Txn B -> Clean auto-merge, ZERO conflicts!
 * 2. Local deletes Txn C (recorded as DELETE tombstone) + Remote unchanged -> Stays DELETED (no resurrection!).
 * 3. Remote deletes Txn D + Local unchanged -> Deleted cleanly.
 * 4. Same GUID edited differently on both sides (or edited on one side & deleted on the other) ->
 *    Surfaces a precise [ThreeWayConflict] item and applies [conflictStrategy].
 * 5. Guarantees referential integrity: any account referenced by a kept split is preserved.
 */
object LedgerThreeWayMerger {

    private fun isHexGuid32(s: String): Boolean =
        s.length == 32 && s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

    private fun preferredEntityId(rawId: String): String {
        val trimmed = rawId.trim()
        val stripped = trimmed.replace("-", "")
        return if (isHexGuid32(stripped)) stripped.lowercase(Locale.US) else trimmed
    }

    private fun buildPreferredIdMap(vararg ids: String?): Map<String, String> {
        val map = HashMap<String, String>()
        for (raw in ids) {
            if (raw.isNullOrBlank()) continue
            val canon = GnuCashRepository.toGnuCashGuid(raw)
            val candidate = preferredEntityId(raw)
            val existing = map[canon]
            // Prefer 32-hex GnuCash GUID if any side has one (e.g. XML remote); otherwise keep original ID
            if (existing == null || (!isHexGuid32(existing) && isHexGuid32(candidate))) {
                map[canon] = candidate
            }
        }
        return map
    }

    private fun remapSnapshot(
        snapshot: LedgerStateSnapshot,
        accountIdMap: Map<String, String>,
        txnIdMap: Map<String, String>
    ): LedgerStateSnapshot {
        fun resolveAcc(raw: String): String =
            accountIdMap[GnuCashRepository.toGnuCashGuid(raw)] ?: preferredEntityId(raw)
        fun resolveTxn(raw: String): String =
            txnIdMap[GnuCashRepository.toGnuCashGuid(raw)] ?: preferredEntityId(raw)

        return LedgerStateSnapshot(
            accounts = snapshot.accounts.map { acc ->
                acc.copy(
                    id = resolveAcc(acc.id),
                    parentId = acc.parentId?.takeIf { it.isNotBlank() }?.let(::resolveAcc)
                )
            },
            transactions = snapshot.transactions.map { txn ->
                txn.copy(id = resolveTxn(txn.id))
            },
            splits = snapshot.splits.map { split ->
                split.copy(
                    id = preferredEntityId(split.id),
                    transactionId = resolveTxn(split.transactionId),
                    accountId = resolveAcc(split.accountId)
                )
            }
        )
    }

    fun merge(
        base: LedgerStateSnapshot?,
        local: LedgerStateSnapshot,
        remote: LedgerStateSnapshot,
        localUnpushedCommits: List<LedgerCommit> = emptyList(),
        conflictStrategy: MergeConflictStrategy = MergeConflictStrategy.KEEP_LOCAL,
        perEntityStrategies: Map<String, MergeConflictStrategy> = emptyMap()
    ): ThreeWayMergeResult {
        val allAccRawIds = buildList {
            base?.accounts?.forEach { add(it.id); add(it.parentId) }
            local.accounts.forEach { add(it.id); add(it.parentId) }
            remote.accounts.forEach { add(it.id); add(it.parentId) }
            localUnpushedCommits.forEach { c ->
                c.ops.filter { it.entityKind == DiffEntityKind.ACCOUNT }.forEach { add(it.entityId) }
            }
        }
        val allTxnRawIds = buildList {
            base?.transactions?.forEach { add(it.id) }
            local.transactions.forEach { add(it.id) }
            remote.transactions.forEach { add(it.id) }
            localUnpushedCommits.forEach { c ->
                c.ops.filter { it.entityKind == DiffEntityKind.TRANSACTION }.forEach { add(it.entityId) }
            }
        }
        val accountIdMap = buildPreferredIdMap(*allAccRawIds.toTypedArray())
        val txnIdMap = buildPreferredIdMap(*allTxnRawIds.toTypedArray())

        val normPerEntityStrategies = HashMap<String, MergeConflictStrategy>(perEntityStrategies.size * 3)
        for ((k, v) in perEntityStrategies) {
            val canon = GnuCashRepository.toGnuCashGuid(k)
            normPerEntityStrategies[k] = v
            normPerEntityStrategies[preferredEntityId(k)] = v
            accountIdMap[canon]?.let { normPerEntityStrategies[it] = v }
            txnIdMap[canon]?.let { normPerEntityStrategies[it] = v }
        }
        fun strategyFor(entityId: String): MergeConflictStrategy =
            normPerEntityStrategies[entityId] ?: conflictStrategy

        val normBase = base?.let { remapSnapshot(it, accountIdMap, txnIdMap) }
        val normLocal = remapSnapshot(local, accountIdMap, txnIdMap)
        val normRemote = remapSnapshot(remote, accountIdMap, txnIdMap)

        val baseAccounts = normBase?.accountsById().orEmpty()
        val localAccounts = normLocal.accountsById()
        val remoteAccounts = normRemote.accountsById()

        val baseTxns = normBase?.transactionSnapshotsById().orEmpty()
        val localTxns = normLocal.transactionSnapshotsById()
        val remoteTxns = normRemote.transactionSnapshotsById()

        // Extract explicit local tombstones & local touched sets from the commit trail
        val localDeletedAccountIds = mutableSetOf<String>()
        val localTouchedAccountIds = mutableSetOf<String>()
        val localDeletedTxnIds = mutableSetOf<String>()
        val localTouchedTxnIds = mutableSetOf<String>()

        for (commit in localUnpushedCommits) {
            for (op in commit.ops) {
                val canon = GnuCashRepository.toGnuCashGuid(op.entityId)
                when (op.entityKind) {
                    DiffEntityKind.ACCOUNT -> {
                        val normEntityId = accountIdMap[canon] ?: preferredEntityId(op.entityId)
                        localTouchedAccountIds.add(normEntityId)
                        if (op.opKind == DiffOpKind.DELETE) {
                            localDeletedAccountIds.add(normEntityId)
                        } else {
                            localDeletedAccountIds.remove(normEntityId)
                        }
                    }
                    DiffEntityKind.TRANSACTION -> {
                        val normEntityId = txnIdMap[canon] ?: preferredEntityId(op.entityId)
                        localTouchedTxnIds.add(normEntityId)
                        if (op.opKind == DiffOpKind.DELETE) {
                            localDeletedTxnIds.add(normEntityId)
                        } else {
                            localDeletedTxnIds.remove(normEntityId)
                        }
                    }
                }
            }
        }

        val conflicts = mutableListOf<ThreeWayConflict>()
        var remoteAdded = 0
        var remoteUpdated = 0
        var remoteDeleted = 0
        var localKept = 0
        var localDeletesPreserved = 0

        // --- 1. Three-Way Merge Accounts ---
        val mergedAccountsMap = LinkedHashMap<String, AccountEntity>()
        val allAccountIds = LinkedHashSet<String>().apply {
            addAll(baseAccounts.keys)
            addAll(remoteAccounts.keys)
            addAll(localAccounts.keys)
        }

        for (id in allAccountIds) {
            val b = baseAccounts[id]
            val l = localAccounts[id]
            val r = remoteAccounts[id]

            when {
                // Identical on both sides
                l != null && r != null && l.semanticallyEquals(r) -> {
                    mergedAccountsMap[id] = l
                }
                // Absent on both sides
                l == null && r == null -> Unit

                // New on local only
                b == null && l != null && r == null -> {
                    mergedAccountsMap[id] = l
                    localKept++
                }
                // New on remote only (unless locally deleted via tombstone)
                b == null && l == null && r != null -> {
                    if (id in localDeletedAccountIds) {
                        localDeletesPreserved++
                    } else {
                        mergedAccountsMap[id] = r
                        remoteAdded++
                    }
                }
                // Added on both sides differently (no base)
                b == null && l != null && r != null -> {
                    if (id !in localTouchedAccountIds && base == null) {
                        mergedAccountsMap[id] = r
                        remoteUpdated++
                    } else {
                        conflicts.add(
                            ThreeWayConflict(
                                entityKind = DiffEntityKind.ACCOUNT,
                                entityId = id,
                                label = l.name.ifBlank { r.name },
                                conflictKind = ConflictKind.BOTH_MODIFIED,
                                localSummary = "${l.name} (${l.currency})",
                                remoteSummary = "${r.name} (${r.currency})"
                            )
                        )
                        mergedAccountsMap[id] = if (strategyFor(id) == MergeConflictStrategy.KEEP_LOCAL) l else r
                    }
                }
                // Existed in base
                b != null -> {
                    val localUnchanged = l != null && l.semanticallyEquals(b)
                    val remoteUnchanged = r != null && r.semanticallyEquals(b)
                    when {
                        // Local deleted, remote unchanged -> preserve local deletion
                        l == null && remoteUnchanged -> {
                            localDeletesPreserved++
                        }
                        // Remote deleted, local unchanged -> apply remote deletion
                        r == null && localUnchanged -> {
                            remoteDeleted++
                        }
                        // Local modified, remote unchanged -> keep local
                        l != null && !localUnchanged && remoteUnchanged -> {
                            mergedAccountsMap[id] = l
                            localKept++
                        }
                        // Remote modified, local unchanged -> take remote
                        r != null && !remoteUnchanged && localUnchanged -> {
                            mergedAccountsMap[id] = r
                            remoteUpdated++
                        }
                        // Local deleted, remote modified -> conflict
                        l == null && r != null -> {
                            conflicts.add(
                                ThreeWayConflict(
                                    entityKind = DiffEntityKind.ACCOUNT,
                                    entityId = id,
                                    label = r.name.ifBlank { b.name },
                                    conflictKind = ConflictKind.REMOTE_EDITED_LOCAL_DELETED,
                                    localSummary = "Silindi / Deleted",
                                    remoteSummary = "${r.name} (${r.currency})"
                                )
                            )
                            if (strategyFor(id) == MergeConflictStrategy.KEEP_REMOTE) {
                                mergedAccountsMap[id] = r
                                remoteUpdated++
                            } else {
                                localDeletesPreserved++
                            }
                        }
                        // Remote deleted, local modified -> conflict
                        r == null && l != null -> {
                            conflicts.add(
                                ThreeWayConflict(
                                    entityKind = DiffEntityKind.ACCOUNT,
                                    entityId = id,
                                    label = l.name.ifBlank { b.name },
                                    conflictKind = ConflictKind.LOCAL_EDITED_REMOTE_DELETED,
                                    localSummary = "${l.name} (${l.currency})",
                                    remoteSummary = "Silindi / Deleted"
                                )
                            )
                            if (strategyFor(id) == MergeConflictStrategy.KEEP_LOCAL) {
                                mergedAccountsMap[id] = l
                                localKept++
                            } else {
                                remoteDeleted++
                            }
                        }
                        // Both modified differently -> conflict
                        l != null && r != null -> {
                            conflicts.add(
                                ThreeWayConflict(
                                    entityKind = DiffEntityKind.ACCOUNT,
                                    entityId = id,
                                    label = l.name.ifBlank { r.name },
                                    conflictKind = ConflictKind.BOTH_MODIFIED,
                                    localSummary = "${l.name} (${l.currency})",
                                    remoteSummary = "${r.name} (${r.currency})"
                                )
                            )
                            mergedAccountsMap[id] = if (strategyFor(id) == MergeConflictStrategy.KEEP_LOCAL) l else r
                        }
                    }
                }
            }
        }

        // --- 2. Three-Way Merge Transactions & Splits ---
        val mergedTxns = mutableListOf<TransactionEntity>()
        val mergedSplits = mutableListOf<SplitEntity>()
        val allTxnIds = LinkedHashSet<String>().apply {
            addAll(baseTxns.keys)
            addAll(remoteTxns.keys)
            addAll(localTxns.keys)
        }

        fun emitTxn(snap: TransactionSnapshot) {
            mergedTxns.add(snap.transaction)
            mergedSplits.addAll(snap.splits)
        }

        for (id in allTxnIds) {
            val b = baseTxns[id]
            val l = localTxns[id]
            val r = remoteTxns[id]

            when {
                l != null && r != null && l.semanticallyEquals(r) -> emitTxn(l)
                l == null && r == null -> Unit

                // New on local only
                b == null && l != null && r == null -> {
                    emitTxn(l)
                    localKept++
                }
                // New on remote only (respecting local tombstone if any)
                b == null && l == null && r != null -> {
                    if (id in localDeletedTxnIds) {
                        localDeletesPreserved++
                    } else {
                        emitTxn(r)
                        remoteAdded++
                    }
                }
                // Present on both with no base
                b == null && l != null && r != null -> {
                    if (id !in localTouchedTxnIds && base == null) {
                        emitTxn(r)
                        remoteUpdated++
                    } else {
                        conflicts.add(
                            ThreeWayConflict(
                                entityKind = DiffEntityKind.TRANSACTION,
                                entityId = id,
                                label = l.transaction.title.ifBlank { r.transaction.title },
                                conflictKind = ConflictKind.BOTH_MODIFIED,
                                localSummary = formatTxnSummary(l),
                                remoteSummary = formatTxnSummary(r)
                            )
                        )
                        emitTxn(if (strategyFor(id) == MergeConflictStrategy.KEEP_LOCAL) l else r)
                    }
                }
                // Existed in base
                b != null -> {
                    val localUnchanged = l != null && l.semanticallyEquals(b)
                    val remoteUnchanged = r != null && r.semanticallyEquals(b)
                    when {
                        // Local deleted, remote unchanged -> keep deleted!
                        l == null && remoteUnchanged -> {
                            localDeletesPreserved++
                        }
                        // Remote deleted, local unchanged -> apply remote delete
                        r == null && localUnchanged -> {
                            remoteDeleted++
                        }
                        // Local edited, remote unchanged -> keep local
                        l != null && !localUnchanged && remoteUnchanged -> {
                            emitTxn(l)
                            localKept++
                        }
                        // Remote edited, local unchanged -> take remote
                        r != null && !remoteUnchanged && localUnchanged -> {
                            emitTxn(r)
                            remoteUpdated++
                        }
                        // Local deleted, remote edited -> conflict
                        l == null && r != null -> {
                            conflicts.add(
                                ThreeWayConflict(
                                    entityKind = DiffEntityKind.TRANSACTION,
                                    entityId = id,
                                    label = r.transaction.title.ifBlank { b.transaction.title },
                                    conflictKind = ConflictKind.REMOTE_EDITED_LOCAL_DELETED,
                                    localSummary = "Silindi / Deleted",
                                    remoteSummary = formatTxnSummary(r)
                                )
                            )
                            if (strategyFor(id) == MergeConflictStrategy.KEEP_REMOTE) {
                                emitTxn(r)
                                remoteUpdated++
                            } else {
                                localDeletesPreserved++
                            }
                        }
                        // Remote deleted, local edited -> conflict
                        r == null && l != null -> {
                            conflicts.add(
                                ThreeWayConflict(
                                    entityKind = DiffEntityKind.TRANSACTION,
                                    entityId = id,
                                    label = l.transaction.title.ifBlank { b.transaction.title },
                                    conflictKind = ConflictKind.LOCAL_EDITED_REMOTE_DELETED,
                                    localSummary = formatTxnSummary(l),
                                    remoteSummary = "Silindi / Deleted"
                                )
                            )
                            if (strategyFor(id) == MergeConflictStrategy.KEEP_LOCAL) {
                                emitTxn(l)
                                localKept++
                            } else {
                                remoteDeleted++
                            }
                        }
                        // Both edited differently -> conflict
                        l != null && r != null -> {
                            conflicts.add(
                                ThreeWayConflict(
                                    entityKind = DiffEntityKind.TRANSACTION,
                                    entityId = id,
                                    label = l.transaction.title.ifBlank { r.transaction.title },
                                    conflictKind = ConflictKind.BOTH_MODIFIED,
                                    localSummary = formatTxnSummary(l),
                                    remoteSummary = formatTxnSummary(r)
                                )
                            )
                            emitTxn(if (strategyFor(id) == MergeConflictStrategy.KEEP_LOCAL) l else r)
                        }
                    }
                }
            }
        }

        // --- 3. Referential Integrity Guard ---
        // Never allow an orphaned split referencing a deleted account: restore the account if needed.
        val requiredAccountIds = mergedSplits.mapTo(HashSet()) { it.accountId }
        for (accId in requiredAccountIds) {
            if (accId !in mergedAccountsMap) {
                val restored = localAccounts[accId] ?: remoteAccounts[accId] ?: baseAccounts[accId]
                if (restored != null) {
                    mergedAccountsMap[accId] = restored
                }
            }
        }
        // Also ensure parent account references exist
        val parentIdsToCheck = mergedAccountsMap.values.mapNotNull { it.parentId }.toMutableList()
        var guard = 0
        while (parentIdsToCheck.isNotEmpty() && guard < 16) {
            guard++
            val nextParents = mutableListOf<String>()
            for (pid in parentIdsToCheck) {
                if (pid !in mergedAccountsMap) {
                    val restored = localAccounts[pid] ?: remoteAccounts[pid] ?: baseAccounts[pid]
                    if (restored != null) {
                        mergedAccountsMap[pid] = restored
                        restored.parentId?.let { nextParents.add(it) }
                    }
                }
            }
            parentIdsToCheck.clear()
            parentIdsToCheck.addAll(nextParents)
        }

        val validAccIds = mergedAccountsMap.keys
        val splitsByTxn = mergedSplits.filter { it.accountId in validAccIds }.groupBy { it.transactionId }
        val balancedValidTxnIds = splitsByTxn.filterValues { it.size >= 2 }.keys
        val finalSplits = splitsByTxn
            .filterKeys { it in balancedValidTxnIds }
            .values
            .flatten()
        val finalTxns = mergedTxns.filter { it.id in balancedValidTxnIds }.sortedByDescending { it.timestamp }

        return ThreeWayMergeResult(
            mergedAccounts = mergedAccountsMap.values.toList(),
            mergedTransactions = finalTxns,
            mergedSplits = finalSplits,
            remoteAddedCount = remoteAdded,
            remoteUpdatedCount = remoteUpdated,
            remoteDeletedCount = remoteDeleted,
            localKeptCount = localKept,
            localDeletesPreservedCount = localDeletesPreserved,
            conflicts = conflicts
        )
    }

    private fun formatTxnSummary(snap: TransactionSnapshot): String {
        val debitSum = snap.splits.filter { it.type == SplitType.DEBIT }.sumOf { it.valueCents }
        val amount = debitSum.takeIf { it > 0L } ?: snap.splits.maxOfOrNull { it.amountCents } ?: 0L
        val formatted = String.format(Locale.US, "%.2f", amount / 100.0)
        return "${snap.transaction.title} · $formatted ${snap.transaction.currencyCode}"
    }
}
