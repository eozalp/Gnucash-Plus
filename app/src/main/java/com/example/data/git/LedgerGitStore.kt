package com.example.data.git

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Lightweight, Git-style semantic diff journal stored per ledger book under:
 * `<filesDir>/ledger_git/<bookId>/`:
 *  - `commits.jsonl`      : append-only SHA-256 hash-chained semantic commits (~400 bytes/edit)
 *  - `refs.json`          : `headHash`, `lastSyncedCommitHash`, `lastSyncedFileSha256`
 *  - `base_state.json.gz` : compact GZIP common-ancestor snapshot for deterministic 3-way merges
 *
 * Keeps the user's `.gnucash` file 100% untouched standard GnuCash XML/GZIP while providing
 * tiny footprint, cryptographic audit trail, single-commit revert, and tombstone-aware 3-way merge.
 */
class LedgerGitStore(private val baseDir: File) {

    companion object {
        private const val ROOT_FOLDER = "ledger_git"
        private const val COMMITS_FILE = "commits.jsonl"
        private const val REFS_FILE = "refs.json"
        private const val BASE_STATE_FILE = "base_state.json.gz"
        private const val MAX_COMMITS_RETAINED = 600
    }

    private data class GitRefs(
        val headHash: String = "",
        val lastSyncedCommitHash: String = "",
        val lastSyncedFileSha256: String = "",
        val baseCapturedAtMs: Long = 0L
    )

    private val lock = Any()
    private val commitsCache = HashMap<String, MutableList<LedgerCommit>>()
    private val chainValidCache = HashMap<String, Boolean>()

    private fun bookKey(bookId: String): String =
        bookId.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "default" }

    private fun bookDir(bookId: String): File {
        val safe = bookKey(bookId)
        return File(File(baseDir, ROOT_FOLDER), safe).apply { mkdirs() }
    }

    fun appendCommit(
        bookId: String,
        origin: CommitOrigin,
        message: String,
        ops: List<LedgerDiffOp>,
        timestampMs: Long = System.currentTimeMillis()
    ): LedgerCommit = synchronized(lock) {
        val key = bookKey(bookId)
        val dir = bookDir(bookId)
        val refs = readRefs(dir)
        val opsCanonicalJson = LedgerGitJson.opsToJsonString(ops)
        val hash = computeCommitHash(
            parentHash = refs.headHash,
            timestampMs = timestampMs,
            origin = origin,
            message = message,
            opsCanonicalJson = opsCanonicalJson
        )
        val commit = LedgerCommit(
            hash = hash,
            parentHash = refs.headHash,
            timestampMs = timestampMs,
            origin = origin,
            message = message,
            ops = ops,
            isSyncedToFile = false
        )

        val commitsFile = File(dir, COMMITS_FILE)
        val line = LedgerGitJson.commitToJsonString(commit) + "\n"
        FileOutputStream(commitsFile, true).use { fos ->
            fos.write(line.toByteArray(Charsets.UTF_8))
            fos.flush()
        }
        writeRefs(dir, refs.copy(headHash = hash))
        commitsCache[key]?.add(commit)
        if (commitsCache[key]?.let { it.size > MAX_COMMITS_RETAINED } != false) {
            pruneIfNeeded(dir, key)
        }
        commit
    }

    /**
     * Captures the common-ancestor base state at sync / file mount time and advances
     * `lastSyncedCommitHash` to current `HEAD`.
     */
    fun recordSyncBase(
        bookId: String,
        state: LedgerStateSnapshot,
        fileSha256: String? = null,
        commitMessage: String? = null,
        commitOrigin: CommitOrigin = CommitOrigin.CHECKPOINT
    ): LedgerCommit? = synchronized(lock) {
        val dir = bookDir(bookId)
        val createdCommit = if (!commitMessage.isNullOrBlank()) {
            appendCommit(
                bookId = bookId,
                origin = commitOrigin,
                message = commitMessage,
                ops = emptyList()
            )
        } else {
            null
        }
        writeBaseStateAtomic(dir, state)
        val currentRefs = readRefs(dir)
        writeRefs(
            dir,
            currentRefs.copy(
                lastSyncedCommitHash = currentRefs.headHash,
                lastSyncedFileSha256 = fileSha256 ?: currentRefs.lastSyncedFileSha256,
                baseCapturedAtMs = System.currentTimeMillis()
            )
        )
        createdCommit
    }

    fun loadBaseState(bookId: String): LedgerStateSnapshot? = synchronized(lock) {
        val file = File(bookDir(bookId), BASE_STATE_FILE)
        if (!file.exists() || file.length() == 0L) return@synchronized null
        runCatching {
            GZIPInputStream(FileInputStream(file)).use { gzin ->
                val text = gzin.bufferedReader(Charsets.UTF_8).readText()
                LedgerGitJson.stateSnapshotFromJsonString(text)
            }
        }.getOrNull()
    }

    /**
     * Returns commits newest-first for timeline display, annotated with `isSyncedToFile`.
     */
    fun loadCommits(bookId: String, limit: Int = 150): List<LedgerCommit> = synchronized(lock) {
        val dir = bookDir(bookId)
        val refs = readRefs(dir)
        val raw = readAllCommitsChronological(dir, bookKey(bookId))
        if (raw.isEmpty()) return@synchronized emptyList()

        val syncedIndex = if (refs.lastSyncedCommitHash.isNotBlank()) {
            raw.indexOfLast { it.hash == refs.lastSyncedCommitHash }
        } else {
            -1
        }
        val annotated = raw.mapIndexed { idx, c ->
            c.copy(isSyncedToFile = syncedIndex >= 0 && idx <= syncedIndex)
        }
        annotated.asReversed().take(limit)
    }

    /**
     * Returns local commits in chronological order that have NOT yet been pushed to the mounted file.
     * Used by [LedgerThreeWayMerger] to preserve local deletions (tombstones) and local edits.
     */
    fun loadUnpushedCommits(bookId: String): List<LedgerCommit> = synchronized(lock) {
        val dir = bookDir(bookId)
        val refs = readRefs(dir)
        val raw = readAllCommitsChronological(dir, bookKey(bookId))
        if (raw.isEmpty()) return@synchronized emptyList()
        if (refs.lastSyncedCommitHash.isBlank()) return@synchronized raw

        val syncedIndex = raw.indexOfLast { it.hash == refs.lastSyncedCommitHash }
        if (syncedIndex < 0) return@synchronized raw
        if (syncedIndex >= raw.lastIndex) return@synchronized emptyList()
        raw.subList(syncedIndex + 1, raw.size)
    }

    fun getCommitByHash(bookId: String, hash: String): LedgerCommit? = synchronized(lock) {
        val dir = bookDir(bookId)
        readAllCommitsChronological(dir, bookKey(bookId)).firstOrNull { it.hash == hash }
    }

    fun getStats(bookId: String): GitRepoStats = synchronized(lock) {
        val key = bookKey(bookId)
        val dir = bookDir(bookId)
        val refs = readRefs(dir)
        val raw = readAllCommitsChronological(dir, key)
        val syncedIdx = if (refs.lastSyncedCommitHash.isNotBlank()) {
            raw.indexOfLast { it.hash == refs.lastSyncedCommitHash }
        } else {
            -1
        }
        val ahead = when {
            raw.isEmpty() -> 0
            syncedIdx < 0 -> raw.size
            else -> (raw.lastIndex - syncedIdx).coerceAtLeast(0)
        }
        val commitsFile = File(dir, COMMITS_FILE)
        val journalBytes = if (commitsFile.exists()) commitsFile.length() else 0L
        val valid = chainValidCache.getOrPut(key) { verifyChainInternal(raw) }
        GitRepoStats(
            commitCount = raw.size,
            aheadCommitCount = ahead,
            headHashShort = refs.headHash.take(7),
            syncedHashShort = refs.lastSyncedCommitHash.take(7),
            journalSizeBytes = journalBytes,
            chainValid = valid
        )
    }

    fun verifyChain(bookId: String): Boolean = synchronized(lock) {
        val key = bookKey(bookId)
        val dir = bookDir(bookId)
        val fresh = readAllCommitsFromDisk(dir)
        commitsCache[key] = fresh.toMutableList()
        val ok = verifyChainInternal(fresh)
        chainValidCache[key] = ok
        ok
    }

    /**
     * Computes the exact inverse patch for a commit so any single edit, addition, or deletion
     * can be cleanly reverted (`git revert`).
     */
    fun buildRevertOps(commit: LedgerCommit): List<LedgerDiffOp> {
        return commit.ops.asReversed().mapNotNull { op ->
            when (op.entityKind) {
                DiffEntityKind.ACCOUNT -> when (op.opKind) {
                    DiffOpKind.ADD -> op.afterAccount?.let { added ->
                        LedgerDiffOp(
                            entityKind = DiffEntityKind.ACCOUNT,
                            entityId = op.entityId,
                            opKind = DiffOpKind.DELETE,
                            summaryLabel = op.summaryLabel,
                            detailText = "Revert add",
                            beforeAccount = added,
                            afterAccount = null
                        )
                    }
                    DiffOpKind.DELETE -> op.beforeAccount?.let { deleted ->
                        LedgerDiffOp(
                            entityKind = DiffEntityKind.ACCOUNT,
                            entityId = op.entityId,
                            opKind = DiffOpKind.ADD,
                            summaryLabel = op.summaryLabel,
                            detailText = "Restore deleted account",
                            beforeAccount = null,
                            afterAccount = deleted
                        )
                    }
                    DiffOpKind.UPDATE -> if (op.beforeAccount != null && op.afterAccount != null) {
                        LedgerDiffOp(
                            entityKind = DiffEntityKind.ACCOUNT,
                            entityId = op.entityId,
                            opKind = DiffOpKind.UPDATE,
                            summaryLabel = op.summaryLabel,
                            detailText = "Revert edit",
                            beforeAccount = op.afterAccount,
                            afterAccount = op.beforeAccount
                        )
                    } else null
                }
                DiffEntityKind.TRANSACTION -> when (op.opKind) {
                    DiffOpKind.ADD -> op.afterTxn?.let { added ->
                        LedgerDiffOp(
                            entityKind = DiffEntityKind.TRANSACTION,
                            entityId = op.entityId,
                            opKind = DiffOpKind.DELETE,
                            summaryLabel = op.summaryLabel,
                            detailText = "Revert add",
                            beforeTxn = added,
                            afterTxn = null
                        )
                    }
                    DiffOpKind.DELETE -> op.beforeTxn?.let { deleted ->
                        LedgerDiffOp(
                            entityKind = DiffEntityKind.TRANSACTION,
                            entityId = op.entityId,
                            opKind = DiffOpKind.ADD,
                            summaryLabel = op.summaryLabel,
                            detailText = "Restore deleted transaction",
                            beforeTxn = null,
                            afterTxn = deleted
                        )
                    }
                    DiffOpKind.UPDATE -> if (op.beforeTxn != null && op.afterTxn != null) {
                        LedgerDiffOp(
                            entityKind = DiffEntityKind.TRANSACTION,
                            entityId = op.entityId,
                            opKind = DiffOpKind.UPDATE,
                            summaryLabel = op.summaryLabel,
                            detailText = "Revert edit",
                            beforeTxn = op.afterTxn,
                            afterTxn = op.beforeTxn
                        )
                    } else null
                }
            }
        }
    }

    private fun verifyChainInternal(commits: List<LedgerCommit>): Boolean {
        if (commits.isEmpty()) return true
        for (i in commits.indices) {
            val c = commits[i]
            if (i > 0 && c.parentHash != commits[i - 1].hash) {
                return false
            }
            val expected = computeCommitHash(
                parentHash = c.parentHash,
                timestampMs = c.timestampMs,
                origin = c.origin,
                message = c.message,
                opsCanonicalJson = LedgerGitJson.opsToJsonString(c.ops)
            )
            if (expected != c.hash) return false
        }
        return true
    }

    private fun readAllCommitsChronological(dir: File, key: String): List<LedgerCommit> {
        commitsCache[key]?.let { return it.toList() }
        val loaded = readAllCommitsFromDisk(dir)
        commitsCache[key] = loaded.toMutableList()
        return loaded
    }

    private fun readAllCommitsFromDisk(dir: File): List<LedgerCommit> {
        val file = File(dir, COMMITS_FILE)
        if (!file.exists()) return emptyList()
        val list = mutableListOf<LedgerCommit>()
        runCatching {
            BufferedReader(InputStreamReader(FileInputStream(file), Charsets.UTF_8)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    val trimmed = line.trim()
                    if (trimmed.isNotEmpty()) {
                        runCatching {
                            list.add(LedgerGitJson.commitFromJsonString(trimmed))
                        }
                    }
                    line = reader.readLine()
                }
            }
        }
        return list
    }

    private fun readRefs(dir: File): GitRefs {
        val file = File(dir, REFS_FILE)
        if (!file.exists()) return GitRefs()
        return runCatching {
            val map = LedgerGitJson.parseJsonObject(file.readText(Charsets.UTF_8))
            GitRefs(
                headHash = map.optString("head", ""),
                lastSyncedCommitHash = map.optString("synced", ""),
                lastSyncedFileSha256 = map.optString("fileSha", ""),
                baseCapturedAtMs = map.optLong("baseTs", 0L)
            )
        }.getOrDefault(GitRefs())
    }

    private fun writeRefs(dir: File, refs: GitRefs) {
        val tmp = File(dir, "$REFS_FILE.tmp")
        val target = File(dir, REFS_FILE)
        val map = linkedMapOf<String, Any?>(
            "head" to refs.headHash,
            "synced" to refs.lastSyncedCommitHash,
            "fileSha" to refs.lastSyncedFileSha256,
            "baseTs" to refs.baseCapturedAtMs
        )
        val text = LedgerGitJson.stringify(map)
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(text, Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun writeBaseStateAtomic(dir: File, state: LedgerStateSnapshot) {
        val tmp = File(dir, "$BASE_STATE_FILE.tmp")
        val target = File(dir, BASE_STATE_FILE)
        val json = LedgerGitJson.stateSnapshotToJsonString(state)
        GZIPOutputStream(FileOutputStream(tmp)).use { gz ->
            BufferedWriter(OutputStreamWriter(gz, Charsets.UTF_8)).use { writer ->
                writer.write(json)
            }
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun pruneIfNeeded(dir: File, key: String) {
        val all = readAllCommitsChronological(dir, key)
        if (all.size <= MAX_COMMITS_RETAINED) return
        val kept = all.takeLast(MAX_COMMITS_RETAINED)
        val tmp = File(dir, "$COMMITS_FILE.tmp")
        val target = File(dir, COMMITS_FILE)
        BufferedWriter(OutputStreamWriter(FileOutputStream(tmp), Charsets.UTF_8)).use { writer ->
            kept.forEach { c ->
                writer.write(LedgerGitJson.commitToJsonString(c))
                writer.newLine()
            }
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        commitsCache[key] = kept.toMutableList()
        chainValidCache.remove(key)
    }

    private fun computeCommitHash(
        parentHash: String,
        timestampMs: Long,
        origin: CommitOrigin,
        message: String,
        opsCanonicalJson: String
    ): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(parentHash.toByteArray(Charsets.UTF_8))
        md.update(0)
        md.update(timestampMs.toString().toByteArray(Charsets.UTF_8))
        md.update(0)
        md.update(origin.name.toByteArray(Charsets.UTF_8))
        md.update(0)
        md.update(message.toByteArray(Charsets.UTF_8))
        md.update(0)
        md.update(opsCanonicalJson.toByteArray(Charsets.UTF_8))
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
