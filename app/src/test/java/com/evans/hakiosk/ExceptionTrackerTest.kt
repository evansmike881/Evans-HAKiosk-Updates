package com.evans.hakiosk

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class ExceptionTrackerTest {

    @After
    fun tearDown() { ExceptionTracker.resetForTest() }

    @Test
    fun recordAndGetLatest() {
        val ex = IllegalStateException("test failure")
        ExceptionTracker.record(ex)
        val latest = ExceptionTracker.getLatest()
        assertNotNull(latest)
        assertEquals("IllegalStateException", latest?.javaClass?.simpleName)
        assertEquals("test failure", latest?.message)
    }

    @Test
    fun getLatestReturnsNullWhenNoneRecorded() {
        assertNull(ExceptionTracker.getLatest())
    }

    @Test
    fun shortSummaryIsEmptyWhenNoneRecorded() {
        assertTrue(ExceptionTracker.shortSummary().isEmpty())
    }

    @Test
    fun shortSummaryContainsClassNameAndMessage() {
        ExceptionTracker.record(IllegalArgumentException("bad value"))
        val summary = ExceptionTracker.shortSummary()
        assertTrue(summary.startsWith("IllegalArgumentException"))
        assertTrue(summary.contains("bad value"))
        assertTrue(summary.length <= 255)
    }

    @Test
    fun shortSummaryTruncatedAt255Chars() {
        val longMsg = "x".repeat(300)
        ExceptionTracker.record(RuntimeException(longMsg))
        val summary = ExceptionTracker.shortSummary()
        assertTrue(summary.length <= 255)
    }

    @Test
    fun attributesEmptyWhenNoneRecorded() {
        assertTrue(ExceptionTracker.attributes().isEmpty())
    }

    @Test
    fun attributesContainsRequiredKeys() {
        ExceptionTracker.record(NullPointerException("null ref"))
        val attrs = ExceptionTracker.attributes()
        assertTrue(attrs["exception_class"]?.endsWith("NullPointerException") ?: false)
        assertEquals("null ref", attrs["message"])
        assertNotNull(attrs["timestamp"])
    }

    @Test
    fun clearRemovesRecordedException() {
        ExceptionTracker.record(RuntimeException("clear test"))
        ExceptionTracker.clear()
        assertNull(ExceptionTracker.getLatest())
        assertTrue(ExceptionTracker.shortSummary().isEmpty())
        assertTrue(ExceptionTracker.attributes().isEmpty())
    }

    @Test
    fun lastRecordWins() {
        ExceptionTracker.record(IllegalStateException("first"))
        ExceptionTracker.record(NullPointerException("second"))
        val latest = ExceptionTracker.getLatest()
        assertEquals("NullPointerException", latest?.javaClass?.simpleName)
        assertEquals("second", latest?.message)
    }

    @Test
    fun shortSummaryCappedAt255Chars() {
        val longMsg = "a".repeat(300)
        ExceptionTracker.record(RuntimeException(longMsg))
        assertTrue(ExceptionTracker.shortSummary().length <= 255)
    }
}
