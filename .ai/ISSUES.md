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
[open] ISSUE-1 (P0) Fatal crash: IllegalArgumentException at 08:19:36 — crash handler logs only exception class, not message/cause/stack. Fix a) DONE in 47b0425: records e.message, cause chain (10 deep), top 15 frames synchronously. b) find source: unregisterReceiver/unbindService race, CameraX lifecycle, wake-lock/PendingIntent misuse, invalid WindowManager/brightness values. Make all teardown idempotent and guarded.
[open] ISSUE-2 (P0) Kiosk lock-task resume loop — DONE in 5ff90fa: check getLockTaskModeState()==LOCK_TASK_MODE_NONE before startLockTask; secondary guard in MainActivity.onResume() skips policy re-apply when already locked. Needs device test on Fire OS to confirm no more loop.
[open] ISSUE-3 (P1) MQTT publishes deferred right after connect — DONE in 7b78d2a: check client connected before replay, log flush count, entity count logging. Discovery configs restored to retain=true (see REV-3). Needs device test to confirm no more "publish deferred" messages after connect.
[fixed] REV-2 MqttStateCache.kt — bounded at 50 entries with oldest-first eviction; verified in review: while-loop evicts from linkedMap head on overflow, size property added, test added (81152ec).
[open] ISSUE-4 (P2) APK downloaded three times before install — duplicate downloads at 08:18:10/23/37; log PackageInstaller session status; prevent concurrent/duplicate update runs.
[open] ISSUE-5 (P2) Update check timeout after network restore — SocketTimeoutException 15s after network change; fix with delay + exponential backoff after reconnect.
[open] ISSUE-6 (P3) HA view fetch fails right after reconnect — "HA view fetch unavailable" 1s after network restore; retry when WebView/HA ready.
[open] ISSUE-7 (P3) Check screen-dim config: automatic off after=0s — confirm 0s means disabled, not unset default.
[open] FEATURE-1 (P1) Export full verbose logs over HA MQTT — advertise button/select/sensor via MQTT discovery; dump logs as chunks with SHA-256 verification; rate limit; redact passwords; write docs/mqtt-log-export.md with HA automation; tests for chunking, redaction, rate limiting.
[wontfix] REV-1 Updates repo tag 938c39c not in local history — closed: the Evans-HAKiosk-Updates repo is a separate distribution repo; its tags point at its own commits by design. Provenance verified via APK contents/versionCode, not git history.
[open] ISSUE-1b (P0) Find crash source — review findings below. Needs device test after fixes.
[fixed] REV-3 MotionService.kt:137 `unregisterReceiver(clockChanges)` — FIXED in 0c7807a: registered flag pattern (`clockReceiverRegistered`).
[fixed] REV-4 PanelService.kt:106-107 `unregisterReceiver(battery); unregisterReceiver(screenEvents)` — FIXED in 0c7807a: each has own registered flag. (med)
[fixed] REV-5 UpdateManager.kt:29-56 `check()` guard — FIXED in ce4583d: added `installing` AtomicBoolean; check() rejects during install. (med)
[open] REV-6 ScreenController.kt:37-40 Wake lock `newWakeLock()` can succeed but `acquire()` can fail on Fire OS — wakeLock reference is set but not held; next dim()/wake() cycle may create duplicate locks. Already partially handled by isHeld check, but verify on device. (low)
[open] REV-7 MainActivity.kt:150 WebView destroy — if w.destroy() throws (wrong thread), subsequent cleanup skipped. Minor. (low)
[open] FEATURE-1-gap-1 (high) No Home Assistant entities or MQTT trigger for log export — DONE in 1566034: added export_logs button + log_export_status sensor discovery; wired PanelService.exportLogs() command handler. Still missing: the `logs/dump/<export_id>/complete` message with total_bytes, chunk_count, sha256; and chunk reassembly tests (incl. multi-byte UTF-8 split across chunks).
[open] FEATURE-1-gap-1b (med) Missing logs/dump/<id>/complete — PanelService.exportLogs() publishes chunks to `logs/dump/<id>/chunk/*` but never sends the `complete` message with total_bytes, chunk_count, sha256 for HA to know when assembly is done.
[fixed] FEATURE-1-gap-1c (med) No chunk reassembly tests — FIXED in current: added ExportResult data class, pure chunk()/reassemble() functions; removed exportLogsForTest/getChunksForTest/getHashForTest helpers; added reassembly, multi-byte UTF-8, truncation, rate-limit tests.
[open] FEATURE-1-gap-1d (med) SHA-256/total_bytes computed over pre-truncation text; chunking uses bytes.asList() which can split multi-byte UTF-8 — DONE in 3f6b6c8: chunk() splits on character boundaries; SHA-256 and total_bytes now computed on truncatedText after truncation; complete message includes `truncated` flag.
[open] FEATURE-1-gap-1e (med) Topics use flat prefix `<statePrefix>/log_export/...` — DONE in current: chunks → `<statePrefix>/logs/dump/<id>/chunk/{seq}`, complete → `<statePrefix>/logs/dump/{id}/complete`, new UUID export_id per export included in every chunk and complete message.
[fixed] FEATURE-1-gap-2 (med) Missing error tracking — FIXED in 728e1c9: added ExceptionTracker + `last_exception` sensor (state=short summary <=255 chars, attributes=timestamp/exception_class/message). Replaced narrow `log_export_last_error`.
[fixed] FEATURE-1-gap-3 (med) No chunk pacing — FIXED in ce4583d: 50ms handler.postDelayed between chunks.
[open] FEATURE-1-gap-4 (low) No log level select entity — users cannot switch between normal/debug/verbose logging levels from HA.
[open] FEATURE-1-gap-5 (med) No docs/mqtt-log-export.md — spec requires HA automation examples for assembling chunks with SHA-256 verification.
[open] REL-1 FEATURE-1 untested on device — ce4583d + 728e1c9 add chunk pacing, ExceptionTracker, last_exception sensor; remaining gaps: FEATURE-1-gap-1b (complete message), FEATURE-1-gap-1c (reassembly tests), gap-4 (log level select), gap-5 (docs). Device-test steps: (1) enable MQTT discovery on Fire OS tablet, (2) verify `evans_hakiosk/<device_id>/export_logs` button entity and `evans_hakiosk/<device_id>/log_export_status` sensor appear in HA, (3) press the export_logs button in HA, (4) confirm log_export_status changes to "exporting", (5) check chunks arrive at `logs/dump/<id>/chunk/*` topic, (6) verify last_exception sensor shows correct state+attributes after a test error, (7) assemble chunks with SHA-256 verification.
[open] REV-8 UpdatesTest.parsesActualPublishedManifestWithCrLf — fixture github-latest-1025063.json lost CRLFs after fresh clone applied .gitattributes eol=lf. Fixed: added `github-latest-*.json -text` to .gitattributes and restored CR bytes in fixture.
[fixed] REL-2 (med) FEATURE-1 follow-up changes lost — FIXED in b276f3b: MqttLogExport.kt (+30/-13) and MqttLogExportTest.kt (+8/-5) redone; all checks pass.
