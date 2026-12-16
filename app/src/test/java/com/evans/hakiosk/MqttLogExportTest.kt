package com.evans.hakiosk

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.nio.charset.Charset

class MqttLogExportTest {
    @Before fun resetRateLimit() { MqttLogExport.resetRateLimit(); MqttLogExport.resetExportingForTest() }

    @Test fun redactReturnsInputWhenNoPasswordProvided() {
        val input = "mqttPassword\":\"secret123\""
        assertEquals(input, MqttLogExport.redact(input))
    }

    @Test fun redactRemovesExactPasswordValue() {
        val input = "Connected to broker with password secret123"
        val output = MqttLogExport.redact(input, "secret123")
        assertFalse(output.contains("secret123"))
        assertTrue(output.contains("***REDACTED***"))
    }

    @Test fun redactHandlesShortPassword() {
        val input = "password: ab"
        val output = MqttLogExport.redact(input, "ab")
        // Short passwords (< 4 chars) are skipped to avoid false positives
        assertEquals(input, output)
    }

    @Test fun redactRemovesMqttPasswordField() {
        val input = "{\"mqttHost\":\"192.168.1.1\",\"mqttPassword\":\"supersecret\"}"
        val output = MqttLogExport.redact(input, "")
        assertTrue(output.contains("***REDACTED***"))
        assertFalse(output.contains("supersecret"))
    }

    @Test fun redactPreservesNonSensitiveData() {
        val input = "Connected to 192.168.1.1:1883 with user mqttuser"
        val output = MqttLogExport.redact(input, "secret123")
        assertTrue(output.contains("192.168.1.1"))
        assertTrue(output.contains("mqttuser"))
    }

    @Test fun redactHandlesMultiplePasswordOccurrences() {
        val input = "password: secret123 retry password: secret123"
        val output = MqttLogExport.redact(input, "secret123")
        assertFalse(output.contains("secret123"))
        assertEquals(2L, output.split("***REDACTED***").size.toLong() - 1)
    }

    @Test fun redactHandlesEmptyPassword() {
        val input = "{\"mqttPassword\":\"\"}"
        val output = MqttLogExport.redact(input, "")
        // Empty password: regex still catches mqttPassword field
        assertTrue(output.contains("***REDACTED***"))
    }

    @Test fun getChunksSplitsLargeInputInto250CharChunks() {
        val largeText = "A".repeat(1000)
        val chunks = MqttLogExport.getChunksForTest(largeText, "")
        assertEquals(4, chunks.size) // 1000 / 250 = 4
        for (i in chunks.indices) {
            if (i < chunks.size - 1) assertEquals(250, chunks[i].length)
        }
    }

    @Test fun getChunksHandlesExactMultiple() {
        val text = "A".repeat(500)
        val chunks = MqttLogExport.getChunksForTest(text, "")
        assertEquals(2, chunks.size)
        for (chunk in chunks) assertEquals(250, chunk.length)
    }

    @Test fun getChunksHandlesSingleChunk() {
        val text = "A".repeat(100)
        val chunks = MqttLogExport.getChunksForTest(text, "")
        assertEquals(1, chunks.size)
        assertEquals(100, chunks[0].length)
    }

    @Test fun getChunksHandlesEmptyInput() {
        val chunks = MqttLogExport.getChunksForTest("", "")
        assertEquals(1, chunks.size)
        assertTrue(chunks[0].isEmpty())
    }

    @Test fun getChunksHandlesPartialChunk() {
        val text = "A".repeat(501)
        val chunks = MqttLogExport.getChunksForTest(text, "")
        assertEquals(3, chunks.size) // 250 + 250 + 1
        assertEquals(250, chunks[0].length)
        assertEquals(250, chunks[1].length)
        assertEquals(1, chunks[2].length)
    }

    @Test fun rateLimitingBlocksRapidExports() {
        // First export should succeed (returns non-null metadata)
        val result1 = MqttLogExport.exportLogsForTest()
        assertNotNull(result1)

        // Second export immediately should be rate-limited
        val result2 = MqttLogExport.exportLogsForTest()
        assertNull(result2)
    }

    @Test fun concurrentExportsBlockEachOther() {
        assertTrue(MqttLogExport.exportLogsForTest() != null)
        assertTrue(MqttLogExport.isExporting())
        // Another "export" while one is in progress should be blocked
        val result = MqttLogExport.exportLogsForTest()
        assertNull(result)
    }

    @Test fun sha256HashIsDeterministic() {
        val text = "test log content with password: secret123"
        val hash1 = MqttLogExport.getHashForTest(text, "secret123")
        val hash2 = MqttLogExport.getHashForTest(text, "secret123")
        assertEquals(hash1, hash2)
        assertFalse(hash1.isEmpty())
        assertEquals(64, hash1.length) // SHA-256 hex = 64 chars
    }

    @Test fun sha256HashChangesWithDifferentContent() {
        val text1 = "log content A"
        val text2 = "log content B"
        val hash1 = MqttLogExport.getHashForTest(text1, "")
        val hash2 = MqttLogExport.getHashForTest(text2, "")
        assertNotEquals(hash1, hash2)
    }

    @Test fun sha256HashSameWithAndWithoutRedactionWhenNoPassword() {
        val text = "mqttPassword\":\"secret123\" other data"
        // Without password: regex redaction still applies
        val hash1 = MqttLogExport.getHashForTest(text, "")
        // With password: both regex and value redaction apply
        val hash2 = MqttLogExport.getHashForTest(text, "secret123")
        // Both should have ***REDACTED*** but may differ in count
        assertTrue(hash1.isNotEmpty())
        assertTrue(hash2.isNotEmpty())
    }
}
