package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.ai.InlineMathEvaluator
import com.example.ai.SmartAutocompleteEngine
import com.example.ai.SmartLedgerParser

/**
 * Live syntax highlighter for the GnuCash Pocket shorthand composer.
 * Uses `OffsetMapping.Identity` so cursor positioning and selection stay 100% exact.
 */
class SmartSyntaxVisualTransformation(
    private val sourceColor: Color,
    private val targetColor: Color,
    private val operatorColor: Color,
    private val dateColor: Color,
    private val descriptionColor: Color,
    private val noteColor: Color
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) return TransformedText(text, OffsetMapping.Identity)

        val blockRanges = findMajorBlockRanges(raw)

        val highlighted = buildAnnotatedString {
            append(raw)

            for ((blockStart, blockEnd, separatorIdx) in blockRanges) {
                if (separatorIdx != null && separatorIdx in raw.indices && raw[separatorIdx] == ':') {
                    addStyle(
                        SpanStyle(color = sourceColor, fontWeight = FontWeight.ExtraBold),
                        separatorIdx,
                        separatorIdx + 1
                    )
                }

                val blockText = raw.substring(blockStart, blockEnd)
                if (blockText.isEmpty()) continue

                val noteRel = SmartLedgerParser.findNoteDoubleSlashIndex(blockText)
                val descLimitRel = if (noteRel >= 0) noteRel else blockText.length
                val descRel = SmartLedgerParser.findDescriptionSlashIndex(blockText, descLimitRel)
                val bodyEndRel = when {
                    descRel >= 0 -> descRel
                    noteRel >= 0 -> noteRel
                    else -> blockText.length
                }
                val body = blockText.substring(0, bodyEndRel)

                // Collect top-level quoted ranges so `#`, `^`, operators, or math inside `@"# 121 Nakit##"` stay cleanly styled
                val protectedTagRanges = mutableListOf<IntRange>()

                // 1. `@source` / `@"Multi Word"` sigils
                for (m in AT_HIGHLIGHT_REGEX.findAll(body)) {
                    protectedTagRanges.add(m.range)
                    addStyle(
                        SpanStyle(color = sourceColor, fontWeight = FontWeight.Bold),
                        blockStart + m.range.first,
                        blockStart + m.range.last + 1
                    )
                }

                // 2. `#target` / `#"Multi Word"` sigils (skip `#` inside `@"..."`)
                for (m in HASH_HIGHLIGHT_REGEX.findAll(body)) {
                    if (protectedTagRanges.any { r -> m.range.first >= r.first && m.range.first <= r.last }) continue
                    protectedTagRanges.add(m.range)
                    addStyle(
                        SpanStyle(color = targetColor, fontWeight = FontWeight.Bold),
                        blockStart + m.range.first,
                        blockStart + m.range.last + 1
                    )
                }

                // 3. Inline math expressions (`3*450+80`, `3x1250`, `1000-10%`)
                for (r in InlineMathEvaluator.findMathHighlightRanges(body)) {
                    if (protectedTagRanges.any { pr -> r.first <= pr.last && r.last >= pr.first }) continue
                    if (r.first >= 0 && r.last < body.length) {
                        addStyle(
                            SpanStyle(color = operatorColor, fontWeight = FontWeight.Bold),
                            blockStart + r.first,
                            blockStart + r.last + 1
                        )
                    }
                }

                // 4. `^date` sigils (`^dün`, `^12.04`, `^-2g`)
                for (m in DATE_HIGHLIGHT_REGEX.findAll(body)) {
                    if (protectedTagRanges.any { pr -> m.range.first <= pr.last && m.range.last >= pr.first }) continue
                    addStyle(
                        SpanStyle(color = dateColor, fontWeight = FontWeight.Bold),
                        blockStart + m.range.first,
                        blockStart + m.range.last + 1
                    )
                }

                // 5. Flow arrows (`->`, `<-`, `=>`, `<=`), `?` remainder, and nested `>`
                for (m in OPERATOR_HIGHLIGHT_REGEX.findAll(body)) {
                    if (protectedTagRanges.any { pr -> m.range.first <= pr.last && m.range.last >= pr.first }) continue
                    addStyle(
                        SpanStyle(color = operatorColor, fontWeight = FontWeight.ExtraBold),
                        blockStart + m.range.first,
                        blockStart + m.range.last + 1
                    )
                }

                // 6. `/ description` (transaction title — strictly scoped to this block!)
                if (descRel >= 0) {
                    addStyle(
                        SpanStyle(color = descriptionColor, fontWeight = FontWeight.SemiBold),
                        blockStart + descRel,
                        blockStart + descLimitRel
                    )
                }

                // 7. `// memo note` (strictly scoped to this block!)
                if (noteRel >= 0) {
                    addStyle(
                        SpanStyle(color = noteColor, fontStyle = FontStyle.Italic),
                        blockStart + noteRel,
                        blockEnd
                    )
                }
            }
        }

        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    /**
     * Splits [raw] into top-level `(startInclusive, endExclusive, trailingSeparatorIdx)` block ranges
     * on `\n`, `;`, and source-block `:` separators while preserving quotes, times (`14:30`), URLs (`://`),
     * leading budget prefixes (`5000:`), and prose colons inside `// notes`.
     */
    private fun findMajorBlockRanges(raw: String): List<Triple<Int, Int, Int?>> {
        val out = mutableListOf<Triple<Int, Int, Int?>>()
        var inQuotes = false
        var inDoubleSlashNote = false
        var blockStart = 0
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '"') {
                inQuotes = !inQuotes
                i++
                continue
            }
            if (!inQuotes && ch == '/' && i + 1 < raw.length && raw[i + 1] == '/') {
                if (i == 0 || raw[i - 1] != ':') {
                    inDoubleSlashNote = true
                }
                i += 2
                continue
            }
            if (!inQuotes) {
                if (ch == '\n' || ch == ';') {
                    out.add(Triple(blockStart, i, i))
                    blockStart = i + 1
                    inDoubleSlashNote = false
                    i++
                    continue
                } else if (ch == ':') {
                    val prev = raw.getOrNull(i - 1)
                    val next = raw.getOrNull(i + 1)
                    val isTime = prev?.isDigit() == true && next?.isDigit() == true
                    val isUrl = next == '/' && raw.getOrNull(i + 2) == '/'
                    val isLeadingBudget = prev?.isDigit() == true &&
                        raw.substring(blockStart, i).trim().matches(Regex("""^[₺$€£]?\d+(?:[.,]\d+)?$"""))
                    val isExplicitBlockInNote = inDoubleSlashNote && prev?.isWhitespace() == true
                    if (!isTime && !isUrl && !isLeadingBudget && (!inDoubleSlashNote || isExplicitBlockInNote)) {
                        out.add(Triple(blockStart, i, i))
                        blockStart = i + 1
                        inDoubleSlashNote = false
                        i++
                        continue
                    }
                }
            }
            i++
        }
        out.add(Triple(blockStart, raw.length, null))
        return out
    }

    companion object {
        private val AT_HIGHLIGHT_REGEX = Regex("""@(?:"[^"]*"?|[^\s,;+/:]+)""")
        private val HASH_HIGHLIGHT_REGEX = Regex("""#(?:"[^"]*"?|[^\s,;+/:]+)""")
        private val DATE_HIGHLIGHT_REGEX = Regex("""\^[^\s,;+/:]*""")
        private val OPERATOR_HIGHLIGHT_REGEX = Regex("""->|<-|=>|<=|➔|←|(?<=^|\s)\?(?=\s|$)|>""")
        private val COLON_SEPARATOR_REGEX = Regex("""(?<![\d:]):(?![\d/])""")
    }
}

/**
 * Deterministic, quote-safe text transformers backing the Interactive Live Preview controls
 * (1-tap source override, target override, flow swap `⇄`, and date tag toggle).
 */
object SmartSyntaxEditor {

    private val AT_REGEX = Regex("""@(?:"[^"]+"|[^\s,;+/:]+)""")
    private val HASH_REGEX = Regex("""#(?:"[^"]+"|[^\s,;+/:]+)""")
    private val DATE_REGEX = Regex("""\^[^\s,;+/:]*""")
    private val FORWARD_ARROW = Regex("""\s*(?:->|=>|➔)\s*""")
    private val REVERSE_ARROW = Regex("""\s*(?:<-|<=|←)\s*""")

    fun replaceSourceAccount(currentText: String, accountName: String): String {
        val tag = SmartAutocompleteEngine.formatTagInsertion("@", accountName)
        val (body, suffix) = splitNote(currentText)

        // 1. Replace existing `@source` tag
        val atMatch = AT_REGEX.find(body)
        if (atMatch != null) {
            val updated = body.replaceRange(atMatch.range, tag)
            return rejoinNote(updated, suffix)
        }

        // 2. If `A -> B` exists, update LHS while preserving any amount on LHS
        val fwd = FORWARD_ARROW.find(body)
        if (fwd != null) {
            val lhs = body.substring(0, fwd.range.first).trim()
            val rhs = body.substring(fwd.range.last + 1).trim()
            val amountPart = extractLeadingOrTrailingAmount(lhs)
            val newLhs = if (amountPart.isNotBlank()) "$tag $amountPart" else tag
            return rejoinNote("$newLhs -> $rhs", suffix)
        }

        // 3. If `A <- B` exists, update RHS (the source side!)
        val rev = REVERSE_ARROW.find(body)
        if (rev != null) {
            val lhs = body.substring(0, rev.range.first).trim()
            val rhs = body.substring(rev.range.last + 1).trim()
            val amountPart = extractLeadingOrTrailingAmount(rhs)
            val newRhs = if (amountPart.isNotBlank()) "$tag $amountPart" else tag
            return rejoinNote("$lhs <- $newRhs", suffix)
        }

        // 4. Otherwise prepend `@Source ` cleanly
        return rejoinNote("$tag $body".trim(), suffix)
    }

    fun replaceTargetAccount(currentText: String, accountName: String): String {
        val tag = SmartAutocompleteEngine.formatTagInsertion("#", accountName)
        val (body, suffix) = splitNote(currentText)

        // 1. Replace existing `#target` tag
        val hashMatch = HASH_REGEX.find(body)
        if (hashMatch != null) {
            val updated = body.replaceRange(hashMatch.range, tag)
            return rejoinNote(updated, suffix)
        }

        // 2. If single-item `A -> B` exists (no `+` or `,` on RHS), update RHS target preserving amount
        val fwd = FORWARD_ARROW.find(body)
        if (fwd != null) {
            val lhs = body.substring(0, fwd.range.first).trim()
            val rhs = body.substring(fwd.range.last + 1).trim()
            if (!rhs.contains('+') && !rhs.contains(',')) {
                val amountPart = extractLeadingOrTrailingAmount(rhs)
                val newRhs = if (amountPart.isNotBlank()) "$tag $amountPart" else tag
                return rejoinNote("$lhs -> $newRhs", suffix)
            }
        }

        // 3. If single-item `A <- B` exists, update LHS (the target side!)
        val rev = REVERSE_ARROW.find(body)
        if (rev != null) {
            val lhs = body.substring(0, rev.range.first).trim()
            val rhs = body.substring(rev.range.last + 1).trim()
            if (!lhs.contains('+') && !lhs.contains(',')) {
                val amountPart = extractLeadingOrTrailingAmount(lhs)
                val newLhs = if (amountPart.isNotBlank()) "$tag $amountPart" else tag
                return rejoinNote("$newLhs <- $rhs", suffix)
            }
        }

        // 4. Otherwise append ` #Target` cleanly
        return rejoinNote("$body $tag".trim(), suffix)
    }

    fun swapFlowDirection(
        currentText: String,
        currentFromName: String?,
        currentToName: String?
    ): String {
        val (body, suffix) = splitNote(currentText)

        // 1. Flip `->` to `<-`
        val fwd = FORWARD_ARROW.find(body)
        if (fwd != null) {
            val updated = body.replaceRange(fwd.range, " <- ")
            return rejoinNote(updated, suffix)
        }

        // 2. Flip `<-` to `->`
        val rev = REVERSE_ARROW.find(body)
        if (rev != null) {
            val updated = body.replaceRange(rev.range, " -> ")
            return rejoinNote(updated, suffix)
        }

        // 3. Swap `@from` and `#to` if both exist
        val atMatch = AT_REGEX.find(body)
        val hashMatch = HASH_REGEX.find(body)
        if (atMatch != null && hashMatch != null) {
            val atVal = atMatch.value.drop(1)
            val hashVal = hashMatch.value.drop(1)
            val first = if (atMatch.range.first < hashMatch.range.first) atMatch to "#$atVal" else hashMatch to "@$hashVal"
            val second = if (atMatch.range.first < hashMatch.range.first) hashMatch to "@$hashVal" else atMatch to "#$atVal"
            val sb = StringBuilder(body)
            sb.replace(second.first.range.first, second.first.range.last + 1, second.second)
            sb.replace(first.first.range.first, first.first.range.last + 1, first.second)
            return rejoinNote(sb.toString(), suffix)
        }

        // 4. Explicit fallback using resolved preview accounts: `@To -> #From <amount>`
        if (!currentFromName.isNullOrBlank() && !currentToName.isNullOrBlank()) {
            val newFromTag = SmartAutocompleteEngine.formatTagInsertion("@", currentToName)
            val newToTag = SmartAutocompleteEngine.formatTagInsertion("#", currentFromName)
            val amountPart = extractLeadingOrTrailingAmount(body)
            val rebuilt = listOf(newFromTag, "->", newToTag, amountPart).filter { it.isNotBlank() }.joinToString(" ")
            return rejoinNote(rebuilt, suffix)
        }

        return currentText
    }

    fun setDateSigil(currentText: String, dateToken: String?): String {
        val (body, suffix) = splitNote(currentText)
        val existing = DATE_REGEX.find(body)
        val updatedBody = when {
            dateToken.isNullOrBlank() -> {
                if (existing != null) {
                    (body.substring(0, existing.range.first) + " " + body.substring(existing.range.last + 1))
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                } else {
                    body
                }
            }
            existing != null -> body.replaceRange(existing.range, dateToken)
            else -> "$body $dateToken".trim()
        }
        return rejoinNote(updatedBody, suffix)
    }

    private fun splitNote(text: String): Pair<String, String> {
        val idx = SmartLedgerParser.findFirstSuffixIndex(text)
        return if (idx >= 0) text.substring(0, idx).trimEnd() to text.substring(idx) else text.trimEnd() to ""
    }

    private fun rejoinNote(body: String, suffix: String): String =
        if (suffix.isNotEmpty()) "${body.trim()} $suffix".trim() else body.trim()

    private fun extractLeadingOrTrailingAmount(segment: String): String {
        val m = Regex("""(?:₺|\$|€|£)?\s*(?:\d+(?:[.,]\d+)?(?:\s*[+\-−*×xX/÷]\s*\d+(?:[.,]\d+)?%?)*)\s*(?:₺|\$|€|£|tl|try|usd|eur|gbp)?""", RegexOption.IGNORE_CASE)
            .find(segment)
        return m?.value?.trim().orEmpty()
    }
}
