package com.cmstudio.player.security

import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM / Android API 25+ compatible AES-256-GCM passphrase encryption & WebDAV settings sync.
 */
object MpvxEncryptedBackupCrypto {

    private const val BACKUP_FORMAT = "mpvx-enc-backup-v1"
    private const val PBKDF2_ITERATIONS = 210_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val MAX_WEBDAV_BACKUP_BYTES = 8L * 1024L * 1024L

    private val webdavClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15L, TimeUnit.SECONDS)
            .readTimeout(25L, TimeUnit.SECONDS)
            .writeTimeout(25L, TimeUnit.SECONDS)
            .followSslRedirects(false)
            .build()
    }

    fun isEncryptedBackup(rawText: String?): Boolean {
        if (rawText.isNullOrBlank()) return false
        return runCatching {
            JSONObject(rawText).optString("format") == BACKUP_FORMAT
        }.getOrDefault(false)
    }

    fun encryptBackupJson(plainSettingsJson: String, passphrase: String): String {
        require(passphrase.length >= 8) { "Passphrase must be at least 8 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = deriveAesKey(passphrase, salt, PBKDF2_ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val aad = "$BACKUP_FORMAT|$PBKDF2_ITERATIONS|v2".toByteArray(Charsets.UTF_8)
        cipher.updateAAD(aad)
        val cipherBytes = cipher.doFinal(plainSettingsJson.toByteArray(Charsets.UTF_8))

        return JSONObject().apply {
            put("format", BACKUP_FORMAT)
            put("aad", "v2")
            put("iterations", PBKDF2_ITERATIONS)
            put("salt", bytesToHex(salt))
            put("iv", bytesToHex(iv))
            put("ciphertext", bytesToHex(cipherBytes))
        }.toString(2)
    }

    fun decryptBackupJson(encryptedEnvelope: String, passphrase: String): String? {
        if (passphrase.isEmpty() || encryptedEnvelope.isBlank()) return null
        return runCatching {
            val root = JSONObject(encryptedEnvelope)
            if (root.optString("format") != BACKUP_FORMAT) return null
            val iterations = root.optInt("iterations", PBKDF2_ITERATIONS).coerceIn(10_000, 1_000_000)
            val salt = hexToBytes(root.optString("salt")) ?: return null
            val iv = hexToBytes(root.optString("iv")) ?: return null
            val cipherBytes = hexToBytes(root.optString("ciphertext")) ?: return null
            val key = deriveAesKey(passphrase, salt, iterations)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            if (root.optString("aad") == "v2") {
                cipher.updateAAD("$BACKUP_FORMAT|$iterations|v2".toByteArray(Charsets.UTF_8))
            }
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    fun normalizeWebDavBackupTarget(rawUrl: String): String {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return ""
        val withScheme = if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
            clean
        } else {
            "https://$clean"
        }
        return if (withScheme.endsWith(".json", true) || withScheme.endsWith(".mpvxbackup", true)) {
            withScheme
        } else {
            "${withScheme.trimEnd('/')}/mpvx-cloud-backup.mpvxbackup"
        }
    }

    fun uploadToWebDav(
        targetUrl: String,
        username: String,
        password: String,
        payload: String
    ): Result<String> = runCatching {
        val url = normalizeWebDavBackupTarget(targetUrl)
        require(url.isNotBlank()) { "WebDAV URL is empty." }
        val reqBuilder = Request.Builder()
            .url(url)
            .put(payload.toRequestBody("application/octet-stream".toMediaType()))
        if (username.isNotBlank() || password.isNotBlank()) {
            reqBuilder.header("Authorization", Credentials.basic(username, password))
        }
        webdavClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("WebDAV upload failed (HTTP ${resp.code} ${resp.message})")
            }
            url
        }
    }

    fun downloadFromWebDav(
        targetUrl: String,
        username: String,
        password: String
    ): Result<String> = runCatching {
        val url = normalizeWebDavBackupTarget(targetUrl)
        require(url.isNotBlank()) { "WebDAV URL is empty." }
        val reqBuilder = Request.Builder().url(url).get()
        if (username.isNotBlank() || password.isNotBlank()) {
            reqBuilder.header("Authorization", Credentials.basic(username, password))
        }
        webdavClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("WebDAV download failed (HTTP ${resp.code} ${resp.message})")
            }
            val declaredLen = resp.body.contentLength()
            if (declaredLen > MAX_WEBDAV_BACKUP_BYTES) {
                error("WebDAV backup exceeds maximum allowed size (8 MB).")
            }
            resp.body.byteStream().use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_WEBDAV_BACKUP_BYTES) {
                        error("WebDAV backup exceeds maximum allowed size (8 MB).")
                    }
                    out.write(buf, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }
        }
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        val encoded = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
        return try {
            SecretKeySpec(encoded, "AES")
        } finally {
            encoded.fill(0)
        }
    }

    private fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }

    private fun hexToBytes(hex: String): ByteArray? {
        val clean = hex.trim()
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            val hi = clean[i * 2].digitToIntOrNull(16) ?: return null
            val lo = clean[i * 2 + 1].digitToIntOrNull(16) ?: return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}
