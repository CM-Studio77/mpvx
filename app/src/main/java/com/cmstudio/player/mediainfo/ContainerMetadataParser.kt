package com.cmstudio.player.mediainfo

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileInputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.min

/**
 * Ultra-fast binary Matroska (EBML) and ISO-BMFF/MP4 header + SeekHead parser.
 * Reads only metadata sections (`Info`, `Tracks`, `Chapters`) using bounded seek offsets
 * so analyzing even multi-gigabyte media files completes in tens of milliseconds without
 * hanging on slow Android media extractors.
 */
object ContainerMetadataParser {

    data class ParsedTrackEntry(
        val number: Int,
        val trackType: Int, // 1 = video, 2 = audio, 17 = subtitle
        val codecId: String,
        val name: String = "",
        val language: String = "",
        val isDefault: Boolean = true,
        val isForced: Boolean = false,
        val width: Int = 0,
        val height: Int = 0,
        val displayWidth: Int = 0,
        val displayHeight: Int = 0,
        val bitDepth: Int = 0,
        val frameRate: Float = 0f,
        val channels: Int = 0,
        val sampleRate: Int = 0,
        val bitrateBps: Long = 0L,
        val trackUid: Long = 0L,
        val colorRange: String = "",
        val colorPrimaries: String = "",
        val transferCharacteristics: String = "",
        val matrixCoefficients: String = "",
        val chromaSubsampling: String = "",
        val profile: String = "",
        val level: String = "",
        val cabac: String = "",
        val refFrames: String = "",
        val writingLibrary: String = "",
        val encodingSettings: String = ""
    )

    data class ParsedContainerInfo(
        val formatName: String = "",
        val formatVersion: String = "",
        val uniqueId: String = "",
        val durationMs: Long = 0L,
        val dateUtcMs: Long = 0L,
        val writingApplication: String = "",
        val writingLibrary: String = "",
        val tracks: List<ParsedTrackEntry> = emptyList(),
        val chapters: List<ChapterInfoItem> = emptyList()
    )

    fun parseUri(context: Context, uri: Uri, resolvedFilePath: String? = null): ParsedContainerInfo? {
        // Direct File path is fastest & always seekable
        resolvedFilePath?.let { path ->
            val f = File(path)
            if (f.isFile && f.canRead()) {
                return runCatching {
                    FileInputStream(f).use { fis -> parseChannel(fis.channel) }
                }.getOrNull()
            }
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme == "file") {
            val f = uri.path?.let(::File)
            if (f != null && f.isFile && f.canRead()) {
                return runCatching {
                    FileInputStream(f).use { fis -> parseChannel(fis.channel) }
                }.getOrNull()
            }
        }
        if (scheme == "content") {
            return runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd: ParcelFileDescriptor ->
                    FileInputStream(pfd.fileDescriptor).use { fis -> parseChannel(fis.channel) }
                }
            }.getOrNull()
        }
        return null
    }

    fun parseBytes(bytes: ByteArray): ParsedContainerInfo? {
        if (bytes.size < 12) return null
        return if (isEbmlHeader(bytes)) {
            parseEbmlBuffer(bytes, seekFn = null)
        } else if (isMp4Header(bytes)) {
            parseMp4Buffer(bytes, seekFn = null, totalSize = bytes.size.toLong())
        } else {
            null
        }
    }

    private fun parseChannel(channel: FileChannel): ParsedContainerInfo? {
        val fileSize = runCatching { channel.size() }.getOrDefault(0L)
        if (fileSize < 12L) return null
        val headSize = min(fileSize, 512L * 1024L).toInt()
        val headBytes = readRange(channel, 0L, headSize) ?: return null
        val seekFn: (Long, Int) -> ByteArray? = { pos, len ->
            if (pos in 0L until fileSize && len > 0) readRange(channel, pos, len) else null
        }
        return when {
            isEbmlHeader(headBytes) -> parseEbmlBuffer(headBytes, seekFn)
            isMp4Header(headBytes) -> parseMp4Buffer(headBytes, seekFn, fileSize)
            else -> null
        }
    }

    private fun readRange(ch: FileChannel, offset: Long, length: Int): ByteArray? {
        return runCatching {
            val avail = (ch.size() - offset).coerceAtLeast(0L)
            val toRead = min(avail, length.toLong()).toInt()
            if (toRead <= 0) return null
            val buf = ByteBuffer.allocate(toRead)
            var readTotal = 0
            while (readTotal < toRead) {
                val n = ch.read(buf, offset + readTotal)
                if (n <= 0) break
                readTotal += n
            }
            if (readTotal <= 0) null else if (readTotal == toRead) buf.array() else buf.array().copyOf(readTotal)
        }.getOrNull()
    }

    private fun isEbmlHeader(b: ByteArray): Boolean =
        b.size >= 4 && b[0] == 0x1A.toByte() && b[1] == 0x45.toByte() && b[2] == 0xDF.toByte() && b[3] == 0xA3.toByte()

    private fun isMp4Header(b: ByteArray): Boolean =
        b.size >= 8 && b[4] == 'f'.code.toByte() && b[5] == 't'.code.toByte() && b[6] == 'y'.code.toByte() && b[7] == 'p'.code.toByte()

    // ──────────────────────────────────────────────────────────────────────────
    // Matroska / WebM (EBML) Parser
    // ──────────────────────────────────────────────────────────────────────────

    private const val ID_EBML = 0x1A45DFA3L
    private const val ID_DOCTYPE = 0x4282L
    private const val ID_DOCTYPE_VERSION = 0x4287L
    private const val ID_SEGMENT = 0x18538067L
    private const val ID_SEEKHEAD = 0x114D9B74L
    private const val ID_SEEK = 0x4DBBL
    private const val ID_SEEK_ID = 0x53ABL
    private const val ID_SEEK_POS = 0x53ACL
    private const val ID_INFO = 0x1549A966L
    private const val ID_TRACKS = 0x1654AE6BL
    private const val ID_CHAPTERS = 0x1043A770L
    private const val ID_CLUSTER = 0x1F43B675L

    // Info sub-elements
    private const val ID_SEGMENT_UID = 0x73A4L
    private const val ID_TIMECODE_SCALE = 0x2AD7B1L
    private const val ID_DURATION = 0x4489L
    private const val ID_DATE_UTC = 0x4461L
    private const val ID_MUXING_APP = 0x4D80L
    private const val ID_WRITING_APP = 0x5741L

    // Tracks sub-elements
    private const val ID_TRACK_ENTRY = 0xAEL
    private const val ID_TRACK_NUMBER = 0xD7L
    private const val ID_TRACK_TYPE = 0x83L
    private const val ID_FLAG_DEFAULT = 0x88L
    private const val ID_FLAG_FORCED = 0x55AAL
    private const val ID_DEFAULT_DURATION = 0x23E383L
    private const val ID_NAME = 0x536EL
    private const val ID_LANGUAGE = 0x22B59CL
    private const val ID_LANGUAGE_IETF = 0x22B59DL
    private const val ID_CODEC_ID = 0x86L
    private const val ID_CODEC_PRIVATE = 0x63A2L
    private const val ID_VIDEO = 0xE0L
    private const val ID_PIXEL_WIDTH = 0xB0L
    private const val ID_PIXEL_HEIGHT = 0xBAL
    private const val ID_DISPLAY_WIDTH = 0x54B0L
    private const val ID_DISPLAY_HEIGHT = 0x54BAL
    private const val ID_COLOUR = 0x55B0L
    private const val ID_MATRIX_COEFF = 0x55B1L
    private const val ID_BITS_PER_CHANNEL = 0x55B2L
    private const val ID_CHROMA_HORZ = 0x55B3L
    private const val ID_CHROMA_VERT = 0x55B4L
    private const val ID_COLOR_RANGE = 0x55B9L
    private const val ID_COLOR_TRANSFER = 0x55BAL
    private const val ID_COLOR_PRIMARIES = 0x55BBL
    private const val ID_AUDIO = 0xE1L
    private const val ID_SAMPLING_FREQ = 0xB5L
    private const val ID_CHANNELS = 0x9FL
    private const val ID_AUDIO_BIT_DEPTH = 0x6264L
    private const val ID_TRACK_UID = 0x73C5L

    // Tags
    private const val ID_TAGS = 0x1254C367L
    private const val ID_TAG = 0x7373L
    private const val ID_TAG_TARGETS = 0x63C0L
    private const val ID_TAG_TRACK_UID = 0x63C5L
    private const val ID_SIMPLE_TAG = 0x67C8L
    private const val ID_TAG_NAME = 0x45A3L
    private const val ID_TAG_STRING = 0x4487L

    // Chapters sub-elements
    private const val ID_EDITION_ENTRY = 0x45B9L
    private const val ID_CHAPTER_ATOM = 0xB6L
    private const val ID_CHAPTER_TIME_START = 0x91L
    private const val ID_CHAPTER_DISPLAY = 0x80L
    private const val ID_CHAPTER_STRING = 0x85L

    private fun parseEbmlBuffer(
        head: ByteArray,
        seekFn: ((Long, Int) -> ByteArray?)?
    ): ParsedContainerInfo {
        var docType = "Matroska"
        var docVersion = ""
        var segmentContentOffset = -1L

        var pos = 0
        while (pos < head.size - 2) {
            val hdr = readEbmlElem(head, pos, head.size) ?: break
            val elemEnd = (hdr.dataOffset.toLong() + hdr.size.coerceAtLeast(0L))
                .coerceAtMost(head.size.toLong())
                .toInt()
            if (hdr.id == ID_EBML) {
                parseEbmlHeaderSection(head, hdr.dataOffset, elemEnd) { dt, ver ->
                    if (dt.isNotBlank()) docType = dt
                    if (ver.isNotBlank()) docVersion = ver
                }
            } else if (hdr.id == ID_SEGMENT) {
                segmentContentOffset = hdr.dataOffset.toLong()
                break
            }
            if (elemEnd <= pos) break
            pos = elemEnd
        }

        if (segmentContentOffset < 0L) {
            return ParsedContainerInfo(formatName = docType.uppercase(Locale.ROOT))
        }

        val seekPositions = linkedMapOf<Long, Long>()
        var uniqueId = ""
        var timecodeScale = 1_000_000L
        var durationRaw = 0.0
        var dateUtcMs = 0L
        var muxingApp = ""
        var writingApp = ""
        val tracks = mutableListOf<ParsedTrackEntry>()
        val chapters = mutableListOf<ChapterInfoItem>()
        val trackBitratesByUid = linkedMapOf<Long, Long>()

        // Walk visible Segment elements in head buffer up to first Cluster
        var segPos = segmentContentOffset.toInt()
        var foundInfo = false
        var foundTracks = false
        var foundChapters = false
        var foundTags = false

        while (segPos < head.size - 2) {
            val elem = readEbmlElem(head, segPos, head.size) ?: break
            if (elem.id == ID_CLUSTER) break // clusters are past headers unless SeekHead says otherwise
            val elemEnd = if (elem.size == Long.MAX_VALUE) head.size else min(head.size.toLong(), elem.dataOffset + elem.size).toInt()
            when (elem.id) {
                ID_SEEKHEAD -> if (elemEnd <= head.size && elem.dataOffset < elemEnd) {
                    parseSeekHead(head, elem.dataOffset, elemEnd, seekPositions)
                }
                ID_INFO -> if (elem.dataOffset < elemEnd) {
                    foundInfo = true
                    parseSegmentInfo(head, elem.dataOffset, elemEnd) { uid, scale, dur, date, mux, wrt ->
                        if (uid.isNotBlank()) uniqueId = uid
                        if (scale > 0L) timecodeScale = scale
                        if (dur > 0.0) durationRaw = dur
                        if (date > 0L) dateUtcMs = date
                        if (mux.isNotBlank()) muxingApp = mux
                        if (wrt.isNotBlank()) writingApp = wrt
                    }
                }
                ID_TRACKS -> if (elem.dataOffset < elemEnd) {
                    foundTracks = true
                    parseTracksSection(head, elem.dataOffset, elemEnd, tracks)
                }
                ID_CHAPTERS -> if (elem.dataOffset < elemEnd) {
                    foundChapters = true
                    parseChaptersSection(head, elem.dataOffset, elemEnd, chapters)
                }
                ID_TAGS -> if (elem.dataOffset < elemEnd) {
                    foundTags = true
                    parseTagsSection(head, elem.dataOffset, elemEnd, trackBitratesByUid)
                }
            }
            if (elemEnd <= segPos || elem.size == Long.MAX_VALUE) break
            segPos = elemEnd
        }

        // If Info, Tracks, or Chapters were stored at the end of the file (referenced by SeekHead), jump directly!
        if (seekFn != null) {
            fun fetchAndParse(targetId: Long, maxRead: Int, block: (ByteArray, Int, Int) -> Unit) {
                val relOffset = seekPositions[targetId] ?: return
                val absOffset = segmentContentOffset + relOffset
                val chunk = seekFn(absOffset, maxRead) ?: return
                val hdr = readEbmlElem(chunk, 0, chunk.size) ?: return
                if (hdr.id == targetId) {
                    val end = if (hdr.size == Long.MAX_VALUE) chunk.size else min(chunk.size.toLong(), hdr.dataOffset + hdr.size).toInt()
                    if (hdr.dataOffset < end) block(chunk, hdr.dataOffset, end)
                }
            }
            if (!foundInfo) {
                fetchAndParse(ID_INFO, 32 * 1024) { buf, s, e ->
                    parseSegmentInfo(buf, s, e) { uid, scale, dur, date, mux, wrt ->
                        if (uid.isNotBlank()) uniqueId = uid
                        if (scale > 0L) timecodeScale = scale
                        if (dur > 0.0) durationRaw = dur
                        if (date > 0L) dateUtcMs = date
                        if (mux.isNotBlank()) muxingApp = mux
                        if (wrt.isNotBlank()) writingApp = wrt
                    }
                }
            }
            if (!foundTracks) {
                fetchAndParse(ID_TRACKS, 256 * 1024) { buf, s, e ->
                    parseTracksSection(buf, s, e, tracks)
                }
            }
            if (!foundChapters) {
                fetchAndParse(ID_CHAPTERS, 128 * 1024) { buf, s, e ->
                    parseChaptersSection(buf, s, e, chapters)
                }
            }
            if (!foundTags) {
                fetchAndParse(ID_TAGS, 256 * 1024) { buf, s, e ->
                    parseTagsSection(buf, s, e, trackBitratesByUid)
                }
            }
        }

        // Scan head buffer for x264/x265 encoder SEI string (`x264 - core ... options: ...`)
        val x264Info = extractX264SeiFromBuffer(head)
        val enrichedTracks = tracks.map { t ->
            var updated = t
            if (x264Info != null && updated.trackType == 1 && updated.writingLibrary.isBlank()) {
                updated = updated.copy(writingLibrary = x264Info.first, encodingSettings = x264Info.second)
            }
            val tagBitrate = if (updated.trackUid != 0L) trackBitratesByUid[updated.trackUid] ?: 0L else 0L
            if (tagBitrate > 0L && updated.bitrateBps <= 0L) {
                updated = updated.copy(bitrateBps = tagBitrate)
            }
            updated
        }

        val durationMs = if (durationRaw > 0.0) {
            ((durationRaw * timecodeScale.toDouble()) / 1_000_000.0).toLong().coerceAtLeast(0L)
        } else 0L

        return ParsedContainerInfo(
            formatName = if (docType.equals("webm", ignoreCase = true)) "WEBM" else "MATROSKA",
            formatVersion = if (docVersion.isNotBlank()) "Version $docVersion" else "",
            uniqueId = uniqueId,
            durationMs = durationMs,
            dateUtcMs = dateUtcMs,
            writingApplication = writingApp,
            writingLibrary = muxingApp,
            tracks = enrichedTracks,
            chapters = chapters.sortedBy { it.startMs }
        )
    }

    private fun parseEbmlHeaderSection(
        buf: ByteArray,
        start: Int,
        end: Int,
        onResult: (String, String) -> Unit
    ) {
        var docType = ""
        var version = ""
        var p = start
        while (p < end - 1) {
            val el = readEbmlElem(buf, p, end) ?: break
            val elEnd = min(end.toLong(), el.dataOffset + el.size).toInt()
            when (el.id) {
                ID_DOCTYPE -> docType = readUtf8(buf, el.dataOffset, elEnd)
                ID_DOCTYPE_VERSION -> version = readUInt(buf, el.dataOffset, elEnd).toString()
            }
            if (elEnd <= p) break
            p = elEnd
        }
        onResult(docType, version)
    }

    private fun parseSeekHead(
        buf: ByteArray,
        start: Int,
        end: Int,
        out: MutableMap<Long, Long>
    ) {
        var p = start
        while (p < end - 1) {
            val el = readEbmlElem(buf, p, end) ?: break
            val elEnd = min(end.toLong(), el.dataOffset + el.size).toInt()
            if (el.id == ID_SEEK) {
                var targetId = 0L
                var targetPos = -1L
                var sp = el.dataOffset
                while (sp < elEnd - 1) {
                    val sub = readEbmlElem(buf, sp, elEnd) ?: break
                    val subEnd = min(elEnd.toLong(), sub.dataOffset + sub.size).toInt()
                    when (sub.id) {
                        ID_SEEK_ID -> targetId = readUInt(buf, sub.dataOffset, subEnd)
                        ID_SEEK_POS -> targetPos = readUInt(buf, sub.dataOffset, subEnd)
                    }
                    if (subEnd <= sp) break
                    sp = subEnd
                }
                if (targetId != 0L && targetPos >= 0L && targetId !in out) {
                    out[targetId] = targetPos
                }
            }
            if (elEnd <= p) break
            p = elEnd
        }
    }

    private fun parseSegmentInfo(
        buf: ByteArray,
        start: Int,
        end: Int,
        onResult: (uid: String, scale: Long, dur: Double, dateMs: Long, mux: String, wrt: String) -> Unit
    ) {
        var uid = ""
        var scale = 1_000_000L
        var dur = 0.0
        var dateMs = 0L
        var mux = ""
        var wrt = ""
        var p = start
        while (p < end - 1) {
            val el = readEbmlElem(buf, p, end) ?: break
            val elEnd = min(end.toLong(), el.dataOffset + el.size).toInt()
            when (el.id) {
                ID_SEGMENT_UID -> if (elEnd - el.dataOffset in 8..32) {
                    val uidBytes = buf.copyOfRange(el.dataOffset, elEnd)
                    val dec = BigInteger(1, uidBytes).toString()
                    val hex = uidBytes.joinToString("") { "%02X".format(it) }
                    uid = "$dec (0x$hex)"
                }
                ID_TIMECODE_SCALE -> scale = readUInt(buf, el.dataOffset, elEnd)
                ID_DURATION -> dur = readFloat(buf, el.dataOffset, elEnd)
                ID_DATE_UTC -> if (elEnd - el.dataOffset == 8) {
                    val nanoSince2001 = ByteBuffer.wrap(buf, el.dataOffset, 8).long
                    // Matroska epoch is 2001-01-01T00:00:00Z = 978307200000L ms
                    dateMs = 978307200000L + (nanoSince2001 / 1_000_000L)
                }
                ID_MUXING_APP -> mux = readUtf8(buf, el.dataOffset, elEnd)
                ID_WRITING_APP -> wrt = readUtf8(buf, el.dataOffset, elEnd)
            }
            if (elEnd <= p) break
            p = elEnd
        }
        onResult(uid, scale, dur, dateMs, mux, wrt)
    }

    private fun parseTracksSection(
        buf: ByteArray,
        start: Int,
        end: Int,
        out: MutableList<ParsedTrackEntry>
    ) {
        var p = start
        while (p < end - 1) {
            val el = readEbmlElem(buf, p, end) ?: break
            val elEnd = min(end.toLong(), el.dataOffset + el.size).toInt()
            if (el.id == ID_TRACK_ENTRY) {
                parseSingleTrackEntry(buf, el.dataOffset, elEnd)?.let { out += it }
            }
            if (elEnd <= p) break
            p = elEnd
        }
    }

    private fun parseSingleTrackEntry(buf: ByteArray, start: Int, end: Int): ParsedTrackEntry? {
        var num = 0
        var trackUid = 0L
        var type = 0
        var codecId = ""
        var name = ""
        var lang = ""
        var langIetf = ""
        var isDef = true
        var isForced = false
        var defDurNs = 0L
        var codecPrivate: ByteArray? = null

        var w = 0
        var h = 0
        var dw = 0
        var dh = 0
        var bitDepth = 0
        var colorRange = ""
        var colorPrimaries = ""
        var transfer = ""
        var matrix = ""
        var chroma = ""

        var ch = 0
        var sr = 0

        var p = start
        while (p < end - 1) {
            val el = readEbmlElem(buf, p, end) ?: break
            val elEnd = min(end.toLong(), el.dataOffset + el.size).toInt()
            when (el.id) {
                ID_TRACK_NUMBER -> num = readUInt(buf, el.dataOffset, elEnd).toInt()
                ID_TRACK_UID -> trackUid = readUInt(buf, el.dataOffset, elEnd)
                ID_TRACK_TYPE -> type = readUInt(buf, el.dataOffset, elEnd).toInt()
                ID_FLAG_DEFAULT -> isDef = readUInt(buf, el.dataOffset, elEnd) != 0L
                ID_FLAG_FORCED -> isForced = readUInt(buf, el.dataOffset, elEnd) != 0L
                ID_DEFAULT_DURATION -> defDurNs = readUInt(buf, el.dataOffset, elEnd)
                ID_NAME -> name = readUtf8(buf, el.dataOffset, elEnd)
                ID_LANGUAGE -> lang = readUtf8(buf, el.dataOffset, elEnd)
                ID_LANGUAGE_IETF -> langIetf = readUtf8(buf, el.dataOffset, elEnd)
                ID_CODEC_ID -> codecId = readUtf8(buf, el.dataOffset, elEnd)
                ID_CODEC_PRIVATE -> if (elEnd > el.dataOffset && (elEnd - el.dataOffset) <= 8192) {
                    codecPrivate = buf.copyOfRange(el.dataOffset, elEnd)
                }
                ID_VIDEO -> {
                    var vp = el.dataOffset
                    while (vp < elEnd - 1) {
                        val vel = readEbmlElem(buf, vp, elEnd) ?: break
                        val vEnd = min(elEnd.toLong(), vel.dataOffset + vel.size).toInt()
                        when (vel.id) {
                            ID_PIXEL_WIDTH -> w = readUInt(buf, vel.dataOffset, vEnd).toInt()
                            ID_PIXEL_HEIGHT -> h = readUInt(buf, vel.dataOffset, vEnd).toInt()
                            ID_DISPLAY_WIDTH -> dw = readUInt(buf, vel.dataOffset, vEnd).toInt()
                            ID_DISPLAY_HEIGHT -> dh = readUInt(buf, vel.dataOffset, vEnd).toInt()
                            ID_COLOUR -> {
                                var cp = vel.dataOffset
                                while (cp < vEnd - 1) {
                                    val cel = readEbmlElem(buf, cp, vEnd) ?: break
                                    val cEnd = min(vEnd.toLong(), cel.dataOffset + cel.size).toInt()
                                    when (cel.id) {
                                        ID_BITS_PER_CHANNEL -> bitDepth = readUInt(buf, cel.dataOffset, cEnd).toInt()
                                        ID_COLOR_RANGE -> colorRange = mapEbmlColorRange(readUInt(buf, cel.dataOffset, cEnd).toInt())
                                        ID_COLOR_PRIMARIES -> colorPrimaries = mapEbmlPrimaries(readUInt(buf, cel.dataOffset, cEnd).toInt())
                                        ID_COLOR_TRANSFER -> transfer = mapEbmlTransfer(readUInt(buf, cel.dataOffset, cEnd).toInt())
                                        ID_MATRIX_COEFF -> matrix = mapEbmlMatrix(readUInt(buf, cel.dataOffset, cEnd).toInt())
                                        ID_CHROMA_HORZ, ID_CHROMA_VERT -> if (chroma.isEmpty()) chroma = "4:2:0"
                                    }
                                    if (cEnd <= cp) break
                                    cp = cEnd
                                }
                            }
                        }
                        if (vEnd <= vp) break
                        vp = vEnd
                    }
                }
                ID_AUDIO -> {
                    var ap = el.dataOffset
                    while (ap < elEnd - 1) {
                        val ael = readEbmlElem(buf, ap, elEnd) ?: break
                        val aEnd = min(elEnd.toLong(), ael.dataOffset + ael.size).toInt()
                        when (ael.id) {
                            ID_CHANNELS -> ch = readUInt(buf, ael.dataOffset, aEnd).toInt()
                            ID_SAMPLING_FREQ -> sr = readFloat(buf, ael.dataOffset, aEnd).toInt()
                            ID_AUDIO_BIT_DEPTH -> if (bitDepth == 0) bitDepth = readUInt(buf, ael.dataOffset, aEnd).toInt()
                        }
                        if (aEnd <= ap) break
                        ap = aEnd
                    }
                }
            }
            if (elEnd <= p) break
            p = elEnd
        }

        if (type == 0) return null
        val fps = if (defDurNs > 0L) (1_000_000_000.0 / defDurNs.toDouble()).toFloat() else 0f
        var profile = ""
        var level = ""
        var cabac = ""
        var refFrames = ""
        if (codecPrivate != null) {
            if (codecId.contains("AVC", ignoreCase = true) && codecPrivate.size >= 4 && codecPrivate[0] == 1.toByte()) {
                val pCode = codecPrivate[1].toInt() and 0xFF
                val compat = codecPrivate[2].toInt() and 0xFF
                val lvlCode = codecPrivate[3].toInt() and 0xFF
                profile = avcProfileName(pCode, compat, lvlCode)
                level = formatLevel(lvlCode)
                if (pCode != 66) cabac = "Yes"
                if (bitDepth == 0) bitDepth = if (pCode == 110) 10 else 8
            } else if (codecId.contains("HEVC", ignoreCase = true) && codecPrivate.size >= 19) {
                val pSpace = (codecPrivate[1].toInt() ushr 6) and 0x03
                val pIdc = codecPrivate[1].toInt() and 0x1F
                val lvlCode = codecPrivate[12].toInt() and 0xFF
                val lumaDepthMinus8 = codecPrivate[17].toInt() and 0x07
                if (bitDepth == 0) bitDepth = (8 + lumaDepthMinus8).coerceIn(8, 12)
                profile = if (pIdc == 2) "Main 10@${formatHevcLevel(lvlCode)}" else "Main@${formatHevcLevel(lvlCode)}"
                level = formatHevcLevel(lvlCode)
            }
        }

        return ParsedTrackEntry(
            number = num,
            trackType = type,
            codecId = codecId,
            name = name,
            language = langIetf.ifBlank { lang },
            isDefault = isDef,
            isForced = isForced,
            width = w,
            height = h,
            displayWidth = dw,
            displayHeight = dh,
            bitDepth = bitDepth,
            frameRate = fps,
            channels = ch,
            sampleRate = sr,
            trackUid = trackUid,
            colorRange = colorRange,
            colorPrimaries = colorPrimaries,
            transferCharacteristics = transfer,
            matrixCoefficients = matrix,
            chromaSubsampling = chroma,
            profile = profile,
            level = level,
            cabac = cabac,
            refFrames = refFrames
        )
    }

    private fun parseChaptersSection(
        buf: ByteArray,
        start: Int,
        end: Int,
        out: MutableList<ChapterInfoItem>
    ) {
        var p = start
        while (p < end - 1) {
            val el = readEbmlElem(buf, p, end) ?: break
            val elEnd = min(end.toLong(), el.dataOffset + el.size).toInt()
            if (el.id == ID_EDITION_ENTRY) {
                var ep = el.dataOffset
                while (ep < elEnd - 1) {
                    val cel = readEbmlElem(buf, ep, elEnd) ?: break
                    val cEnd = min(elEnd.toLong(), cel.dataOffset + cel.size).toInt()
                    if (cel.id == ID_CHAPTER_ATOM) {
                        var timeNs = -1L
                        var title = ""
                        var ap = cel.dataOffset
                        while (ap < cEnd - 1) {
                            val ael = readEbmlElem(buf, ap, cEnd) ?: break
                            val aEnd = min(cEnd.toLong(), ael.dataOffset + ael.size).toInt()
                            when (ael.id) {
                                ID_CHAPTER_TIME_START -> timeNs = readUInt(buf, ael.dataOffset, aEnd)
                                ID_CHAPTER_DISPLAY -> {
                                    var dp = ael.dataOffset
                                    while (dp < aEnd - 1) {
                                        val del = readEbmlElem(buf, dp, aEnd) ?: break
                                        val dEnd = min(aEnd.toLong(), del.dataOffset + del.size).toInt()
                                        if (del.id == ID_CHAPTER_STRING && title.isBlank()) {
                                            title = readUtf8(buf, del.dataOffset, dEnd)
                                        }
                                        if (dEnd <= dp) break
                                        dp = dEnd
                                    }
                                }
                            }
                            if (aEnd <= ap) break
                            ap = aEnd
                        }
                        if (timeNs >= 0L) {
                            val startMs = timeNs / 1_000_000L
                            out += ChapterInfoItem(
                                index = out.size,
                                title = title.ifBlank { "Chapter ${out.size + 1}" },
                                startMs = startMs
                            )
                        }
                    }
                    if (cEnd <= ep) break
                    ep = cEnd
                }
            }
            if (elEnd <= p) break
            p = elEnd
        }
    }

    private fun extractX264SeiFromBuffer(buf: ByteArray): Pair<String, String>? {
        val text = String(buf, 0, min(buf.size, 384 * 1024), StandardCharsets.ISO_8859_1)
        val idx = text.indexOf("x264 - core ")
        if (idx >= 0) {
            val end = text.indexOf('\u0000', idx).let { if (it < 0) min(text.length, idx + 900) else it }
            val full = text.substring(idx, end).trim()
            val lib = full.substringBefore(" - H.264").trim().ifBlank { "x264" }
            val settings = full.substringAfter("options:", "").trim()
            return lib to settings
        }
        val x265Idx = text.indexOf("x265 (")
        if (x265Idx >= 0) {
            val end = text.indexOf('\u0000', x265Idx).let { if (it < 0) min(text.length, x265Idx + 900) else it }
            val full = text.substring(x265Idx, end).trim()
            val lib = full.substringBefore("options:").trim().ifBlank { "x265" }
            val settings = full.substringAfter("options:", "").trim()
            return lib to settings
        }
        return null
    }

    // ──────────────────────────────────────────────────────────────────────────
    // ISO-BMFF / MP4 Box Parser (mvhd / hdlr / mdhd / colr / tkhd)
    // ──────────────────────────────────────────────────────────────────────────

    private fun parseMp4Buffer(
        head: ByteArray,
        seekFn: ((Long, Int) -> ByteArray?)?,
        totalSize: Long
    ): ParsedContainerInfo {
        var pos = 0L
        var moovBytes: ByteArray? = null
        while (pos < head.size - 8) {
            val box = readMp4BoxHeader(head, pos.toInt()) ?: break
            val bSize = if (box.size == 1L && pos + 16 <= head.size) {
                ByteBuffer.wrap(head, (pos + 8).toInt(), 8).long
            } else box.size
            if (bSize < 8L) break
            if (box.type == "moov") {
                val end = min(head.size.toLong(), pos + bSize).toInt()
                moovBytes = if (pos + bSize <= head.size) {
                    head.copyOfRange(pos.toInt(), end)
                } else {
                    seekFn?.invoke(pos, min(bSize, 4L * 1024L * 1024L).toInt())
                }
                break
            }
            if (pos + bSize > head.size && seekFn != null && pos + bSize < totalSize) {
                pos += bSize
                // Jump across mdat to find trailing moov!
                var jumpPos = pos
                var hops = 0
                while (jumpPos + 8 < totalSize && hops < 16) {
                    val hdr = seekFn(jumpPos, 16) ?: break
                    val jBox = readMp4BoxHeader(hdr, 0) ?: break
                    val jSize = if (jBox.size == 1L && hdr.size >= 16) ByteBuffer.wrap(hdr, 8, 8).long else jBox.size
                    if (jSize < 8L) break
                    if (jBox.type == "moov") {
                        moovBytes = seekFn(jumpPos, min(jSize, 4L * 1024L * 1024L).toInt())
                        break
                    }
                    jumpPos += jSize
                    hops++
                }
                break
            }
            pos += bSize
        }

        if (moovBytes == null || moovBytes.size < 16) {
            return ParsedContainerInfo(formatName = "MPEG-4")
        }

        var durationMs = 0L
        val tracks = mutableListOf<ParsedTrackEntry>()
        var trackIndex = 1
        var p = 8
        while (p <= moovBytes.size - 8) {
            val box = readMp4BoxHeader(moovBytes, p) ?: break
            val end = min(moovBytes.size.toLong(), p + box.size).toInt()
            if (box.size < 8L) break
            when (box.type) {
                "mvhd" -> durationMs = parseMp4MvhdDuration(moovBytes, p + 8, end)
                "trak" -> parseMp4Trak(moovBytes, p + 8, end, trackIndex++)?.let { tracks += it }
            }
            if (end <= p) break
            p = end
        }
        return ParsedContainerInfo(
            formatName = "MPEG-4",
            durationMs = durationMs,
            tracks = tracks
        )
    }

    private data class Mp4Box(val size: Long, val type: String)

    private fun readMp4BoxHeader(buf: ByteArray, offset: Int): Mp4Box? {
        if (offset + 8 > buf.size) return null
        val size = ByteBuffer.wrap(buf, offset, 4).int.toLong() and 0xFFFFFFFFL
        val type = String(buf, offset + 4, 4, StandardCharsets.US_ASCII)
        return Mp4Box(size, type)
    }

    private fun parseMp4MvhdDuration(buf: ByteArray, start: Int, end: Int): Long {
        if (start + 20 > end) return 0L
        val version = buf[start].toInt() and 0xFF
        return if (version == 0 && start + 20 <= end) {
            val scale = ByteBuffer.wrap(buf, start + 12, 4).int.toLong() and 0xFFFFFFFFL
            val dur = ByteBuffer.wrap(buf, start + 16, 4).int.toLong() and 0xFFFFFFFFL
            if (scale > 0L) (dur * 1000L) / scale else 0L
        } else if (version == 1 && start + 32 <= end) {
            val scale = ByteBuffer.wrap(buf, start + 20, 4).int.toLong() and 0xFFFFFFFFL
            val dur = ByteBuffer.wrap(buf, start + 24, 8).long
            if (scale > 0L) (dur * 1000L) / scale else 0L
        } else 0L
    }

    private fun parseMp4Trak(buf: ByteArray, start: Int, end: Int, number: Int): ParsedTrackEntry? {
        var w = 0
        var h = 0
        var handlerType = ""
        var codecFourCc = ""
        var sampleRate = 0
        var ch = 0
        var bitrateBps = 0L
        var lang = ""

        fun scan(s: Int, e: Int, depth: Int) {
            if (depth > 4) return
            var p = s
            while (p <= e - 8) {
                val b = readMp4BoxHeader(buf, p) ?: break
                val bEnd = min(e.toLong(), p + b.size).toInt()
                if (b.size < 8L) break
                when (b.type) {
                    "mdia", "minf", "stbl" -> scan(p + 8, bEnd, depth + 1)
                    "tkhd" -> if (p + 8 + 84 <= bEnd) {
                        val ver = buf[p + 8].toInt() and 0xFF
                        val off = if (ver == 1) p + 8 + 88 else p + 8 + 76
                        if (off + 8 <= bEnd) {
                            val rawW = (ByteBuffer.wrap(buf, off, 4).int ushr 16) and 0xFFFF
                            val rawH = (ByteBuffer.wrap(buf, off + 4, 4).int ushr 16) and 0xFFFF
                            if (rawW > 0) w = rawW
                            if (rawH > 0) h = rawH
                        }
                    }
                    "mdhd" -> if (p + 8 + 24 <= bEnd) {
                        val ver = buf[p + 8].toInt() and 0xFF
                        val langOff = if (ver == 1) p + 8 + 32 else p + 8 + 20
                        if (langOff + 2 <= bEnd) {
                            val packedLang = ByteBuffer.wrap(buf, langOff, 2).short.toInt() and 0x7FFF
                            if (packedLang > 0) {
                                val c1 = ((packedLang ushr 10) and 0x1F) + 0x60
                                val c2 = ((packedLang ushr 5) and 0x1F) + 0x60
                                val c3 = (packedLang and 0x1F) + 0x60
                                val iso = "${c1.toChar()}${c2.toChar()}${c3.toChar()}"
                                if (iso != "und") lang = iso
                            }
                        }
                    }
                    "hdlr" -> if (p + 8 + 12 <= bEnd) {
                        handlerType = String(buf, p + 8 + 8, 4, StandardCharsets.US_ASCII)
                    }
                    "stsd" -> if (p + 8 + 16 <= bEnd) {
                        val entryStart = p + 16
                        val entryBox = readMp4BoxHeader(buf, entryStart)
                        val entryEnd = if (entryBox != null && entryBox.size >= 8L) {
                            min(bEnd.toLong(), entryStart + entryBox.size).toInt()
                        } else bEnd
                        codecFourCc = String(buf, entryStart + 4, 4, StandardCharsets.US_ASCII)
                        if (handlerType == "soun" && p + 8 + 44 <= entryEnd) {
                            // ISO-BMFF AudioSampleEntry:
                            // +24 (p+32): version(2), +26: revision(2), +28: vendor(4),
                            // +32 (p+40): channelCount(2), +34 (p+42): sampleSize(2),
                            // +36 (p+44): preDefined/reserved(4), +40 (p+48): sampleRate 16.16 fixed
                            val soundVer = ByteBuffer.wrap(buf, p + 8 + 24, 2).short.toInt() and 0xFFFF
                            if (soundVer == 2 && p + 8 + 64 <= entryEnd) {
                                val srBits = ByteBuffer.wrap(buf, p + 8 + 48, 8).long
                                val srDouble = Double.fromBits(srBits)
                                if (srDouble > 0.0 && srDouble < 1_000_000.0) {
                                    sampleRate = srDouble.toInt()
                                }
                                ch = ByteBuffer.wrap(buf, p + 8 + 56, 4).int.coerceAtLeast(0)
                            } else {
                                ch = ByteBuffer.wrap(buf, p + 8 + 32, 2).short.toInt() and 0xFFFF
                                sampleRate = (ByteBuffer.wrap(buf, p + 8 + 40, 4).int ushr 16) and 0xFFFF
                            }
                            val childStart = when (soundVer) {
                                1 -> p + 8 + 44 + 16
                                2 -> p + 8 + 64
                                else -> p + 8 + 44
                            }
                            if (childStart + 8 <= entryEnd) {
                                bitrateBps = extractMp4EsdsBitrate(buf, childStart, entryEnd)
                            }
                        }
                    }
                }
                if (bEnd <= p) break
                p = bEnd
            }
        }
        scan(start, end, 0)

        val tType = when (handlerType) {
            "vide" -> 1
            "soun" -> 2
            "sbtl", "text", "subt" -> 17
            else -> return null
        }
        return ParsedTrackEntry(
            number = number,
            trackType = tType,
            codecId = codecFourCc,
            language = lang,
            width = w,
            height = h,
            channels = ch,
            sampleRate = sampleRate,
            bitrateBps = bitrateBps
        )
    }

    internal fun parseMp4BytesForTest(data: ByteArray): ParsedContainerInfo =
        parseMp4Buffer(data, null, data.size.toLong())

    private fun extractMp4EsdsBitrate(buf: ByteArray, start: Int, end: Int): Long {
        var p = start
        while (p <= end - 12) {
            val box = readMp4BoxHeader(buf, p) ?: break
            if (box.size < 8L) break
            val bEnd = min(end.toLong(), p + box.size).toInt()
            if (box.type == "esds" && p + 12 < bEnd) {
                var pos = p + 12 // skip box header + version/flags
                while (pos + 2 < bEnd) {
                    val tag = buf[pos].toInt() and 0xFF
                    pos++
                    var size = 0
                    var lenBytes = 0
                    while (pos < bEnd && lenBytes < 4) {
                        val b = buf[pos].toInt() and 0xFF
                        pos++
                        lenBytes++
                        size = (size shl 7) or (b and 0x7F)
                        if ((b and 0x80) == 0) break
                    }
                    when (tag) {
                        0x03 -> { // ES_Descriptor: 2B ES_ID + 1B flags (+ optional fields)
                            if (pos + 3 > bEnd) return 0L
                            val flags = buf[pos + 2].toInt() and 0xFF
                            pos += 3
                            if ((flags and 0x80) != 0) pos += 2
                            if ((flags and 0x40) != 0 && pos < bEnd) {
                                val urlLen = buf[pos].toInt() and 0xFF
                                pos += 1 + urlLen
                            }
                            if ((flags and 0x20) != 0) pos += 2
                        }
                        0x04 -> { // DecoderConfigDescriptor: objectType(1) + streamType(1) + bufSize(3) + maxBitrate(4) + avgBitrate(4)
                            if (pos + 13 <= bEnd) {
                                val maxBr = ByteBuffer.wrap(buf, pos + 5, 4).int.toLong() and 0xFFFFFFFFL
                                val avgBr = ByteBuffer.wrap(buf, pos + 9, 4).int.toLong() and 0xFFFFFFFFL
                                return if (avgBr > 0L) avgBr else maxBr
                            }
                            return 0L
                        }
                        else -> {
                            if (size < 0 || size > bEnd - pos) return 0L
                            pos += size
                        }
                    }
                }
            }
            if (bEnd <= p) break
            p = bEnd
        }
        return 0L
    }

    private fun parseTagsSection(
        buf: ByteArray,
        start: Int,
        end: Int,
        outBitrates: MutableMap<Long, Long>
    ) {
        var p = start
        while (p < end - 1) {
            val tagEl = readEbmlElem(buf, p, end) ?: break
            val tagEnd = min(end.toLong(), tagEl.dataOffset + tagEl.size).toInt()
            if (tagEl.id == ID_TAG) {
                val targetUids = mutableListOf<Long>()
                var parsedBps = 0L
                var tp = tagEl.dataOffset
                while (tp < tagEnd - 1) {
                    val sub = readEbmlElem(buf, tp, tagEnd) ?: break
                    val subEnd = min(tagEnd.toLong(), sub.dataOffset + sub.size).toInt()
                    when (sub.id) {
                        ID_TAG_TARGETS -> {
                            var qp = sub.dataOffset
                            while (qp < subEnd - 1) {
                                val tel = readEbmlElem(buf, qp, subEnd) ?: break
                                val tEnd = min(subEnd.toLong(), tel.dataOffset + tel.size).toInt()
                                if (tel.id == ID_TAG_TRACK_UID) {
                                    targetUids += readUInt(buf, tel.dataOffset, tEnd)
                                }
                                if (tEnd <= qp) break
                                qp = tEnd
                            }
                        }
                        ID_SIMPLE_TAG -> {
                            var name = ""
                            var value = ""
                            var sp = sub.dataOffset
                            while (sp < subEnd - 1) {
                                val sel = readEbmlElem(buf, sp, subEnd) ?: break
                                val sEnd = min(subEnd.toLong(), sel.dataOffset + sel.size).toInt()
                                when (sel.id) {
                                    ID_TAG_NAME -> name = readUtf8(buf, sel.dataOffset, sEnd)
                                    ID_TAG_STRING -> value = readUtf8(buf, sel.dataOffset, sEnd)
                                }
                                if (sEnd <= sp) break
                                sp = sEnd
                            }
                            if (name.equals("BPS", ignoreCase = true) ||
                                name.equals("BPS-eng", ignoreCase = true)
                            ) {
                                value.trim().toLongOrNull()?.let { if (it > 0L) parsedBps = it }
                            }
                        }
                    }
                    if (subEnd <= tp) break
                    tp = subEnd
                }
                if (parsedBps > 0L && targetUids.isNotEmpty()) {
                    targetUids.forEach { uid ->
                        if (uid != 0L && !outBitrates.containsKey(uid)) {
                            outBitrates[uid] = parsedBps
                        }
                    }
                }
            }
            if (tagEnd <= p) break
            p = tagEnd
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Low-Level EBML Primitive Readers
    // ──────────────────────────────────────────────────────────────────────────

    private data class EbmlElem(val id: Long, val size: Long, val dataOffset: Int)

    private fun readEbmlElem(buf: ByteArray, offset: Int, limit: Int): EbmlElem? {
        if (offset >= limit) return null
        var p = offset
        val firstId = buf[p].toInt() and 0xFF
        if (firstId == 0) return null
        var idLen = 1
        var mask = 0x80
        while (idLen <= 4 && (firstId and mask) == 0) {
            idLen++
            mask = mask ushr 1
        }
        if (idLen > 4 || p + idLen > limit) return null
        var id = 0L
        for (i in 0 until idLen) {
            id = (id shl 8) or (buf[p + i].toInt() and 0xFF).toLong()
        }
        p += idLen
        if (p >= limit) return null

        val firstSz = buf[p].toInt() and 0xFF
        var szLen = 1
        var szMask = 0x80
        while (szLen <= 8 && (firstSz and szMask) == 0) {
            szLen++
            szMask = szMask ushr 1
        }
        if (szLen > 8 || p + szLen > limit) return null
        var sz = (firstSz and (szMask - 1)).toLong()
        var allOnes = sz == (szMask - 1).toLong()
        for (i in 1 until szLen) {
            val b = buf[p + i].toInt() and 0xFF
            if (b != 0xFF) allOnes = false
            sz = (sz shl 8) or b.toLong()
        }
        val finalSize = if (allOnes) Long.MAX_VALUE else sz
        return EbmlElem(id, finalSize, p + szLen)
    }

    private fun readUInt(buf: ByteArray, start: Int, end: Int): Long {
        var v = 0L
        for (i in start until end) {
            v = (v shl 8) or (buf[i].toInt() and 0xFF).toLong()
        }
        return v
    }

    private fun readFloat(buf: ByteArray, start: Int, end: Int): Double {
        return when (end - start) {
            4 -> ByteBuffer.wrap(buf, start, 4).float.toDouble()
            8 -> ByteBuffer.wrap(buf, start, 8).double
            else -> 0.0
        }
    }

    private fun readUtf8(buf: ByteArray, start: Int, end: Int): String {
        var realEnd = end
        while (realEnd > start && buf[realEnd - 1] == 0.toByte()) realEnd--
        return if (realEnd <= start) "" else String(buf, start, realEnd - start, StandardCharsets.UTF_8).trim()
    }

    private fun avcProfileName(profileIdc: Int, compat: Int, levelIdc: Int): String {
        val name = when (profileIdc) {
            66 -> if ((compat and 0x40) != 0) "Constrained Baseline" else "Baseline"
            77 -> "Main"
            88 -> "Extended"
            100 -> "High"
            110 -> "High 10"
            122 -> "High 4:2:2"
            244 -> "High 4:4:4 Predictive"
            else -> "Profile $profileIdc"
        }
        return "$name@${formatLevel(levelIdc)}"
    }

    private fun formatLevel(levelIdc: Int): String {
        val major = levelIdc / 10
        val minor = levelIdc % 10
        return if (minor == 0) "L$major" else "L$major.$minor"
    }

    private fun formatHevcLevel(generalLevelIdc: Int): String {
        val lvl = generalLevelIdc / 30.0
        val major = lvl.toInt()
        val tenths = ((lvl - major) * 10.0 + 0.01).toInt()
        return if (tenths == 0) "L$major" else "L$major.$tenths"
    }

    private fun mapEbmlColorRange(v: Int): String = when (v) {
        1 -> "Limited"
        2 -> "Full"
        else -> ""
    }

    private fun mapEbmlPrimaries(v: Int): String = when (v) {
        1 -> "BT.709"
        4, 5 -> "BT.601 PAL"
        6 -> "BT.601 NTSC"
        9 -> "BT.2020"
        11, 12 -> "DCI-P3"
        else -> if (v > 0) "Code $v" else ""
    }

    private fun mapEbmlTransfer(v: Int): String = when (v) {
        1 -> "BT.709"
        6 -> "BT.601"
        13 -> "sRGB"
        14 -> "BT.2020 (10-bit)"
        15 -> "BT.2020 (12-bit)"
        16 -> "PQ (ST 2084)"
        18 -> "HLG"
        else -> if (v > 0) "Code $v" else ""
    }

    private fun mapEbmlMatrix(v: Int): String = when (v) {
        1 -> "BT.709"
        5, 6 -> "BT.601"
        9, 10 -> "BT.2020"
        else -> if (v > 0) "Code $v" else ""
    }
}
