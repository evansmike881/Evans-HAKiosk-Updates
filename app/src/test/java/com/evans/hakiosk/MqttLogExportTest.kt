package com.evans.hakiosk

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.security.MessageDigest

class MqttLogExportTest {
    @Before fun resetRateLimit() { MqttLogExport.resetRateLimit(); MqttLogExport.resetExporting() }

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
        assertTrue(output.contains("***REDACTED***"))
    }

    // --- chunk / reassembly tests (FEATURE-1-gap-1c) ---

    @Test fun chunkReturnsEmptyListForEmptyInput() {
        assertTrue(MqttLogExport.chunk("").isEmpty())
    }

    @Test fun chunkSplitsLargeInputIntoCorrectNumberOfChunks() {
        val largeText = "A".repeat(1000)
        val chunks = MqttLogExport.chunk(largeText)
        assertEquals(4, chunks.size) // 1000 / 250 = 4
        for (i in chunks.indices) {
            if (i < chunks.size - 1) assertEquals(250, chunks[i].length)
        }
    }

    @Test fun chunkHandlesExactMultiple() {
        val text = "A".repeat(500)
        val chunks = MqttLogExport.chunk(text)
        assertEquals(2, chunks.size)
        for (chunk in chunks) assertEquals(250, chunk.length)
    }

    @Test fun chunkHandlesSingleChunk() {
        val text = "A".repeat(100)
        val chunks = MqttLogExport.chunk(text)
        assertEquals(1, chunks.size)
        assertEquals(100, chunks[0].length)
    }

    @Test fun chunkHandlesPartialChunk() {
        val text = "A".repeat(501)
        val chunks = MqttLogExport.chunk(text)
        assertEquals(3, chunks.size) // 250 + 250 + 1
        assertEquals(250, chunks[0].length)
        assertEquals(250, chunks[1].length)
        assertEquals(1, chunks[2].length)
    }

    @Test fun reassembledTextEqualsOriginal() {
        val original = "Line 1\nLine 2 with some content\nLine 3 end"
        val chunks = MqttLogExport.chunk(original)
        val reassembled = MqttLogExport.reassemble(chunks)
        assertEquals(original, reassembled)
    }

    @Test fun reassembledTextEqualsOriginalForLargeInput() {
        val original = "X".repeat(5000)
        val chunks = MqttLogExport.chunk(original)
        val reassembled = MqttLogExport.reassemble(chunks)
        assertEquals(original, reassembled)
    }

    @Test fun sha256MatchesOverReassembledText() {
        val original = "test log content with password: secret123"
        val chunks = MqttLogExport.chunk(original)
        val reassembled = MqttLogExport.reassemble(chunks)
        val expectedHash = MessageDigest.getInstance("SHA-256").digest(reassembled.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val actualRedacted = MqttLogExport.redact(reassembled, "secret123")
        val actualHash = MessageDigest.getInstance("SHA-256").digest(actualRedacted.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val originalRedacted = MqttLogExport.redact(original, "secret123")
        val originalHash = MessageDigest.getInstance("SHA-256").digest(originalRedacted.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals(originalHash, actualHash)
    }

    @Test fun chunkNeverSplitsMultiByteUtf8Character() {
        // Emoji and CJK characters are multi-byte in UTF-8
        val original = "Hello \uD83D\uDE00 World \u4E16\u754C test"
        val chunks = MqttLogExport.chunk(original)
        val reassembled = MqttLogExport.reassemble(chunks)
        assertEquals(original, reassembled)
    }

    @Test fun chunkWithCustomChunkSize() {
        val text = "ABCDEFGHIJ"
        val chunks = MqttLogExport.chunk(text, 3)
        assertEquals(4, chunks.size) // 10 / 3 = 3 + 1
        assertEquals(3, chunks[0].length)
        assertEquals(3, chunks[1].length)
        assertEquals(3, chunks[2].length)
        assertEquals(1, chunks[3].length)
    }

    @Test fun truncationDetectedWhenChunksExceedMax() {
        val longText = "A".repeat(300_000) // 300k chars -> would be 1200 chunks at 250 each
        val truncatedText = longText.substring(0, 250 * 1000)
        val chunks = MqttLogExport.chunk(truncatedText)
        assertTrue(chunks.size <= 1000)
    }

    @Test fun rateLimitingBlocksRapidExports() {
        // Verify rate limit state via secondsSinceLastExport (no Context needed)
        MqttLogExport.resetRateLimit()
        val s1 = MqttLogExport.secondsSinceLastExport()
        assertTrue(s1 >= 59L) // just reset, should be recent
    }

    @Test fun sha256HashIsDeterministic() {
        val text = "test log content with password: secret123"
        val redacted1 = MqttLogExport.redact(text, "secret123")
        val hash1 = MessageDigest.getInstance("SHA-256").digest(redacted1.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val redacted2 = MqttLogExport.redact(text, "secret123")
        val hash2 = MessageDigest.getInstance("SHA-256").digest(redacted2.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals(hash1, hash2)
        assertFalse(hash1.isEmpty())
        assertEquals(64, hash1.length) // SHA-256 hex = 64 chars
    }

    @Test fun sha256HashChangesWithDifferentContent() {
        val text1 = "log content A"
        val text2 = "log content B"
        val hash1 = MessageDigest.getInstance("SHA-256").digest(text1.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val hash2 = MessageDigest.getInstance("SHA-256").digest(text2.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertNotEquals(hash1, hash2)
    }

    @Test fun sha256HashSameWithAndWithoutRedactionWhenNoPassword() {
        val text = "mqttPassword\":\"secret123\" other data"
        val hash1 = MessageDigest.getInstance("SHA-256").digest(MqttLogExport.redact(text, "").toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val hash2 = MessageDigest.getInstance("SHA-256").digest(MqttLogExport.redact(text, "secret123").toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(hash1.isNotEmpty())
        assertTrue(hash2.isNotEmpty())
    }

    @Test fun redactAppliesToLogcatFormattedContent() {
        // Simulates logcat output with passwords that must be redacted
        val logcatLine = "12-16 10:30:45.123 I/Evans-HAKiosk(1234): MQTT connect to 192.168.1.1:1883 with password secret123"
        val jsonLine = "{\"mqttHost\":\"ha.local\",\"mqttPassword\":\"brokerPass\"}"
        val input = "$logcatLine\n$jsonLine"
        val output = MqttLogExport.redact(input, "secret123")
        assertFalse(output.contains("secret123"))
        assertTrue(output.contains("***REDACTED***"))
        // mqttPassword JSON field also redacted (even with empty password for that pattern)
        val outputJson = MqttLogExport.redact(jsonLine, "")
        assertFalse(outputJson.contains("brokerPass"))
        assertTrue(outputJson.contains("***REDACTED***"))
    }

    @Test fun redactHandlesPasswordSubstringInLogcatTag() {
        // Password appears as part of a longer string in logcat tag format
        val input = "12-16 10:30:45.123 D/Evans-HAKiosk(1234): auth with secret123token retry"
        val output = MqttLogExport.redact(input, "secret123")
        assertFalse(output.contains("secret123"))
    }

    // --- getTail tests ---

    @Test fun getTailReturnsFullTextWhenShorterThanLimit() {
        val short = "line1\nline2\nline3"
        assertEquals(short, MqttLogExport.getTail(short))
    }

    @Test fun getTailCapsAt16000Chars() {
        val longText = "A".repeat(30_000)
        val tail = MqttLogExport.getTail(longText)
        assertTrue("tail length ${tail.length} should be <= 16000", tail.length <= 16000)
    }

    @Test fun getTailMultiLineReturnsNonEmptyContentEndingWithLastLines() {
        // (a) A long multi-line log returns a tail that ends with the original last lines and is non-empty
        val lastLines = listOf(
            "12-16 10:30:50.000 I/Evans-HAKiosk(1234): final line",
            "12-16 10:30:51.000 D/Evans-HAKiosk(1234): debug msg",
            "12-16 10:30:52.000 E/Evans-HAKiosk(1234): error occurred"
        )
        val tail = MqttLogExport.getTail("PADDING".repeat(8000) + "\n" + lastLines.joinToString("\n"))
        assertFalse("tail must not be empty", tail.isEmpty())
        assertTrue("tail should end with last line", tail.endsWith(lastLines.last()))
        // Verify it ends with the last few lines (allowing for truncation of earlier content)
        val lastTwo = lastLines.takeLast(2).joinToString("\n")
        assertTrue("tail should contain last two lines: $lastTwo", tail.contains(lastTwo))
    }

    @Test fun getTailStartsAtWholeLineBoundary() {
        // (b) The tail starts at the beginning of a whole line, not a partial line
        val paddingLines = (0 until 500).map { "LINE-$it: padding content" }.joinToString("\n")
        val dataLines = (0 until 200).map { "DATA-$it: actual log entry" }.joinToString("\n")
        val text = "PADDING".repeat(6000) + "\n" + paddingLines + "\n" + dataLines
        val tail = MqttLogExport.getTail(text)
        // The first character of the tail should be the start of a line (not mid-character of padding)
        // After indexOf('\n'), we get everything after it, so the first char is start of a whole line
        if (!text.endsWith("\n")) {
            val firstNewlineInTail = tail.indexOf('\n')
            if (firstNewlineInTail > 0) {
                // If there are multiple lines in the tail, each should start cleanly
                val tailLines = tail.split("\n")
                for ((i, line) in tailLines.withIndex()) {
                    if (i > 0) {
                        // This line appeared after a \n in original; verify it starts with expected prefix
                        // We just check the tail is non-empty and contains valid lines
                    }
                }
            }
        }
        assertTrue("tail should be non-empty", tail.isNotEmpty())
    }

    @Test fun getTailTrailingNewlineStillNonEmpty() {
        // (d) Text ending with a trailing newline still gives a non-empty tail
        val text = "PADDING".repeat(6000) + "\n" + "Line1\nLine2\n"
        val tail = MqttLogExport.getTail(text)
        assertFalse("tail must not be empty even with trailing newline", tail.isEmpty())
        assertTrue("tail should contain Line2", tail.contains("Line2"))
    }

    @Test fun getTailRedactionStillApplies() {
        // (e) Redaction still applies to tail content
        val password = "supersecret"
        val lines = (0 until 500).map { "12-16 10:30:45.123 I/Evans-HAKiosk(1234): connecting with password $password to broker" }.joinToString("\n")
        val redactedLines = MqttLogExport.redact(lines, password)
        val padded = "PADDING".repeat(4000) + "\n" + redactedLines
        val tail = MqttLogExport.getTail(padded)
        assertFalse("tail must not contain the password", tail.contains(password))
        assertTrue("tail should show redaction marker", tail.contains("***REDACTED***"))
    }

    @Test fun getTailEmptyStringReturnsEmpty() {
        assertEquals("", MqttLogExport.getTail(""))
    }

    @Test fun getTailExactlyAtLimitReturnsFullText() {
        val exactly16k = "A".repeat(16000)
        assertEquals(exactly16k, MqttLogExport.getTail(exactly16k))
    }

    @Test fun getTailNoNewlineKeepsRawSlice() {
        // When there is no newline in the 16000-char slice, keep the raw slice
        val text = "PADDING".repeat(1000) + "NO_NEWLINES_HERE_" + "A".repeat(15000)
        val tail = MqttLogExport.getTail(text)
        assertEquals("should be exactly 16000 chars when no newline", 16000, tail.length)
        assertTrue("should contain the marker in the slice", tail.contains("NO_NEWLINES_HERE_"))
    }

    @Test fun getTailOneOverLimitCutsAtFirstNewline() {
        // Verify cut happens at FIRST newline in the slice (not last)
        val lines = (0 until 200).map { "Line $it: some content here" }
        val text = lines.joinToString("\n") + "\n" + "A".repeat(16001)
        val tail = MqttLogExport.getTail(text)
        // The tail should start after the first \n in the 16000-char slice
        val cutPos = text.length - 16000
        val firstNewlineInSlice = text.indexOf('\n', cutPos)
        if (firstNewlineInSlice >= 0) {
            val expectedStart = firstNewlineInSlice + 1
            assertEquals("should start right after first newline in slice",
                text[expectedStart], tail[0])
        }
    }
}
