package com.cmstudio.player.torrent

import fi.iki.elonen.NanoHTTPD
import org.libtorrent4j.Priority
import org.libtorrent4j.TorrentHandle
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.URI
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.LockSupport
import kotlin.math.min

/**
 * Localhost-only HTTP/1.1 byte-range bridge serving selected torrent media pieces directly to MPV or ExoPlayer.
 */
class MpvxTorrentProxy(
    private val target: Target
) : NanoHTTPD("127.0.0.1", 0), Closeable {

    data class Target(
        val handle: TorrentHandle,
        val file: File,
        val fileOffset: Long,
        val fileSize: Long,
        val pieceLength: Int,
        val firstPiece: Int,
        val lastPiece: Int,
        val mimeType: String
    )

    companion object {
        private const val READ_AHEAD_BYTES = 16L * 1024L * 1024L
        private const val PIECE_WAIT_TIMEOUT_MS = 120_000L
        private const val POLL_WAIT_NANOS = 40_000_000L
        private const val PROXY_ROUTE_PREFIX = "/mpvx-torrent/"
    }

    private class HeadOnlyResponse(
        status: Response.IStatus,
        mimeType: String,
        contentLength: Long
    ) : Response(status, mimeType, ByteArrayInputStream(ByteArray(0)), contentLength)

    private val token = UUID.randomUUID().toString().replace("-", "")
    private val route = "$PROXY_ROUTE_PREFIX$token"
    private val activeStreams = ConcurrentHashMap.newKeySet<RangePieceInputStream>()
    private val priorityLock = Any()
    private var lastPriorityStart = -1
    private var lastPriorityEnd = -1

    val streamUrl: String
        get() = URI("http", null, "127.0.0.1", listeningPort, route, null, null).toASCIIString()

    override fun useGzipWhenAccepted(r: Response?): Boolean = false

    override fun serve(session: IHTTPSession): Response {
        val headOnly = session.method == Method.HEAD
        if (session.uri != route) {
            return plainText(Response.Status.NOT_FOUND, "Not found", headOnly)
        }
        if (session.method != Method.GET && !headOnly) {
            return plainText(Response.Status.METHOD_NOT_ALLOWED, "Method not allowed", false).apply {
                addHeader("Allow", "GET, HEAD")
            }
        }
        if (!runCatching { target.handle.isValid }.getOrDefault(false)) {
            return plainText(Response.Status.SERVICE_UNAVAILABLE, "Torrent inactive", headOnly)
        }

        val rangeHeader = session.headers["range"]
        if (target.fileSize <= 0L) {
            if (rangeHeader != null) return rangeNotSatisfiable(headOnly)
            return HeadOnlyResponse(Response.Status.OK, target.mimeType, 0L).apply {
                addHeader("Accept-Ranges", "bytes")
            }
        }

        val range = if (rangeHeader == null) {
            MpvxHttpByteRange(0L, target.fileSize - 1L)
        } else {
            MpvxTorrentRangeMath.parseByteRange(rangeHeader, target.fileSize) ?: return rangeNotSatisfiable(headOnly)
        }
        val status = if (rangeHeader == null) Response.Status.OK else Response.Status.PARTIAL_CONTENT

        val response = if (headOnly) {
            HeadOnlyResponse(status, target.mimeType, range.length)
        } else {
            val stream = RangePieceInputStream(
                target = target,
                startOffset = range.start,
                totalLength = range.length,
                prioritizeReadAhead = ::prioritizeFromOffset,
                onClosed = { activeStreams.remove(it) }
            )
            activeStreams += stream
            newFixedLengthResponse(status, target.mimeType, stream, range.length)
        }

        response.addHeader("Accept-Ranges", "bytes")
        if (rangeHeader != null) {
            response.addHeader("Content-Range", "bytes ${range.start}-${range.endInclusive}/${target.fileSize}")
        }
        return response
    }

    private fun prioritizeFromOffset(relativeOffset: Long) {
        val absStart = target.fileOffset + relativeOffset
        val first = (absStart / target.pieceLength).toInt().coerceIn(target.firstPiece, target.lastPiece)
        val absEnd = min(target.fileOffset + target.fileSize - 1L, absStart + READ_AHEAD_BYTES - 1L)
        val last = (absEnd / target.pieceLength).toInt().coerceIn(first, target.lastPiece)

        synchronized(priorityLock) {
            if (lastPriorityStart >= 0 && first in lastPriorityStart..(lastPriorityStart + 1) && last <= lastPriorityEnd) return
            if (!runCatching { target.handle.isValid }.getOrDefault(false)) return
            // Smooth deadline curve prevents overlapping head/tail MKV/MP4 probes from starving playback.
            for (piece in first..last) {
                runCatching {
                    target.handle.piecePriority(piece, Priority.TOP_PRIORITY)
                    target.handle.setPieceDeadline(piece, ((piece - first) * 100).coerceAtMost(10_000))
                }
            }
            lastPriorityStart = first
            lastPriorityEnd = last
        }
    }

    override fun close() {
        activeStreams.toList().forEach { runCatching { it.close() } }
        activeStreams.clear()
        runCatching { super.stop() }
    }

    private fun rangeNotSatisfiable(headOnly: Boolean): Response =
        plainText(Response.Status.RANGE_NOT_SATISFIABLE, "Invalid range", headOnly).apply {
            addHeader("Content-Range", "bytes */${target.fileSize}")
            addHeader("Accept-Ranges", "bytes")
        }

    private fun plainText(status: Response.IStatus, msg: String, headOnly: Boolean): Response =
        if (headOnly) {
            HeadOnlyResponse(status, MIME_PLAINTEXT, msg.toByteArray(Charsets.UTF_8).size.toLong())
        } else {
            newFixedLengthResponse(status, MIME_PLAINTEXT, msg)
        }

    private class RangePieceInputStream(
        private val target: Target,
        private val startOffset: Long,
        private val totalLength: Long,
        private val prioritizeReadAhead: (Long) -> Unit,
        private val onClosed: (RangePieceInputStream) -> Unit
    ) : InputStream() {
        private var randomFile: RandomAccessFile? = null
        private var position = 0L
        @Volatile private var closed = false

        override fun read(): Int {
            val single = ByteArray(1)
            return if (read(single, 0, 1) == 1) single[0].toInt() and 0xff else -1
        }

        override fun read(buffer: ByteArray, offset: Int, byteCount: Int): Int {
            if (closed || position >= totalLength) return -1
            if (byteCount == 0) return 0
            if (offset < 0 || byteCount < 0 || byteCount > buffer.size - offset) {
                throw IndexOutOfBoundsException()
            }

            val requested = min(byteCount.toLong(), totalLength - position).toInt()
            val relativePos = startOffset + position
            prioritizeReadAhead(relativePos)
            waitUntilPiecesDownloaded(relativePos, requested)

            val raf = randomFile ?: openBackingFile(relativePos).also { randomFile = it }
            if (raf.filePointer != relativePos) {
                raf.seek(relativePos)
            }
            var bytesRead = raf.read(buffer, offset, requested)
            var retries = 0
            while (bytesRead < 0 && retries < 20) {
                if (closed || !runCatching { target.handle.isValid }.getOrDefault(false)) {
                    throw IOException("Torrent stream closed")
                }
                LockSupport.parkNanos(POLL_WAIT_NANOS)
                if (Thread.interrupted()) throw IOException("Torrent read interrupted")
                raf.seek(relativePos)
                bytesRead = raf.read(buffer, offset, requested)
                retries++
            }
            if (bytesRead < 0) throw IOException("Torrent piece unavailable on disk")
            position += bytesRead
            return bytesRead
        }

        private fun openBackingFile(relativePos: Long): RandomAccessFile {
            val deadline = System.currentTimeMillis() + 8_000L
            while (!target.file.isFile && System.currentTimeMillis() < deadline) {
                if (closed || !runCatching { target.handle.isValid }.getOrDefault(false)) throw IOException("Torrent stream closed")
                LockSupport.parkNanos(POLL_WAIT_NANOS)
                if (Thread.interrupted()) throw IOException("Torrent read interrupted")
            }
            if (!target.file.isFile) throw IOException("Torrent backing file unavailable")
            return RandomAccessFile(target.file, "r").apply { seek(relativePos) }
        }

        private fun waitUntilPiecesDownloaded(relativePos: Long, count: Int) {
            val absStart = target.fileOffset + relativePos
            val absEnd = absStart + count - 1L
            val first = (absStart / target.pieceLength).toInt()
            val last = (absEnd / target.pieceLength).toInt()
            val deadline = System.currentTimeMillis() + PIECE_WAIT_TIMEOUT_MS

            for (piece in first..last) {
                while (!runCatching { target.handle.havePiece(piece) }.getOrDefault(false)) {
                    if (closed || !runCatching { target.handle.isValid }.getOrDefault(false)) throw IOException("Torrent stream closed")
                    if (System.currentTimeMillis() >= deadline) throw IOException("Timed out buffering torrent data")
                    LockSupport.parkNanos(POLL_WAIT_NANOS)
                    if (Thread.interrupted()) throw IOException("Torrent stream interrupted")
                }
            }
        }

        override fun close() {
            if (closed) return
            closed = true
            runCatching { randomFile?.close() }
            randomFile = null
            onClosed(this)
        }
    }
}
