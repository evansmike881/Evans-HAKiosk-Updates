# Session status – 2026-12-17 evening

## RELEASED v1.0.1030356 (2026-12-17)
https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1030356

### Changes in this release
- Log export getTail(): fixed empty tail attribute — `lastIndexOf('\n')` → `indexOf('\n')`. Tests rewritten to verify content.
- MQTT replaySession(): fixed `states.replay(::publish)` binding to `::publishState` (bare root topics).
- MQTT discovery reliability: `maxInflight` 10→64, one-shot retry for failed discovery publishes.
- Regression test `replayFirstKeyIsAvailabilityEnsuresPublishStateBindingNotBroken`.

### Validation
- scripts/check.sh: lint ✓, 132 unit tests 0 failures ✓, debug build ✓
- assembleRelease: clean
- SHA-256 verified on uploaded assets
- Release published as Latest

## Unreleased (not yet released)
- None.

### Open questions / blockers
- Device test on Fire OS tablet — verify entities appear as available after install (REL-1).
- Junk cleanup from REV-10 left out per reviewer request; clear manually from HA after tablet update.
- Device test for getTail() fix: re-test log export, confirm 'Last log export' attributes.tail is non-empty (REV-11).
