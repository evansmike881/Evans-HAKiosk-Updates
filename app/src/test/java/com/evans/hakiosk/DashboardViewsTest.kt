package com.evans.hakiosk

import org.json.JSONObject
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class DashboardViewsTest {
    private val routes = DashboardRoutes("http://ha.local:8123/wall-tablet/0?hide_sidebar&kiosk")
    @Test fun autoViewsKeepOriginalIndexesSkipSubviewsAndResolveNames() {
        val json = JSONObject("""{"views":[{"title":"Home","path":"home"},{"subview":true,"title":"Hidden"},{"path":"lights"},{}]}""")
        assertEquals(listOf(DashboardView("Home", "/wall-tablet/home"), DashboardView("lights", "/wall-tablet/lights"), DashboardView("View 4", "/wall-tablet/3")), routes.parseConfig(json))
    }
    @Test fun titlesAreUniqueAndBoundedWithoutLosingPaths() {
        val views = routes.parseConfig(JSONObject("""{"views":[{"title":"Room","path":"a"},{"title":"Room","path":"b"},{"title":"Room (2)","path":"c"}]}"""))
        assertEquals(3, views.map { it.name }.distinct().size)
        assertEquals(listOf("/wall-tablet/a", "/wall-tablet/b", "/wall-tablet/c"), views.map { it.path })
    }
    @Test fun allViewUrlsRetainConfiguredQueryAndOrigin() {
        assertEquals("http://ha.local:8123/wall-tablet/kitchen?hide_sidebar&kiosk", routes.url("/wall-tablet/kitchen"))
        assertEquals("wall-tablet", routes.lovelaceUrlPath)
        assertTrue(routes.onDashboard("http://ha.local:8123/wall-tablet/lights?foo"))
        assertFalse(routes.onDashboard("http://ha.local:8123/wall-tablet-other/0"))
        assertFalse(routes.onDashboard("http://other.local:8123/wall-tablet/0"))
    }
    @Test fun defaultDashboardApiUsesNullPathAndNormalizesDefaultPorts() {
        val r = DashboardRoutes("http://HA.local:80/lovelace/0?kiosk")
        assertNull(r.lovelaceUrlPath); assertEquals("http://ha.local", r.origin)
        assertTrue(r.sameOrigin("http://ha.local/lovelace/home"))
    }
    @Test fun manualOverrideSupportsNamesAndRejectsForeignOrTraversingPaths() {
        val views = routes.parseManual(" Home = /wall-tablet/0\nKitchen=/wall-tablet/kitchen\n")
        assertEquals(2, views.size); assertEquals("Kitchen", views[1].name)
        listOf("Bad=https://other.local/path", "Bad=//other.local/path", "Bad=/wall-tablet/../auth", "Bad=/wall-tablet/%2e%2e/auth", "Bad=/wall-tablet/a?x=1", "No separator").forEach { text ->
            try { routes.parseManual(text); fail("Accepted invalid override: $text") } catch (_: IllegalArgumentException) { }
        }
    }
    @Test fun cachedMetadataRoundTripsAndMissingConfigDoesNotBecomeEmptyViews() {
        val views = routes.parseConfig(JSONObject("""{"views":[{"title":"Home"},{"title":"Kitchen","path":"kitchen"}]}"""))
        val array = JSONArray().apply { views.forEach { put(it.json()) } }
        assertEquals(views, DashboardRoutes.decodeCache(JSONArray(array.toString())))
        try { routes.parseConfig(JSONObject()); fail("Missing config must leave cached views alone") } catch (_: IllegalStateException) { }
        assertEquals(listOf(routes.fallback), routes.parseConfig(JSONObject().put("views", JSONArray())))
    }
    @Test fun unknownPathFallsBackToFirstOptionAndNavigationStateNeverLeaksQueries() {
        val views = listOf(DashboardView("Home", "/wall-tablet/0"), DashboardView("Kitchen", "/wall-tablet/kitchen"))
        assertEquals("Kitchen", DashboardRoutes.currentName(views, "/wall-tablet/kitchen?hide_sidebar"))
        assertEquals("Home", DashboardRoutes.currentName(views, "/unknown"))
        val state = DashboardRoutes.pathOnly("http://ha.local:8123/" + "a".repeat(400) + "?token=secret#fragment")
        assertEquals(255, state.length); assertTrue(state.startsWith('/')); assertFalse(state.contains("secret"))
    }
    @Test fun longViewPathRemainsSelectableWhileOnlyMqttTextIsTruncated() {
        val path = "/wall-tablet/" + "a".repeat(350)
        val views = listOf(DashboardView("Home", "/wall-tablet/home"), DashboardView("Long path", path))
        assertEquals("Long path", DashboardRoutes.currentName(views, path))
        assertEquals(255, DashboardRoutes.pathOnly(routes.url(path)).length)
        assertTrue(routes.url(path).contains(path))
    }
    @Test fun returnHomeIsDisabledOnHomeOrZeroAndWaitsUntilPopupCompletes() {
        val views = listOf(DashboardView("Home", "/wall-tablet/home"), DashboardView("Room", "/wall-tablet/room"))
        assertNull(ReturnHomePolicy.delayMillis(0, views, "/wall-tablet/room", 120_000, 1000, 0))
        assertNull(ReturnHomePolicy.delayMillis(120, views, "/wall-tablet/home", 120_000, 1000, 0))
        assertEquals(119_000L, ReturnHomePolicy.delayMillis(120, views, "/wall-tablet/room", 120_000, 1000, 0))
        assertEquals(299_000L, ReturnHomePolicy.delayMillis(120, views, "/wall-tablet/room", 120_000, 1000, 300_000))
        assertEquals(1L, ReturnHomePolicy.delayMillis(120, views, "/wall-tablet/room", 120_000, 130_000, 0))
    }
}
