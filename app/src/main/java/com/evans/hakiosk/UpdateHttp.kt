package com.evans.hakiosk

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class UpdateHttpException(val status: Int?, message: String, cause: Throwable? = null) : IOException(message, cause)

object UpdateHttp {
    fun open(url: String, log: (String) -> Unit = {}, factory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }): HttpURLConnection {
        var next = url
        for (redirects in 0..5) {
            require(Config.secureUrl(next)) { "Update URL must remain HTTPS" }
            val con = factory(URL(next))
            con.connectTimeout = 15_000; con.readTimeout = 30_000; con.instanceFollowRedirects = false
            con.setRequestProperty("Accept", "application/json, application/octet-stream, */*")
            con.setRequestProperty("User-Agent", "Evans-HAKiosk updater")
            val status = try { con.responseCode } catch (e: Exception) { con.disconnect(); throw UpdateHttpException(null, "HTTP status unavailable at ${URL(next).host}: ${e.javaClass.simpleName}: ${e.message}", e) }
            log("Update HTTP $status from ${URL(next).host} (redirects=$redirects)")
            if (status in listOf(301, 302, 303, 307, 308)) {
                val location = con.getHeaderField("Location"); con.disconnect()
                if (location.isNullOrBlank()) throw UpdateHttpException(status, "HTTP $status redirect is missing Location")
                if (redirects == 5) throw UpdateHttpException(status, "HTTP $status: more than 5 redirects")
                next = URL(URL(next), location).toExternalForm()
                if (!Config.secureUrl(next)) throw UpdateHttpException(status, "HTTP $status: redirect to non-HTTPS URL rejected")
            } else {
                if (status !in 200..299) { val message = con.responseMessage; con.disconnect(); throw UpdateHttpException(status, "HTTP $status $message at ${URL(next).host}") }
                return con // Content-Type is intentionally irrelevant: release assets can be octet-stream.
            }
        }
        error("Unreachable redirect state")
    }
    fun failure(error: Throwable): String {
        val chain = generateSequence(error) { it.cause }.take(5).joinToString(" ← ") { "${it.javaClass.simpleName}: ${it.message ?: "(no message)"}" }
        return chain.take(1600)
    }
}
