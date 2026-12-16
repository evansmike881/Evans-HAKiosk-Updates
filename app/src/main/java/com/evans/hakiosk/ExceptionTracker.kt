package com.evans.hakiosk

import java.time.Instant
import java.util.concurrent.atomic.AtomicReference

object ExceptionTracker {
    private val lastException = AtomicReference<Throwable?>(null)

    /** Record an exception (thread-safe). */
    fun record(t: Throwable) {
        lastException.set(t)
    }

    /** Retrieve the most recent recorded exception. Returns null if none recorded. */
    fun getLatest(): Throwable? = lastException.get()

    /** Format as a short summary for sensor state (<=255 chars). */
    fun shortSummary(): String {
        val t = lastException.get() ?: return ""
        var result = t.javaClass.simpleName + (t.message?.let { ": $it" } ?: "")
        if (result.length > 255) result = result.substring(0, 255)
        return result
    }

    /** Get attributes for MQTT sensor: timestamp, exception_class, message. */
    fun attributes(): Map<String, String> {
        val t = lastException.get() ?: return emptyMap()
        return mapOf(
            "timestamp" to Instant.now().toString(),
            "exception_class" to t.javaClass.name,
            "message" to (t.message ?: "")
        )
    }

    /** Clear the recorded exception. */
    fun clear() { lastException.set(null) }

    /** Reset for testing. */
    @JvmStatic fun resetForTest() { lastException.set(null) }
}
