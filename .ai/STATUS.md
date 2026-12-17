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
- `clearOldExports(statePrefix)`: subscribes to `<statePrefix>/logs/dump/#`, clears retained messages with empty payloads, unsubscribes. Uses 500ms timeout latch. Saves/restores transport callback.
- "Last log export" MQTT discovery sensor: `device_class=timestamp`, state topic `${statePrefix}/last_log_export/state`, attributes topic `${statePrefix}/last_log_export/attributes`.
- `MqttLogExport.getTail(text)`: returns last 16,000 chars cut at a line boundary.
- Tests added for `getTail()` and new sensor discovery payload.
- `entity()` helper in MqttDiscovery respects pre-set `state_topic` in extras.
- Updated `.ai/ISSUES.md`, `.ai/LOG.md`, `CHANGELOG.md`.

### Committed (7 commits)
1. `MqttConnection.kt`: add `retained` param to `publish()`, merge duplicate overloads
2. `MqttDiscovery.kt`: "Last log export" sensor discovery message
3. `PanelService.kt`: `retained=false` for dump messages, `clearOldExports()`, sensor state/attributes post-export
4. `MqttLogExport.kt`: `getTail()` method (16k limit, line-boundary cut)
5. Tests: `getTail()` and sensor discovery payload tests
6. Fix: compilation errors (CountDownLatch generic, callback scope, syntax)
7. Fix: entity() respects pre-set state_topic in extras

### Blocked
- Device test on Fire OS tablet required to verify MQTT retained message behavior end-to-end.

## Next steps
1. Device test FEATURE-2 on Fire OS tablet — verify log export delivery and cleanup
2. ISSUE-5: update check timeout after network restore
3. ISSUE-6: HA view fetch fails right after reconnect

## Open questions / blockers
- None currently (waiting on device test)
