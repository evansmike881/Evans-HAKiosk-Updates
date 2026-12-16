# Current goal
Address FEATURE-1-gap-1: wire MqttLogExport into PanelService for MQTT log export; close the gap between shipped code and usable functionality.

# Done recently
- CHANGELOG.md updated with sections for 1.0.1028775 and 1.0.1028147 (committed 6baeb30)
- FEATURE-1-gap-1 logged in ISSUES.md (high): no callers of MqttLogExport.exportLogs() or getChunks() at b488ffa
- RELEASED: v1.0.1028775 published to GitHub Updates repo at 2026-12-16T10:19Z; APK downloaded and archived in build/updates/release/1028775/

# In progress
- Next fix session: wire MqttLogExport into PanelService (MQTT command subscription or discovery button) so logs are actually exportable to Home Assistant

# Next steps (numbered, concrete)
1. Wire MqttLogExport.exportLogs() into PanelService on MQTT message receipt or expose via a new discovery button entity
2. Test on tablet with live HA environment
3. Update CHANGELOG.md [Unreleased] with user-facing change when gap is closed

# Open questions / blockers
- UPDATE: 1028775 APK does contain MqttLogExport.kt string pool entries (offsets ~491738, ~757469) — code shipped but not reachable; no discovery entities for log export
