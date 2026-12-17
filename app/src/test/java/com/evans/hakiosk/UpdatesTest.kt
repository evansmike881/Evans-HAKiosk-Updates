package com.evans.hakiosk

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class UpdatesTest {
    private fun fixture() = javaClass.getResourceAsStream("/github-latest-1025063.json")!!.use { it.readBytes() }
    @Test fun parsesActualPublishedManifestWithCrLf() {
        val bytes = fixture()
        assertTrue(bytes.toString(Charsets.UTF_8).contains("\r\n"))
        val release = Release.parse(bytes)
        assertEquals(1025063L, release.code); assertEquals("1.0.1025063", release.version)
        assertEquals("https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/download/v1.0.1025063/Evans-HAKiosk.apk", release.apk)
        assertTrue(release.notes.startsWith("Fix MQTT availability"))
        assertEquals(release, Release.parse(("\uFEFF" + bytes.toString(Charsets.UTF_8)).toByteArray()))
    }
    @Test fun identifiesEachMissingFieldAndDoesNotAcceptAliases() {
        listOf("versionCode", "versionName", "apkUrl", "releaseNotes").forEach { field ->
            val json = JSONObject(fixture().toString(Charsets.UTF_8)).apply { remove(field) }
            try { Release.parse(json); fail("Accepted missing $field") }
            catch (e: ManifestFieldException) { assertEquals(field, e.field); assertTrue(UpdateHttp.failure(e).contains("missing")) }
        }
    }
    private class Response(url: URL, val status: Int, val location: String? = null) : HttpURLConnection(url) {
        var disconnected = false
        override fun connect() {}
        override fun disconnect() { disconnected = true }
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getResponseMessage() = "test status"
        override fun getHeaderField(name: String?) = if (name == "Location") location else "application/octet-stream"
    }
    @Test fun followsFiveCrossHostRedirectsRegardlessOfMimeType() {
        val responses = mutableListOf<Response>()
        val opened = UpdateHttp.open("https://github.com/latest.json", factory = { url ->
            Response(url, if (responses.size < 5) 302 else 200, "https://release-assets.githubusercontent.com/${responses.size}").also { responses.add(it) }
        })
        assertEquals(6, responses.size); assertEquals(200, opened.responseCode)
        assertTrue(responses.dropLast(1).all { it.disconnected })
        assertEquals("release-assets.githubusercontent.com", opened.url.host)
    }
    @Test fun rejectsSixthRedirectAndReportsHttpFailure() {
        try { UpdateHttp.open("https://github.com/latest.json", factory = { Response(it, 302, "/next") }); fail() }
        catch (e: UpdateHttpException) { assertEquals(302, e.status); assertTrue(e.message!!.contains("5 redirects")) }
        try { UpdateHttp.open("https://github.com/latest.json", factory = { Response(it, 404) }); fail() }
        catch (e: UpdateHttpException) { assertEquals(404, e.status); assertTrue(UpdateHttp.failure(e).contains("HTTP 404")) }
    }
    @Test fun rejectsRedirectDowngrade() {
        try { UpdateHttp.open("https://github.com/latest.json", factory = { Response(it, 302, "http://unsafe.test/file") }); fail() }
        catch (e: UpdateHttpException) { assertTrue(e.message!!.contains("non-HTTPS")) }
    }
}

class RetryPolicyTest {
    companion object {
        private const val MAX_ATTEMPTS = 3
        private val BACKOFF_MS = listOf(3000L, 8000L)
    }

    data class FetchResult(val release: Release? = null, val error: UpdateHttpException? = null)

    /** Pure retry policy: given a list of fetch results in order, returns the outcome. */
    private fun simulateRetry(fetchResults: List<FetchResult>): Result {
        var attempt = 0
        while (attempt < MAX_ATTEMPTS && attempt < fetchResults.size) {
            val r = fetchResults[attempt]
            attempt++
            if (r.error != null && r.error.status == null) {
                // Connection-level failure: retry with backoff
                continue
            }
            // Success or HTTP error: stop
            return if (r.release != null) Result(success = true, attempts = attempt, release = r.release)
            else Result(httpError = r.error, attempts = attempt)
        }
        return Result(maxedOut = true, attempts = attempt)
    }

    data class Result(
        val success: Boolean = false,
        val httpError: UpdateHttpException? = null,
        val maxedOut: Boolean = false,
        val attempts: Int = 0,
        val release: Release? = null,
    )

    @Test fun retriesOnNullStatusFailuresUntilSuccess() {
        val r1 = FetchResult(error = UpdateHttpException(null, "timeout"))
        val r2 = FetchResult(error = UpdateHttpException(null, "connect failed"))
        val r3 = FetchResult(release = Release(100L, "1.0.1", "https://example.com/a.apk", "notes"))
        val res = simulateRetry(listOf(r1, r2, r3))
        assertTrue(res.success)
        assertEquals(3, res.attempts)
    }

    @Test fun stopsOnFirstHttpStatusFailure() {
        val r1 = FetchResult(error = UpdateHttpException(null, "timeout"))
        val r2 = FetchResult(error = UpdateHttpException(404, "HTTP 404 Not Found"))
        val res = simulateRetry(listOf(r1, r2))
        assertFalse(res.success)
        assertEquals(2, res.attempts)
        assertNotNull(res.httpError)
        assertEquals(404, res.httpError!!.status)
    }

    @Test fun stopsAfterMaxAttemptsOnAllNullStatus() {
        val results = listOf(
            FetchResult(error = UpdateHttpException(null, "timeout 1")),
            FetchResult(error = UpdateHttpException(null, "timeout 2")),
            FetchResult(error = UpdateHttpException(null, "timeout 3")),
        )
        val res = simulateRetry(results)
        assertTrue(res.maxedOut)
        assertEquals(3, res.attempts)
        assertFalse(res.success)
    }

    @Test fun succeedsOnLaterAttempt() {
        val results = listOf(
            FetchResult(error = UpdateHttpException(null, "fail 1")),
            FetchResult(error = UpdateHttpException(null, "fail 2")),
            FetchResult(release = Release(300L, "1.0.3", "https://example.com/a.apk", "notes")),
        )
        val res = simulateRetry(results)
        assertTrue(res.success)
        assertEquals(3, res.attempts)
    }

    @Test fun stopsOnHttp5xx() {
        val res = simulateRetry(listOf(FetchResult(error = UpdateHttpException(502, "HTTP 502 Bad Gateway"))))
        assertFalse(res.success)
        assertEquals(1, res.attempts)
        assertNotNull(res.httpError)
    }

    @Test fun stopsOnHttp4xx() {
        val res = simulateRetry(listOf(FetchResult(error = UpdateHttpException(403, "HTTP 403 Forbidden"))))
        assertFalse(res.success)
        assertEquals(1, res.attempts)
        assertNotNull(res.httpError)
    }

    @Test fun succeedsOnFirstAttempt() {
        val r = FetchResult(release = Release(100L, "1.0.1", "https://example.com/a.apk", "notes"))
        val res = simulateRetry(listOf(r))
        assertTrue(res.success)
        assertEquals(1, res.attempts)
    }
}
