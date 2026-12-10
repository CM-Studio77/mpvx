package com.cmstudio.player.verification

import android.content.SharedPreferences
import com.cmstudio.player.PlaybackHistoryBridge
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.QueueTransferStore
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Shared pure-JVM verification infrastructure:
 * - Thread-safe [InMemorySharedPreferences] for `AppSettings` and `PlaybackHistoryBridge` tests
 * - CWD-agnostic workspace/main-source file resolver (`app/` or repo root)
 * - Localhost loopback [HttpServer] wrapper and ZIP/subprocess builders
 */
object VerificationTestSupport {

    class InMemorySharedPreferences : SharedPreferences {
        private val lock = Any()
        private val data = linkedMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = synchronized(lock) { data.toMutableMap() }

        override fun getString(key: String?, defValue: String?): String? = synchronized(lock) {
            (data[key] as? String) ?: defValue
        }

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = synchronized(lock) {
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        }

        override fun getInt(key: String?, defValue: Int): Int = synchronized(lock) {
            (data[key] as? Int) ?: defValue
        }

        override fun getLong(key: String?, defValue: Long): Long = synchronized(lock) {
            (data[key] as? Long) ?: defValue
        }

        override fun getFloat(key: String?, defValue: Float): Float = synchronized(lock) {
            (data[key] as? Float) ?: defValue
        }

        override fun getBoolean(key: String?, defValue: Boolean): Boolean = synchronized(lock) {
            (data[key] as? Boolean) ?: defValue
        }

        override fun contains(key: String?): Boolean = synchronized(lock) { data.containsKey(key) }

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
                if (key != null) pending[key] = values?.toSet()
            }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) pending[key] = REMOVE_SENTINEL }
            override fun clear() = apply { clearAll = true }

            override fun commit(): Boolean {
                synchronized(lock) {
                    if (clearAll) data.clear()
                    pending.forEach { (k, v) ->
                        if (v === REMOVE_SENTINEL) data.remove(k) else data[k] = v
                    }
                }
                return true
            }

            override fun apply() {
                commit()
            }
        }

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        private companion object {
            val REMOVE_SENTINEL = Any()
        }
    }

    fun resolveProjectRoot(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".").canonicalFile
        return when {
            File(cwd, "app/src/main/java/com/cmstudio/player").isDirectory -> cwd
            File(cwd, "src/main/java/com/cmstudio/player").isDirectory && cwd.parentFile != null -> cwd.parentFile
            else -> cwd
        }
    }

    fun resolveAppDir(): File = File(resolveProjectRoot(), "app")

    fun resolveMainDir(): File = File(resolveAppDir(), "src/main")

    fun readMainFile(relativeUnderMain: String): String {
        val f = File(resolveMainDir(), relativeUnderMain)
        require(f.isFile) { "Missing main file: ${f.absolutePath}" }
        return f.readText(StandardCharsets.UTF_8)
    }

    fun readJavaFile(relativeUnderPackage: String): String =
        readMainFile("java/com/cmstudio/player/$relativeUnderPackage")

    fun listMainSourceAndResFiles(): List<File> {
        val mainDir = resolveMainDir()
        return mainDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in setOf("kt", "java", "xml") }
            .toList()
    }

    fun resetAppStateForTest(): InMemorySharedPreferences {
        val prefs = InMemorySharedPreferences()
        AppSettings.initWithPrefsForTest(prefs)
        AppSettings.resetPreferencesOnly()
        AppSettings.clearAutoSubDownloadHistoryForTest()
        com.cmstudio.player.player.IntroOutroManager.clearSponsorBlockCache(prefs)
        PlaybackHistoryBridge.clearInMemoryCacheForTest()
        QueueTransferStore.clear()
        return prefs
    }

    data class LoopbackHandle(val server: HttpServer, val baseUrl: String) : AutoCloseable {
        override fun close() {
            runCatching { server.stop(0) }
        }
    }

    fun startLoopbackHttpServer(handler: (HttpExchange) -> Unit): LoopbackHandle {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { ex ->
            try {
                handler(ex)
            } finally {
                runCatching { ex.close() }
            }
        }
        server.start()
        val url = "http://127.0.0.1:${server.address.port}"
        return LoopbackHandle(server, url)
    }

    fun sendBytesResponse(ex: HttpExchange, status: Int, contentType: String, payload: ByteArray) {
        ex.responseHeaders.set("Content-Type", contentType)
        ex.sendResponseHeaders(status, payload.size.toLong())
        ex.responseBody.use { it.write(payload) }
    }

    fun sendTextResponse(ex: HttpExchange, status: Int, contentType: String, body: String) {
        sendBytesResponse(ex, status, contentType, body.toByteArray(StandardCharsets.UTF_8))
    }

    fun createSingleEntryZip(entryName: String, content: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry(entryName))
            zos.write(content)
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    fun resolveJavaExecutable(): String {
        val home = File(System.getProperty("java.home") ?: error("Missing java.home"))
        val winExe = File(home, "bin/java.exe")
        if (winExe.isFile) return winExe.absolutePath
        val unixExe = File(home, "bin/java")
        if (unixExe.isFile) return unixExe.absolutePath
        error("Cannot locate java executable inside ${home.absolutePath}")
    }

    inline fun withTempDirectory(prefix: String, block: (File) -> Unit) {
        val dir = Files.createTempDirectory(prefix).toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }
}
