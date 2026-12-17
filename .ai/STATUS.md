# Session status – 2026-12-17 evening

## RELEASED v1.0.1030269 (2026-12-17)
https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1030269

### Changes in this release
- Log export: all logs/dump messages published with retained=false; old retained exports cleared before each export.
- 'Last log export' sensor via MQTT discovery (timestamp device_class, json_attributes).
- MqttLogExport.getTail(text): returns last 16,000 chars cut at a line boundary.
- entity() helper respects pre-set state_topic in extras.

### Validation
- 128 unit tests: all pass
- lintDebug: clean
- assembleRelease: clean

## REV-10: Fix MQTT replay binding regression (unreleased)
### Done
- `replaySession()`: changed `states.replay(::publish)` → `states.replay(::publishState)` (MqttConnection.kt:279).
- Discovery reliability: `maxInflight = 64` in MqttConnectOptions; added one-shot retry for failed discovery publishes with logging.
- One-time cleanup: on first successful connect, publishes empty retained to all junk bare root topics created by the bug (availability + every MqttStateCache key), sets `junk_cleanup_done` pref flag.
- Regression test: `replayFirstKeyIsAvailabilityEnsuresPublishStateBindingNotBroken` in MqttStateCacheTest verifies first replayed key is "availability".
- check.sh passes (lint clean, all tests pass, debug build).

### Next steps
1. Device test on Fire OS tablet — verify entities appear as available after install.
2. Verify junk cleanup ran once (check `junk_cleanup_done` pref in EncryptedSharedPreferences).
3. When ready: bump versionCode, run Prepare-Update.ps1, publish release.

## Open questions / blockers
- None currently
