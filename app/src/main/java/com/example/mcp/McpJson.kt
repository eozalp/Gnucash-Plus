package com.example.mcp

/**
 * Pure-Kotlin, zero-dependency RFC-8259 JSON object/array & depth-limited parser for the Embedded MCP Server.
 *
 * Benefits over Android's org.json:
 * - Enforces a strict nesting depth cap (32) against stack-overflow DoS payloads from untrusted network clients.
 * - Handles JSON null cleanly (never coerces null into the literal string "null").
 * - Runs identically on Android devices and pure JVM CI unit tests without Robolectric.
 */
class McpJsonObj(
    private val map: LinkedHashMap<String, Any?> = LinkedHashMap()
) {
    fun put(key: String, value: Any?): McpJsonObj {
        map[key] = value
        return this
    }

    fun has(key: String): Boolean = map.containsKey(key)

    fun isNull(key: String): Boolean = map[key] == null

    fun getRaw(key: String): Any? = map[key]

    fun optString(key: String, fallback: String = ""): String {
        val v = map[key] ?: return fallback
        return when (v) {
            is String -> v
            is Number, is Boolean -> v.toString()
            else -> fallback
        }
    }

    fun getString(key: String): String =
        optString(key, "").takeIf { has(key) && !isNull(key) }
            ?: throw IllegalArgumentException("Missing string field '$key'")

    fun optInt(key: String, fallback: Int = 0): Int {
        val v = map[key] ?: return fallback
        return when (v) {
            is Number -> v.toInt()
            is String -> v.toIntOrNull() ?: fallback
            else -> fallback
        }
    }

    fun getInt(key: String): Int =
        (map[key] as? Number)?.toInt()
            ?: throw IllegalArgumentException("Missing int field '$key'")

    fun optLong(key: String, fallback: Long = 0L): Long {
        val v = map[key] ?: return fallback
        return when (v) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull() ?: fallback
            else -> fallback
        }
    }

    fun getLong(key: String): Long =
        (map[key] as? Number)?.toLong()
            ?: throw IllegalArgumentException("Missing long field '$key'")

    fun optDouble(key: String, fallback: Double = Double.NaN): Double {
        val v = map[key] ?: return fallback
        return when (v) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull() ?: fallback
            else -> fallback
        }
    }

    fun optBoolean(key: String, fallback: Boolean = false): Boolean {
        val v = map[key] ?: return fallback
        return when (v) {
            is Boolean -> v
            is String -> v.equals("true", ignoreCase = true)
            else -> fallback
        }
    }

    fun optObject(key: String): McpJsonObj? = map[key] as? McpJsonObj

    fun getObject(key: String): McpJsonObj =
        optObject(key) ?: throw IllegalArgumentException("Missing object field '$key'")

    fun optArray(key: String): McpJsonArr? = map[key] as? McpJsonArr

    fun getArray(key: String): McpJsonArr =
        optArray(key) ?: throw IllegalArgumentException("Missing array field '$key'")

    fun entries(): Set<Map.Entry<String, Any?>> = map.entries

    fun toJsonString(indent: Int = 0): String {
        val sb = StringBuilder()
        McpJsonCodec.writeValue(this, sb, indent, 0)
        return sb.toString()
    }

    override fun toString(): String = toJsonString(0)

    companion object {
        fun parse(raw: String): McpJsonObj {
            val value = McpJsonCodec.parse(raw)
            return value as? McpJsonObj
                ?: throw IllegalArgumentException("Expected JSON object")
        }
    }
}

class McpJsonArr(
    private val list: ArrayList<Any?> = ArrayList()
) {
    val size: Int get() = list.size

    fun add(value: Any?): McpJsonArr {
        list.add(value)
        return this
    }

    fun optObject(index: Int): McpJsonObj? = list.getOrNull(index) as? McpJsonObj

    fun getObject(index: Int): McpJsonObj =
        optObject(index) ?: throw IllegalArgumentException("Expected object at index $index")

    fun optString(index: Int, fallback: String = ""): String {
        val v = list.getOrNull(index) ?: return fallback
        return when (v) {
            is String -> v
            is Number, is Boolean -> v.toString()
            else -> fallback
        }
    }

    fun items(): List<Any?> = list

    fun toJsonString(indent: Int = 0): String {
        val sb = StringBuilder()
        McpJsonCodec.writeValue(this, sb, indent, 0)
        return sb.toString()
    }

    override fun toString(): String = toJsonString(0)

    companion object {
        fun parse(raw: String): McpJsonArr {
            val value = McpJsonCodec.parse(raw)
            return value as? McpJsonArr
                ?: throw IllegalArgumentException("Expected JSON array")
        }
    }
}

internal object McpJsonCodec {
    private const val MAX_DEPTH = 32

    fun parse(raw: String): Any? {
        val parser = Parser(raw)
        val value = parser.parseValue(0)
        parser.skipWhitespace()
        if (!parser.isEnd()) {
            throw IllegalArgumentException("Trailing characters after JSON value")
        }
        return value
    }

    fun writeValue(value: Any?, sb: StringBuilder, indent: Int, level: Int) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Int, is Long, is Short, is Byte -> sb.append(value.toString())
            is Double -> {
                if (value.isFinite()) sb.append(value.toString()) else sb.append("null")
            }
            is Float -> {
                if (value.isFinite()) sb.append(value.toString()) else sb.append("null")
            }
            is String -> writeEscapedString(value, sb)
            is McpJsonObj -> {
                val entries = value.entries()
                if (entries.isEmpty()) {
                    sb.append("{}")
                    return
                }
                sb.append('{')
                var first = true
                for ((k, v) in entries) {
                    if (!first) sb.append(',')
                    first = false
                    if (indent > 0) {
                        sb.append('\n')
                        repeat((level + 1) * indent) { sb.append(' ') }
                    }
                    writeEscapedString(k, sb)
                    sb.append(if (indent > 0) ": " else ":")
                    writeValue(v, sb, indent, level + 1)
                }
                if (indent > 0) {
                    sb.append('\n')
                    repeat(level * indent) { sb.append(' ') }
                }
                sb.append('}')
            }
            is McpJsonArr -> {
                val items = value.items()
                if (items.isEmpty()) {
                    sb.append("[]")
                    return
                }
                sb.append('[')
                for (i in items.indices) {
                    if (i > 0) sb.append(',')
                    if (indent > 0) {
                        sb.append('\n')
                        repeat((level + 1) * indent) { sb.append(' ') }
                    }
                    writeValue(items[i], sb, indent, level + 1)
                }
                if (indent > 0) {
                    sb.append('\n')
                    repeat(level * indent) { sb.append(' ') }
                }
                sb.append(']')
            }
            else -> writeEscapedString(value.toString(), sb)
        }
    }

    private fun writeEscapedString(str: String, sb: StringBuilder) {
        sb.append('"')
        for (i in str.indices) {
            when (val ch = str[i]) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun isEnd(): Boolean = pos >= s.length

        fun skipWhitespace() {
            while (pos < s.length) {
                when (s[pos]) {
                    ' ', '\t', '\r', '\n' -> pos++
                    else -> return
                }
            }
        }

        fun parseValue(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw IllegalArgumentException("JSON nesting exceeds max depth ($MAX_DEPTH)")
            skipWhitespace()
            if (isEnd()) throw IllegalArgumentException("Unexpected end of JSON")
            return when (s[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '${s[pos]}' at index $pos")
            }
        }

        private fun parseObject(depth: Int): McpJsonObj {
            pos++ // '{'
            val obj = McpJsonObj()
            skipWhitespace()
            if (!isEnd() && s[pos] == '}') {
                pos++
                return obj
            }
            while (true) {
                skipWhitespace()
                if (isEnd() || s[pos] != '"') throw IllegalArgumentException("Expected string key at index $pos")
                val key = parseString()
                skipWhitespace()
                if (isEnd() || s[pos] != ':') throw IllegalArgumentException("Expected ':' at index $pos")
                pos++
                val value = parseValue(depth)
                obj.put(key, value)
                skipWhitespace()
                if (isEnd()) throw IllegalArgumentException("Unterminated JSON object")
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return obj
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at index $pos")
                }
            }
        }

        private fun parseArray(depth: Int): McpJsonArr {
            pos++ // '['
            val arr = McpJsonArr()
            skipWhitespace()
            if (!isEnd() && s[pos] == ']') {
                pos++
                return arr
            }
            while (true) {
                arr.add(parseValue(depth))
                skipWhitespace()
                if (isEnd()) throw IllegalArgumentException("Unterminated JSON array")
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return arr
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at index $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < s.length) {
                val ch = s[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= s.length) throw IllegalArgumentException("Unterminated escape sequence")
                        when (val esc = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = s.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Invalid hex escape '\\u$hex'")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string literal")
        }

        private fun parseLiteral(literal: String, result: Any?): Any? {
            if (!s.startsWith(literal, pos)) {
                throw IllegalArgumentException("Expected '$literal' at index $pos")
            }
            pos += literal.length
            return result
        }

        private fun parseNumber(): Number {
            val start = pos
            if (s[pos] == '-') pos++
            if (pos >= s.length || s[pos] !in '0'..'9') {
                throw IllegalArgumentException("Invalid number at index $start")
            }
            while (pos < s.length && s[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < s.length && s[pos] == '.') {
                isFloat = true
                pos++
                if (pos >= s.length || s[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid fraction at index $pos")
                }
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                if (pos >= s.length || s[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid exponent at index $pos")
                }
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            val token = s.substring(start, pos)
            return if (isFloat) {
                token.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid float '$token'")
            } else {
                token.toLongOrNull() ?: token.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid integer '$token'")
            }
        }
    }
}
