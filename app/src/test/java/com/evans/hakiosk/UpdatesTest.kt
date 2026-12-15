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
