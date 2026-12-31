package com.cmstudio.player.net

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaLibraryInfo
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.cmstudio.player.ui.network.NetworkPlaybackHeaders
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlin.math.min

internal object MpvxHttpHeaderHelper {
    fun buildRangeHeader(position: Long, length: Long): String? {
        if (position == 0L && length == C.LENGTH_UNSET.toLong()) return null
        val start = position.coerceAtLeast(0L)
        return if (length != C.LENGTH_UNSET.toLong() && length > 0L) {
            "bytes=$start-${start + length - 1L}"
        } else {
            "bytes=$start-"
        }
    }

    fun mergeHeaders(
        factoryDefaults: Map<String, String>,
        perUriDynamic: Map<String, String>,
        instanceProps: Map<String, String>,
        dataSpecHeaders: Map<String, String>,
        defaultUserAgent: String
    ): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        fun putCaseInsensitive(src: Map<String, String>) {
            src.forEach { (rawK, rawV) ->
                val k = rawK.trim()
                val v = rawV.replace(Regex("[\\r\\n]+"), " ").trim()
                if (k.isNotEmpty() && v.isNotEmpty()) {
                    val existingKey = merged.keys.firstOrNull { it.equals(k, ignoreCase = true) }
                    if (existingKey != null && existingKey != k) merged.remove(existingKey)
                    merged[k] = v
                }
            }
        }
        putCaseInsensitive(factoryDefaults)
        putCaseInsensitive(perUriDynamic)
        putCaseInsensitive(instanceProps)
        putCaseInsensitive(dataSpecHeaders)
        if (merged.keys.none { it.equals("User-Agent", ignoreCase = true) } && defaultUserAgent.isNotBlank()) {
            merged["User-Agent"] = defaultUserAgent.trim()
        }
        return merged
    }
}

/**
 * Original Media3 [HttpDataSource] backed by OkHttp (HTTP/2 + HTTP/1.1 multiplexing, connection pooling,
 * cross-protocol redirects, fail-fast unseekable range guard, and per-URI dynamic header resolution).
 */
@UnstableApi
class MpvxOkHttpDataSource(
    private val callFactory: Call.Factory,
    private val userAgent: String = DEFAULT_USER_AGENT,
    private val defaultRequestProperties: HttpDataSource.RequestProperties? = null,
    private val perUriHeadersProvider: ((String) -> Map<String, String>)? = null,
    private val onResponseMetadata: ((url: String, contentType: String?, contentDisposition: String?) -> Unit)? = null
) : BaseDataSource(/* isNetwork = */ true), HttpDataSource {

    private val requestProperties = HttpDataSource.RequestProperties()
    private var dataSpec: DataSpec? = null
    private var response: Response? = null
    private var responseBody: ResponseBody? = null
    private var responseStream: InputStream? = null
    private var opened = false
    private var bytesToRead: Long = C.LENGTH_UNSET.toLong()
    private var bytesRead: Long = 0L

    override fun getUri(): Uri? =
        response?.request?.url?.toString()?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: dataSpec?.uri

    override fun getResponseCode(): Int = response?.code ?: -1

    override fun getResponseHeaders(): Map<String, List<String>> =
        response?.headers?.toMultimap() ?: Collections.emptyMap()

    override fun setRequestProperty(name: String, value: String) {
        requestProperties.set(name, value)
    }

    override fun clearRequestProperty(name: String) {
        requestProperties.remove(name)
    }

    override fun clearAllRequestProperties() {
        requestProperties.clear()
    }

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        bytesRead = 0L
        bytesToRead = C.LENGTH_UNSET.toLong()
        transferInitializing(dataSpec)

        val request = buildRequest(dataSpec)
        val activeCallFactory = if (
            com.cmstudio.player.torrent.MpvxTorrentEngine.isBuiltInStreamUrl(dataSpec.uri.toString())
        ) {
            sharedTorrentClient
        } else {
            callFactory
        }
        val executed: Response = try {
            activeCallFactory.newCall(request).execute()
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }
        response = executed
        val finalUrl = executed.request.url.toString()
        runCatching {
            onResponseMetadata?.invoke(
                finalUrl,
                executed.header("Content-Type"),
                executed.header("Content-Disposition")
            )
        }
        val body = executed.body
        responseBody = body
        responseStream = body.byteStream()

        val code = executed.code
        if (!executed.isSuccessful) {
            if (code == 416) {
                val contentRange = executed.headers["Content-Range"]
                val docSize = parseContentRangeSize(contentRange)
                if (dataSpec.position >= 0L && dataSpec.position == docSize) {
                    opened = true
                    transferStarted(dataSpec)
                    return 0L
                }
            }
            val errBody = runCatching {
                val src = body.source()
                src.request(64L * 1024L)
                val len = src.buffer.size.coerceAtMost(64L * 1024L)
                src.buffer.readByteArray(len)
            }.getOrDefault(ByteArray(0))
            closeConnectionQuietly()
            throw HttpDataSource.InvalidResponseCodeException(
                code,
                executed.message,
                null,
                executed.headers.toMultimap(),
                dataSpec,
                errBody
            )
        }

        // Fail fast if server ignored Range on a large seek offset (e.g. MP4 moov at EOF),
        // preventing ExoPlayer from reading gigabytes inside open() while frozen at 00:00.
        if (code == 200 && dataSpec.position > MAX_UNSEEKABLE_SKIP_BYTES) {
            closeConnectionQuietly()
            throw HttpDataSource.HttpDataSourceException(
                EOFException("Server ignored Range header at byte offset ${dataSpec.position}"),
                dataSpec,
                PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }

        val contentLen = body.contentLength()
        try {
            bytesToRead = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length
            } else if (code == 200 && dataSpec.position > 0L && contentLen >= 0L) {
                skipBytesInternal(dataSpec.position, dataSpec)
                (contentLen - dataSpec.position).coerceAtLeast(0L)
            } else if (contentLen >= 0L) {
                contentLen
            } else {
                C.LENGTH_UNSET.toLong()
            }

            if (code == 200 && dataSpec.position > 0L && contentLen < 0L) {
                skipBytesInternal(dataSpec.position, dataSpec)
            }
        } catch (e: IOException) {
            closeConnectionQuietly()
            if (e is HttpDataSource.HttpDataSourceException) throw e
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }

        opened = true
        transferStarted(dataSpec)
        return bytesToRead
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining <= 0L) return C.RESULT_END_OF_INPUT
        }
        val toRead = if (bytesToRead == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            min(length.toLong(), bytesToRead - bytesRead).toInt()
        }
        if (toRead <= 0) return C.RESULT_END_OF_INPUT

        val stream = responseStream ?: return C.RESULT_END_OF_INPUT
        val read = try {
            stream.read(buffer, offset, toRead)
        } catch (e: IOException) {
            closeConnectionQuietly()
            val spec = dataSpec ?: throw e
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                spec,
                HttpDataSource.HttpDataSourceException.TYPE_READ
            )
        }
        if (read == -1) {
            if (bytesToRead != C.LENGTH_UNSET.toLong() && bytesRead < bytesToRead) {
                closeConnectionQuietly()
                val spec = dataSpec ?: throw EOFException("Premature EOF at $bytesRead/$bytesToRead bytes")
                throw HttpDataSource.HttpDataSourceException.createForIOException(
                    EOFException("Premature EOF at $bytesRead/$bytesToRead bytes"),
                    spec,
                    HttpDataSource.HttpDataSourceException.TYPE_READ
                )
            }
            return C.RESULT_END_OF_INPUT
        }
        bytesRead += read
        bytesTransferred(read)
        return read
    }

    override fun close() {
        if (opened) {
            opened = false
            transferEnded()
        }
        closeConnectionQuietly()
        dataSpec = null
    }

    private fun buildRequest(dataSpec: DataSpec): Request {
        val urlStr = dataSpec.uri.toString()
        val dynamic = perUriHeadersProvider?.invoke(urlStr).orEmpty()
        val headersMap = MpvxHttpHeaderHelper.mergeHeaders(
            factoryDefaults = defaultRequestProperties?.snapshot.orEmpty(),
            perUriDynamic = dynamic,
            instanceProps = requestProperties.snapshot,
            dataSpecHeaders = dataSpec.httpRequestHeaders,
            defaultUserAgent = userAgent
        )

        val builder = Request.Builder().url(urlStr)
        val headersBuilder = Headers.Builder()
        if (!dataSpec.isFlagSet(DataSpec.FLAG_ALLOW_GZIP) &&
            headersMap.keys.none { it.equals("Accept-Encoding", ignoreCase = true) }
        ) {
            headersBuilder.add("Accept-Encoding", "identity")
        }
        headersMap.forEach { (k, v) ->
            runCatching { headersBuilder.addUnsafeNonAscii(k, v) }
        }
        if (headersMap.keys.none { it.equals("Range", ignoreCase = true) }) {
            MpvxHttpHeaderHelper.buildRangeHeader(dataSpec.position, dataSpec.length)?.let { range ->
                headersBuilder.add("Range", range)
            }
        }
        builder.headers(headersBuilder.build())

        val httpBody = dataSpec.httpBody
        val body = when {
            httpBody != null -> httpBody.toRequestBody("application/octet-stream".toMediaTypeOrNull())
            dataSpec.httpMethod == DataSpec.HTTP_METHOD_POST -> ByteArray(0).toRequestBody(null)
            else -> null
        }
        builder.method(dataSpec.httpMethodString, body)
        return builder.build()
    }

    private fun skipBytesInternal(bytesToSkip: Long, spec: DataSpec) {
        var remaining = bytesToSkip
        val stream = responseStream ?: return
        val scratch = ByteArray(8192)
        while (remaining > 0L) {
            if (Thread.interrupted()) {
                throw HttpDataSource.HttpDataSourceException(
                    InterruptedIOException(),
                    spec,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN
                )
            }
            val read = stream.read(scratch, 0, min(remaining, scratch.size.toLong()).toInt())
            if (read == -1) {
                throw HttpDataSource.HttpDataSourceException(
                    EOFException(),
                    spec,
                    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN
                )
            }
            remaining -= read
            bytesTransferred(read)
        }
    }

    private fun parseContentRangeSize(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        return contentRange.substringAfterLast('/', "").trim().toLongOrNull() ?: -1L
    }

    private fun closeConnectionQuietly() {
        runCatching { response?.close() }
        response = null
        responseBody = null
        responseStream = null
    }

    class Factory(
        private val callFactory: Call.Factory = sharedStreamingClient,
        private val userAgent: String = DEFAULT_USER_AGENT,
        private val perUriHeadersProvider: ((String) -> Map<String, String>)? = { url ->
            NetworkPlaybackHeaders.getHeadersForUrl(url)
        },
        private val onResponseMetadata: ((url: String, contentType: String?, contentDisposition: String?) -> Unit)? = null
    ) : HttpDataSource.BaseFactory() {
        override fun createDataSourceInternal(
            defaultRequestProperties: HttpDataSource.RequestProperties
        ): HttpDataSource {
            return MpvxOkHttpDataSource(
                callFactory = callFactory,
                userAgent = userAgent,
                defaultRequestProperties = defaultRequestProperties,
                perUriHeadersProvider = perUriHeadersProvider,
                onResponseMetadata = onResponseMetadata
            )
        }
    }

    companion object {
        internal const val MAX_UNSEEKABLE_SKIP_BYTES = 512L * 1024L
        val DEFAULT_USER_AGENT = "MPVXPlayer/${MediaLibraryInfo.VERSION_SLASHY}"

        val sharedStreamingClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(35, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .callTimeout(0, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .build()
        }

        // Dedicated long-timeout client for localhost built-in torrent loopback requests so even if
        // ExoPlayer was created before the torrent URI was assigned, heavy 2–3 GB+ pieces never abort early.
        val sharedTorrentClient: OkHttpClient by lazy {
            sharedStreamingClient.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(150, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(true)
                .build()
        }

        fun clientForTimeout(timeoutSec: Int): OkHttpClient {
            val safeSec = timeoutSec.coerceIn(15, 150).toLong()
            return sharedStreamingClient.newBuilder()
                .connectTimeout(minOf(30L, safeSec), TimeUnit.SECONDS)
                .readTimeout(maxOf(25L, safeSec), TimeUnit.SECONDS)
                .writeTimeout(minOf(60L, safeSec), TimeUnit.SECONDS)
                .build()
        }
    }
}
