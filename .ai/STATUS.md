# Current goal
FEATURE-1 complete (all gaps resolved). Next: device test REL-1, then ISSUE-5/6/4 low-severity fixes.

# Done recently
- FEATURE-1-gap-4: log level select entity (INFO/DEBUG/VERBOSE) via MQTT discovery + command handler (34dc5d6)
- FEATURE-1-gap-1b: logs/dump/<id>/complete message with total_bytes, chunk_count, sha256 (0a0fe3f)
- Fix unregisterReceiver guards with per-receiver registered flags (0c7807a)
- ExceptionTracker + last_exception sensor (state+attributes) (728e1c9)
- Chunk pacing (50ms handler.postDelayed) to exportLogs() (ce4583d)
- UpdatesTest.CRLF fixture fix (.gitattributes -text rule + restored CR bytes) (6b948a8) — REV-8
- check.sh passes: lint + 94 tests + debug build
- FEATURE-1-gap-4b: d()/v() calls at MQTT/camera/policy lifecycle; VERBOSE stack traces + logcat capture (redacted); discovery test — 33fb219
- FEATURE-1-gap-5: docs/mqtt-log-export.md with two HA automation methods (MQTT listen, shell_command) — 1244ca6

# In progress
- None. All FEATURE-1 gaps resolved.

# Next steps (numbered, concrete)
1. REL-1: device-test FEATURE-1 on Fire OS tablet — set log_level to VERBOSE, enable MQTT discovery, verify export_logs button + log_export_status sensor in HA, press export_logs, confirm chunks at logs/dump/<id>/chunk/* with correct JSON (export_id, seq, lines), verify complete message SHA-256 matches reassembled text, test 60s rate-limit ("busy"), set log_level back to INFO
2. ISSUE-5: update check timeout after network restore — add delay + exponential backoff in UpdateManager/UpdateHttp
3. ISSUE-6: HA view fetch fails right after reconnect — retry when WebView/HA ready
4. ISSUE-4: APK downloaded three times before install — log PackageInstaller status, prevent duplicate runs
5. ISSUE-7: confirm screen-dim after=0s means disabled (check ScreenController.kt)
6. REV-6: verify ScreenController wake lock acquire() on Fire OS (low priority)
7. REV-7: fix WebView destroy thread-safety in MainActivity.kt:150 (low priority)

# Open questions / blockers
- None currently
