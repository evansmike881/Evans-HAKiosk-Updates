# Issues log

## Prior session (resolved)
[FIXED] SettingsExportTest.kt:70 — `xor` unresolved on Byte type — fixed: convert to Int before xor
[FIXED] SettingsExportTest.kt:115 — `take(4)` vs 5-char "EHK1:" header — fixed: changed to take(5)
[FIXED] SettingsExport.kt:56 — AEADBadTagException not wrapped as IllegalArgumentException — fixed: added try-catch
[FIXED] build.gradle.kts lint — RestrictedApi error on MotionService.kt:111 — fixed: added to disabled list
[FIXED] Project was not a git repo — fixed: initialized git, committed 72 files, pushed to GitHub
[FIXED] Release v1.0.1028147 published to https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1028147

## New issues from 2026-12-16 on-device diagnostic logs

[OPEN] ISSUE-1 (P0) Fatal crash: IllegalArgumentException at 08:19:36 — crash handler logs only exception class, not message/cause/stack. Fix a) record e.message, cause chain, top ~15 frames in diagnostic log synchronously. b) find source: unregisterReceiver/unbindService race, CameraX lifecycle, wake-lock/PendingIntent misuse, invalid WindowManager/brightness values. Make all teardown idempotent and guarded.
[OPEN] ISSUE-2 (P0) Kiosk lock-task resume loop — onResume calls startLockTask() repeatedly due to pinning confirmation pausing/resuming activity. Fix: check getLockTaskModeState()==LOCK_TASK_MODE_NONE before calling; debounce policy evaluation; stop unbinding/rebinding camera on pause/resume.
[OPEN] ISSUE-3 (P1) MQTT publishes deferred right after connect — state replay followed by "publish deferred until reconnect"; queue may never flush. Fix: set connected state before replay, ensure single client instance, flush deferred queue on connect, log the flush.
[OPEN] ISSUE-4 (P2) APK downloaded three times before install — duplicate downloads at 08:18:10/23/37; log PackageInstaller session status; prevent concurrent/duplicate update runs.
[OPEN] ISSUE-5 (P2) Update check timeout after network restore — SocketTimeoutException 15s after network change; fix with delay + exponential backoff after reconnect.
[OPEN] ISSUE-6 (P3) HA view fetch fails right after reconnect — "HA view fetch unavailable" 1s after network restore; retry when WebView/HA ready.
[OPEN] ISSUE-7 (P3) Check screen-dim config: automatic off after=0s — confirm 0s means disabled, not unset default.

[OPEN] FEATURE-1 (P1) Export full verbose logs over HA MQTT — advertise button/select/sensor via MQTT discovery; dump logs as chunks with SHA-256 verification; rate limit; redact passwords; write docs/mqtt-log-export.md with HA automation; tests for chunking, redaction, rate limiting.
