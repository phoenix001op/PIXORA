# PIXORA

A native Android photography app named PIXORA. Kotlin, Jetpack Compose, Material 3, CameraX, ML Kit, OpenCV and Room. Original UI and branding.

**Status: Stages 1, 2 and 3 complete; Stage 4 implemented, waiting for device testing.** Stages 2 and 3 (CameraX preview and capture; aspect ratios, flash, pinch zoom, tap-to-focus, exposure and capability-gated manual controls) were reported working on a physical phone by the owner on 2026-12-10. Stage 4 (rule-of-thirds grid, level, on-device face and object detection, tap-to-track with focus following, composition hints) builds and its logic is unit-tested in CI, but it has not been run on a phone yet, so it is not marked complete. Stage 8 (gallery and export) was built next, ahead of Stages 5 to 7, and also awaits device testing. The camera screen was redesigned to a pro-camera layout (exposure dial, zoom pills, assist button); also CI-verified, not yet device tested. See [NOTES.md](NOTES.md) for the development log, the Stage 4 device test script and next steps.

## Requirements

- Android Studio Ladybug (2024.2) or newer
- JDK 17
- Android SDK 35 (installed through Android Studio)
- Min Android version: 8.0 (API 26)

## Build

Open the project folder in Android Studio and let Gradle sync, or from a terminal with the Android SDK configured (`ANDROID_HOME` or `local.properties`):

```bash
./gradlew assembleDebug      # app/build/outputs/apk/debug
./gradlew assembleRelease    # unsigned unless keystore.properties exists
```

On Windows PowerShell use `.\gradlew.bat assembleDebug`.

### Release signing

Create `keystore.properties` in the project root (it is git-ignored):

```properties
storeFile=release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## Architecture

MVVM + Clean Architecture, package `com.framed.app`:

```
data/        camera, database, preferences, repository      (Stages 2, 8, 9)
domain/      model, repository, usecase                     (grows per stage)
ui/          camera, editor, gallery, settings, components, theme
ai/          detection, composition, tracking               (Stage 4)
image/       filters, processing, export                    (Stages 5 to 8)
navigation/  Destination, PixoraRoot
```

## Stage plan

| Stage | Scope | State |
|---|---|---|
| 1 | Project, architecture, theme, navigation | Done |
| 2 | Live CameraX preview and capture | Done (device tested) |
| 3 | Camera controls, aspect ratios, manual controls | Done (device tested) |
| 4 | AI composition, subject detection and tracking | Implemented, CI passing; device validation pending |
| 5 | Film presets and image processing | Planned |
| 6 | Photo editor | Planned |
| 7 | Frames and date stamps | Planned |
| 8 | Gallery and export | Implemented; device validation pending |
| 9 | Settings and performance mode | Planned |
| 10 | Testing, fixes, APKs | Planned |

See [NOTES.md](NOTES.md) for the Stage 2, 3 and 4 implementation details, acceptance checklists, device-test requirements, and handoff instructions.

Sections not yet built show a "built in Stage N" pane. These are removed as each stage lands.

## Privacy

The camera, face/object detection and editing workflow is on-device: ML Kit models are bundled in the app, analysis frames are never stored or uploaded, and detection only runs while a detection switch is on. The gallery reads only PIXORA photos; photo access is optional on Android 10+. A photo leaves the app only when you share it. No analytics or tracking. Any future feature needing internet access must be documented here.
