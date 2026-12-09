# PIXORA

A native Android photography app named PIXORA. Kotlin, Jetpack Compose, Material 3, CameraX, ML Kit, OpenCV and Room. Original UI and branding.

**Status: Stage 1 complete; Stage 2 and Stage 3 implementations committed.** Stage 2 and Stage 3 still require physical-device validation. Stage 3 includes a correction to restore automatic exposure/focus after manual mode and reapply supported controls after camera rebinding. The latest debug build passed in GitHub Actions (run 48340613347); physical-device validation remains pending, because a successful compile does not prove camera behavior on a device.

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
| 2 | Live CameraX preview and capture | Implemented (physical-device validation pending) |
| 3 | Camera controls, aspect ratios, manual controls | Implemented in code (latest CI build passed; physical-device validation pending) |
| 4 | AI composition, subject detection and tracking | Planned |
| 5 | Film presets and image processing | Planned |
| 6 | Photo editor | Planned |
| 7 | Frames and date stamps | Planned |
| 8 | Gallery and export | Planned |
| 9 | Settings and performance mode | Planned |
| 10 | Testing, fixes, APKs | Planned |

See [NOTES.md](NOTES.md) for the Stage 2 and Stage 3 implementation details, acceptance checklists, device-test requirements, and handoff instructions.

Sections not yet built show a "built in Stage N" pane. These are removed as each stage lands.

## Privacy

The intended camera and editing workflow is on-device. Photos should not be uploaded. No analytics or tracking. Any future feature needing internet access must be documented here.
