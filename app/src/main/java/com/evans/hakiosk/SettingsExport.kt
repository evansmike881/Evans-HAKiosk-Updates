package com.evans.hakiosk

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object SettingsExport {
    private const val FORMAT_VERSION = 1
    private const val HEADER = "EHK${FORMAT_VERSION}:"
    private const val SALT_SIZE = 16
    private const val IV_SIZE = 12
    private const val TAG_SIZE = 128
    private const val KEY_SIZE = 256
    private const val ITERATIONS = 200_000
    private const val CODE_DIGITS = 6

    private val base64Url = Base64.getUrlEncoder().withoutPadding()
    private val base64UrlDecoder = Base64.getUrlDecoder()

    /** Payload: `EHK1:<base64url(salt|iv|ciphertext)>` */
    fun encrypt(config: Config, pinHash: String?, setupCode: String, apkUrl: String? = null): String {
        val salt = ByteArray(SALT_SIZE).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(setupCode, salt)
        val iv = ByteArray(IV_SIZE).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_SIZE, iv))
        val json = buildJson(config, pinHash, apkUrl)
        val compressed = deflate(json.toString())
        val ciphertext = cipher.doFinal(compressed)
        val payload = ByteArrayOutputStream().apply {
            write(salt)
            write(iv)
            write(ciphertext)
        }.toByteArray()
        return HEADER + base64Url.encodeToString(payload)
    }

    /** Returns decrypted Config or throws on bad code/tampered payload. */
    fun decrypt(payload: String, setupCode: String): Config {
        require(payload.startsWith(HEADER)) { "Invalid payload format" }
        val data = base64UrlDecoder.decode(payload.substring(HEADER.length))
        require(data.size > SALT_SIZE + IV_SIZE) { "Payload too short" }
        val salt = data.copyOfRange(0, SALT_SIZE)
        val iv = data.copyOfRange(SALT_SIZE, SALT_SIZE + IV_SIZE)
        val ciphertext = data.copyOfRange(SALT_SIZE + IV_SIZE, data.size)
        val key = deriveKey(setupCode, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_SIZE, iv))
        val decompressedBytes = try {
            cipher.doFinal(ciphertext)
        } catch (e: javax.crypto.AEADBadTagException) {
            throw IllegalArgumentException("Bad setup code or tampered payload", e)
        }
        val json = JSONObject(inflate(decompressedBytes).toString("UTF-8"))
        val cfg = Config.fromExport(json)
        cfg.validate()
        return cfg
    }

    /** Parse JSON without decryption (for summary screen). */
    fun parseSummary(payload: String): JSONObject? {
        require(payload.startsWith(HEADER)) { "Invalid payload format" }
        val data = base64UrlDecoder.decode(payload.substring(HEADER.length))
        require(data.size > SALT_SIZE + IV_SIZE) { "Payload too short" }
        return try {
            val salt = data.copyOfRange(0, SALT_SIZE)
            val iv = data.copyOfRange(SALT_SIZE, SALT_SIZE + IV_SIZE)
            val ciphertext = data.copyOfRange(SALT_SIZE + IV_SIZE, data.size)
            val key = deriveKey("000000", salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_SIZE, iv))
            val decompressed = inflate(cipher.doFinal(ciphertext))
            JSONObject(decompressed.toString("UTF-8"))
        } catch (_: Exception) {
            null
        }
    }

    /** Parse summary JSON without throwing (returns null on any error). */
    fun parseSummaryAsJson(payload: String): JSONObject? {
        return try { parseSummary(payload) } catch (_: Exception) { null }
    }

    /** Generate a random 6-digit setup code. */
    fun generateSetupCode(): String {
        val secureRandom = SecureRandom()
        val code = secureRandom.nextInt(900000) + 100000
        return code.toString()
    }

    internal fun deriveKey(code: String, salt: ByteArray): ByteArray {
        require(code.length == CODE_DIGITS && code.all { it in '0'..'9' }) { "Setup code must be 6 digits" }
        val spec = PBEKeySpec(code.toCharArray(), salt, ITERATIONS, KEY_SIZE)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun buildJson(config: Config, pinHash: String?, apkUrl: String? = null): JSONObject {
        val j = JSONObject().apply {
            put("version", FORMAT_VERSION)
            put("haUrl", config.dashboard)
            put("dashboard", config.dashboard)
            put("displayMode", config.displayMode)
            put("mqttHost", config.mqttHost)
            put("mqttPort", config.mqttPort)
            put("mqttUser", config.mqttUser)
            put("mqttPassword", config.mqttPassword)
            put("mqttTls", config.mqttTls)
            put("dimAfterSeconds", config.dimAfterSeconds)
            put("offAfterSeconds", config.offAfterSeconds)
            put("dimBrightness", config.dimBrightness)
            put("brightness", config.brightness)
            put("idleMode", config.idleMode)
            put("cameraEnabled", config.cameraEnabled)
            put("motionThreshold", config.motionThreshold)
            put("motionHits", config.motionHits)
            put("cameraStart", config.cameraStart)
            put("cameraEnd", config.cameraEnd)
            put("autoUpdate", config.autoUpdate)
            put("returnHomeSeconds", config.returnHomeSeconds)
            if (pinHash != null) put("pinHash", pinHash)
            if (!apkUrl.isNullOrEmpty()) put("apkUrl", apkUrl)
        }
        return j
    }

    private fun deflate(data: String): ByteArray {
        val os = ByteArrayOutputStream()
        val out = java.util.zip.DeflaterOutputStream(os).apply {
            write(data.toByteArray(Charsets.UTF_8))
            finish()
        }
        return os.toByteArray()
    }

    private fun inflate(data: ByteArray): ByteArrayOutputStream {
        val os = ByteArrayOutputStream()
        val `is` = java.io.ByteArrayInputStream(data)
        val `in` = java.util.zip.InflaterInputStream(`is`).use { src ->
            src.copyTo(os)
        }
        return os
    }
}
