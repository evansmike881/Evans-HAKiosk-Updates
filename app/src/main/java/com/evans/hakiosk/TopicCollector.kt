package com.evans.hakiosk

import java.util.Collections

/** Thread-safe topic collector with configurable quiet period. Testable on JVM. */
object TopicCollector {
    private const val DEFAULT_QUIET_MS = 300L

    class Collector(private val quietMs: Long = DEFAULT_QUIET_MS) {
        @Volatile private var _done = false
        private val collected = Collections.synchronizedSet(mutableSetOf<String>())
        private var lastActivity = System.currentTimeMillis()

        fun add(topic: String): Boolean {
            if (_done) return false
            synchronized(this) {
                collected.add(topic)
                lastActivity = System.currentTimeMillis()
            }
            return true
        }

        val isDone: Boolean get() = _done

        /** Returns collected topics and marks done, or null if still collecting. */
        fun tryComplete(): Set<String>? {
            synchronized(this) {
                if (_done) return Collections.unmodifiableSet(collected)
                if (System.currentTimeMillis() - lastActivity >= quietMs) {
                    _done = true
                    return Collections.unmodifiableSet(collected)
                }
            }
            return null
        }

        fun forceDone(): Set<String> {
            synchronized(this) {
                if (!_done) {
                    _done = true
                    return Collections.unmodifiableSet(collected)
                }
            }
            return Collections.unmodifiableSet(collected)
        }
    }
}
