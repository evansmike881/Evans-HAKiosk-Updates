# Session status – 2026-12-17 evening

## RELEASED v1.0.1030269 (2026-12-17)
https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1030269

### Changes in this release
- Log export: all logs/dump messages published with retained=false; old retained exports cleared before each export.
- 'Last log export' sensor via MQTT discovery (timestamp device_class, json_attributes).
- MqttLogExport.getTail(text): returns last 16000 characters cut at line boundary.
- entity() helper respects pre-set state_topic in extras.

### Validation
- 128 unit tests: all pass
- lintDebug: clean
- assembleRelease: clean

## FEATURE-2: Fix HA log export delivery
### Done
- `MqttConnection.publish()` now takes `retained: Boolean = true` parameter (default kept for state topics).
- All `logs/dump/*` messages published with `retained=false`.
- `clearOldExports(statePrefix)`: async cleanup using TopicCollector.
- "Last log export" MQTT discovery sensor.
- `MqttLogExport.getTail(text)`: returns last 16,000 chars cut at a line boundary.
- TopicCollector: thread-safe collector with quiet-period detection (8 test cases).

### Blocked
- Device test on Fire OS tablet required to verify MQTT retained message behavior end-to-end.

## Next steps
1. Device test FEATURE-2 and FEATURE-1-gap-retained on Fire OS tablet — verify log export delivery, cleanup of old retained dumps, 'Last log export' sensor updates.
2. ISSUE-5: update check timeout after network restore.
3. ISSUE-6: HA view fetch fails right after reconnect.

## Open questions / blockers
- None currently (waiting on device test)
