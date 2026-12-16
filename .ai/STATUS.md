# Current goal
Fix remaining P2 issues: ISSUE-5 (update check timeout after network restore), ISSUE-6 (HA view fetch fails after reconnect).

# Done recently
- Updated AGENTS.md with Z:\ path and new Gotchas (core.fileMode, reset-hard)
- Added REL-2 to ISSUES.md (lost follow-up changes)
- Logged path/fileMode decision in DECISIONS.md
- Fixed MqttLogExport.kt compilation errors: PanelLog.w/e→i, ByteArray chunking fix, regex empty password match
- Fixed MqttLogExportTest.kt: String.count()→split(), reset exporting flag between tests, malformed JSON input
- Implemented ISSUE-1a (47b0425): crash handler logs e.message, cause chain (10 deep), top 15 frames synchronously
- Committed ISSUE-2 fix (5ff90fa): skip startLockTask when already in lock task mode; secondary guard in onResume()
- Committed ISSUE-3 fix (7b78d2a): check client connected before replay, log flush count, non-retained discovery, entity count logging
- Committed MQTT state cache size cap (81152ec): 50 entry limit with oldest-first eviction; added test
- Committed FEATURE-1-gap-1 fix (1566034): export_logs button + log_export_status sensor discovery; PanelService.exportLogs() command handler
- All checks pass: lint + 84 tests + debug build

# In progress
- ISSUE-5: Update check timeout after network restore — SocketTimeoutException 15s after network change; fix with delay + exponential backoff after reconnect

# Next steps (numbered, concrete)
1. Read UpdateManager.kt and UpdateHttp.kt to understand update check flow
2. Fix ISSUE-5: add delay + exponential backoff after network restore before first update check
3. Continue with ISSUE-6: HA view fetch fails right after reconnect; retry when WebView/HA ready

# Open questions / blockers
- None currently
