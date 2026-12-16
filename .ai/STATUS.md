# Current goal
FEATURE-1 remaining gaps + ISSUE-5/6/4 low-severity fixes.

# Done recently
- Added log level select entity (INFO/DEBUG/VERBOSE) via MQTT discovery + command handler (34dc5d6) — FEATURE-1-gap-4
- Added logs/dump/<id>/complete message with total_bytes, chunk_count, sha256 (0a0fe3f) — FEATURE-1-gap-1b
- Fixed unregisterReceiver guards with per-receiver registered flags (0c7807a)
- Added ExceptionTracker + last_exception sensor (state+attributes) (728e1c9)
- Added chunk pacing (50ms handler.postDelayed) to exportLogs() (ce4583d)
- Fixed UpdatesTest.CRLF fixture (.gitattributes -text rule + restored CR bytes) (6b948a8) — REV-8
- check.sh passes: lint + 94 tests + debug build

# In progress
- None. Context handoff complete.

# Next steps (numbered, concrete)
1. FEATURE-1-gap-5: write docs/mqtt-log-export.md with HA automation examples for chunk assembly + SHA-256 verification
2. REL-1: device-test FEATURE-1 — enable MQTT discovery on Fire OS tablet, verify export_logs button entity + log_export_status sensor appear in HA, press export_logs, confirm chunks arrive at logs/dump/<id>/chunk/*, verify last_exception sensor state+attributes, assemble chunks with SHA-256
3. REL-1: device-test FEATURE-1 — enable MQTT discovery on Fire OS tablet, verify export_logs button entity + log_export_status sensor appear in HA, press export_logs, confirm chunks arrive at logs/dump/<id>/chunk/*, verify last_exception sensor state+attributes, assemble chunks with SHA-256
4. ISSUE-5: update check timeout after network restore — add delay + exponential backoff in UpdateManager/UpdateHttp
5. ISSUE-6: HA view fetch fails right after reconnect — retry when WebView/HA ready
6. ISSUE-4: APK downloaded three times before install — log PackageInstaller status, prevent duplicate runs
7. ISSUE-7: confirm screen-dim after=0s means disabled (check ScreenController.kt)
8. REV-6: verify ScreenController wake lock acquire() on Fire OS (low priority)
9. REV-7: fix WebView destroy thread-safety in MainActivity.kt:150 (low priority)

# Open questions / blockers
- None currently
