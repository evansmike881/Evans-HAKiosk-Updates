# Current goal
Investigate and fix P0 issues from 2026-12-16 on-device diagnostic logs: crash handler (ISSUE-1) and lock-task resume loop (ISSUE-2).

# Done recently
- Release v1.0.1028147 published locally at build/updates/release/1028147/
- AGENTS.md updated to global rules format; .ai/ memory files created
- scripts/check.sh created (lint + tests + assembleDebug)
- All prior issues from previous sessions resolved (QR crashes, motion camera binding, lint fixes)
- MqttLogExport.kt: chunked MQTT log export with SHA-256 integrity, password redaction, rate limiting
- MqttLogExportTest.kt with 17 tests covering redact, chunking, rate limiting, hashing

# In progress
- None (ready to begin ISSUE-1a: improve crash handler logging)

# Next steps (numbered, concrete)
1. Run scripts/check.sh to verify clean build
2. Begin ISSUE-1a: improve crash handler logging (record e.message, cause chain, top ~15 frames in diagnostic log synchronously)
3. Investigate ISSUE-2: Kiosk lock-task resume loop — check getLockTaskModeState() before startLockTask()
4. Address remaining open issues from 2026-12-16 diagnostics (ISSUE-3 through ISSUE-7)

# Open questions / blockers
- ISSUE-1 source unknown: need device logs to identify crash origin (unregisterReceiver/unbindService race, CameraX lifecycle, wake-lock/PendingIntent misuse, invalid WindowManager/brightness values)
- Debug-signed APK only; tablets with release-signed installation will reject it (signature mismatch)
- Need production keystore for signed releases
