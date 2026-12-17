package com.evans.hakiosk

import android.app.*
import android.content.*
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class UpdateManager(context: Context) {
    private val c = context.applicationContext
    private val store = Store(c)
    private val main = Handler(Looper.getMainLooper())
    companion object {
        private val worker = Executors.newSingleThreadExecutor()
        private val busy = AtomicBoolean(false)
    private val installing = AtomicBoolean(false)
    }
    fun latest(): Release? = try { store.prefs.getString("release", null)?.let { Release.parse(JSONObject(it)) } } catch (_: Exception) { null }
    fun availableState(): String = latest()?.let { if (it.code > BuildConfig.VERSION_CODE) "yes" else "no" } ?: "unknown"
    fun check(callback: ((String) -> Unit)? = null) {
        if (!busy.compareAndSet(false, true)) { callback?.invoke("An update operation is already running"); return }
        if (installing.get()) { busy.set(false); callback?.invoke("An install is in progress; check after completion"); return }
        callback?.invoke("Checking…")
        val url = store.config?.updateUrl.orEmpty()
        worker.execute {
            var httpStatus: Int? = null
            var lastFailure: String? = null
            var attempts = 0
            var result: String? = null
            while (result == null && attempts < 3) {
                attempts++
                try {
                    require(Config.secureUrl(url)) { "Set an HTTPS update manifest URL first" }
                    val connection = open(url)
                    httpStatus = connection.responseCode
                    val data = try { connection.inputStream.use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) { val n = input.read(buffer); if (n < 0) break; require(output.size() + n <= 1024 * 1024); output.write(buffer, 0, n) }
                        output.toByteArray()
                    } } finally { connection.disconnect() }
                    val release = Release.parse(data)
                    store.prefs.edit().putString("release", release.json().toString()).putLong("updateChecked", System.currentTimeMillis()).remove("update_error").commit()
                    if (attempts > 1) PanelLog.i("Update check succeeded on attempt $attempts") else PanelLog.i("Update check complete: installed ${BuildConfig.VERSION_CODE}, available ${release.code}")
                    result = if (release.code > BuildConfig.VERSION_CODE) "Update available" else "Up to date"
                } catch (e: Exception) {
                    val uhe = e as? UpdateHttpException
                    if (uhe != null && uhe.status != null) {
                        lastFailure = "Update check failed (HTTP ${uhe.status}): ${UpdateHttp.failure(e)}"
                        PanelLog.i(lastFailure)
                        break
                    }
                    if (e !is java.io.IOException) {
                        lastFailure = "Update check failed (${e.javaClass.simpleName}): ${UpdateHttp.failure(e)}"
                        PanelLog.i(lastFailure)
                        break
                    }
                    lastFailure = "Update check failed attempt $attempts/3 (${httpStatus ?: "unavailable"}): ${UpdateHttp.failure(e)}"
                    PanelLog.i(lastFailure)
                    try { logWifiDiagnostics() } catch (_: Exception) {}
                    if (attempts < 3) {
                        val delayMs = when (attempts) { 1 -> 3000L; 2 -> 8000L; else -> 0L }
                        Thread.sleep(delayMs)
                    }
                }
            }
            if (result == null) {
                result = lastFailure ?: "Update check failed (no attempts succeeded)"
                store.prefs.edit().putString("update_error", result).apply()
            }
            busy.set(false)
            main.post { PanelService.instance?.state("update_available", availableState()); callback?.invoke(result) }
        }
    }
    private fun logWifiDiagnostics() {
        try {
            val wm = c.applicationContext.getSystemService(android.content.Context.WIFI_SERVICE) as? android.net.wifi.WifiManager ?: return
            val ci: android.net.wifi.WifiInfo? = wm.connectionInfo
            if (ci == null) return
            PanelLog.i("Update network netId=${ci.networkId} ssid='${ci.ssid}' rssi=${ci.rssi} speed=${ci.linkSpeed} Mbps")
        } catch (_: Exception) {}
    }
    fun install(activity: MainActivity, callback: (String) -> Unit) {
        if (!activity.settingsAuthenticated) return
        val release = latest() ?: return
        if (release.code <= BuildConfig.VERSION_CODE || !busy.compareAndSet(false, true)) return
        installing.set(true)
        if (!KioskPolicy(c).owner && !c.packageManager.canRequestPackageInstalls()) {
            busy.set(false); installing.set(false)
            activity.leaveLockTaskForSystemPrompt()
            activity.openSystemIntent(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}")))
            callback("Allow updates from Evans-HAKiosk, then tap Install update again"); return
        }
        callback("Downloading and verifying APK…")
        worker.execute {
            try {
                val target = File(c.cacheDir, "updates/update.apk").apply { parentFile?.mkdirs(); delete() }
                val connection = open(release.apk)
                try { connection.inputStream.use { input -> target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024); var total = 0L
                    while (true) {
                        val n = input.read(buffer); if (n < 0) break
                        total += n; require(total <= 150L * 1024 * 1024) { "APK too large" }; output.write(buffer, 0, n)
                    }
                } } } finally { connection.disconnect() }
                verify(target, release)
                if (KioskPolicy(c).owner) {
                    silentInstall(target)
                    main.post { callback("Verified update submitted to Android PackageInstaller") }
                } else main.post {
                    if (activity.settingsAuthenticated && !activity.isFinishing) {
                        activity.leaveLockTaskForSystemPrompt()
                        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", target)
                        activity.openSystemIntent(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        callback("Verified APK opened in Android installer")
                    } else callback("PIN session expired; open Settings and install again")
                }
            } catch (e: Exception) {
                val failure = "Install failed: ${UpdateHttp.failure(e)}"
                PanelLog.i(failure)
                main.post { callback(failure) }
            } finally { busy.set(false); installing.set(false) }
        }
    }
    @Suppress("DEPRECATION")
    private fun verify(file: File, release: Release) {
        val pm = c.packageManager
        val archive = pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: error("Invalid APK")
        val running = pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        require(archive.packageName == c.packageName && archive.longVersionCode == release.code && archive.longVersionCode > running.longVersionCode) { "Package/version mismatch" }
        fun signatures(info: android.content.pm.PackageInfo): Set<String> = info.signingInfo?.apkContentsSigners?.map {
            MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) }
        }?.toSet() ?: emptySet()
        val current = signatures(running)
        // PackageManager verifies the APK schemes; apkContentsSigners contains ALL current signers.
        // A shared certificate in one chain/history is insufficient for multi-signer APK identity.
        // Deliberately require the exact set: this deployment does not permit key rotation.
        require(current.isNotEmpty() && current == signatures(archive)) { "Signing certificate mismatch" }
        PanelLog.i("Downloaded APK package, version and current signing certificates verified")
    }
    private fun silentInstall(file: File) {
        val installer = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName); setSize(file.length()); setInstallReason(PackageManager.INSTALL_REASON_POLICY)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { output -> file.inputStream().use { it.copyTo(output) }; session.fsync(output) }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val pi = PendingIntent.getBroadcast(c, id, Intent(c, InstallReceiver::class.java), flags)
                session.commit(pi.intentSender)
            }
        } catch (e: Exception) { installer.abandonSession(id); throw e }
    }
    // Explicit redirect processing follows HTTPS release assets across hosts without MIME checks.
    private fun open(url: String): HttpURLConnection = UpdateHttp.open(url, { PanelLog.i(it) })
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION") val confirmation = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            val activity = MainActivity.current
            if (confirmation != null && activity?.settingsAuthenticated == true) {
                activity.leaveLockTaskForSystemPrompt(); activity.openSystemIntent(confirmation)
            } else PanelLog.i("Fire OS requires update confirmation; return to PIN Settings and retry installation")
        } else PanelLog.i("PackageInstaller completed with status $status (0 = success)")
    }
}
