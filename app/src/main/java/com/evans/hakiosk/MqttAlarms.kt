package com.evans.hakiosk

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.*
import android.os.PowerManager
import android.os.SystemClock
import org.eclipse.paho.client.mqttv3.*
import org.eclipse.paho.client.mqttv3.internal.ClientComms
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Protocol keepalives, not a polling loop. One wake alarm is scheduled by Paho's activity check. */
class AndroidPingSender(private val context: Context) : MqttPingSender {
    private lateinit var comms: ClientComms
    private val id = sequence.incrementAndGet()
    private val alarm = context.getSystemService(AlarmManager::class.java)
    private val pending get() = PendingIntent.getBroadcast(context, id,
        Intent(context, MqttAlarmReceiver::class.java).setAction("ping").putExtra("sender", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    @Volatile private var started = false
    override fun init(comms: ClientComms) { this.comms = comms }
    override fun start() { started = true; senders[id] = this; schedule(comms.keepAlive) }
    override fun stop() { started = false; alarm.cancel(pending); senders.remove(id) }
    override fun schedule(delayInMilliseconds: Long) {
        if (started) alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + delayInMilliseconds.coerceAtLeast(1000), pending)
    }
    private fun ping() {
        if (!started) return
        val wake = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Evans-HAKiosk:mqtt-ping")
        wake.setReferenceCounted(false)
        wake.acquire(10_000)
        fun release() { synchronized(wake) { if (wake.isHeld) wake.release() } }
        try {
            val token = comms.checkForActivity(object : IMqttActionListener {
                override fun onSuccess(token: IMqttToken?) = release()
                override fun onFailure(token: IMqttToken?, error: Throwable?) = release()
            })
            if (token == null) release()
        } catch (_: Exception) { release(); PanelLog.i("MQTT keepalive failed; reconnect callback will recover") }
    }
    companion object {
        private val sequence = AtomicInteger(100)
        private val senders = ConcurrentHashMap<Int, AndroidPingSender>()
        fun deliver(id: Int) { senders[id]?.ping() }
    }
}

class MqttAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "ping" -> AndroidPingSender.deliver(intent.getIntExtra("sender", -1))
            "reconnect" -> PanelService.instance?.retryMqtt()
        }
    }
}
