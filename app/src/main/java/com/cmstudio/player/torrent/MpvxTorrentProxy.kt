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
import java.util.concurrent.atomic.AtomicInteger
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
        private const val PIECE_WAIT_TIMEOUT_MS = 150_000L
        private const val POLL_WAIT_NANOS = 40_000_000L
        private const val DISK_READY_TIMEOUT_MS = 25_000L
        private const val DISK_FLUSH_MAX_RETRIES = 200
        private const val PROBE_REQUEST_MAX_BYTES = 4L * 1024L * 1024L
        private const val PROBE_MIN_FILE_BYTES = 16L * 1024L * 1024L
        private const val PROBE_PROMOTE_BYTES = 4L * 1024L * 1024L
        private const val REASSERT_INTERVAL_MS = 2_500L
        private const val PROXY_ROUTE_PREFIX = "/mpvx-torrent/"

        /**
         * Detects MP4 `moov` / MKV `Cues` tail metadata probes, including open-ended `Range: bytes=<tail>-`
         * requests sent by ExoPlayer/FFmpeg on 2–3 GB+ files while the primary playhead is still near byte 0.
         */
        internal fun isTailMetadataProbe(
            fileSize: Long,
            rangeStart: Long,
            rangeLength: Long,
            primaryNearStart: Boolean
        ): Boolean {
            if (fileSize <= PROBE_MIN_FILE_BYTES) return false
            val tailThreshold = (fileSize * 85L) / 100L
            if (rangeStart < tailThreshold) return false
            return rangeLength <= PROBE_REQUEST_MAX_BYTES || primaryNearStart
        }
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
    private val readAheadBytes = MpvxTorrentRangeMath.calculateReadAheadBytes(target.pieceLength)
    @Volatile private var shuttingDown = false
    private val activeHandleCalls = AtomicInteger(0)
    private var lastPrimaryStart = -1
    private var lastPrimaryEnd = -1
    private var lastProbeStart = -1
    private var lastProbeEnd = -1

    private inline fun <T> withValidHandle(default: T, block: () -> T): T {
        if (shuttingDown) return default
        activeHandleCalls.incrementAndGet()
        return try {
            if (shuttingDown) {
                default
            } else {
                runCatching {
                    if (target.handle.isValid) block() else default
                }.getOrDefault(default)
            }
        } finally {
            activeHandleCalls.decrementAndGet()
        }
    }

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
        if (!withValidHandle(false) { true }) {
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
            val primaryNearStart = synchronized(priorityLock) {
                lastPrimaryStart < 0 || lastPrimaryStart <= target.firstPiece + 8
            }
            val isProbe = isTailMetadataProbe(
                fileSize = target.fileSize,
                rangeStart = range.start,
                rangeLength = range.length,
                primaryNearStart = primaryNearStart
            )
            val stream = RangePieceInputStream(
                target = target,
                startOffset = range.start,
                totalLength = range.length,
                isMetadataProbe = isProbe,
                prioritizeReadAhead = ::prioritizeFromOffset,
                reassertUrgentPiece = ::reassertPieceUrgent,
                isHandleAlive = { withValidHandle(false) { true } },
                hasPiece = { piece -> withValidHandle(false) { target.handle.havePiece(piece) } },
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

    private fun prioritizeFromOffset(relativeOffset: Long, isMetadataProbe: Boolean) {
        if (shuttingDown) return
        val pieceLen = target.pieceLength.toLong().coerceAtLeast(16L * 1024L)
        val absStart = target.fileOffset + relativeOffset.coerceAtLeast(0L)
        val first = (absStart / pieceLen).toInt().coerceIn(target.firstPiece, target.lastPiece)
        val windowBytes = if (isMetadataProbe) min(readAheadBytes, 12L * 1024L * 1024L) else readAheadBytes
        val absEnd = min(target.fileOffset + target.fileSize - 1L, absStart + windowBytes - 1L)
        val last = (absEnd / pieceLen).toInt().coerceIn(first, target.lastPiece)

        synchronized(priorityLock) {
            if (shuttingDown || !withValidHandle(false) { true }) return
            if (isMetadataProbe) {
                // Keep small tail probes (MP4 moov / MKV Cues) in an independent slot so they
                // never clobber the active sequential playhead window at the front of the file.
                if (first == lastProbeStart && last == lastProbeEnd) return
                for (piece in first..last) {
                    withValidHandle(Unit) {
                        target.handle.piecePriority(piece, Priority.SIX)
                        target.handle.setPieceDeadline(piece, (250 + (piece - first) * 120).coerceAtMost(5_000))
                    }
                }
                lastProbeStart = first
                lastProbeEnd = last
                return
            }

            if (lastPrimaryStart >= 0 && first in lastPrimaryStart..(lastPrimaryStart + 1) && last <= lastPrimaryEnd) return

            // Release stale deadlines far from the new playhead (e.g. after seeking in a 3GB+ file)
            // so abandoned seek points stop stealing bandwidth from current playback.
            if (lastPrimaryStart >= 0 && (first > lastPrimaryEnd + 2 || last < lastPrimaryStart - 2)) {
                for (stale in lastPrimaryStart..lastPrimaryEnd) {
                    if (stale !in first..last && !(lastProbeStart >= 0 && stale in lastProbeStart..lastProbeEnd)) {
                        withValidHandle(Unit) {
                            target.handle.resetPieceDeadline(stale)
                            target.handle.piecePriority(stale, Priority.LOW)
                        }
                    }
                }
            }

            // Tiered sequential window: immediate pieces TOP_PRIORITY + ascending deadlines,
            // remaining read-ahead SIX priority so libtorrent pipelines smoothly on 4-16 MiB pieces.
            val urgentCount = maxOf(2, ((12L * 1024L * 1024L) / pieceLen).toInt())
            val urgentEnd = (first + urgentCount - 1).coerceAtMost(last)
            for (piece in first..last) {
                val prio = if (piece <= urgentEnd) Priority.TOP_PRIORITY else Priority.SIX
                val deadlineMs = ((piece - first) * 110).coerceAtMost(12_000)
                withValidHandle(Unit) {
                    target.handle.piecePriority(piece, prio)
                    target.handle.setPieceDeadline(piece, deadlineMs)
                }
            }
            lastPrimaryStart = first
            lastPrimaryEnd = last
        }
    }

    private fun reassertPieceUrgent(piece: Int) {
        if (piece !in target.firstPiece..target.lastPiece) return
        withValidHandle(Unit) {
            target.handle.piecePriority(piece, Priority.TOP_PRIORITY)
            target.handle.setPieceDeadline(piece, 0)
        }
    }

    override fun close() {
        shuttingDown = true
        activeStreams.toList().forEach { runCatching { it.close() } }
        activeStreams.clear()
        runCatching { super.stop() }
        // Wait briefly for in-flight HTTP worker threads to exit libtorrent4j handle JNI calls
        // before cleanupSession tears down the native lt::session.
        val waitDeadline = System.currentTimeMillis() + 800L
        while (activeHandleCalls.get() > 0 && System.currentTimeMillis() < waitDeadline) {
            runCatching { Thread.sleep(15L) }
        }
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
        private val isMetadataProbe: Boolean,
        private val prioritizeReadAhead: (Long, Boolean) -> Unit,
        private val reassertUrgentPiece: (Int) -> Unit,
        private val isHandleAlive: () -> Boolean,
        private val hasPiece: (Int) -> Boolean,
        private val onClosed: (RangePieceInputStream) -> Unit
    ) : InputStream() {
        private var randomFile: RandomAccessFile? = null
        private var position = 0L
        private var promotedFromProbe = false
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
            // If an open-ended tail request keeps reading sequentially (>4 MiB), the user genuinely
            // seeked near the end rather than probing moov/Cues metadata — promote to primary read-ahead.
            val effectiveProbe = if (isMetadataProbe && !promotedFromProbe && position >= PROBE_PROMOTE_BYTES) {
                promotedFromProbe = true
                false
            } else {
                isMetadataProbe && !promotedFromProbe
            }
            prioritizeReadAhead(relativePos, effectiveProbe)
            waitUntilPiecesDownloaded(relativePos, requested)

            val raf = randomFile ?: openBackingFile(relativePos).also { randomFile = it }
            if (raf.filePointer != relativePos) {
                raf.seek(relativePos)
            }
            var bytesRead = raf.read(buffer, offset, requested)
            var retries = 0
            // Large 3GB+ files on Android flash storage can report havePiece=true slightly before RAF flushes.
            while (bytesRead < 0 && retries < DISK_FLUSH_MAX_RETRIES) {
                if (closed || !isHandleAlive()) {
                    throw IOException("Torrent stream closed")
                }
                LockSupport.parkNanos(50_000_000L)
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
            val deadline = System.currentTimeMillis() + DISK_READY_TIMEOUT_MS
            while (!target.file.isFile && System.currentTimeMillis() < deadline) {
                if (closed || !isHandleAlive()) throw IOException("Torrent stream closed")
                LockSupport.parkNanos(POLL_WAIT_NANOS)
                if (Thread.interrupted()) throw IOException("Torrent read interrupted")
            }
            if (!target.file.isFile) throw IOException("Torrent backing file unavailable")
            return RandomAccessFile(target.file, "r").apply { seek(relativePos) }
        }

        private fun waitUntilPiecesDownloaded(relativePos: Long, count: Int) {
            val pieceLen = target.pieceLength.toLong().coerceAtLeast(16L * 1024L)
            val absStart = target.fileOffset + relativePos
            val absEnd = absStart + count - 1L
            val first = (absStart / pieceLen).toInt()
            val last = (absEnd / pieceLen).toInt()
            val deadline = System.currentTimeMillis() + PIECE_WAIT_TIMEOUT_MS

            for (piece in first..last) {
                var lastReassertAt = 0L
                while (!hasPiece(piece)) {
                    if (closed || !isHandleAlive()) throw IOException("Torrent stream closed")
                    val now = System.currentTimeMillis()
                    if (now >= deadline) throw IOException("Timed out buffering torrent data")
                    if (now - lastReassertAt >= REASSERT_INTERVAL_MS) {
                        reassertUrgentPiece(piece)
                        lastReassertAt = now
                    }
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
