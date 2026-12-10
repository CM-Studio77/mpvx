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
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val webdavClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15L, TimeUnit.SECONDS)
            .readTimeout(25L, TimeUnit.SECONDS)
            .writeTimeout(25L, TimeUnit.SECONDS)
            .build()
    }

    fun isEncryptedBackup(rawText: String?): Boolean {
        if (rawText.isNullOrBlank()) return false
        return runCatching {
            JSONObject(rawText).optString("format") == BACKUP_FORMAT
        }.getOrDefault(false)
    }

    fun encryptBackupJson(plainSettingsJson: String, passphrase: String): String {
        val cleanPass = passphrase.trim()
        require(cleanPass.length >= 4) { "Passphrase must be at least 4 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = deriveAesKey(cleanPass, salt, PBKDF2_ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainSettingsJson.toByteArray(Charsets.UTF_8))

        return JSONObject().apply {
            put("format", BACKUP_FORMAT)
            put("iterations", PBKDF2_ITERATIONS)
            put("salt", bytesToHex(salt))
            put("iv", bytesToHex(iv))
            put("ciphertext", bytesToHex(cipherBytes))
        }.toString(2)
    }

    fun decryptBackupJson(encryptedEnvelope: String, passphrase: String): String? {
        val cleanPass = passphrase.trim()
        if (cleanPass.isEmpty() || encryptedEnvelope.isBlank()) return null
        return runCatching {
            val root = JSONObject(encryptedEnvelope)
            if (root.optString("format") != BACKUP_FORMAT) return null
            val iterations = root.optInt("iterations", PBKDF2_ITERATIONS).coerceIn(10_000, 500_000)
            val salt = hexToBytes(root.optString("salt")) ?: return null
            val iv = hexToBytes(root.optString("iv")) ?: return null
            val cipherBytes = hexToBytes(root.optString("ciphertext")) ?: return null
            val key = deriveAesKey(cleanPass, salt, iterations)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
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
            resp.body.string()
        }
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val encoded = factory.generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }

    private fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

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
