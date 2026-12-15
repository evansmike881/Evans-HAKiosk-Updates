package com.evans.hakiosk

import java.net.URI
import java.net.URLDecoder

object DisplayUrls {
    val modes = listOf("Normal", "Hide sidebar", "Hide header", "Kiosk")
    private val parameters = mapOf("Normal" to null, "Hide sidebar" to "hide_sidebar", "Hide header" to "hide_header", "Kiosk" to "kiosk")
    private val pluginKeys = setOf("kiosk", "hide_sidebar", "hide_header", "clear_km_cache")
    fun mode(value: String): String = when (value.trim().lowercase().replace(' ', '_')) {
        "normal" -> "Normal"; "hide_sidebar" -> "Hide sidebar"; "hide_header" -> "Hide header"; "kiosk" -> "Kiosk"
        else -> throw IllegalArgumentException("Unknown display mode: $value")
    }
    private fun key(part: String) = URLDecoder.decode(part.substringBefore('='), "UTF-8").lowercase()
    private fun query(url: String) = URI(url).rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }
    fun legacyMode(url: String): String? {
        val keys = query(url).map(::key).toSet()
        return when {
            "kiosk" in keys || "hide_sidebar" in keys && "hide_header" in keys -> "Kiosk"
            "hide_header" in keys -> "Hide header"
            "hide_sidebar" in keys -> "Hide sidebar"
            else -> null
        }
    }
    private fun rebuild(url: String, parts: List<String>): String {
        val u = URI(url)
        val base = "${u.scheme}://${u.rawAuthority}${u.rawPath.orEmpty()}"
        return base + (if (parts.isEmpty()) "" else "?${parts.joinToString("&")}") + (u.rawFragment?.let { "#$it" } ?: "")
    }
    fun strip(url: String) = rebuild(url, query(url).filter { key(it) !in pluginKeys })
    fun sameHost(home: String, target: String): Boolean = try {
        val h = URI(home); val t = URI(target)
        h.host != null && h.host.equals(t.host, true) && t.userInfo == null && t.scheme in listOf("http", "https")
    } catch (_: Exception) { false }
    fun resolve(home: String, value: String): String {
        val input = value.trim()
        require(!input.startsWith("//")) { "Protocol-relative URLs are not allowed" }
        val url = if (input.startsWith('/')) DashboardRoutes(home).origin + input else input
        require(Config.allowedUrl(url)) { "Expected an HTTP(S) URL or a /path" }
        require(sameHost(home, url)) { "URL host does not match the configured HA host" }
        val clean = strip(url)
        val own = query(clean)
        val keys = own.map(::key).toSet()
        return rebuild(clean, query(strip(home)).filter { key(it) !in keys } + own)
    }
    fun apply(home: String, selectedMode: String, target: String, clearCache: Boolean = false): String {
        if (!sameHost(home, target)) return target
        val clean = resolve(home, target)
        val parameter = if (clearCache) "clear_km_cache" else parameters.getValue(mode(selectedMode))
        return rebuild(clean, query(clean) + listOfNotNull(parameter))
    }
}
