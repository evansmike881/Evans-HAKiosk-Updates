package com.evans.hakiosk

import android.Manifest
import android.app.Activity
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.app.admin.SystemUpdatePolicy
import android.app.ActivityManager
import android.content.*

class AdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) { PanelLog.i("Device admin enabled; lockNow screen control available") }
    override fun onDisabled(context: Context, intent: Intent) { PanelLog.i("Device admin disabled; off mode falls back to dim") }
}

class KioskPolicy(private val c: Context) {
    val dpm = c.getSystemService(DevicePolicyManager::class.java)
    val admin = ComponentName(c, AdminReceiver::class.java)
    val owner get() = dpm.isDeviceOwnerApp(c.packageName)
    val active get() = dpm.isAdminActive(admin)
    val level get() = if (owner) "3 · Device owner" else if (active) "2 · Device admin" else "1 · Basic"
    private inline fun attempt(name: String, block: () -> Unit) {
        try { block(); PanelLog.i("Policy applied: $name; verify Fire OS honours it") }
        catch (e: Exception) { PanelLog.i("Fire OS policy unavailable: $name (${e.javaClass.simpleName})"); PanelLog.v("  at ${e.stackTrace.joinToString("\n  at ")}") }
    }
    fun apply(activity: Activity) {
        PanelLog.d("KioskPolicy apply: owner=$owner admin=$active level=${level}")
        if (owner) {
            attempt("lock-task allowlist") { dpm.setLockTaskPackages(admin, arrayOf(c.packageName)); dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE) }
            attempt("persistent HOME (if unsupported, lock-task remains the fallback)") {
                val filter = IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME); addCategory(Intent.CATEGORY_DEFAULT) }
                dpm.addPersistentPreferredActivity(admin, filter, ComponentName(c, "${c.packageName}.Launcher"))
            }
            attempt("disable keyguard") { dpm.setKeyguardDisabled(admin, true) }
            attempt("disable status bar") { check(dpm.setStatusBarDisabled(admin, true)) }
            attempt("OTA window 02:00–04:00") { dpm.setSystemUpdatePolicy(admin, SystemUpdatePolicy.createWindowedInstallPolicy(120, 240)) }
            setAmazonHidden(true)
        } else PanelLog.i("Basic/admin kiosk: system screen-pinning confirmation and escape gestures remain available")
        val am = c.getSystemService(ActivityManager::class.java)
        if (am?.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE) {
            attempt("start lock task") { activity.startLockTask() }
        } else PanelLog.i("Lock task already active; skipping startLockTask")
    }
    fun setAmazonHidden(hidden: Boolean) {
        if (!owner) return
        c.resources.getStringArray(R.array.amazon_overlay_packages).forEach { pkg ->
            attempt("${if (hidden) "hide" else "restore"} $pkg") { dpm.setApplicationHidden(admin, pkg, hidden) }
        }
    }
    fun settingsBars(visible: Boolean) {
        if (!owner) return
        attempt("${if (visible) "show" else "hide"} Settings system bars") {
            dpm.setStatusBarDisabled(admin, !visible)
            dpm.setLockTaskFeatures(admin, if (visible) DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO else DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
        }
    }
    fun grantCamera() {
        if (owner) attempt("grant camera") {
            dpm.setPermissionGrantState(admin, c.packageName, Manifest.permission.CAMERA, DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED)
        }
    }
    fun removeOwner(activity: Activity) {
        if (!owner) return
        setAmazonHidden(false)
        attempt("stop lock task") { activity.stopLockTask() }
        attempt("restore status bar") { dpm.setStatusBarDisabled(admin, false) }
        attempt("restore keyguard") { dpm.setKeyguardDisabled(admin, false) }
        attempt("remove HOME preference") { dpm.clearPackagePersistentPreferredActivities(admin, c.packageName) }
        attempt("remove OTA policy") { dpm.setSystemUpdatePolicy(admin, null) }
        attempt("remove lock-task allowlist") { dpm.setLockTaskPackages(admin, emptyArray()) }
        attempt("remove device owner") { dpm.clearDeviceOwnerApp(c.packageName) }
    }
}
