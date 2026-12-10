# PIXORA Project Handoff

Read [NOTES.md](NOTES.md) first. It is the current source of truth for project status, detailed Stage 2 implementation, verification results, and the Stage 3 plan.

## Current status

- Stage 1: complete.
- Stage 2: CameraX preview, front/back switching, still capture, MediaStore gallery saving, permission handling, and lifecycle cleanup are implemented.
- Stage 3: aspect ratios (shared ViewPort), flash, zoom, tap-to-focus, exposure compensation and capability-gated manual ISO/shutter/focus are implemented.
- Latest GitHub Actions debug build: passed (run [48497535301](https://github.com/phoenix001op/PIXORA/actions/runs/48497535301), commit `3bc1b4a`).
- Physical-device testing of Stages 2 and 3: still pending; do not claim hardware validation.

## Next development task

Follow "Next steps for the next developer/AI" in NOTES.md: test Stages 2 and 3 on a physical device and record results. The development log in NOTES.md lists every change and what is still unverified. Never show fake controls.

## Project conventions

- Preserve PIXORA branding and current application ID `com.framed.app`.
- Keep camera code modular and lifecycle-aware.
- Do not upload user photos.
- Keep README.md and NOTES.md accurate.
- Run `./gradlew assembleDebug` and test on a real device before marking hardware-dependent work complete.
- Commit short messages to `main`; never force-push.
