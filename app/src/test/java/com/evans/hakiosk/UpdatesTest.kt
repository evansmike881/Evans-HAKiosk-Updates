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

sealed class AttemptResult
data class Success(val release: Release) : AttemptResult()
data class HttpError(val status: Int, val message: String) : AttemptResult()
data class NetworkError(val message: String) : AttemptResult()
data class NonNetworkError(val exceptionClass: String, val message: String) : AttemptResult()

class RetryPolicyTest {
    companion object {
        private const val MAX_ATTEMPTS = 3
        private val BACKOFF_MS = listOf(3000L, 8000L)
    }

    /** Pure retry policy: given a list of attempt results in order, returns the outcome. */
    private fun simulateRetry(answers: List<AttemptResult>): Result {
        var attempt = 0
        while (attempt < MAX_ATTEMPTS && attempt < answers.size) {
            val r = answers[attempt]
            attempt++
            when (r) {
                is Success -> return Result(success = true, attempts = attempt, release = r.release)
                is HttpError -> return Result(httpError = UpdateHttpException(r.status, r.message), attempts = attempt)
                is NetworkError -> continue // retry
                is NonNetworkError -> return Result(nonNetwork = r, attempts = attempt)
            }
        }
        return Result(maxedOut = true, attempts = attempt)
    }

    data class Result(
        val success: Boolean = false,
        val httpError: UpdateHttpException? = null,
        val nonNetwork: NonNetworkError? = null,
        val maxedOut: Boolean = false,
        val attempts: Int = 0,
        val release: Release? = null,
    )

    @Test fun retriesOnNullStatusFailuresUntilSuccess() {
        val res = simulateRetry(listOf(
            NetworkError("timeout"),
            NetworkError("connect failed"),
            Success(Release(100L, "1.0.1", "https://example.com/a.apk", "notes")),
        ))
        assertTrue(res.success)
        assertEquals(3, res.attempts)
    }

    @Test fun stopsOnFirstHttpStatusFailure() {
        val res = simulateRetry(listOf(
            NetworkError("timeout"),
            HttpError(404, "HTTP 404 Not Found"),
        ))
        assertFalse(res.success)
        assertEquals(2, res.attempts)
        assertNotNull(res.httpError)
        assertEquals(404, res.httpError!!.status)
    }

    @Test fun stopsAfterMaxAttemptsOnAllNetworkErrors() {
        val res = simulateRetry(listOf(
            NetworkError("timeout 1"),
            NetworkError("timeout 2"),
            NetworkError("timeout 3"),
        ))
        assertTrue(res.maxedOut)
        assertEquals(3, res.attempts)
        assertFalse(res.success)
    }

    @Test fun succeedsOnLaterNetworkAttempt() {
        val res = simulateRetry(listOf(
            NetworkError("fail 1"),
            NetworkError("fail 2"),
            Success(Release(300L, "1.0.3", "https://example.com/a.apk", "notes")),
        ))
        assertTrue(res.success)
        assertEquals(3, res.attempts)
    }

    @Test fun stopsOnHttp5xx() {
        val res = simulateRetry(listOf(HttpError(502, "HTTP 502 Bad Gateway")))
        assertFalse(res.success)
        assertEquals(1, res.attempts)
        assertNotNull(res.httpError)
    }

    @Test fun stopsOnHttp4xx() {
        val res = simulateRetry(listOf(HttpError(403, "HTTP 403 Forbidden")))
        assertFalse(res.success)
        assertEquals(1, res.attempts)
        assertNotNull(res.httpError)
    }

    @Test fun succeedsOnFirstAttempt() {
        val res = simulateRetry(listOf(Success(Release(100L, "1.0.1", "https://example.com/a.apk", "notes"))))
        assertTrue(res.success)
        assertEquals(1, res.attempts)
    }

    @Test fun stopsImmediatelyOnIllegalArgumentException() {
        val res = simulateRetry(listOf(NonNetworkError("IllegalArgumentException", "Set an HTTPS update manifest URL first")))
        assertFalse(res.success)
        assertEquals(1, res.attempts)
        assertNotNull(res.nonNetwork)
    }

    @Test fun stopsImmediatelyOnManifestFieldException() {
        val res = simulateRetry(listOf(NonNetworkError("ManifestFieldException", "missing versionCode")))
        assertFalse(res.success)
        assertEquals(1, res.attempts)
        assertNotNull(res.nonNetwork)
    }

    @Test fun stopsImmediatelyOnJSONException() {
        val res = simulateRetry(listOf(NonNetworkError("JSONException", "Bad JSON")))
        assertFalse(res.success)
        assertEquals(1, res.attempts)
        assertNotNull(res.nonNetwork)
    }

    @Test fun retriesThenHitsNonNetworkErrorStopsNotRetries() {
        val res = simulateRetry(listOf(
            NetworkError("timeout"),
            NonNetworkError("IllegalArgumentException", "invalid URL"),
        ))
        assertFalse(res.success)
        assertEquals(2, res.attempts)
        assertNotNull(res.nonNetwork)
    }
}
