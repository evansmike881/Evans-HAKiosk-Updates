package com.evans.hakiosk

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

object MqttLogExport {
    private val exporting = AtomicBoolean(false)
    private val lastExportTime = AtomicLong(0L)
    private const val RATE_LIMIT_MS = 60_000L
    private const val CHUNK_SIZE = 250 // leave room for header
    private const val MAX_CHUNKS = 1000

    /** Redact sensitive values from log text. */
    fun redact(text: String, password: String? = null): String {
        val pwd = password ?: return text
        var result = text
        if (pwd.length >= 4) {
            result = result.replace(pwd, "***REDACTED***")
        }
        result = Regex("""("mqttPassword"\s*:\s*)"[^"]*"""").replace(result) { match ->
            "${match.value.substringBefore('"')}\"***REDACTED***\""
        }
        return result
    }

    /** Export logs as MQTT discovery chunks. Returns (totalBytes, totalChunks, sha256Hash) or null if rate-limited/exporting. */
    fun exportLogs(context: Context): Triple<Int, Int, String>? {
        if (!exporting.compareAndSet(false, true)) {
            PanelLog.i("Log export: another export already in progress")
            return null
        }
        val now = System.currentTimeMillis()
        if (now - lastExportTime.get() < RATE_LIMIT_MS) {
            exporting.set(false)
            PanelLog.i("Log export: rate limited (${RATE_LIMIT_MS / 1000}s minimum between exports)")
            return null
        }
        lastExportTime.set(now)
        return try {
            val raw = PanelLog.read()
            val store = Store(context)
            val password = store.config?.mqttPassword
            val redacted = redact(raw, password)
            val bytes = redacted.toByteArray(Charsets.UTF_8)
            val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val totalChunks = (bytes.size + CHUNK_SIZE - 1) / CHUNK_SIZE
            val clamped = minOf(totalChunks, MAX_CHUNKS)
            if (totalChunks > MAX_CHUNKS) {
                PanelLog.i("Log export: truncated to $MAX_CHUNKS chunks (${redacted.length} chars)")
            }
            Triple(bytes.size, clamped, sha256)
        } catch (e: Exception) {
            exporting.set(false)
            PanelLog.i("Log export failed: ${e.message}")
            null
        }
    }

    /** Get log content as a list of chunks ready for MQTT publishing. */
    fun getChunks(context: Context): List<String> {
        val raw = PanelLog.read()
        val store = Store(context)
        val password = store.config?.mqttPassword
        val redacted = redact(raw, password)
        val bytes = redacted.toByteArray(Charsets.UTF_8)
        return if (bytes.isEmpty()) listOf("") else bytes.asList().chunked(CHUNK_SIZE).map { String(it.toByteArray(), Charsets.UTF_8) }
    }

    /** Get the SHA-256 hash of the current log content. */
    fun getLogHash(context: Context): String {
        val raw = PanelLog.read()
        val store = Store(context)
        val password = store.config?.mqttPassword
        val redacted = redact(raw, password)
        return MessageDigest.getInstance("SHA-256").digest(redacted.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    /** Reset rate limit (for testing or manual override). */
    fun resetRateLimit() { lastExportTime.set(0L) }

    /** Reset exporting flag (for testing). */
    @JvmStatic fun resetExportingForTest() { exporting.set(false) }

    /** Check if currently exporting. */
    fun isExporting(): Boolean = exporting.get()

    /** Get time since last export in seconds. */
    fun secondsSinceLastExport(): Long = (System.currentTimeMillis() - lastExportTime.get()) / 1000

    // --- Test helpers (internal, not for production use) ---
    @JvmStatic fun getChunksForTest(text: String, password: String): List<String> {
        val redacted = redact(text, password)
        val bytes = redacted.toByteArray(Charsets.UTF_8)
        return if (bytes.isEmpty()) listOf("") else bytes.asList().chunked(CHUNK_SIZE).map { String(it.toByteArray(), Charsets.UTF_8) }
    }

    @JvmStatic fun exportLogsForTest(): Triple<Int, Int, String>? {
        if (!exporting.compareAndSet(false, true)) return null
        val now = System.currentTimeMillis()
        if (now - lastExportTime.get() < RATE_LIMIT_MS) { exporting.set(false); return null }
        lastExportTime.set(now)
        try {
            val bytes = redact("", "").toByteArray(Charsets.UTF_8)
            val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            return Triple(0, 0, sha256)
        } catch (e: Exception) { exporting.set(false); return null }
    }

    @JvmStatic fun getHashForTest(text: String, password: String): String {
        val redacted = redact(text, password)
        return MessageDigest.getInstance("SHA-256").digest(redacted.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
