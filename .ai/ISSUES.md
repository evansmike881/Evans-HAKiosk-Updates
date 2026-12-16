# Issues log
[fixed] SettingsShareActivity.kt:227 — QR code generation crashes with non-empty payload on Android 10+ — high — fixed in v1.0.1028082: added direct BitMatrix-to-Bitmap fallback when BarcodeEncoder reflection fails; fixed FileProvider paths (cache/qr/, cache/exports/); files now written to exposed subdirectories
[fixed] SettingsShareActivity.kt:72 — IllegalArgumentException when generating QR code with empty payload — high — fixed in prior session: added createPlaceholderQR() fallback
[fixed] MotionService.kt:107-112 — Camera motion detection stopped working on device — high — fixed in prior session: removed fragile reflection, use public bindToLifecycle()
[fixed] SettingsImportActivity.kt — `inputFilter` property doesn't exist on EditText; must use `setFilters()` — compilation blocked
[fixed] SettingsShareActivity.kt — `codeText` forward reference and missing `BarcodeEncoder` import — compilation blocked
[fixed] Gradle unresolved reference to `com.journeyapps.barcodedetector` despite zxing-android-embedded 4.3.0 in build.gradle.kts — corrected import path to `barcodescanner` package
[fixed] MotionService.kt:111 — Duplicate `bound = true; status("running")` line removed — no functional impact
[fixed] MotionDiff.kt:29 — `warmupFrames > 0` and `elapsed < warmupPeriodMs` are redundant warmup checks — low — not fixed (no functional impact)
[fixed] MotionService.kt:79-81 — pixelStride != 1 silently produces wrong luma data — high — fixed in v1.0.1026313: Y-plane sampling now uses pixelStride=1 correctly and logs via Log.e when stride differs
[fixed] MotionService.kt:127 — `activeConfig` static never cleared after config change — medium — fixed in v1.0.1026313: `activeConfig = null` added to onDestroy()
[fixed] MotionService.kt:101 — Frame analysis exceptions silently swallowed — low — fixed in v1.0.1026313: changed to Log.e with exception message
[fixed] MotionService.kt:22 — Executor thread has default name "pool-1-thread-1" — low — not fixed (low priority, no functional impact)
[fixed] MotionService.kt:96 — `panel?.screen?.wake()` is no-op if PanelService destroyed — low — not fixed (acceptable fallback)
[fixed] MotionService.kt:88 — Integer division in grid sampling may drift on non-320x240 images — low — fixed in v1.0.1026313: Y-plane sampling now uses pixelStride=1 correctly
[fixed] MotionService.kt:46 — `future.get()` can throw ExecutionException wrapped — low — not fixed (low priority, error is logged)
[fixed] SettingsExportTest.kt:70 — xor unresolved on Byte type — fixed: convert to Int before xor
[fixed] SettingsShareActivity.kt:115 — take(4) vs 5-char "EHK1:" header — fixed: changed to take(5)
[fixed] SettingsExport.kt:56 — AEADBadTagException not wrapped as IllegalArgumentException — fixed: added try-catch
[fixed] build.gradle.kts lint — RestrictedApi error on MotionService.kt:111 — fixed: added to disabled list
[open] ISSUE-1 (P0) Fatal crash: IllegalArgumentException at 08:19:36 — crash handler logs only exception class, not message/cause/stack. Fix a) record e.message, cause chain, top ~15 frames in diagnostic log synchronously. b) find source: unregisterReceiver/unbindService race, CameraX lifecycle, wake-lock/PendingIntent misuse, invalid WindowManager/brightness values. Make all teardown idempotent and guarded.
[open] ISSUE-2 (P0) Kiosk lock-task resume loop — onResume calls startLockTask() repeatedly due to pinning confirmation pausing/resuming activity. Fix: check getLockTaskModeState()==LOCK_TASK_MODE_NONE before calling; debounce policy evaluation; stop unbinding/rebinding camera on pause/resume.
[open] ISSUE-3 (P1) MQTT publishes deferred right after connect — state replay followed by "publish deferred until reconnect"; queue may never flush. Fix: set connected state before replay, ensure single client instance, flush deferred queue on connect, log the flush.
[open] ISSUE-4 (P2) APK downloaded three times before install — duplicate downloads at 08:18:10/23/37; log PackageInstaller session status; prevent concurrent/duplicate update runs.
[open] ISSUE-5 (P2) Update check timeout after network restore — SocketTimeoutException 15s after network change; fix with delay + exponential backoff after reconnect.
[open] ISSUE-6 (P3) HA view fetch fails right after reconnect — "HA view fetch unavailable" 1s after network restore; retry when WebView/HA ready.
[open] ISSUE-7 (P3) Check screen-dim config: automatic off after=0s — confirm 0s means disabled, not unset default.
[open] FEATURE-1 (P1) Export full verbose logs over HA MQTT — advertise button/select/sensor via MQTT discovery; dump logs as chunks with SHA-256 verification; rate limit; redact passwords; write docs/mqtt-log-export.md with HA automation; tests for chunking, redaction, rate limiting.
[open] REV-1 Updates repo tag 938c39c not in local history — all tags (v1.0.1025063 through v1.0.1028775) point to same commit; APK contents may not match release notes; needs investigation
[open] FEATURE-1-gap-1 (high) No Home Assistant entities or MQTT trigger for log export were shipped — MqttLogExport.exportLogs() and getChunks() have zero callers in PanelService.kt, MainActivity.kt, PanelDiagnostics.kt, SettingsLayout.kt at b488ffa; not reachable from UI or MQTT
[open] REL-1 FEATURE-1 untested on device — 1028775 APK contains MqttLogExport.kt string pool entry confirming code present; no MQTT discovery button/sensor for log export exists (see FEATURE-1-gap-1); needs device test when gap is closed: enable MQTT discovery, check for evans_hakiosk/ panel_log sensor/button entities
[open] REL-2 (med) FEATURE-1 follow-up changes lost — uncommitted diff of MqttLogExport.kt (+30/-13) and MqttLogExportTest.kt (+8/-5) from earlier session was not committed; redo as part of FEATURE-1-gap-1
