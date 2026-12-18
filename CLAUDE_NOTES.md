# PIXORA Project Handoff

Read [NOTES.md](NOTES.md) first. It is the current source of truth: status, development log (newest first, one entry per step), acceptance checklists, device test scripts and known limits. Update it after every step.

## Current status

- Stages 1, 2 and 3: complete (owner validated Stages 2 and 3 on a physical phone, 2026-12-10).
- Stage 4: implemented in Steps E to H (grid, level, ML Kit face + object detection, tap-to-track with focus following, composition hints). CI passes (`testDebugUnitTest assembleDebug`, run 48506332612). **Not tested on a device, so not marked complete.** The device test script is in NOTES.md.
- Stage 8 (gallery and export): implemented ahead of 5 to 7, not device tested (checklist in NOTES.md).
- Stage 5 (film looks, applied from the gallery viewer): implemented, not device tested. App icon replaced with the website logo.
- Stages 6, 7, 9 and 10: not started.

## Latest step

Step T (NOTES.md, development log): fixes from two cloud-device recordings. The EV dial no longer shows CameraX's "Cancelled by another setExposureCompensationIndex()" and the gallery viewer's six actions fit narrow screens. Both need a re-test on a real phone. Gradle cannot run in the cloud sandbox (hosts blocked); GitHub Actions is the build check.

## Next development task

Step J (pro-camera UI redesign, see NOTES.md) is CI green but not device tested. Get the owner's Stage 4 device results (script in NOTES.md), fix failures, tick the checklist. Then Stage 5 (film presets and image processing), which has no spec in NOTES.md yet: write one and agree it with the owner first, like Stage 4.

## Project conventions

- Preserve PIXORA branding and application ID `com.framed.app` (Kotlin names such as `FramedApp` are historical).
- Pure logic goes in `ai/` or `image/` with JUnit tests (`app/src/test`); CI runs them. Android/ML Kit code stays thin.
- No local Gradle/Android SDK in the cloud sandbox (Google Maven is blocked). CI is the compile check; read failures with `gh api repos/phoenix001op/PIXORA/check-runs/<job id>/annotations`. `gh` works in the sandbox.
- Never show fake controls or claim a capability the device or model lacks (see "Stage 4 known limits").
- Commit short messages to `main`, `git fetch --depth=50 origin main` before pushing, never force-push (the owner has rewritten history once; always re-fetch and read NOTES.md first).
- Keep README.md and NOTES.md accurate; do not mark a stage complete until its checklist passes on a device.
