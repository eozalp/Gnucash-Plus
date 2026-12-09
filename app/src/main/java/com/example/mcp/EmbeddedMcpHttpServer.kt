package com.example.mcp

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight, zero-dependency embedded Streamable HTTP MCP server.
 *
 * Security protections built in:
 * 1. Binds to 127.0.0.1 (loopback) by default; LAN exposure requires explicit user opt-in.
 * 2. Mandatory `Authorization: Bearer <token>` on `/mcp` using constant-time comparison.
 * 3. DNS-rebinding & cross-origin browser request blocking (`Host` and `Origin` validation; no wildcard CORS).
 * 4. Strict 256 KB body limit, 16 KB header limit, 10 s socket read timeout, 16-connection cap, and 60 req/min rate limit.
 */
class EmbeddedMcpHttpServer(
    private val store: McpStore,
    private val engine: McpToolEngine
) {
    private val lifecycleLock = Any()
    private var serverScope: CoroutineScope? = null
    private var acceptJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private val connectionSemaphore = Semaphore(MAX_CONCURRENT_CONNECTIONS)
    private val activeSessions = ConcurrentHashMap<String, Long>()
    private val rateWindows = ConcurrentHashMap<String, ArrayDeque<Long>>()
    private val totalRequests = AtomicLong(0L)

    private val _runtimeState = MutableStateFlow(
        McpServerRuntimeState(
            isRunning = false,
            boundPort = store.config.value.port,
            lanIpAddress = discoverLanIpv4()
        )
    )
    val runtimeState: StateFlow<McpServerRuntimeState> = _runtimeState.asStateFlow()

    fun start(config: McpServerConfig = store.config.value): Result<McpServerRuntimeState> {
        synchronized(lifecycleLock) {
            stopInternal()
            val bindHost = config.bindMode.bindHost
            val port = config.port.coerceIn(McpServerConfig.MIN_PORT, McpServerConfig.MAX_PORT)
            return runCatching {
                val addr = InetAddress.getByName(bindHost)
                val sock = ServerSocket(port, 32, addr).apply {
                    reuseAddress = true
                }
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                serverSocket = sock
                serverScope = scope
                val lanIp = discoverLanIpv4()
                val actualPort = sock.localPort
                val prev = _runtimeState.value
                val state = McpServerRuntimeState(
                    isRunning = true,
                    boundAddress = bindHost,
                    boundPort = actualPort,
                    lanIpAddress = lanIp,
                    activeSessionsCount = activeSessions.size,
                    totalRequestsHandled = totalRequests.get(),
                    lastError = null,
                    startedAtMs = System.currentTimeMillis(),
                    foregroundServiceActive = prev.foregroundServiceActive,
                    wakeLockHeld = prev.wakeLockHeld
                )
                _runtimeState.value = state
                acceptJob = scope.launch {
                    acceptLoop(sock)
                }
                state
            }.onFailure { err ->
                _runtimeState.value = _runtimeState.value.copy(
                    isRunning = false,
                    lastError = err.message ?: "Failed to bind port $port"
                )
            }
        }
    }

    fun stop() {
        synchronized(lifecycleLock) {
            stopInternal()
        }
    }

    fun invalidateAllSessions() {
        activeSessions.clear()
        _runtimeState.value = _runtimeState.value.copy(activeSessionsCount = 0)
    }

    fun refreshLanIp() {
        _runtimeState.value = _runtimeState.value.copy(lanIpAddress = discoverLanIpv4())
    }

    fun updateBackgroundStatus(foregroundServiceActive: Boolean, wakeLockHeld: Boolean) {
        _runtimeState.value = _runtimeState.value.copy(
            foregroundServiceActive = foregroundServiceActive,
            wakeLockHeld = wakeLockHeld
        )
    }

    private fun stopInternal() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
        serverScope?.cancel()
        serverScope = null
        activeSessions.clear()
        _runtimeState.value = _runtimeState.value.copy(
            isRunning = false,
            activeSessionsCount = 0,
            startedAtMs = null
        )
    }

    private suspend fun acceptLoop(sock: ServerSocket) {
        while (serverScope?.isActive == true && !sock.isClosed) {
            val client = try {
                sock.accept()
            } catch (_: SocketException) {
                break
            } catch (_: Exception) {
                if (sock.isClosed) break
                continue
            }
            serverScope?.launch {
                connectionSemaphore.withPermit {
                    handleConnection(client)
                }
            }
        }
    }

    private suspend fun handleConnection(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = SOCKET_TIMEOUT_MS
            val remoteIp = sock.inetAddress?.hostAddress ?: "unknown"
            val input = BufferedInputStream(sock.getInputStream())
            val output = BufferedOutputStream(sock.getOutputStream())

            val parsed = try {
                readHttpRequest(input)
            } catch (e: HttpProtocolException) {
                writeHttpResponse(
                    output = output,
                    statusCode = e.statusCode,
                    statusText = e.statusText,
                    body = McpJsonObj().put("error", e.message).toString()
                )
                return
            } catch (_: Exception) {
                return
            } ?: return

            val config = store.config.value

            // 1. Validate Host header (blocks DNS rebinding attacks)
            val hostHeader = parsed.headers["host"].orEmpty()
            if (hostHeader.isNotBlank() && !isAllowedHostHeader(hostHeader, config.bindMode)) {
                writeHttpResponse(
                    output,
                    403,
                    "Forbidden",
                    McpJsonObj().put("error", "Rejected untrusted Host header").toString()
                )
                return
            }

            // 2. Reject cross-origin browser requests (no wildcard CORS on authenticated MCP endpoints)
            val originHeader = parsed.headers["origin"].orEmpty()
            if (originHeader.isNotBlank() && !isLocalOrigin(originHeader)) {
                writeHttpResponse(
                    output,
                    403,
                    "Forbidden",
                    McpJsonObj().put("error", "Cross-origin browser requests are blocked").toString()
                )
                return
            }

            // 3. Per-client sliding-window rate limit
            if (!checkRateLimit(remoteIp)) {
                store.recordAudit(
                    method = "${parsed.method} ${parsed.path}",
                    clientLabel = remoteIp,
                    outcome = McpAuditOutcome.RATE_LIMITED,
                    summary = "Rate limit exceeded ($MAX_REQUESTS_PER_MINUTE req/min)"
                )
                writeHttpResponse(
                    output,
                    429,
                    "Too Many Requests",
                    McpJsonObj().put("error", "Rate limit exceeded").toString()
                )
                return
            }

            val path = parsed.path.substringBefore('?')

            // Minimal non-sensitive liveness probe
            if (parsed.method == "GET" && path == "/health") {
                val body = McpJsonObj().apply {
                    put("status", "ok")
                    put("protocol", "mcp")
                    put("protocolVersion", McpToolEngine.PROTOCOL_VERSION)
                }.toString()
                writeHttpResponse(output, 200, "OK", body)
                return
            }

            if (path != "/mcp") {
                writeHttpResponse(
                    output,
                    404,
                    "Not Found",
                    McpJsonObj().put("error", "Use POST /mcp for MCP JSON-RPC 2.0 requests").toString()
                )
                return
            }

            // 4. Mandatory Bearer token authentication (constant-time comparison)
            val authHeader = parsed.headers["authorization"].orEmpty().trim()
            if (!verifyBearerToken(authHeader, config.bearerToken)) {
                store.recordAudit(
                    method = "${parsed.method} /mcp",
                    clientLabel = remoteIp,
                    outcome = McpAuditOutcome.DENIED_AUTH,
                    summary = "Rejected missing or invalid Bearer token"
                )
                writeHttpResponse(
                    output = output,
                    statusCode = 401,
                    statusText = "Unauthorized",
                    body = McpJsonObj().put("error", "Unauthorized: valid Authorization: Bearer token required").toString(),
                    extraHeaders = mapOf("WWW-Authenticate" to "Bearer realm=\"GnuCashPocketPlusMCP\"")
                )
                return
            }

            when (parsed.method) {
                "DELETE" -> {
                    val sessionId = parsed.headers["mcp-session-id"].orEmpty()
                    if (sessionId.isNotBlank()) {
                        activeSessions.remove(sessionId)
                        _runtimeState.value = _runtimeState.value.copy(activeSessionsCount = activeSessions.size)
                    }
                    writeHttpResponse(output, 204, "No Content", "")
                }

                "POST" -> {
                    val clientHeader = parsed.headers["x-mcp-client"]
                        ?.takeIf { it.isNotBlank() }
                        ?: parsed.headers["user-agent"]?.take(48)
                        ?: remoteIp
                    val incomingSession = parsed.headers["mcp-session-id"].orEmpty()
                    val sessionId = if (incomingSession.isNotBlank()) {
                        incomingSession.take(80)
                    } else {
                        UUID.randomUUID().toString()
                    }
                    activeSessions[sessionId] = System.currentTimeMillis()
                    pruneStaleSessions()

                    val count = totalRequests.incrementAndGet()
                    _runtimeState.value = _runtimeState.value.copy(
                        activeSessionsCount = activeSessions.size,
                        totalRequestsHandled = count
                    )

                    val dispatch = engine.handleJsonRpc(
                        rawBody = parsed.body,
                        clientLabel = "$clientHeader ($remoteIp)"
                    )
                    val headers = mapOf("Mcp-Session-Id" to sessionId)
                    if (dispatch.isNotification || dispatch.responseJson == null) {
                        writeHttpResponse(output, 202, "Accepted", "", headers)
                    } else {
                        writeHttpResponse(output, 200, "OK", dispatch.responseJson, headers)
                    }
                }

                else -> {
                    writeHttpResponse(
                        output = output,
                        statusCode = 405,
                        statusText = "Method Not Allowed",
                        body = McpJsonObj().put("error", "Method not allowed. Use POST /mcp.").toString(),
                        extraHeaders = mapOf("Allow" to "POST, DELETE")
                    )
                }
            }
        }
    }

    private fun verifyBearerToken(authHeader: String, expectedToken: String): Boolean {
        if (expectedToken.isBlank()) return false
        if (!authHeader.startsWith("Bearer ", ignoreCase = true)) return false
        val provided = authHeader.substring(7).trim()
        if (provided.isEmpty()) return false
        val expectedBytes = expectedToken.toByteArray(StandardCharsets.UTF_8)
        val providedBytes = provided.toByteArray(StandardCharsets.UTF_8)
        return MessageDigest.isEqual(expectedBytes, providedBytes)
    }

    private fun isAllowedHostHeader(hostHeader: String, bindMode: McpBindMode): Boolean {
        val hostOnly = hostHeader.trim().lowercase(Locale.US).let { h ->
            if (h.startsWith("[")) h.substringBefore("]") + "]" else h.substringBefore(":")
        }
        if (hostOnly == "127.0.0.1" || hostOnly == "localhost" || hostOnly == "[::1]") return true
        if (bindMode == McpBindMode.LAN_WIFI) {
            val lan = _runtimeState.value.lanIpAddress?.lowercase(Locale.US)
            if (lan != null && hostOnly == lan) return true
            // Also allow valid RFC1918 private IPv4 literals when LAN mode is explicitly enabled
            if (isPrivateIpv4Literal(hostOnly)) return true
        }
        return false
    }

    private fun isLocalOrigin(origin: String): Boolean {
        val lower = origin.trim().lowercase(Locale.US)
        return lower.startsWith("http://127.0.0.1") ||
            lower.startsWith("http://localhost") ||
            lower.startsWith("https://127.0.0.1") ||
            lower.startsWith("https://localhost")
    }

    private fun isPrivateIpv4Literal(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val a = octets[0]
        val b = octets[1]
        return a == 10 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
    }

    private fun checkRateLimit(clientKey: String): Boolean {
        val now = System.currentTimeMillis()
        val window = rateWindows.computeIfAbsent(clientKey) { ArrayDeque() }
        synchronized(window) {
            val cutoff = now - 60_000L
            while (window.isNotEmpty() && window.first() < cutoff) {
                window.removeFirst()
            }
            if (window.size >= MAX_REQUESTS_PER_MINUTE) {
                return false
            }
            window.addLast(now)
            return true
        }
    }

    private fun pruneStaleSessions() {
        val cutoff = System.currentTimeMillis() - SESSION_TTL_MS
        activeSessions.entries.removeIf { it.value < cutoff }
    }

    private class HttpProtocolException(
        val statusCode: Int,
        val statusText: String,
        message: String
    ) : Exception(message)

    private data class ParsedHttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String
    )

    private fun readHttpRequest(input: BufferedInputStream): ParsedHttpRequest? {
        val headerBuf = ByteArrayOutputStream()
        var matched = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBuf.write(b)
            if (headerBuf.size() > MAX_HEADER_BYTES) {
                throw HttpProtocolException(431, "Request Header Fields Too Large", "Headers exceed 16 KB limit")
            }
            matched = when {
                (matched == 0 || matched == 2) && b == '\r'.code -> matched + 1
                (matched == 1 || matched == 3) && b == '\n'.code -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }

        val headerText = headerBuf.toString(StandardCharsets.ISO_8859_1.name())
        val lines = headerText.split("\r\n")
        val requestLine = lines.firstOrNull()?.trim().orEmpty()
        val reqParts = requestLine.split(' ')
        if (reqParts.size < 2) {
            throw HttpProtocolException(400, "Bad Request", "Malformed HTTP request line")
        }
        val method = reqParts[0].uppercase(Locale.US)
        val path = reqParts[1]

        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            if (line.isBlank()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.US)
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
        }

        val isChunked = headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true
        val bodyString = if (isChunked) {
            readChunkedBody(input)
        } else {
            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
                throw HttpProtocolException(413, "Payload Too Large", "Request body exceeds 256 KB limit")
            }
            val bodyBytes = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(bodyBytes, offset, contentLength - offset)
                if (read == -1) break
                offset += read
            }
            String(bodyBytes, 0, offset, StandardCharsets.UTF_8)
        }

        return ParsedHttpRequest(
            method = method,
            path = path,
            headers = headers,
            body = bodyString
        )
    }

    private fun readChunkedBody(input: BufferedInputStream): String {
        val out = ByteArrayOutputStream()
        while (true) {
            val sizeLine = readLineCrLf(input)?.substringBefore(';')?.trim()
                ?: throw HttpProtocolException(400, "Bad Request", "Truncated chunked body")
            val chunkSize = sizeLine.toIntOrNull(16)
                ?: throw HttpProtocolException(400, "Bad Request", "Invalid chunk size")
            if (chunkSize < 0 || out.size() + chunkSize > MAX_BODY_BYTES) {
                throw HttpProtocolException(413, "Payload Too Large", "Chunked request body exceeds 256 KB limit")
            }
            if (chunkSize == 0) {
                // Consume optional trailing headers until empty CRLF line
                while (true) {
                    val trailer = readLineCrLf(input) ?: break
                    if (trailer.isEmpty()) break
                }
                break
            }
            val buf = ByteArray(chunkSize)
            var offset = 0
            while (offset < chunkSize) {
                val read = input.read(buf, offset, chunkSize - offset)
                if (read == -1) throw HttpProtocolException(400, "Bad Request", "Unexpected EOF in chunk")
                offset += read
            }
            out.write(buf)
            readLineCrLf(input) // trailing CRLF after chunk payload
        }
        return out.toString(StandardCharsets.UTF_8.name())
    }

    private fun readLineCrLf(input: BufferedInputStream): String? {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (buf.size() == 0) null else buf.toString(StandardCharsets.ISO_8859_1.name())
            if (b == '\n'.code) {
                val bytes = buf.toByteArray()
                val len = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, StandardCharsets.ISO_8859_1)
            }
            if (buf.size() > 4096) throw HttpProtocolException(400, "Bad Request", "Chunk header line too long")
            buf.write(b)
        }
    }

    private fun writeHttpResponse(
        output: BufferedOutputStream,
        statusCode: Int,
        statusText: String,
        body: String,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n")
        if (bodyBytes.isNotEmpty()) {
            sb.append("Content-Type: application/json; charset=utf-8\r\n")
        }
        sb.append("Content-Length: ").append(bodyBytes.size).append("\r\n")
        sb.append("Cache-Control: no-store\r\n")
        sb.append("X-Content-Type-Options: nosniff\r\n")
        sb.append("Connection: close\r\n")
        extraHeaders.forEach { (k, v) ->
            sb.append(k).append(": ").append(v).append("\r\n")
        }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.ISO_8859_1))
        if (bodyBytes.isNotEmpty()) {
            output.write(bodyBytes)
        }
        output.flush()
    }

    companion object {
        private const val SOCKET_TIMEOUT_MS = 10_000
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_BODY_BYTES = 256 * 1024
        private const val MAX_CONCURRENT_CONNECTIONS = 16
        private const val MAX_REQUESTS_PER_MINUTE = 60
        private const val SESSION_TTL_MS = 30 * 60 * 1000L

        fun discoverLanIpv4(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                var fallback: String? = null
                while (interfaces.hasMoreElements()) {
                    val ni = interfaces.nextElement()
                    if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
                    val addrs = ni.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            val host = addr.hostAddress ?: continue
                            if (ni.name.startsWith("wlan") || ni.name.startsWith("eth")) {
                                return host
                            }
                            if (fallback == null) fallback = host
                        }
                    }
                }
                fallback
            }.getOrNull()
        }
    }
}
