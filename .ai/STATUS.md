# Session status – 2026-12-17 evening

## RELEASED v1.0.1030432 (2026-12-17)
https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/tag/v1.0.1030432

### Changes in this release
- Update check retry: `check()` retries manifest fetch up to 3 attempts (3s then 8s backoff) for connection-level failures; lowered connectTimeout from 15s to 8s; logs Wi-Fi diagnostics per attempt.
- HA view fetch recovery: dashboard-bridge.js retries failed refresh with backoff (1,2,5,15,30s then 60s); attaches conn ready listener early; logs recovery count via viewsRecovered callback.

### Validation
- scripts/check.sh: lint ✓, 143 unit tests 0 failures ✓, debug build ✓
- assembleRelease: clean
- SHA-256 verified on uploaded assets
- Release published as Latest

## Unreleased (not yet released)
- None.

### Open questions / blockers
- Device test on Fire OS tablet — verify entities appear as available after install (REL-1).
- DEVICE TEST needed for ISSUE-5: test update check retry on flaky network.
- DEVICE TEST needed for ISSUE-6: test dashboard-bridge.js backoff recovery on reconnect.
