# Current goal
FEATURE-1 remaining gaps + ISSUE-5/6/4 low-severity fixes.

# Done recently
- Fixed unregisterReceiver guards with per-receiver registered flags (0c7807a)
- Added ExceptionTracker + last_exception sensor (state+attributes) (728e1c9)
- Added chunk pacing (50ms handler.postDelayed) to exportLogs() (ce4583d)
- Added UpdateManager.check() busy guard during install (ce4583d)
- check.sh passes: lint + 94 tests + debug build

# In progress
- None. Handing off for next session.

# Next steps (numbered, concrete)
1. FEATURE-1-gap-1b: add `logs/dump/<id>/complete` message with total_bytes, chunk_count, sha256 in PanelService.exportLogs()
2. FEATURE-1-gap-1c: add chunk reassembly tests to MqttLogExportTest.kt (incl. multi-byte UTF-8 split across chunks)
3. FEATURE-1-gap-4: add log level select entity (INFO/DEBUG/VERBOSE) via MQTT discovery + command handler
4. FEATURE-1-gap-5: write docs/mqtt-log-export.md with HA automation examples for chunk assembly + SHA-256 verification
5. ISSUE-5: update check timeout after network restore — add delay + exponential backoff in UpdateManager/UpdateHttp
6. ISSUE-6: HA view fetch fails right after reconnect — retry when WebView/HA ready
7. ISSUE-4: APK downloaded three times before install — log PackageInstaller status, prevent duplicate runs
8. ISSUE-7: confirm screen-dim after=0s means disabled (check ScreenController.kt)
9. REV-6: verify ScreenController wake lock acquire() on Fire OS (low priority)
10. REV-7: fix WebView destroy thread-safety in MainActivity.kt:150 (low priority)

# Open questions / blockers
- None currently
