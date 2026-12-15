package com.evans.hakiosk

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DisplayAndIdleTest {
    private val home = "http://ha.local:8123/wall-tablet/home?theme=dark"
    @Test fun migratesLegacyFlagsAndRetainsUnrelatedParameters() {
        listOf("kiosk" to "Kiosk", "hide_sidebar" to "Hide sidebar", "hide_header" to "Hide header").forEach { (flag, mode) ->
            val cfg = Config.from(JSONObject().put("dashboard", "$home&$flag").put("mqttHost", "broker"))
            assertEquals(home, cfg.dashboard); assertEquals(mode, cfg.displayMode)
            assertEquals(cfg, Config.from(cfg.json()))
        }
        assertEquals("Normal", Config.from(JSONObject().put("display_mode", "normal")).displayMode)
        assertEquals("Hide sidebar", Config().displayMode)
    }
    @Test fun appliesSelectedModeToEveryHaPageAndKeepsOtherQueryParameters() {
        val page = DisplayUrls.resolve(home, "/other-dashboard/door?camera=1&kiosk")
        assertEquals("http://ha.local:8123/other-dashboard/door?theme=dark&camera=1", page)
        assertEquals("$page&hide_header", DisplayUrls.apply(home, "Hide header", page))
        assertEquals(page, DisplayUrls.apply(home, "Normal", page))
        assertEquals("$page&clear_km_cache", DisplayUrls.apply(home, "Kiosk", page, true))
        assertEquals("$page&kiosk", DisplayUrls.apply(home, "Kiosk", "$page&clear_km_cache"))
        assertEquals("https://elsewhere.test/page?kiosk", DisplayUrls.apply(home, "Hide sidebar", "https://elsewhere.test/page?kiosk"))
    }
    @Test fun homeAndOpenPageCommandsRejectForeignHosts() {
        listOf("http://other.local/a", "//other.local/a", "https://ha.local.evil/a", "http://user@ha.local/a").forEach {
            try { DisplayUrls.resolve(home, it); fail("Accepted $it") } catch (_: IllegalArgumentException) {}
        }
        assertEquals("http://ha.local:8123/wall-tablet/lights?theme=dark", DisplayUrls.resolve(home, "/wall-tablet/lights"))
    }
    @Test fun repeatedWakeResetsDeadlineAndCancelsEveryIdlePhase() {
        val idle = IdleTiming()
        idle.wake(100, 60); assertEquals(60100, idle.deadline)
        idle.wake(200, 60); assertEquals(60200, idle.deadline)
        idle.dim(300, true, 30); assertEquals("dim", idle.state); assertEquals(30300, idle.deadline)
        idle.wake(400, 60); assertEquals("on", idle.state); assertEquals(60400, idle.deadline)
        idle.off(); idle.wake(500, 60); assertEquals("on", idle.state); assertEquals(60500, idle.deadline)
    }
    @Test fun zeroOffNeverSchedulesOffAndTimerChangesRestartFromNow() {
        val idle = IdleTiming()
        idle.dim(0, true, 0); assertEquals(0, idle.deadline)
        idle.restart(1000, 10, true, 30); assertEquals(31000, idle.deadline)
        idle.restart(2000, 10, false, 30); assertEquals(0, idle.deadline)
        idle.wake(3000, 60); idle.restart(4000, 10, true, 30); assertEquals(14000, idle.deadline)
        idle.off(); idle.restart(5000, 10, true, 30); assertEquals("off", idle.state); assertEquals(0, idle.deadline)
    }
    @Test fun idleValuesPersistAndRejectOutOfRangeCommands() {
        val cfg = Config(mqttHost = "broker", dimAfterSeconds = 50, offAfterSeconds = 0, dimBrightness = 18)
        cfg.validate(); assertEquals(cfg, Config.from(cfg.json()))
        assertEquals(75, Config.from(JSONObject().put("idleSeconds", 75)).dimAfterSeconds)
        listOf(cfg.copy(dimAfterSeconds = 9), cfg.copy(dimAfterSeconds = 3601), cfg.copy(offAfterSeconds = -1), cfg.copy(offAfterSeconds = 7201), cfg.copy(dimBrightness = 0), cfg.copy(dimBrightness = 256)).forEach {
            try { it.validate(); fail("Accepted out-of-range idle value") } catch (_: IllegalArgumentException) {}
        }
    }
    @Test fun returnHomeUsesSavedPageEvenWhenItIsNotTheFirstView() {
        val views = listOf(DashboardView("First", "/wall-tablet/first"), DashboardView("My home", "/wall-tablet/home"))
        assertNull(ReturnHomePolicy.delayMillis(120, views, "/wall-tablet/home", 1000, 0, 0, home))
        assertEquals(1000L, ReturnHomePolicy.delayMillis(120, views, "/wall-tablet/first", 1000, 0, 0, home))
    }
}
