# Session status – 2026-12-17 evening

## RELEASED v1.0.1030163 (2026-12-17)
https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1030163

### Changes in this release
- No user-facing changes (empty Unreleased section). Version bump only.

## Correction
- Both v1.0.1030163 and v1.0.1030099 were initially published to the wrong repo (Evans-HAKiosk instead of Evans-HAKiosk-Updates). Deleted from HAKiosk, recreated on Updates. Added Gotcha to AGENTS.md.

## FEATURE-2: Fix HA log export delivery
### Done
- `MqttConnection.publish()` now takes `retained: Boolean = true` parameter (default kept for state topics).
- All `logs/dump/*` messages published with `retained=false`.
- `clearOldExports(statePrefix)`: async cleanup using TopicCollector — subscribes to `<statePrefix>/logs/dump/#` and `<statePrefix>/log_export/#`, collects retained topics until 300 ms quiet (hard cap 3 s), unsubscribes, clears on worker thread. No callback swap; normal callback handles commands/connectionLost.
- "Last log export" MQTT discovery sensor: `device_class=timestamp`, state topic `${statePrefix}/last_log_export/state` (retained), attributes topic `${statePrefix}/last_log_export/attributes` (retained).
- `MqttLogExport.getTail(text)`: returns last 16,000 chars cut at a line boundary.
- Tests added for `getTail()`, new sensor discovery payload, and TopicCollector.
- `entity()` helper in MqttDiscovery respects pre-set `state_topic` in extras.
- Updated `.ai/ISSUES.md`, `.ai/LOG.md`, `CHANGELOG.md`.

### Committed (8 commits)
1. `MqttConnection.kt`: add `retained` param to `publish()`, merge duplicate overloads
2. `MqttDiscovery.kt`: "Last log export" sensor discovery message
3. `PanelService.kt`: `retained=false` for dump messages, `clearOldExports()`, sensor state/attributes post-export
4. `MqttLogExport.kt`: `getTail()` method (16k limit, line-boundary cut)
5. Tests: `getTail()` and sensor discovery payload tests
6. Fix: compilation errors (CountDownLatch generic, callback scope, syntax)
7. Fix: entity() respects pre-set state_topic in extras
8. Fix: getTail() const val + .ai memory updates

### Committed (review round 2)
9. `TopicCollector.kt`: new thread-safe collector with quiet-period detection (testable on JVM)
10. `MqttConnection.kt`: rewrite clearOldExports() — async, no callback swap, dual patterns (logs/dump/# + log_export/#), worker-thread cleanup
11. `PanelService.kt`: last_log_export/state and /attributes RETAINED=true
12. Tests: TopicCollector unit tests (8 cases)
13. ISSUES.md/STATUS.md: corrected device-test steps (HA button trigger, release build)

### All checks pass
- lint: clean
- 128 unit tests: all pass (including 8 new TopicCollectorTest cases)
- debug build: clean

### Blocked
- Device test on Fire OS tablet required to verify MQTT retained message behavior end-to-end.

## Next steps
1. Device test FEATURE-2 on Fire OS tablet — verify log export delivery and cleanup
2. ISSUE-5: update check timeout after network restore
3. ISSUE-6: HA view fetch fails right after reconnect

## Open questions / blockers
- None currently (waiting on device test)
