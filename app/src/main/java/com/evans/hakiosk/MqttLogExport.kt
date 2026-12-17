package com.evans.hakiosk

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class ExportResult(
    val truncatedText: String,
    val totalBytes: Int,
    val totalChunks: Int,
    val sha256: String,
    val logcatHeader: String? = null,
)

object MqttLogExport {
    private val exporting = AtomicBoolean(false)
    private val lastExportTime = AtomicLong(0L)
    private const val RATE_LIMIT_MS = 60_000L
    private const val CHUNK_SIZE = 250 // leave room for header
    private const val MAX_CHUNKS = 1000

    /** Split text into chunks of at most `chunkSize` characters. Never splits a multi-byte UTF-8 character. */
    @JvmStatic fun chunk(text: String, chunkSize: Int = CHUNK_SIZE): List<String> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        var pos = 0
        while (pos < text.length) {
            result.add(text.substring(pos, minOf(pos + chunkSize, text.length)))
            pos += chunkSize
        }
        return result
    }

    /** Reassemble chunks into original text. */
    @JvmStatic fun reassemble(chunks: List<String>): String = chunks.joinToString("")

    /** Capture app's logcat output bounded to last `maxLines` lines (default 500). Returns null on failure. */
    @JvmStatic fun captureLogcat(context: Context, maxLines: Int = 500): String? {
        val pid = android.os.Process.myPid()
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "--pid", pid.toString()))
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val lines = mutableListOf<String>()
            var line: String?
            while (reader.readLine().also { line = it } != null) lines.add(line!!)
            process.waitFor()
            if (lines.size > maxLines) " [truncated to last $maxLines lines]" + lines.takeLast(maxLines).joinToString("\n")
            else lines.joinToString("\n")
        } catch (_: Exception) { null }
    }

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

    /** Export logs as MQTT chunks. Returns ExportResult or null if rate-limited/exporting. */
    fun exportLogs(context: Context): ExportResult? {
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
        val store = Store(context)
        val password = store.config?.mqttPassword
        val logcatContent = if (PanelLog.getLogLevel() >= 2) {
            captureLogcat(context).let { lc ->
                if (lc != null) " [app logcat pid=${android.os.Process.myPid()}]\n${redact(lc, password)}" else null
            }
        } else null
        return try {
            val raw = PanelLog.read()
            val redactedLogs = redact(raw, password)
            val textWithLogcat = logcatContent?.plus(redactedLogs) ?: redactedLogs
            val chunks = chunk(textWithLogcat)
            val totalChunks = chunks.size
            val truncated = totalChunks > MAX_CHUNKS
            val truncatedText = if (truncated) {
                val limit = CHUNK_SIZE * MAX_CHUNKS
                val t = if (textWithLogcat.length > limit) textWithLogcat.substring(0, limit) else textWithLogcat
                PanelLog.i("Log export: truncated to $MAX_CHUNKS chunks (${t.length} chars)")
                t
            } else textWithLogcat
            val bytes = truncatedText.toByteArray(Charsets.UTF_8)
            val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            ExportResult(truncatedText, bytes.size, minOf(totalChunks, MAX_CHUNKS), sha256, logcatContent)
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
        return chunk(redacted)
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
    @JvmStatic fun resetExporting() { exporting.set(false) }

    /** Check if currently exporting. */
    fun isExporting(): Boolean = exporting.get()

    /** Get time since last export in seconds. */
    fun secondsSinceLastExport(): Long = (System.currentTimeMillis() - lastExportTime.get()) / 1000

    /** Return the last 16,000 characters of text, cut at a line boundary if truncation occurred. */
    @JvmStatic fun getTail(text: String): String {
        const val TAIL_MAX = 16000
        if (text.length <= TAIL_MAX) return text
        var tail = text.substring(text.length - TAIL_MAX)
        val lastNewline = tail.lastIndexOf('\n')
        if (lastNewline > 0) {
            tail = tail.substring(lastNewline + 1)
        }
        return tail
    }
}
