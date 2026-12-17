# Session status – 2026-12-17 evening

## RELEASED v1.0.1030315 (2026-12-17)
https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1030315

### Changes in this release
- MQTT: fixed tablet showing unavailable in HA after startup — `replaySession()` bound to wrong publish method (`::publish` instead of `::publishState`).
- MQTT: discovery reliability — `maxInflight` increased from 10 to 64, added one-shot retry for failed discovery publishes.
- Regression test `replayFirstKeyIsAvailabilityEnsuresPublishStateBindingNotBroken` in MqttStateCacheTest.

### Validation
- assembleRelease: clean
- SHA-256 verified on uploaded assets
- Release published as Latest

## Unreleased fix (not yet released)
- getTail() empty tail bug — `lastIndexOf('\n')` → `indexOf('\n')`; rewrote content-aware tests. All checks pass. Needs device test on Fire OS.

### Open questions / blockers
- Device test on Fire OS tablet — verify entities appear as available after install (REL-1).
- Junk cleanup from REV-10 left out per reviewer request; clear manually from HA after tablet update.
- Device test for getTail() fix: re-test v1.0.1030315 log export, confirm 'Last log export' attributes.tail is non-empty (REV-11).
