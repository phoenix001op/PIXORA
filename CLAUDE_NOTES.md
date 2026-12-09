# PIXORA: project notes

Read this first at the start of every session. Update it at the end of every task.

## Overview

- Native Android camera/photo app named **PIXORA** (repo: PIXORA, owner phoenix001op).
- Kotlin, Jetpack Compose, Material 3, CameraX (+ Camera2 interop), ML Kit, OpenCV, Room, DataStore, Coil, MediaStore.
- Package `com.framed.app`, minSdk 26, compileSdk/targetSdk 35. MVVM + Clean Architecture.
- Original UI and branding (inspired by the iOS photography app "Framed", no copied code or assets).
- Full spec: the user's long prompt (10 stages). Key rules: no fake AI, no fake manual controls, every button works, no single giant file, update docs per stage.

## Stage plan and status

| Stage | Scope | State |
|---|---|---|
| 1 | Project, architecture, theme, navigation, camera permission gate | Done (not compiled) |
| 2 | Live CameraX preview and capture | Next |
| 3 | Camera controls, aspect ratios, manual controls (Camera2 interop) | |
| 4 | AI composition, subject detection, tracking (ML Kit) | |
| 5 | Film presets and image processing | |
| 6 | Photo editor (non-destructive, undo/redo) | |
| 7 | Frames and date stamps | |
| 8 | Gallery (MediaStore + Room) and export | |
| 9 | Settings (DataStore) and performance mode | |
| 10 | Testing, fixes, APKs | |

## Current state (after Stage 1)

- Gradle: `gradle/libs.versions.toml` lists the full stack; `app/build.gradle.kts` only wires Stage 1 libs (Compose, navigation, lifecycle, DataStore, coroutines). Add CameraX / ML Kit / OpenCV / Room (+ KSP) / Coil in the stage that uses them.
- Versions: AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, Gradle wrapper 8.14.3, CameraX 1.4.1.
- Implemented: theme (dark default + light scheme), bottom nav (Camera/Edit/Gallery/Settings), `PermissionGate` for CAMERA, app icon, release signing via optional `keystore.properties`.
- Placeholder screens (Edit, Gallery, Settings, and the camera body behind the permission gate) use `PendingStagePane`. Delete that component when the last placeholder is replaced.
- Theme mode is hard-coded dark in `MainActivity`; Stage 9 reads it from DataStore.

## Important caveats

- **Nothing has been compiled yet.** The Claude sandbox cannot reach Google Maven, Maven Central or the Android SDK, so builds and APKs cannot be produced there. The user must sync/build in Android Studio and report errors. Do not claim "builds successfully" or ship APKs until confirmed.
- Because of that, Stage 10 "generate APKs" can only be done by the user locally (or via CI such as GitHub Actions, if added).

## Conventions

- Commits: author "Phoenix Dev" <phoenix001op@users.noreply.github.com>, short messages, push straight to `main`. No Claude co-author trailers (user preference).
- Before pushing: `git fetch --depth=50 origin main` and rebase if remote moved (it has happened once). Never force push.
- Keep one responsibility per file; follow the package layout in README.md.
- Sandbox git proxy: shallow clone only; bounded fetches.

## Next step

Stage 2: add CameraX dependencies, `data/camera` camera controller (bind Preview + ImageCapture to lifecycle, front/back switch), `ui/camera` ViewModel and screen with live preview and capture button, save via MediaStore, handle camera-unavailable and capture errors, release resources properly.

## Change log

- Stage 1: scaffold, theme, navigation, permission gate, Gradle wrapper, README, this notes file.
