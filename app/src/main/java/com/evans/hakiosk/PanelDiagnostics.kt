package com.evans.hakiosk

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.time.Instant

object PanelDiagnostics {
    fun record(context: Context, reason: String) {
        val entry = "${Instant.now()} $reason".take(255)
        PanelLog.i("Dashboard diagnostic: $entry")
        try { Store(context).prefs.edit().putString("last_crash", entry).commit() } catch (_: Exception) { }
        Handler(Looper.getMainLooper()).post { PanelService.instance?.state("last_crash", entry) }
    }
}
