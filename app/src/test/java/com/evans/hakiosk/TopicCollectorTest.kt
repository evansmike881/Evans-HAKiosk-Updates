package com.evans.hakiosk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopicCollectorTest {

    @Test fun collectAddsTopicsToSet() {
        val collector = TopicCollector.Collector(quietMs = 300L)
        assertTrue(collector.add("topic/1"))
        assertTrue(collector.add("topic/2"))
        assertFalse(collector.isDone)
    }

    @Test fun tryCompleteReturnsNullWhileCollecting() {
        val collector = TopicCollector.Collector(quietMs = 300L)
        collector.add("topic/1")
        assertNull(collector.tryComplete())
    }

    @Test fun tryCompleteReturnsSnapshotAfterQuietPeriod() {
        val collector = TopicCollector.Collector(quietMs = 100L)
        collector.add("topic/1")
        collector.add("topic/2")
        // Wait for quiet period to elapse
        Thread.sleep(150L)
        val topics = collector.tryComplete()
        assertTrue(collector.isDone)
        assertEquals(2, topics?.size)
        assertTrue(topics!!.contains("topic/1"))
        assertTrue(topics.contains("topic/2"))
    }

    @Test fun tryCompleteAfterForceDoneReturnsSnapshot() {
        val collector = TopicCollector.Collector(quietMs = 300L)
        collector.add("topic/1")
        collector.forceDone()
        assertTrue(collector.isDone)
        val topics = collector.tryComplete()
        assertEquals(1, topics?.size)
    }

    @Test fun addRejectsAfterForceDone() {
        val collector = TopicCollector.Collector(quietMs = 300L)
        collector.add("topic/1")
        collector.forceDone()
        assertFalse(collector.add("topic/2"))
        assertEquals(1, collector.tryComplete()?.size)
    }

    @Test fun addReturnsFalseAfterQuietCompletion() {
        val collector = TopicCollector.Collector(quietMs = 50L)
        collector.add("topic/1")
        Thread.sleep(100L)
        collector.tryComplete() // completes via quiet period
        assertFalse(collector.add("topic/2")) // rejected after done
    }

    @Test fun forceDoneReturnsSnapshotImmediately() {
        val collector = TopicCollector.Collector(quietMs = 300L)
        collector.add("topic/a")
        collector.add("topic/b")
        collector.add("topic/c")
        val topics = collector.forceDone()
        assertTrue(collector.isDone)
        assertEquals(3, topics.size)
    }

    @Test fun forceDoneIsIdempotent() {
        val collector = TopicCollector.Collector(quietMs = 300L)
        collector.add("topic/1")
        val s1 = collector.forceDone()
        val s2 = collector.forceDone()
        assertEquals(s1.size, s2.size)
    }
}
