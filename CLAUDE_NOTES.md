# PIXORA Project Handoff

Read [NOTES.md](NOTES.md) first. It is the current source of truth for project status, detailed Stage 2 implementation, verification results, and the Stage 3 plan.

## Current status

- Stage 1: complete.
- Stage 2: CameraX preview, front/back switching, still capture, MediaStore gallery saving, permission handling, and lifecycle cleanup are implemented.
- Stage 2 GitHub Actions debug build: passed on commit `1bc6ee5fe424b0aef0c0c075c053f41b12511cd0` (run [48329700340](https://github.com/phoenix001op/PIXORA/actions/runs/48329700340)).
- Physical-device camera and gallery test: still pending; do not claim hardware validation.
- Stage 3: not started.

## Next development task

Implement Stage 3 from NOTES.md only after Stage 2 has been tested on a physical Android device. Stage 3 includes aspect ratios, flash, zoom, tap-to-focus, exposure compensation, and manual Camera2 controls that must be capability-gated. Never show fake controls.

## Project conventions

- Preserve PIXORA branding and current application ID `com.framed.app`.
- Keep camera code modular and lifecycle-aware.
- Do not upload user photos.
- Keep README.md and NOTES.md accurate.
- Run `./gradlew assembleDebug` and test on a real device before marking hardware-dependent work complete.
- Commit short messages to `main`; never force-push.
