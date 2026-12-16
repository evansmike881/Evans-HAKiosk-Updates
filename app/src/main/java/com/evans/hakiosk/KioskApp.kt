package com.evans.hakiosk

import android.app.*
import android.content.*
import android.os.*
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

object PanelLog {
    private lateinit var directory: File
    private val writer = Executors.newSingleThreadExecutor()
    @Volatile private var _logLevel = 0 // INFO=0, DEBUG=1, VERBOSE=2
    fun setLogLevel(level: String) {
        _logLevel = when (level.uppercase()) { "DEBUG" -> 1; "VERBOSE" -> 2; else -> 0 }
    }
    fun getLogLevel(): Int = _logLevel
    fun init(context: Context) {
        directory = File(context.filesDir, "logs").apply { mkdirs() }
        val legacy = File(directory, "panel.previous.log")
        if (legacy.exists()) { if (!File(directory, "panel.1.log").exists()) legacy.renameTo(File(directory, "panel.1.log")) else legacy.delete() }
    }
    fun i(message: String) {
        Log.i("Evans-HAKiosk", message)
        if (!::directory.isInitialized) return
        writer.execute {
            synchronized(this) { try {
                val current = File(directory, "panel.log")
                val entry = "${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK).format(Date())} [I] ${message.take(8192)}\n"
                if (current.length() + entry.toByteArray(Charsets.UTF_8).size > 1024 * 1024) {
                    File(directory, "panel.4.log").delete()
                    for (index in 3 downTo 1) File(directory, "panel.$index.log").let { if (it.exists()) it.renameTo(File(directory, "panel.${index + 1}.log")) }
                    current.renameTo(File(directory, "panel.1.log"))
                }
                current.appendText(entry)
            } catch (_: Exception) { /* Logging must never stop kiosk recovery. */ } }
        }
    }
    @Synchronized fun read(): String {
        if (!::directory.isInitialized) return ""
        var remaining = 64 * 1024
        val chunks = mutableListOf<String>()
        for (name in listOf("panel.log") + (1..4).map { "panel.$it.log" }) {
            val file = File(directory, name)
            if (!file.exists() || remaining == 0) continue
            java.io.RandomAccessFile(file, "r").use { input ->
                val size = minOf(remaining.toLong(), input.length()).toInt()
                val offset = input.length() - size
                input.seek(offset); val bytes = ByteArray(size); input.readFully(bytes)
                val text = bytes.toString(Charsets.UTF_8)
                chunks.add(0, if (offset > 0) text.substringAfter('\n', "") else text)
                remaining -= size
            }
        }
        return chunks.joinToString("").lineSequence().toList().takeLast(500).joinToString("\n")
    }
    fun d(message: String) {
        if (_logLevel < 1) return
        Log.d("Evans-HAKiosk", message)
        writer.execute {
            synchronized(this) { try {
                val current = File(directory, "panel.log")
                val entry = "${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK).format(Date())} [D] ${message.take(8192)}\n"
                if (current.length() + entry.toByteArray(Charsets.UTF_8).size > 1024 * 1024) {
                    File(directory, "panel.4.log").delete()
                    for (index in 3 downTo 1) File(directory, "panel.$index.log").let { if (it.exists()) it.renameTo(File(directory, "panel.${index + 1}.log")) }
                    current.renameTo(File(directory, "panel.1.log"))
                }
                current.appendText(entry)
            } catch (_: Exception) { /* Logging must never stop kiosk recovery. */ } }
        }
    }
    fun v(message: String) {
        if (_logLevel < 2) return
        Log.v("Evans-HAKiosk", message)
        writer.execute {
            synchronized(this) { try {
                val current = File(directory, "panel.log")
                val entry = "${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK).format(Date())} [V] ${message.take(8192)}\n"
                if (current.length() + entry.toByteArray(Charsets.UTF_8).size > 1024 * 1024) {
                    File(directory, "panel.4.log").delete()
                    for (index in 3 downTo 1) File(directory, "panel.$index.log").let { if (it.exists()) it.renameTo(File(directory, "panel.${index + 1}.log")) }
                    current.renameTo(File(directory, "panel.1.log"))
                }
                current.appendText(entry)
            } catch (_: Exception) { /* Logging must never stop kiosk recovery. */ } }
        }
    }
    fun export(context: Context): File = File(context.cacheDir, "logs/Evans-HAKiosk.log").apply {
        parentFile?.mkdirs(); writeText(read())
    }
}

class KioskApp : Application() {
    override fun onLowMemory() {
        super.onLowMemory(); MainActivity.current?.trimDashboardMemory()
    }
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == TRIM_MEMORY_RUNNING_LOW || level == TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_BACKGROUND)
            MainActivity.current?.trimDashboardMemory()
    }
    override fun onCreate() {
        super.onCreate(); PanelLog.init(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            PanelDiagnostics.record(this, "crash: ${error.javaClass.simpleName}")
            ExceptionTracker.record(error)
            try {
                val store = Store(this)
                store.lastCrashClass = error.javaClass.name
                store.lastCrashMessage = error.message?.take(500) ?: ""
                store.lastCrashTimestamp = System.currentTimeMillis()
                PanelLog.i("Fatal ${error.javaClass.simpleName}: ${error.message}")
                var cause = error.cause; var depth = 0
                while (cause != null && depth < 10) {
                    PanelLog.i("  caused by ${cause.javaClass.simpleName}: ${cause.message}")
                    cause = cause.cause; depth++
                }
                for (frame in error.stackTrace.take(15)) PanelLog.i("  at $frame")
            } catch (_: Exception) { }
            val pi = PendingIntent.getActivity(this, 91, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val alarm = getSystemService(AlarmManager::class.java)
            try {
                if (Build.VERSION.SDK_INT >= 31 && !alarm.canScheduleExactAlarms()) alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 3000, pi)
                else alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 3000, pi)
            }
            catch (_: SecurityException) { alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 3000, pi) }
            previous?.uncaughtException(thread, error)
        }
    }
}

class RecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Manifest DUMP permission is granted to adb shell/system, never ordinary applications.
        if (intent.action != "com.evans.hakiosk.RESET_PIN") return
        val pending = goAsync()
        Executors.newSingleThreadExecutor().apply { execute {
            try {
                val hash = PinHash.create(intent.getStringExtra("pin") ?: error("Missing PIN"))
                Store(context).apply { pin = hash; saveGate(PinGate()) }
                PanelLog.i("PIN recovered using shell-protected receiver")
            } catch (_: Exception) { PanelLog.i("Rejected invalid ADB PIN recovery") }
            finally { pending.finish(); shutdown() }
        } }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) return
        PanelLog.i("Boot/package replacement received; Fire OS background launch restrictions may apply")
        DailyReceiver.schedule(context)
        if (Store(context).config == null) return
        try {
            context.startForegroundService(Intent(context, PanelService::class.java))
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { PanelLog.i("Boot start blocked: ${e.javaClass.simpleName}; HOME device-owner policy is fallback") }
    }
}

class DailyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in listOf("com.evans.hakiosk.DAILY", Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) return
        schedule(context)
        if (intent.action == "com.evans.hakiosk.DAILY") {
            PanelService.instance?.daily() ?: run {
                try { context.startForegroundService(Intent(context, PanelService::class.java).setAction("daily")) }
                catch (e: Exception) { PanelLog.i("Daily service deferred: ${e.javaClass.simpleName}") }
            }
        }
    }
    companion object {
        fun schedule(c: Context) {
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 3); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            val pi = PendingIntent.getBroadcast(c, 30, Intent(c, DailyReceiver::class.java).setAction("com.evans.hakiosk.DAILY"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
        }
    }
}
