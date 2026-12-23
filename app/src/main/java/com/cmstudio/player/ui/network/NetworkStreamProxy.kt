package com.cmstudio.player.ui.network

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import fi.iki.elonen.NanoHTTPD
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import java.io.EOFException
import java.io.FilterInputStream
import java.io.InputStream
import java.net.URLEncoder
import java.util.EnumSet
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class RemoteStreamTarget(
    val protocol: String, // SMB, FTP, SFTP
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val shareName: String = "",
    val remotePath: String,
    val mimeType: String = "video/mp4"
)

/**
 * Loopback-only (`127.0.0.1`) HTTP/1.1 range-supporting streaming proxy allowing both
 * `ExoPlayer` and `libmpv` to play & seek `SMB`, `FTP`, and `SFTP` files cleanly without
 * exposing any open network socket externally.
 */
object NetworkStreamProxy {

    internal const val MAX_TARGETS = 64
    internal const val MAX_SMB_POOL = 8
    internal const val MAX_SFTP_POOL = 8
    internal const val TARGET_IDLE_TTL_MS = 6L * 3600_000L
    internal const val POOL_IDLE_TTL_MS = 3L * 60_000L

    internal data class ByteRange(val start: Long, val end: Long, val isPartial: Boolean)

    private data class TargetEntry(
        val target: RemoteStreamTarget,
        val token: String,
        @Volatile var lastAccessMs: Long
    )

    private class PooledSmbShare(
        val conn: com.hierynomus.smbj.connection.Connection,
        val session: com.hierynomus.smbj.session.Session,
        val share: DiskShare
    ) {
        val lastUsedMs = AtomicLong(System.currentTimeMillis())
        val activeStreams = AtomicInteger(0)
        val retired = AtomicBoolean(false)

        fun isAlive(): Boolean = !retired.get() && conn.isConnected && share.isConnected

        fun closeQuietly() {
            retired.set(true)
            runCatching { share.close() }
            runCatching { session.close() }
            runCatching { conn.close() }
        }
    }

    private class PooledSftpSession(
        val session: com.jcraft.jsch.Session
    ) {
        val lastUsedMs = AtomicLong(System.currentTimeMillis())
        val activeStreams = AtomicInteger(0)
        val retired = AtomicBoolean(false)

        fun isAlive(): Boolean = !retired.get() && session.isConnected

        fun closeQuietly() {
            retired.set(true)
            runCatching { session.disconnect() }
        }
    }

    private val targets = ConcurrentHashMap<String, TargetEntry>()
    private val keyLocks = ConcurrentHashMap<String, Any>()
    private val lock = Any()
    private var server: LocalBridgeServer? = null
    private var boundPort: Int = 0

    private val smbClient = SMBClient()
    private val smbSharePool = ConcurrentHashMap<String, PooledSmbShare>()
    private val sftpSessionPool = ConcurrentHashMap<String, PooledSftpSession>()

    @androidx.annotation.VisibleForTesting
    internal fun targetCount(): Int = targets.size

    fun registerTarget(target: RemoteStreamTarget): String {
        val now = System.currentTimeMillis()
        // Prune idle targets and cap size to prevent unbounded memory growth
        targets.entries.removeIf { (_, entry) -> now - entry.lastAccessMs > TARGET_IDLE_TTL_MS }
        while (targets.size >= MAX_TARGETS) {
            val eldestKey = targets.entries.minByOrNull { it.value.lastAccessMs }?.key ?: break
            targets.remove(eldestKey)
        }
        val id = UUID.randomUUID().toString().replace("-", "")
        val targetToken = UUID.randomUUID().toString().replace("-", "")
        targets[id] = TargetEntry(target, targetToken, now)
        val safeRaw = target.remotePath.substringAfterLast('/').ifBlank { "stream.mp4" }
        val safeName = URLEncoder.encode(safeRaw, "UTF-8").replace("+", "%20")
        val port = runCatching {
            ensureStarted()
            boundPort
        }.getOrDefault(0)
        return "http://127.0.0.1:$port/stream/$id/$safeName?tok=$targetToken"
    }

    fun clearTargets() {
        targets.clear()
        smbSharePool.values.forEach { entry ->
            entry.retired.set(true)
            if (entry.activeStreams.get() <= 0) {
                entry.closeQuietly()
            }
        }
        smbSharePool.clear()
        sftpSessionPool.values.forEach { entry ->
            entry.retired.set(true)
            if (entry.activeStreams.get() <= 0) {
                entry.closeQuietly()
            }
        }
        sftpSessionPool.clear()
        keyLocks.clear()
    }

    fun stop() {
        synchronized(lock) {
            runCatching { server?.stop() }
            server = null
            boundPort = 0
        }
        clearTargets()
    }

    private fun ensureStarted() {
        synchronized(lock) {
            if (server?.isAlive == true && boundPort > 0) return
            val s = LocalBridgeServer()
            s.start(30_000, true)
            boundPort = s.listeningPort
            server = s
        }
    }

    internal fun skipFully(stream: InputStream, bytesToSkip: Long) {
        if (bytesToSkip <= 0L) return
        var remaining = bytesToSkip
        val scratch = ByteArray(8192)
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val toRead = minOf(remaining, scratch.size.toLong()).toInt()
                val got = stream.read(scratch, 0, toRead)
                if (got < 0) {
                    throw EOFException("Unexpected EOF skipping $bytesToSkip bytes ($remaining remaining)")
                }
                remaining -= got
            }
        }
    }

    internal fun parseRange(rangeHeader: String?, totalLength: Long): ByteRange {
        if (totalLength <= 0L) {
            return ByteRange(0L, 0L, isPartial = false)
        }
        val lastByte = totalLength - 1L
        if (rangeHeader.isNullOrBlank()) {
            return ByteRange(0L, lastByte, isPartial = false)
        }
        val trimmed = rangeHeader.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) {
            return ByteRange(0L, lastByte, isPartial = false)
        }
        val spec = trimmed.substringAfter('=').substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return ByteRange(0L, lastByte, isPartial = false)

        val startStr = spec.substring(0, dash).trim()
        val endStr = spec.substring(dash + 1).trim()
        if (startStr.isEmpty() && endStr.isEmpty()) {
            return ByteRange(0L, lastByte, isPartial = false)
        }
        if (startStr.isEmpty()) {
            val suffix = endStr.toLongOrNull() ?: return ByteRange(0L, lastByte, isPartial = false)
            if (suffix <= 0L) return ByteRange(0L, lastByte, isPartial = false)
            val safeStart = (totalLength - suffix).coerceAtLeast(0L)
            return ByteRange(safeStart, lastByte, isPartial = true)
        }
        val rawStart = startStr.toLongOrNull() ?: return ByteRange(0L, lastByte, isPartial = false)
        if (rawStart < 0L || rawStart > lastByte) {
            return ByteRange(0L, lastByte, isPartial = false)
        }
        val rawEnd = if (endStr.isEmpty()) lastByte else (endStr.toLongOrNull() ?: return ByteRange(0L, lastByte, isPartial = false))
        if (rawEnd < rawStart) {
            return ByteRange(0L, lastByte, isPartial = false)
        }
        return ByteRange(rawStart, rawEnd.coerceAtMost(lastByte), isPartial = true)
    }

    private fun acquireSmbShare(poolKey: String, target: RemoteStreamTarget): PooledSmbShare {
        val now = System.currentTimeMillis()
        // Sweep idle/dead pooled shares without holding per-key connect lock
        smbSharePool.entries.removeIf { (_, entry) ->
            val expired = !entry.isAlive() || (now - entry.lastUsedMs.get() > POOL_IDLE_TTL_MS && entry.activeStreams.get() <= 0)
            if (expired) {
                entry.retired.set(true)
                if (entry.activeStreams.get() <= 0) entry.closeQuietly()
            }
            expired
        }
        smbSharePool[poolKey]?.let { existing ->
            if (!existing.retired.get() && existing.isAlive()) {
                existing.activeStreams.incrementAndGet()
                if (!existing.retired.get()) {
                    existing.lastUsedMs.set(now)
                    return existing
                }
                existing.activeStreams.decrementAndGet()
            }
        }
        val kLock = keyLocks.computeIfAbsent("smb:$poolKey") { Any() }
        return synchronized(kLock) {
            smbSharePool[poolKey]?.let { existing ->
                if (!existing.retired.get() && existing.isAlive()) {
                    existing.activeStreams.incrementAndGet()
                    existing.lastUsedMs.set(System.currentTimeMillis())
                    return@synchronized existing
                } else {
                    smbSharePool.remove(poolKey)
                    existing.retired.set(true)
                    if (existing.activeStreams.get() <= 0) existing.closeQuietly()
                }
            }
            while (smbSharePool.size >= MAX_SMB_POOL) {
                val eldestKey = smbSharePool.entries.minByOrNull { it.value.lastUsedMs.get() }?.key ?: break
                smbSharePool.remove(eldestKey)?.let { ev ->
                    ev.retired.set(true)
                    if (ev.activeStreams.get() <= 0) ev.closeQuietly()
                }
            }
            var conn: com.hierynomus.smbj.connection.Connection? = null
            var smbSession: com.hierynomus.smbj.session.Session? = null
            var newShare: DiskShare? = null
            try {
                conn = smbClient.connect(target.host, target.port)
                val auth = if (target.username.isBlank()) AuthenticationContext.guest()
                else AuthenticationContext(target.username, target.password.toCharArray(), "")
                smbSession = conn.authenticate(auth)
                val opened = smbSession.connectShare(target.shareName)
                newShare = opened as? DiskShare
                    ?: run {
                        runCatching { opened.close() }
                        throw IllegalStateException("SMB share is not a disk share")
                    }
                PooledSmbShare(conn, smbSession, newShare).also {
                    it.activeStreams.incrementAndGet()
                    smbSharePool[poolKey] = it
                }
            } catch (t: Throwable) {
                runCatching { newShare?.close() }
                runCatching { smbSession?.close() }
                runCatching { conn?.close() }
                throw t
            }
        }
    }

    private fun acquireSftpSession(sftpKey: String, target: RemoteStreamTarget): PooledSftpSession {
        val now = System.currentTimeMillis()
        sftpSessionPool.entries.removeIf { (_, entry) ->
            val expired = !entry.isAlive() || (now - entry.lastUsedMs.get() > POOL_IDLE_TTL_MS && entry.activeStreams.get() <= 0)
            if (expired) {
                entry.retired.set(true)
                if (entry.activeStreams.get() <= 0) entry.closeQuietly()
            }
            expired
        }
        sftpSessionPool[sftpKey]?.let { existing ->
            if (!existing.retired.get() && existing.isAlive()) {
                existing.activeStreams.incrementAndGet()
                if (!existing.retired.get()) {
                    existing.lastUsedMs.set(now)
                    return existing
                }
                existing.activeStreams.decrementAndGet()
            }
        }
        val kLock = keyLocks.computeIfAbsent("sftp:$sftpKey") { Any() }
        return synchronized(kLock) {
            sftpSessionPool[sftpKey]?.let { existing ->
                if (!existing.retired.get() && existing.isAlive()) {
                    existing.activeStreams.incrementAndGet()
                    existing.lastUsedMs.set(System.currentTimeMillis())
                    return@synchronized existing
                } else {
                    sftpSessionPool.remove(sftpKey)
                    existing.retired.set(true)
                    if (existing.activeStreams.get() <= 0) existing.closeQuietly()
                }
            }
            while (sftpSessionPool.size >= MAX_SFTP_POOL) {
                val eldestKey = sftpSessionPool.entries.minByOrNull { it.value.lastUsedMs.get() }?.key ?: break
                sftpSessionPool.remove(eldestKey)?.let { ev ->
                    ev.retired.set(true)
                    if (ev.activeStreams.get() <= 0) ev.closeQuietly()
                }
            }
            val jsch = JSch()
            val s = jsch.getSession(target.username.ifBlank { "root" }, target.host, target.port)
            try {
                s.setPassword(target.password)
                s.setConfig("StrictHostKeyChecking", "no")
                s.timeout = 12_000
                s.connect()
                PooledSftpSession(s).also {
                    it.activeStreams.incrementAndGet()
                    sftpSessionPool[sftpKey] = it
                }
            } catch (t: Throwable) {
                runCatching { s.disconnect() }
                throw t
            }
        }
    }

    private class LocalBridgeServer : NanoHTTPD("127.0.0.1", 0) {
        override fun serve(session: IHTTPSession): Response {
            if (session.method != Method.GET && session.method != Method.HEAD) {
                return newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, MIME_PLAINTEXT, "Method not allowed").apply {
                    addHeader("Allow", "GET, HEAD")
                }
            }
            val segments = session.uri.trimStart('/').split('/')
            if (segments.size < 2 || segments[0] != "stream") {
                return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
            }
            val entry = targets[segments[1]]
                ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Stream expired")
            if (session.parms["tok"] != entry.token) {
                return newFixedLengthResponse(Response.Status.FORBIDDEN, MIME_PLAINTEXT, "Forbidden")
            }
            entry.lastAccessMs = System.currentTimeMillis()
            val target = entry.target

            return try {
                serveTarget(session, target)
            } catch (_: Exception) {
                newFixedLengthResponse(
                    Response.Status.INTERNAL_ERROR,
                    MIME_PLAINTEXT,
                    "Stream bridge error"
                )
            }
        }

        private fun serveTarget(session: IHTTPSession, target: RemoteStreamTarget): Response {
            val rangeHeader = session.headers["range"]
            val isHead = session.method == Method.HEAD
            return when (target.protocol.uppercase(Locale.ROOT)) {
                "SMB" -> serveSmb(target, rangeHeader, isHead)
                "FTP" -> serveFtp(target, rangeHeader, isHead)
                "SFTP" -> serveSftp(target, rangeHeader, isHead)
                else -> newFixedLengthResponse(Response.Status.BAD_REQUEST, MIME_PLAINTEXT, "Unsupported protocol")
            }
        }

        private fun isRangeUnsatisfiable(rangeHeader: String?, totalLength: Long): Boolean {
            if (totalLength <= 0L || rangeHeader.isNullOrBlank()) return false
            val trimmed = rangeHeader.trim()
            if (!trimmed.startsWith("bytes=", ignoreCase = true)) return false
            val spec = trimmed.substringAfter('=').substringBefore(',').trim()
            val startStr = spec.substringBefore('-', "").trim()
            if (startStr.isEmpty()) return false
            val start = startStr.toLongOrNull() ?: return false
            return start >= totalLength
        }

        private fun buildRangeNotSatisfiable(totalLength: Long): Response =
            newFixedLengthResponse(Response.Status.RANGE_NOT_SATISFIABLE, MIME_PLAINTEXT, "Range not satisfiable").apply {
                addHeader("Content-Range", "bytes */$totalLength")
                addHeader("Accept-Ranges", "bytes")
            }

        private fun buildRangeResponse(
            stream: InputStream,
            mimeType: String,
            totalLength: Long,
            range: ByteRange,
            isHead: Boolean = false
        ): Response {
            val contentLength = (range.end - range.start + 1L).coerceAtLeast(0L)
            val resp = if (isHead) {
                runCatching { stream.close() }
                if (range.isPartial && totalLength > 0L) {
                    newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, mimeType, "").apply {
                        addHeader("Content-Length", contentLength.toString())
                        addHeader("Content-Range", "bytes ${range.start}-${range.end}/$totalLength")
                    }
                } else if (totalLength > 0L) {
                    newFixedLengthResponse(Response.Status.OK, mimeType, "").apply {
                        addHeader("Content-Length", totalLength.toString())
                    }
                } else {
                    newFixedLengthResponse(Response.Status.OK, mimeType, "")
                }
            } else if (range.isPartial && totalLength > 0L) {
                newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, mimeType, stream, contentLength).apply {
                    addHeader("Content-Range", "bytes ${range.start}-${range.end}/$totalLength")
                }
            } else if (totalLength > 0L) {
                newFixedLengthResponse(Response.Status.OK, mimeType, stream, totalLength)
            } else {
                newChunkedResponse(Response.Status.OK, mimeType, stream)
            }
            resp.addHeader("Accept-Ranges", "bytes")
            resp.addHeader("Connection", "close")
            return resp
        }

        private fun serveSmb(target: RemoteStreamTarget, rangeHeader: String?, isHead: Boolean): Response {
            val pwdHash = target.password.hashCode().toString(16)
            val poolKey = "${target.host}:${target.port}@${target.username}:$pwdHash/${target.shareName}"
            val pooled = acquireSmbShare(poolKey, target)

            val smbPath = target.remotePath.trimStart('/')
            var file: com.hierynomus.smbj.share.File? = null
            var rawIn: InputStream? = null
            try {
                file = pooled.share.openFile(
                    smbPath,
                    EnumSet.of(AccessMask.GENERIC_READ),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN,
                    null
                )
                val totalLen = file.fileInformation.standardInformation.endOfFile
                if (isRangeUnsatisfiable(rangeHeader, totalLen)) {
                    runCatching { file.close() }
                    if (pooled.activeStreams.decrementAndGet() <= 0 && pooled.retired.get()) pooled.closeQuietly()
                    return buildRangeNotSatisfiable(totalLen)
                }
                val range = parseRange(rangeHeader, totalLen)
                if (isHead) {
                    runCatching { file.close() }
                    if (pooled.activeStreams.decrementAndGet() <= 0 && pooled.retired.get()) pooled.closeQuietly()
                    return buildRangeResponse(java.io.ByteArrayInputStream(ByteArray(0)), target.mimeType, totalLen, range, isHead = true)
                }
                rawIn = file.inputStream
                if (range.start > 0L) {
                    skipFully(rawIn, range.start)
                }
                val openedFile = file
                val wrapped = object : FilterInputStream(rawIn) {
                    private val closed = AtomicBoolean(false)
                    override fun close() {
                        if (!closed.compareAndSet(false, true)) return
                        runCatching { super.close() }
                        runCatching { openedFile.close() }
                        if (pooled.activeStreams.decrementAndGet() <= 0 && pooled.retired.get()) {
                            pooled.closeQuietly()
                        }
                    }
                }
                return buildRangeResponse(wrapped, target.mimeType, totalLen, range)
            } catch (t: Throwable) {
                runCatching { rawIn?.close() }
                runCatching { file?.close() }
                if (pooled.activeStreams.decrementAndGet() <= 0 && pooled.retired.get()) {
                    pooled.closeQuietly()
                }
                throw t
            }
        }

        private fun serveFtp(target: RemoteStreamTarget, rangeHeader: String?, isHead: Boolean): Response {
            val ftp = FTPClient()
            var loggedIn = false
            var rawIn: InputStream? = null
            try {
                ftp.connectTimeout = 10_000
                ftp.defaultTimeout = 15_000
                ftp.connect(target.host, target.port)
                ftp.soTimeout = 15_000
                ftp.setDataTimeout(java.time.Duration.ofSeconds(15))
                val user = target.username.ifBlank { "anonymous" }
                val pass = if (target.username.isBlank()) "anonymous@" else target.password
                if (!ftp.login(user, pass)) {
                    runCatching { ftp.disconnect() }
                    return newFixedLengthResponse(Response.Status.UNAUTHORIZED, MIME_PLAINTEXT, "FTP authentication failed")
                }
                loggedIn = true
                ftp.enterLocalPassiveMode()
                ftp.setFileType(FTP.BINARY_FILE_TYPE)
                val totalLen = runCatching { ftp.mlistFile(target.remotePath)?.size ?: -1L }.getOrDefault(-1L)
                if (isRangeUnsatisfiable(rangeHeader, totalLen)) {
                    runCatching { if (ftp.isConnected) ftp.logout() }
                    runCatching { if (ftp.isConnected) ftp.disconnect() }
                    return buildRangeNotSatisfiable(totalLen)
                }
                val range = if (totalLen > 0L) parseRange(rangeHeader, totalLen) else ByteRange(0L, -1L, isPartial = false)
                if (isHead) {
                    runCatching { if (ftp.isConnected) ftp.logout() }
                    runCatching { if (ftp.isConnected) ftp.disconnect() }
                    return buildRangeResponse(java.io.ByteArrayInputStream(ByteArray(0)), target.mimeType, totalLen, range, isHead = true)
                }
                if (range.start > 0L) ftp.restartOffset = range.start
                rawIn = ftp.retrieveFileStream(target.remotePath)
                if (rawIn == null) {
                    runCatching { if (ftp.isConnected) ftp.logout() }
                    runCatching { if (ftp.isConnected) ftp.disconnect() }
                    return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "FTP file open failed")
                }
                val wrapped = object : FilterInputStream(rawIn) {
                    private val closed = AtomicBoolean(false)
                    override fun close() {
                        if (!closed.compareAndSet(false, true)) return
                        runCatching { super.close() }
                        runCatching { if (ftp.isConnected) ftp.abort() }
                        runCatching { if (ftp.isConnected) ftp.logout() }
                        runCatching { if (ftp.isConnected) ftp.disconnect() }
                    }
                }
                return buildRangeResponse(wrapped, target.mimeType, totalLen, range)
            } catch (t: Throwable) {
                runCatching { rawIn?.close() }
                if (loggedIn) {
                    runCatching { if (ftp.isConnected) ftp.logout() }
                }
                runCatching { if (ftp.isConnected) ftp.disconnect() }
                throw t
            }
        }

        private fun serveSftp(target: RemoteStreamTarget, rangeHeader: String?, isHead: Boolean): Response {
            val pwdHash = target.password.hashCode().toString(16)
            val sftpKey = "${target.host}:${target.port}@${target.username}:$pwdHash"
            val pooled = acquireSftpSession(sftpKey, target)

            var channel: ChannelSftp? = null
            var rawIn: InputStream? = null
            try {
                channel = pooled.session.openChannel("sftp") as ChannelSftp
                channel.connect(12_000)
                val totalLen = runCatching { channel.lstat(target.remotePath).size }.getOrDefault(-1L)
                if (isRangeUnsatisfiable(rangeHeader, totalLen)) {
                    runCatching { channel.disconnect() }
                    if (pooled.activeStreams.decrementAndGet() <= 0 && pooled.retired.get()) pooled.closeQuietly()
                    return buildRangeNotSatisfiable(totalLen)
                }
                val range = if (totalLen > 0L) parseRange(rangeHeader, totalLen) else ByteRange(0L, -1L, isPartial = false)
                if (isHead) {
                    runCatching { channel.disconnect() }
                    if (pooled.activeStreams.decrementAndGet() <= 0 && pooled.retired.get()) pooled.closeQuietly()
                    return buildRangeResponse(java.io.ByteArrayInputStream(ByteArray(0)), target.mimeType, totalLen, range, isHead = true)
                }
                rawIn = channel.get(target.remotePath, null, range.start)
                val openedChannel = channel
                val wrapped = object : FilterInputStream(rawIn) {
                    private val closed = AtomicBoolean(false)
                    override fun close() {
                        if (!closed.compareAndSet(false, true)) return
                        runCatching { super.close() }
                        runCatching { openedChannel.disconnect() }
                        if (pooled.activeStreams.decrementAndGet() <= 0 && pooled.retired.get()) {
                            pooled.closeQuietly()
                        }
                    }
                }
                return buildRangeResponse(wrapped, target.mimeType, totalLen, range)
            } catch (t: Throwable) {
                runCatching { rawIn?.close() }
                runCatching { channel?.disconnect() }
                // Evict half-closed/broken session from pool
                if (!pooled.session.isConnected) {
                    sftpSessionPool.remove(sftpKey, pooled)
                    pooled.retired.set(true)
                }
                if (pooled.activeStreams.decrementAndGet() <= 0 && pooled.retired.get()) {
                    pooled.closeQuietly()
                }
                throw t
            }
        }
    }
}
