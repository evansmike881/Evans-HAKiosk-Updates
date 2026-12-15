package com.evans.hakiosk

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

data class DashboardView(val name: String, val path: String) {
    fun json() = JSONObject().put("name", name).put("path", path)
}

class DashboardRoutes(val configuredUrl: String) {
    private val uri = URI(configuredUrl)
    val origin: String = URI(uri.scheme.lowercase(), null, uri.host.lowercase(),
        uri.port.takeUnless { it == 80 && uri.scheme.equals("http", true) || it == 443 && uri.scheme.equals("https", true) } ?: -1,
        null, null, null).toASCIIString()
    val dashboard = uri.path.trim('/').substringBefore('/').ifEmpty { "lovelace" }
    val rootPath: String = URI(null, null, "/$dashboard", null).rawPath
    val scope get() = origin + rootPath
    val lovelaceUrlPath: String? get() = dashboard.takeUnless { it == "lovelace" }
    val fallback get() = DashboardView("Home", uri.rawPath?.takeIf { it.startsWith(rootPath) && it != rootPath } ?: "$rootPath/0")
    fun url(path: String): String {
        require(validPath(path)) { "View paths must belong to the configured dashboard" }
        return origin + path + (uri.rawQuery?.let { "?$it" } ?: "")
    }
    fun sameOrigin(url: String): Boolean = try {
        val other = URI(url)
        other.scheme.equals(uri.scheme, true) && other.host.equals(uri.host, true) && port(other) == port(uri) && other.userInfo == null
    } catch (_: Exception) { false }
    fun onDashboard(url: String): Boolean = sameOrigin(url) && validPath(URI(url).rawPath ?: "/")
    fun validPath(path: String): Boolean = try {
        val p = URI(path)
        p.scheme == null && p.rawAuthority == null && p.rawQuery == null && p.rawFragment == null &&
            (p.rawPath == rootPath || p.rawPath.startsWith("$rootPath/")) &&
            p.path.split('/').none { it == "." || it == ".." } && !p.path.contains('\\')
    } catch (_: Exception) { false }
    fun parseConfig(config: JSONObject): List<DashboardView> {
        val views = config.optJSONArray("views") ?: error("Dashboard config contains no views")
        require(views.length() <= 512)
        val result = mutableListOf<DashboardView>()
        for (index in 0 until views.length()) {
            val view = views.optJSONObject(index) ?: continue
            if (view.optBoolean("subview")) continue
            val path = view.optString("path").trim()
            val name = view.optString("title").trim().ifEmpty { path }.ifEmpty { "View ${index + 1}" }
            val route = URI(null, null, "/$dashboard/${path.ifEmpty { index.toString() }}", null).rawPath
            require(validPath(route))
            result += DashboardView(name, route)
        }
        return uniqueNames(result).ifEmpty { listOf(fallback) }
    }
    fun parseManual(text: String): List<DashboardView> {
        if (text.isBlank()) return emptyList()
        val views = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val parts = line.split('=', limit = 2)
            require(parts.size == 2 && parts[0].isNotBlank()) { "Views must use Name=/dashboard/path, one per line" }
            val path = parts[1].trim()
            require(validPath(path)) { "View paths must be under $rootPath without a query string" }
            DashboardView(parts[0].trim(), path)
        }.toList()
        require(views.size in 1..512)
        require(views.map { it.path }.distinct().size == views.size) { "View paths must be unique" }
        return uniqueNames(views)
    }
    companion object {
        private fun port(uri: URI) = if (uri.port >= 0) uri.port else if (uri.scheme.equals("https", true)) 443 else 80
        fun path(url: String): String = try { URI(url).rawPath.orEmpty().ifEmpty { "/" } } catch (_: Exception) { "/" }
        fun pathOnly(url: String): String = path(url).take(255)
        fun currentName(views: List<DashboardView>, path: String): String =
            (views.firstOrNull { it.path.trimEnd('/') == path(path).trimEnd('/') } ?: views.first()).name
        fun uniqueNames(views: List<DashboardView>): List<DashboardView> {
            val names = mutableSetOf<String>()
            return views.map { view ->
                val base = view.name.replace(Regex("[\\p{Cntrl}]"), " ").trim().take(240).ifEmpty { "View" }
                var name = base; var n = 2
                while (!names.add(name)) name = "$base (${n++})"
                view.copy(name = name)
            }
        }
        fun decodeCache(array: JSONArray): List<DashboardView> = (0 until array.length()).map {
            array.getJSONObject(it).let { j -> DashboardView(j.getString("name"), j.getString("path")) }
        }
    }
}

object ReturnHomePolicy {
    fun delayMillis(seconds: Int, views: List<DashboardView>, currentPath: String, deadline: Long, now: Long, popupUntil: Long,
                    homePath: String = views.firstOrNull()?.path ?: "/"): Long? {
        if (seconds == 0 || DashboardRoutes.path(currentPath).trimEnd('/') == DashboardRoutes.path(homePath).trimEnd('/')) return null
        return (maxOf(deadline, popupUntil) - now).coerceAtLeast(1)
    }
}
