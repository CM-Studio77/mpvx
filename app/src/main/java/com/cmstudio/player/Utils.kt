package com.cmstudio.player

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.UiModeManager
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.media.AudioManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.util.Rational
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import com.sigpwned.chardet4j.Chardet
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStreamWriter
import java.io.Reader
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.Locale

object Utils {

    const val TAG: String = "MPVXPlayer"

    const val FEATURE_FIRE_TV: String = "amazon.hardware.fire_tv"

    @JvmField
    val supportedExtensionsVideo: Array<String> = arrayOf("3gp", "m4v", "mkv", "mov", "mp4", "ts", "webm")

    @JvmField
    val supportedExtensionsSubtitle: Array<String> = arrayOf(
        "srt", "ssa", "ass", "vtt", "ttml", "dfxp", "xml",
        "smi", "sami", "mpl", "sub", "sup", "idx"
    )

    @JvmField
    val supportedMimeTypesVideo: Array<String> = arrayOf(
        MimeTypes.VIDEO_MATROSKA,
        MimeTypes.VIDEO_MP4,
        MimeTypes.VIDEO_WEBM,
        "video/quicktime",
        "video/mp2ts", // .ts, but also incompatible .m2ts
        MimeTypes.VIDEO_H263,
        "video/x-m4v" // .m4v from remote storages
    )

    @JvmField
    val supportedMimeTypesSubtitle: Array<String> = arrayOf(
        MimeTypes.APPLICATION_SUBRIP,
        MimeTypes.TEXT_SSA,
        MimeTypes.TEXT_VTT,
        MimeTypes.APPLICATION_TTML,
        "text/*",
        "application/octet-stream"
    )

    @JvmStatic
    fun dpToPx(dp: Int): Int {
        return (dp * Resources.getSystem().displayMetrics.density).toInt()
    }

    @JvmStatic
    fun pxToDp(px: Float): Float {
        return px / Resources.getSystem().displayMetrics.density
    }

    private const val MAX_IN_MEMORY_FILE_BYTES: Long = 16L * 1024L * 1024L
    const val DEFAULT_BOUNDED_TEXT_BYTES: Int = 4 * 1024 * 1024

    @JvmStatic
    @Throws(IOException::class)
    fun readFile(file: File): ByteArray {
        val declaredLen = file.length()
        if (declaredLen > MAX_IN_MEMORY_FILE_BYTES) {
            throw IOException("File exceeds ${MAX_IN_MEMORY_FILE_BYTES / (1024 * 1024)} MB in-memory safety limit")
        }
        val initialCap = if (declaredLen > 0L) declaredLen.coerceAtMost(65536L).toInt() else 8192
        FileInputStream(file).use { `in` ->
            val out = ByteArrayOutputStream(initialCap)
            val buffer = ByteArray(8192)
            var total = 0L
            var got: Int
            while (`in`.read(buffer).also { got = it } > 0) {
                total += got
                if (total > MAX_IN_MEMORY_FILE_BYTES) {
                    throw IOException("File exceeds ${MAX_IN_MEMORY_FILE_BYTES / (1024 * 1024)} MB in-memory safety limit")
                }
                out.write(buffer, 0, got)
            }
            return out.toByteArray()
        }
    }

    @JvmStatic
    @Throws(IOException::class)
    fun readTextBounded(input: InputStream, maxBytes: Int = DEFAULT_BOUNDED_TEXT_BYTES): String {
        val safeCap = maxBytes.coerceAtLeast(1024)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        var got: Int
        while (input.read(buffer).also { got = it } > 0) {
            total += got
            if (total > safeCap) {
                throw IOException("Text stream exceeds ${safeCap / 1024} KB safety limit")
            }
            out.write(buffer, 0, got)
        }
        return out.toString(StandardCharsets.UTF_8.name())
    }

    @JvmStatic
    @Throws(IOException::class)
    fun readFileTextBounded(file: File, maxBytes: Int = DEFAULT_BOUNDED_TEXT_BYTES): String {
        if (file.length() > maxBytes.toLong()) {
            throw IOException("File exceeds ${maxBytes / 1024} KB safety limit")
        }
        return FileInputStream(file).use { readTextBounded(it, maxBytes) }
    }

    @JvmStatic
    fun fileExists(context: Context?, uri: Uri?): Boolean {
        if (context == null || uri == null) {
            return false
        }
        val scheme = uri.scheme
        return if (ContentResolver.SCHEME_CONTENT == scheme) {
            try {
                context.contentResolver.openInputStream(uri)?.use { true } ?: false
            } catch (e: Exception) {
                false
            }
        } else {
            val path = if (ContentResolver.SCHEME_FILE == scheme) uri.path else uri.toString()
            if (path.isNullOrEmpty()) {
                return false
            }
            val file = File(path)
            file.exists()
        }
    }

    @JvmStatic
    @JvmOverloads
    fun getFileName(context: Context?, uri: Uri?, keepExtension: Boolean = true): String {
        if (uri == null) return ""
        var result: String? = null
        try {
            if (ContentResolver.SCHEME_CONTENT == uri.scheme && context != null) {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val columnIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (columnIndex > -1) {
                            result = cursor.getString(columnIndex)
                        }
                    }
                }
            }
            if (result == null) {
                result = uri.lastPathSegment
                if (result == null) {
                    result = uri.path
                }
                result?.let {
                    val cut = it.lastIndexOf('/')
                    if (cut != -1) {
                        result = it.substring(cut + 1)
                    }
                }
            }
            if (result != null && !keepExtension) {
                val dot = result!!.lastIndexOf(".")
                if (dot > 0) {
                    result = result!!.substring(0, dot)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, e)
        }
        return result ?: ""
    }

    @JvmStatic
    fun isVolumeMax(audioManager: AudioManager?): Boolean {
        if (audioManager == null) return false
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    }

    @JvmStatic
    fun isVolumeMin(audioManager: AudioManager?): Boolean {
        if (audioManager == null) return false
        val min = if (Build.VERSION.SDK_INT >= 28) audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC) else 0
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == min
    }

    enum class Orientation(val value: Int, val description: Int) {
        LANDSCAPE(0, R.string.video_orientation_landscape),
        PORTRAIT(4, R.string.video_orientation_portrait),
        // SENSOR ignores the system rotation lock on purpose
        SENSOR(3, R.string.video_orientation_sensor);

        companion object {
            @JvmStatic
            fun fromValue(value: Int): Orientation {
                return when (value) {
                    4 -> PORTRAIT
                    1, 3 -> SENSOR
                    else -> LANDSCAPE
                }
            }
        }
    }

    @JvmStatic
    @SuppressLint("SourceLockedOrientationActivity")
    fun setOrientation(activity: Activity, orientation: Orientation) {
        when (orientation) {
            Orientation.PORTRAIT -> activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
            Orientation.SENSOR -> activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
            Orientation.LANDSCAPE -> activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
        }
    }

    @JvmStatic
    fun getNextOrientation(orientation: Orientation): Orientation {
        return when (orientation) {
            Orientation.LANDSCAPE -> Orientation.PORTRAIT
            Orientation.PORTRAIT -> Orientation.SENSOR
            Orientation.SENSOR -> Orientation.LANDSCAPE
        }
    }

    @JvmStatic
    fun isRotated(format: Format): Boolean {
        return format.rotationDegrees == 90 || format.rotationDegrees == 270
    }

    @JvmStatic
    fun isPortrait(format: Format): Boolean {
        return if (isRotated(format)) {
            format.width > format.height
        } else {
            format.height > format.width
        }
    }

    @JvmStatic
    fun getRational(format: Format): Rational {
        return if (isRotated(format)) {
            Rational(format.height, format.width)
        } else {
            Rational(format.width, format.height)
        }
    }

    @JvmStatic
    fun formatMilis(time: Long): String {
        val totalSeconds = Math.abs((time / 1000).toInt())
        val seconds = totalSeconds % 60
        val minutes = totalSeconds % 3600 / 60
        val hours = totalSeconds / 3600

        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
    }

    @JvmStatic
    fun formatMilisSign(time: Long): String {
        return if (time in -999..999) {
            formatMilis(time)
        } else {
            (if (time < 0) "−" else "+") + formatMilis(time)
        }
    }

    @JvmStatic
    fun log(text: String) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, text)
        }
    }

    @JvmStatic
    fun setViewMargins(view: View?, marginLeft: Int, marginTop: Int, marginRight: Int, marginBottom: Int) {
        if (view == null) return
        val layoutParams = view.layoutParams
        if (layoutParams is ViewGroup.MarginLayoutParams) {
            layoutParams.setMargins(marginLeft, marginTop, marginRight, marginBottom)
            view.layoutParams = layoutParams
        }
    }

    @JvmStatic
    fun setViewParams(
        view: View?,
        paddingLeft: Int, paddingTop: Int, paddingRight: Int, paddingBottom: Int,
        marginLeft: Int, marginTop: Int, marginRight: Int, marginBottom: Int
    ) {
        if (view == null) return
        view.setPadding(paddingLeft, paddingTop, paddingRight, paddingBottom)
        setViewMargins(view, marginLeft, marginTop, marginRight, marginBottom)
    }

    @JvmStatic
    fun isDeletable(context: Context?, uri: Uri?): Boolean {
        if (context == null || uri == null) return false
        try {
            if (ContentResolver.SCHEME_CONTENT == uri.scheme) {
                context.contentResolver.query(
                    uri,
                    arrayOf(DocumentsContract.Document.COLUMN_FLAGS),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val columnIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
                        if (columnIndex > -1) {
                            val flags = cursor.getInt(columnIndex)
                            return (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) == DocumentsContract.Document.FLAG_SUPPORTS_DELETE
                        }
                    }
                }
            } else if (ContentResolver.SCHEME_FILE == uri.scheme) {
                if (Build.VERSION.SDK_INT >= 23) {
                    val hasPermission = context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                    if (!hasPermission) return false
                }
                val ssp = uri.schemeSpecificPart
                if (ssp.isNullOrEmpty()) return false
                val file = File(ssp)
                return file.canWrite()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return false
    }

    @JvmStatic
    fun safeSideInset(systemLeft: Int, systemRight: Int, cutoutLeft: Int, cutoutRight: Int): Int {
        val left = Math.max(systemLeft, cutoutLeft)
        val right = Math.max(systemRight, cutoutRight)
        return Math.max(Math.max(left, right), 0)
    }

    @JvmStatic
    fun isSupportedNetworkUri(uri: Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme ?: return false
        return scheme.startsWith("http") || scheme == "rtsp"
    }

    @JvmStatic
    fun isLocal(uri: Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme ?: return true
        return "file".equalsIgnoreCase(scheme) || "content".equalsIgnoreCase(scheme)
    }

    @JvmStatic
    fun resolvePlayableUriForMpv(context: Context?, uri: Uri?): String? {
        if (uri == null) return null
        val scheme = uri.scheme
        if (scheme == null || "file".equalsIgnoreCase(scheme)) {
            val path = uri.path
            return path ?: uri.toString()
        }
        if (!"content".equalsIgnoreCase(scheme)) {
            return uri.toString()
        }
        // Strategy 1: Attempt to extract direct local filesystem path
        try {
            val decoded = Uri.decode(uri.toString())
            val prefixes = arrayOf("/storage/emulated/", "/storage/", "/sdcard/")
            for (prefix in prefixes) {
                val index = decoded.indexOf(prefix)
                if (index != -1) {
                    var candidate = decoded.substring(index)
                    val queryIndex = candidate.indexOf('?')
                    if (queryIndex != -1) candidate = candidate.substring(0, queryIndex)
                    val hashIndex = candidate.indexOf('#')
                    if (hashIndex != -1) candidate = candidate.substring(0, hashIndex)
                    val file = File(candidate)
                    if (file.canRead()) {
                        return candidate
                    }
                }
            }
        } catch (ignored: Exception) {}

        // Strategy 2: Query MediaStore DATA column
        val resolverCtx = context?.applicationContext ?: context
        if (resolverCtx != null) {
            try {
                resolverCtx.contentResolver.query(
                    uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val col = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                        if (col != -1) {
                            val data = cursor.getString(col)
                            if (!data.isNullOrEmpty() && File(data).canRead()) {
                                return data
                            }
                        }
                    }
                }
            } catch (ignored: Exception) {}

            // Strategy 3: Open file descriptor and pass as fd:// for native libmpv
            try {
                val pfd = resolverCtx.contentResolver.openFileDescriptor(uri, "r")
                if (pfd != null) {
                    val fd = pfd.detachFd()
                    return "fd://$fd"
                }
            } catch (e: Exception) {
                log("resolvePlayableUriForMpv fallback failed: $e")
            }
        }

        return uri.toString()
    }

    @JvmStatic
    fun parseDetachedFd(uriOrPath: String?): Int {
        if (uriOrPath == null) return -1
        val trimmed = uriOrPath.trim()
        if (trimmed.length <= 5 || !trimmed.regionMatches(0, "fd://", 0, 5, ignoreCase = true)) {
            return -1
        }
        val digits = trimmed.substring(5)
        for (element in digits) {
            if (element !in '0'..'9') {
                return -1
            }
        }
        return try {
            digits.toInt()
        } catch (ignored: NumberFormatException) {
            -1
        }
    }

    @JvmStatic
    fun closeDetachedFdIfNeeded(uriOrPath: String?): Boolean {
        val fd = parseDetachedFd(uriOrPath)
        if (fd < 0) return false
        return try {
            ParcelFileDescriptor.adoptFd(fd)?.use { true } ?: false
        } catch (t: Throwable) {
            log("closeDetachedFdIfNeeded failed for fd=$fd: $t")
            false
        }
    }

    @JvmStatic
    fun isTvBox(context: Context?): Boolean {
        if (context == null) return false
        if (Showcase.on(context, Showcase.PREF_TV)) return true
        val pm = context.packageManager

        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        if (uiModeManager != null && uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) {
            return true
        }

        if (pm == null) return false

        val hasSaf = hasSAFChooser(pm)
        if (pm.hasSystemFeature(FEATURE_FIRE_TV)) return true

        if (!hasSaf) return true

        if (Build.VERSION.SDK_INT < 30) {
            if (!pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) && !pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
                return true
            }

            if (pm.hasSystemFeature("android.hardware.hdmi.cec")) {
                return true
            }

            if (Build.MANUFACTURER.equals("zidoo", ignoreCase = true)) {
                return true
            }
        }

        return false
    }

    @JvmStatic
    fun hasSAFChooser(pm: PackageManager?): Boolean {
        if (pm == null) return false
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
        }
        return intent.resolveActivity(pm) != null
    }

    @JvmStatic
    fun normRate(rate: Float): Int {
        return (rate * 100f).toInt()
    }

    @JvmStatic
    fun convertInputStreamToUTF(context: Context?, subtitleUri: Uri?, inputStream: InputStream?): Uri? {
        val scheme = subtitleUri?.scheme
        val isContentUri = scheme != null && "content".equalsIgnoreCase(scheme)
        return convertInputStreamToUTF(context, subtitleUri, inputStream, isContentUri)
    }

    @JvmStatic
    fun convertInputStreamToUTF(
        context: Context?,
        subtitleUri: Uri?,
        inputStream: InputStream?,
        keepCopy: Boolean
    ): Uri? {
        var currentUri = subtitleUri
        if (context == null || currentUri == null || inputStream == null) {
            return if (keepCopy) null else currentUri
        }
        var createdFile: File? = null
        try {
            val decodedInputStreamReader = Chardet.decode(inputStream, StandardCharsets.UTF_8)
            val charset = decodedInputStreamReader.charset()
            if (keepCopy || StandardCharsets.UTF_8 != charset) {
                val file = SubtitleFiles.fileFor(context, currentUri, null)
                createdFile = file
                if (writeDecodedReaderToUtf8File(decodedInputStreamReader, file, 2_000_000)) {
                    currentUri = Uri.fromFile(file)
                } else {
                    if (file.exists()) {
                        file.delete()
                    }
                    currentUri = null
                }
            }
        } catch (t: Throwable) {
            if (createdFile != null && createdFile.exists()) {
                createdFile.delete()
            }
            if (keepCopy) return null
        }
        return currentUri
    }

    @JvmStatic
    fun writeStreamAsUtf8File(inputStream: InputStream?, file: File?, maxChars: Int): Boolean {
        if (inputStream == null || file == null) return false
        return try {
            Chardet.decode(inputStream, StandardCharsets.UTF_8).use { decodedReader ->
                writeDecodedReaderToUtf8File(decodedReader, file, maxChars)
            }
        } catch (t: Throwable) {
            if (file.exists()) {
                file.delete()
            }
            false
        }
    }

    private fun writeDecodedReaderToUtf8File(reader: Reader, file: File, maxChars: Int): Boolean {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        var success = true
        try {
            BufferedReader(reader).use { bufferedReader ->
                BufferedWriter(OutputStreamWriter(FileOutputStream(file), StandardCharsets.UTF_8)).use { bufferedWriter ->
                    val buffer = CharArray(512)
                    var num: Int
                    var totalChars = 0L
                    while (bufferedReader.read(buffer).also { num = it } != -1) {
                        bufferedWriter.write(buffer, 0, num)
                        totalChars += num
                        if (totalChars > maxChars) {
                            success = false
                            break
                        }
                    }
                    bufferedWriter.flush()
                }
            }
        } catch (t: Throwable) {
            if (file.exists()) {
                file.delete()
            }
            throw t
        }
        if (!success && file.exists()) {
            file.delete()
        }
        return success
    }

    @JvmStatic
    fun isPiPSupported(context: Context?): Boolean {
        if (context == null) return false
        val packageManager = context.packageManager ?: return false
        if (BuildConfig.FLAVOR_distribution == "amazon" && packageManager.hasSystemFeature(FEATURE_FIRE_TV)) {
            return false
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    @JvmStatic
    fun getMoviesFolderUri(): Uri? {
        var uri: Uri? = null
        if (Build.VERSION.SDK_INT >= 26) {
            val authority = "com.android.externalstorage.documents"
            val documentId = "primary:" + Environment.DIRECTORY_MOVIES
            uri = DocumentsContract.buildDocumentUri(authority, documentId)
        }
        return uri
    }

    @JvmStatic
    fun isProgressiveContainerUri(uri: Uri?): Boolean {
        if (uri == null) return false
        var path = uri.path ?: return false
        path = path.lowercase(Locale.ROOT)
        for (extension in supportedExtensionsVideo) {
            if (path.endsWith(extension)) {
                return true
            }
        }
        return false
    }

    @JvmStatic
    fun getDeviceLanguages(): Array<String> {
        val locales = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 24) {
            val localeList = Resources.getSystem().configuration.locales
            for (i in 0 until localeList.size()) {
                locales.add(localeList.get(i).isO3Language)
            }
        } else {
            val locale = Resources.getSystem().configuration.locale
            locales.add(locale.isO3Language)
        }
        return locales.toTypedArray()
    }

    @JvmStatic
    fun getSystemComponent(context: Context?, intent: Intent?): ComponentName? {
        if (context == null || intent == null || context.packageManager == null) {
            return null
        }
        val resolveInfos = context.packageManager.queryIntentActivities(intent, 0)
        if (resolveInfos.size < 2) {
            return null
        }
        var systemCount = 0
        var componentName: ComponentName? = null
        for (resolveInfo in resolveInfos) {
            if (resolveInfo?.activityInfo?.applicationInfo == null) {
                continue
            }
            val flags = resolveInfo.activityInfo.applicationInfo.flags
            val system = (flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (system) {
                systemCount++
                componentName = ComponentName(resolveInfo.activityInfo.packageName, resolveInfo.activityInfo.name)
            }
        }
        if (systemCount == 1) {
            return componentName
        }
        return null
    }

    @JvmStatic
    fun normalizeScaleFactor(scaleFactor: Float, min: Float): Float {
        return Math.max(min, Math.min(scaleFactor, 2.0f))
    }

    @JvmStatic
    fun isTablet(context: Context?): Boolean {
        return context != null && context.resources.configuration.smallestScreenWidthDp >= 720
    }

    @JvmStatic
    fun <K, V> orderByValue(m: LinkedHashMap<K, V>, c: Comparator<in V>) {
        val entries = ArrayList(m.entries)
        Collections.sort(entries) { lhs, rhs -> c.compare(lhs.value, rhs.value) }
        m.clear()
        for (e in entries) {
            m[e.key] = e.value
        }
    }

    @JvmStatic
    @RequiresApi(api = Build.VERSION_CODES.R)
    fun scanMediaStorage(context: Context?) {
        if (context == null) return
        val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager ?: return
        val storageVolumes = storageManager.storageVolumes
        val storagePaths = ArrayList<String>()
        for (volume in storageVolumes) {
            val directory = volume.directory
            if (directory != null) {
                storagePaths.add(directory.absolutePath)
            }
        }
        if (storagePaths.isNotEmpty()) {
            MediaScannerConnection.scanFile(context, storagePaths.toTypedArray(), arrayOf("*/*"), null)
        }
    }

    @JvmStatic
    fun getFrameRate(context: Context?, videoUri: Uri?): Double {
        if (context == null || videoUri == null) {
            return Format.NO_VALUE.toDouble()
        }
        val mediaExtractor = MediaExtractor()
        val timestamps = ArrayList<Long>()
        var frameRate = Format.NO_VALUE.toDouble()
        val ignoreSamples = 30
        try {
            mediaExtractor.setDataSource(context, videoUri, null)
            for (i in 0 until mediaExtractor.trackCount) {
                val format = mediaExtractor.getTrackFormat(i)
                val mimeType = format.getString(MediaFormat.KEY_MIME)
                if (mimeType != null && mimeType.startsWith("video/")) {
                    mediaExtractor.selectTrack(i)
                    while (timestamps.size < 350 + ignoreSamples) {
                        val timestamp = mediaExtractor.sampleTime
                        if (timestamp < 0) {
                            break
                        }
                        timestamps.add(timestamp)
                        mediaExtractor.advance()
                    }
                    break
                }
            }
            frameRate = computeFrameRateFromTimestamps(timestamps)
        } catch (e: Exception) {
            Log.w(TAG, e)
        } finally {
            mediaExtractor.release()
        }
        return frameRate
    }

    @JvmStatic
    fun computeFrameRateFromTimestamps(rawTimestamps: List<Long>?): Double {
        if (rawTimestamps == null || rawTimestamps.size < 2) {
            return Format.NO_VALUE.toDouble()
        }
        val timestamps = ArrayList(rawTimestamps)
        Collections.sort(timestamps)
        val ignoreSamples = if (timestamps.size > 35) 30 else 0
        val usableEnd = timestamps.size - ignoreSamples
        val intervals = usableEnd - 1
        if (intervals <= 0) {
            return Format.NO_VALUE.toDouble()
        }
        var totalFrameDuration = 0L
        for (i in 1 until usableEnd) {
            totalFrameDuration += Math.max(0L, timestamps[i] - timestamps[i - 1])
        }
        if (totalFrameDuration <= 0L) {
            return Format.NO_VALUE.toDouble()
        }
        val averageFrameDuration = totalFrameDuration.toDouble() / intervals
        if (averageFrameDuration <= 0.0) {
            return Format.NO_VALUE.toDouble()
        }
        var frameRate = 1_000_000.0 / averageFrameDuration
        if (frameRate > 23.95 && frameRate < 23.988) {
            frameRate = 24000.0 / 1001.0
        } else if (frameRate > 23.988 && frameRate < 24.1) {
            frameRate = 24.0
        } else if (frameRate > 24.9 && frameRate < 25.1) {
            frameRate = 25.0
        } else if (frameRate > 29.95 && frameRate < 29.985) {
            frameRate = 30000.0 / 1001.0
        } else if (frameRate > 29.985 && frameRate < 30.1) {
            frameRate = 30.0
        } else if (frameRate > 49.9 && frameRate < 50.1) {
            frameRate = 50.0
        } else if (frameRate > 59.9 && frameRate < 59.97) {
            frameRate = 60000.0 / 1001.0
        }
        return frameRate
    }

    @JvmStatic
    fun showFocused(dialog: android.app.AlertDialog, button: Int) {
        val ctx = dialog.context
        val activity = when (ctx) {
            is android.app.Activity -> ctx
            is android.content.ContextWrapper -> ctx.baseContext as? android.app.Activity
            else -> null
        }
        if (activity != null && (activity.isFinishing || activity.isDestroyed)) return
        try {
            dialog.show()
        } catch (_: android.view.WindowManager.BadTokenException) {
            return
        }
        val target = dialog.getButton(button) ?: return
        target.requestFocus()
        val window = dialog.window ?: return
        val observer = window.decorView.viewTreeObserver
        observer.addOnWindowFocusChangeListener(object : ViewTreeObserver.OnWindowFocusChangeListener {
            override fun onWindowFocusChanged(hasFocus: Boolean) {
                if (!hasFocus) return
                target.requestFocus()
                val current = target.viewTreeObserver
                if (current.isAlive) {
                    current.removeOnWindowFocusChangeListener(this)
                }
            }
        })
    }
}
private infix fun String.equalsIgnoreCase(other: String?): Boolean {
    return this.equals(other, ignoreCase = true)
}
