# Session log
2026-12-14: Updated AGENTS.md to global rules format; created .ai memory files
2026-12-14: Read-only camera/motion review + fixed 5 issues; built release v1.0.1026313
2026-12-14: Camera motion detection verified working on Fire OS tablet
2026-12-14: Fixed SettingsExport.kt, SettingsImportActivity.kt, SettingsShareActivity.kt compilation errors; blocked by ZXing dependency sync and View API mismatches
2026-12-14: Fixed ZXing import path (barcodedetector?barcodescanner) and API mismatches; debug build passes
2026-12-14: released v1.0.1026632 to GitHub (https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1026632)
2026-12-14: Fixed QR crash (empty payload â†’ IllegalArgumentException) and motion camera binding (removed reflection, added diagnostics)
2026-12-15: released v1.0.1027204 to GitHub (https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1027204)
2026-12-15: Fixed QR crash and motion camera binding; released v1.0.1027204 (debug-signed APK)
2026-12-15: Fixed QR generation crash (ZXing encode 1x1 â†’ auto-version); published release v1.0.1027794
2026-12-15:  Fixed QR crash round 2: BarcodeEncoder reflection fallback + FileProvider paths; prepared release v1.0.1028082 locally
2026-12-15: scripts/check.sh created and verified; fixed xor type, header length, AEAD wrapping, RestrictedApi lint; build passes twice cleanly
2026-12-15: Initialized git repo, committed 72 files, pushed to GitHub. Published release v1.0.1028147 to Evans-HAKiosk-Updates
2026-12-16: Created MqttLogExport.kt with chunked MQTT log export, SHA-256 integrity, redaction; published release v1.0.1028775
2026-12-16: Ran on-device diagnostics; logged 7 open issues (ISSUE-1 through ISSUE-7) and FEATURE-1
2026-12-16: Archived v1.0.1028775 release; verified APK contents; logged FEATURE-1-gap-1 (no MQTT trigger); wrote CHANGELOG for 1.0.1028775 and 1.0.1028147
2026-12-16: fixed ISSUE-1a crash handler, ISSUE-2 lock-task resume loop, ISSUE-3 MQTT deferred publish, ISSUE-4 state cache cap, FEATURE-1-gap-1 MQTT log export integration

2026-12-16: Fixed teardown idempotency (MotionService/PanelService unregisterReceiver guards), UpdateManager busy guard, chunk pacing for exportLogs(), added log_export_last_error sensor; all checks pass

2026-12-16: Handoff — verified commits 0c7807a (teardown guards) + 728e1c9 (ExceptionTracker/last_exception); updated ISSUES.md gaps, REL-1 device-test steps; rewrote STATUS.md next-steps order
2026-12-16: Updated AGENTS.md path to D:\dev\Evans-HAKiosk, fixed gotchas, added DECISIONS entry; fixed UpdatesTest.CRLF fixture (REV-8); all checks pass
2026-12-16: FEATURE-1-gap-1b complete — Triple(totalBytes,totalChunks,sha256) return type + `logs/dump/<id>/complete` MQTT message with total_bytes/chunk_count/sha256/timestamp (0a0fe3f); updated STATUS.md next steps
2026-12-16: Fixed chunking (char boundaries, SHA-256 after truncation), topics (logs/dump/<id>/), removed test helpers, added reassembly/multi-byte/truncation/rate-limit tests; 3 fixes committed (3f6b6c8 + 99328c9)

2026-12-16: FEATURE-1-gap-4 done â€” log level select entity (INFO/DEBUG/VERBOSE) via MQTT discovery + PanelLog d()/v() methods; all checks pass
2026-12-16: FEATURE-1 gap-4b + gap-5 complete; 3 commits (33fb219, 1244ca6, c5c5bec); all gaps resolved, check.sh passes

2026-12-16: released v1.0.1029517 to GitHub (https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1029517) â€” device-test release

2026-12-16: Completed 4 fixes â€” ISSUE-1 safeWorker + PIN validation, FEATURE-1-gap-1f log_export_status discovery, last_crash persistence across restarts, executor audit (REV-n); 3 commits, all checks pass

2026-12-17: released v1.0.1030099 to GitHub (https://github.com/evansmike881/Evans-HAKiosk/releases/tag/v1.0.1030099)

2026-12-17: released v1.0.1030163 to GitHub (https://github.com/evansmike881/Evans-HAKiosk/releases/tag/v1.0.1030163)

2026-12-17: Fixed log export: non-retained chunks/complete, clearOldExports() before each export, 'Last log export' sensor with attributes+tail, getTail() method, tests; 5 commits (773be75 d23c79e 832277c 21525c8 b60750d)
2026-12-17: Fixed compilation errors (CountDownLatch generic, callback scope, syntax) + entity() state_topic override; 2 commits; all checks pass
2026-12-17: Review round 2 fixes — TopicCollector.kt (new thread-safe collector with quiet-period detection), async clearOldExports() (no callback swap, dual patterns logs/dump/# + log_export/#, worker-thread cleanup), last_log_export/state+attributes RETAINED=true, 8 TopicCollector unit tests; corrected ISSUES/STATUS device-test steps (HA button trigger, release build); check.sh passes

2026-12-17: released v1.0.1030269 to GitHub (https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1030269)
2026-12-17: Fixed REV-10 MQTT replay binding regression — states.replay(::publish) sent bare root topics; changed to ::publishState, added maxInflight=64 + discovery retry, regression test. check.sh passes (lint clean, all tests pass, debug build). Junk cleanup left out per reviewer request.
2026-12-17: released v1.0.1030315 to GitHub (https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1030315) - MQTT replaySession binding fix + discovery reliability
2026-12-17: Fixed getTail() empty tail bug — lastIndexOf ? indexOf, rewrote content-aware tests; all checks pass (lint clean, 34 tests, debug build)

2026-12-17: released v1.0.1030356 to GitHub (https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1030356)
2026-12-17: Robustness fixes — UpdateManager retry (3 attempts, 3s/8s backoff), connectTimeout 8s, Wi-Fi diagnostics logging; dashboard-bridge.js backoff retry (1,2,5,15,30s then 60s) + conn ready listener + viewsRecovered callback; 7 unit tests in RetryPolicyTest; check.sh passes (lint clean, 139 tests, debug build)

2026-12-17: released v1.0.1030432 to GitHub (https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1030432)

2026-12-24: QR scanner minimum display delay (3s hold), APK URL embedding in encrypted payload, missing APK detection with install prompt, lint fix for ByteArrayOutputStream.toString minSdk
2026-12-24: Fixed QR overload ambiguity, committed ehk1:// prefix support and motion awake check (5541e12). Build/tests/lint all passing.
2026-12-24: released v1.0.1040595 to GitHub (https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1040595)
2026-12-24: QR easier to scan â€” size 280dpâ†’500dp, EC Level Lâ†’M, 4-module quiet zone, explicit size hints to ZXing writer
