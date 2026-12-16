Note: the project is now opened from the mapped drive Z:\ (\\192.168.4.229\html\!HA Addons\Evans-HAKiosk) instead of the UNC path, and core.fileMode is set to false for this repo. Use Z:\ for all commands (no pushd needed). Update AGENTS.md: project path, and Gotchas ("open via Z:, not the UNC path"; "core.fileMode=false, so change exec bits with git update-index --chmod=+x"; "never use git reset --hard"). Note it in .ai/DECISIONS.md. The FEATURE-1 follow-up changes were lost earlier (there is no Step 0 work): log it as REL-2 and redo it as part of FEATURE-1-gap-1.

You are an autonomous engineer working on my Home Assistant kiosk app
(Evans-HAKiosk, Android/Kotlin) in the current project folder. Follow my
global AGENTS.md rules, with the extra permissions and rules below.
Work without asking me questions unless truly blocked.

## Permissions for this task (these override the global "stop and ask")
- You MAY run scripts/check.sh (lint, tests, debug build) as often as
  needed. On Windows run it through Git Bash; on the UNC path use
  `pushd`.
- You MAY make local git commits, always with explicit file paths
  (`git commit -m "..." -- <files>`), never `git add -A`.
- You may NOT push, tag, bump versions, build or publish releases, or
  delete files. This task never releases anything: when the work is
  ready for a release, stop and tell me to run `/release`. (An earlier
  autonomous session published v1.0.1028775 untested; see REL-1. That
  must not happen again.)
- Never touch release.jks, keystore.properties, signing-backup/,
  local.properties, version-counter.properties or the build archive
  (build/updates/).

## Memory (most important)
Your context is limited and this chat WILL end. Files are your only
memory. Use the files in the global rules:
- .ai/STATUS.md: the handoff. Item 1 of "Next steps" must be precise
  enough for a fresh session to continue with no other context.
- .ai/ISSUES.md: `[open|fixed|wontfix] ID file:line — severity — problem — fix`
  (global rules format; severity high/med/low). Keep existing IDs.
  Write `unknown` until you've found the file. Extra states go in the
  fix text:
    fixed  → include the commit hash
    blocked → keep [open], fix text "BLOCKED: <notes>"
    device-only → [fixed] + "needs device test: <exact steps>"
- .ai/DECISIONS.md: append design decisions as you make them.
- .ai/LOG.md: one line per session.
- CHANGELOG.md: one plain-English line under ## [Unreleased] per
  user-facing fix or feature.
Update STATUS.md and ISSUES.md after EVERY fix, not at the end.

## Startup
1. Read AGENTS.md and .ai/STATUS.md (and .ai/ISSUES.md).
2. Save this entire prompt to .ai/TASK_PROMPT.md, replacing any older
   version, and commit it (`-- .ai/TASK_PROMPT.md`), so future sessions
   can reread the rules.
3. Add every entry from "Known issues" below to .ai/ISSUES.md as
   [open], unless it's already there (match on issue ID). Don't
   duplicate or reword existing lines.
4. scripts/check.sh already exists (lint, tests, assembleDebug; needs
   Git Bash on Windows). Don't change it unless it's broken.
5. Run scripts/check.sh and record any failures in .ai/ISSUES.md.
6. Start with "Step 0" below, then the work loop. If STATUS.md has
   Next steps from an earlier session that conflict with this order,
   tell me in one line and follow this prompt.

## Step 0: uncommitted follow-up work (do this first)
The working tree has uncommitted changes from the earlier session:
`app/.../MqttLogExport.kt` (+30/-13), `MqttLogExportTest.kt` (+8/-5)
and possibly `CHANGELOG.md`. They were NOT in release 1.0.1028775.
1. Show `git diff` for them and work out what they do.
2. If they're a sensible, complete follow-up to FEATURE-1 and
   scripts/check.sh passes: commit them
   (`fix(mqtt): FEATURE-1 follow-up — <what>`), add an [Unreleased]
   CHANGELOG line if user-facing, and update ISSUES.
3. If they're half-finished or unclear: don't revert. Finish them if
   the intent is obvious; otherwise record what they do in STATUS.md
   Open questions, leave them uncommitted, and move on to ISSUE-1a
   only if check.sh still passes with them in place. Never leave the
   build broken.

## Target environment (keep all fixes compatible)
- Latest release 1.0.1028775 (Build 1028775, untested); logs below came from 1.0.1028147
- Device: Amazon Fire tablet KFRAWI, Fire OS, Android API 30
- WebView: com.amazon.webview.chromium
  146.amazon-webview-v146-7680.7680.219.77
- Kiosk mode: Device admin, NOT device owner (screen-pinning
  confirmation and escape gestures remain available)
- Features: HA dashboard in a WebView (login kept in WebView cookies),
  MQTT foreground service with HA discovery, front camera via CameraX
  (320x240, analysis capped at 2fps, bound to the foreground-service
  lifecycle), schedule 07:00-23:00, screen dim/wake, self-update from
  GitHub releases (download APK, verify signature, package replace).
- Fire OS-specific behaviour (lock task, screen-off camera, deferred
  alarms, background launch limits) can't be proven by unit tests.
  Write tests where you can, and mark fixes that depend on it
  "needs device test" with exact steps for me to run on the tablet.

## Known issues (from on-device diagnostic logs, 2026-12-16)

### ISSUE-1 (P0): Fatal crash, IllegalArgumentException
Log sequence:
  08:18:40 Boot/package replacement received (app just self-updated)
  08:18:41 Single MQTT foreground-service owner started without
           persistent CPU/Wi-Fi locks
  08:18:41 Dashboard diagnostic: reload: initial
  08:18:42 Resume: re-evaluating kiosk policy -> start lock task
  08:18:42 Network restored; no dashboard reload
  08:18:42 MQTT connect-complete (reconnect=false); state replay
  08:18:42 MQTT publish deferred until reconnect (x3)
  08:18:42 reconcileSchedule: inSchedule=true, bound=false
  08:18:42 Front camera bound to foreground-service lifecycle
  08:18:46 Screen wake: restoring brightness and live HA document
  08:19:36 Dashboard diagnostic: ...crash: IllegalArgumentException
  08:19:36 Fatal IllegalArgumentException; scheduling relaunch in 3s
  08:19:38 App relaunched
Tasks:
a) ISSUE-1a: the crash handler logs only the exception class. Make it
   record e.message, the cause chain and the top ~15 stack frames,
   written to the diagnostic log synchronously before the process
   dies. Do this FIRST so future crashes are diagnosable.
b) ISSUE-1b: find the likely source by code review. Prime suspects:
   unregisterReceiver() on an unregistered receiver, unbindService()
   on an unbound service, CameraX bind/unbind racing lifecycle
   changes, wake-lock/PendingIntent misuse, invalid values passed to
   WindowManager/brightness APIs. Make all teardown idempotent and
   guarded. Add tests for teardown called twice or out of order.

### ISSUE-2 (P0): Kiosk lock-task resume loop
Every onResume logs "Resume: re-evaluating kiosk policy (2 · Device
admin)" then "Policy applied: start lock task", sometimes 2-3 times in
the same second (08:16:56, 08:18:12 x3, 08:22:09 x2). Each cycle also
re-runs reconcileSchedule (always bound=false) and rebinds the camera.
Suspected cause: in device-admin mode startLockTask() shows the
system pinning confirmation, which pauses/resumes the activity, which
calls startLockTask() again.
Fix: only call startLockTask() when
ActivityManager.getLockTaskModeState() == LOCK_TASK_MODE_NONE; don't
re-apply policy on resumes caused by our own pinning dialog; debounce
policy evaluation. Stop unbinding/rebinding the camera on every
activity pause/resume when the service lifecycle owns it.

### ISSUE-3 (P1): MQTT publishes deferred right after connect-complete
"MQTT connect-complete (reconnect=false); retained online and complete
state replay" is immediately followed by ~5 "publish deferred until reconnect" and ~15 "discovery publish deferred" (08:16:58, and again
at 08:18:42). Nothing shows the deferred queue being flushed, so HA
discovery entities may be missing.
Fix: set connected state before replay (or check the client's real
state), make sure only one client instance exists, flush the deferred
queue on connect, and log the flush.

### FEATURE-1 status: SHIPPED in v1.0.1028775 (commit b488ffa), untested
The first version was released untested (REL-1). The APK does not
contain the "Log export status" entity or the `logs/dump` topic, so it
doesn't fully match the spec below. After ISSUE-1, ISSUE-2 and ISSUE-3:
compare the code with this spec, log each gap as `FEATURE-1-gap-<n>`
in ISSUES.md, fix them in priority order, and write the exact
"needs device test" steps for REL-1 (how I check each entity and an
export in Home Assistant).

### REL-1 (high): v1.0.1028775 published without checks
Already in ISSUES.md. You can't close it: it closes when I confirm the
device tests. Keep its device-test steps up to date.

### FEATURE-1 spec (for comparison):
### Export full verbose logs over the existing HA MQTT connection
Goal: I can pull the complete diagnostic log off the tablet from Home
Assistant, without touching the tablet or using adb.
Requirements:
1. Reuse the single MQTT foreground-service client (no second client)
   and the existing HA discovery setup. Depends on ISSUE-3's
   deferred-queue fix, so exports aren't silently held back.
2. Advertise these through HA MQTT discovery on the existing device:
   - button "Export diagnostic logs": triggers a full dump
   - select "Log level": INFO / DEBUG / VERBOSE, saved across
     restarts. VERBOSE adds full stack traces, MQTT/network/lifecycle
     detail and the app's own logcat (logcat -d --pid=<own pid>)
   - sensor "Last error": short summary (<= 255 chars, HA state
     limit) of the most recent exception, with timestamp and
     exception class+message in attributes
   - sensor "Log export status": idle / exporting / done / failed,
     with last export time, bytes and chunk count as attributes
3. Dump format: publish to <base_topic>/logs/dump/<export_id> as
   chunks of at most 64 KB each, QoS 1, retain=false (never retain
   logs on the broker). Each chunk is JSON:
   {"export_id","seq","total","app_version","build","device",
    "android_api","webview","generated_at","lines"}
   Finish with a <base_topic>/logs/dump/<export_id>/complete message
   containing the total bytes, total chunks and a SHA-256 of the full
   text, so the receiver can check nothing is missing.
4. Rate limit: ignore export requests while one is running, and at
   most 1 export per 60 s. Pace chunks so a large dump can't block
   state publishes or starve the MQTT keepalive.
5. Redact before sending: passwords, MQTT credentials, HA
   access/refresh tokens, cookies, auth headers, URL query tokens.
   Camera frames or images must never be logged or sent (the app
   promises this on its settings screen).
6. Make the on-device log buffer big enough to be useful (e.g. a
   rotating file of a few MB in app storage) and make the on-screen
   "Export diagnostic logs" button use the same export code.
7. Write docs/mqtt-log-export.md with a ready-to-paste HA automation
   that, when the export button is pressed, collects the chunks for
   that export_id, checks the SHA-256, and saves the log to a file
   under /config/kiosk_logs/, plus a simpler "listen to the topic in
   MQTT settings" method.
8. Tests: chunking and reassembly (including multi-byte UTF-8 split
   across chunk boundaries), redaction, rate limiting, discovery
   payloads. Mark the end-to-end test against my real broker
   "needs device test" with exact steps.

### ISSUE-4 (P2): APK downloaded three times before install
"Downloaded APK package, version and current signing certificates
verified" at 08:18:10, 08:18:23, 08:18:37; package replaced only at
08:18:40. Each download was followed by a kiosk policy re-evaluation
(possibly the ISSUE-2 loop cancelling the install).
Fix: log PackageInstaller session status/results, prevent concurrent
or duplicate update runs, reuse an already-verified APK.

### ISSUE-5 (P2): Update check timeout after network restore
  08:16:57 Network restored
  08:17:55 Update check failed: SocketTimeoutException: failed to
           connect to github.com/4.159.108.160 (port 443) from
           /192.168.4.40 after 15000ms
  08:18:00 Retry succeeded (302 -> 302 -> 200 from
           release-assets.githubusercontent.com)
Fix: delay the first update check after a network change; exponential
backoff with retry.

### ISSUE-6 (P3): HA view fetch fails right after reconnect
08:16:58 "HA view fetch unavailable (login/offline/config); keeping
saved options", 1s after network restore. Retry once the WebView/HA
connection is ready.

### ISSUE-7 (P3): Check screen-dim config
"Screen dim; brightness=1; automatic off after=0s". Confirm 0s means
"disabled" and isn't an unset/default value. Close as [fixed] or
[wontfix] with a note.

Informational, not bugs: "Fire OS may defer alarms", "Low memory:
trimmed WebView memory cache", "escape gestures remain available".

## Work loop
1. Take the highest-priority [open] issue (or find new ones from tests,
   build warnings, linter output and code review, and log them).
2. Make the smallest correct fix.
3. Run scripts/check.sh. If it fails, fix or revert. Never leave the
   repo broken.
4. When it passes: git commit with a clear message naming the issue ID.
5. Update .ai/ISSUES.md, .ai/STATUS.md, CHANGELOG.md [Unreleased],
   and .ai/DECISIONS.md if you made a design choice.
6. Repeat.
If one issue fails 3 attempts, mark it BLOCKED (see Memory) and move
on. Never delete, skip or weaken tests to make them pass.

## Context handoff
After every 3 fixes, or sooner if context is over ~70% or you notice
you're forgetting earlier details or re-reading the same files:
1. Make sure everything is committed.
2. Do the global "Wrapping up" steps (rewrite STATUS.md, add a LOG.md
   line, update AGENTS.md only if stable facts changed).
3. Stop working and print exactly:
   === CONTEXT HANDOFF ===
   Open a new chat and type: /resume go

## When the work is ready for a release
This task never releases. When there are no [open] high-severity
issues left (other than REL-1 and ones I've approved), check.sh passes
twice from a clean tree, and everything is committed:
1. Do the global "Wrapping up" steps.
2. List the local commits not yet pushed, the [Unreleased] CHANGELOG
   lines, every BLOCKED and "needs device test" item, and anything I
   should test on the tablet first.
3. Stop and print: "Ready for release: review the list above, push
   when happy, then run /release."

Begin now with Startup.
