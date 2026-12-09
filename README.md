# FRAMED

A native Android photography app (repository name: PIXORA). Kotlin, Jetpack Compose, Material 3, CameraX, ML Kit, OpenCV and Room. Original UI and branding.

**Status: Stage 1 of 10 complete** (project scaffold, theme, navigation, camera permission flow).

## Requirements

- Android Studio Ladybug (2024.2) or newer
- JDK 17
- Android SDK 35 (installed through Android Studio)
- Min Android version: 8.0 (API 26)

## Build

Open the project folder in Android Studio and let Gradle sync, or from a terminal with the Android SDK configured (`ANDROID_HOME` or `local.properties`):

```
./gradlew assembleDebug      # app/build/outputs/apk/debug
./gradlew assembleRelease    # unsigned unless keystore.properties exists
```

### Release signing

Create `keystore.properties` in the project root (it is git-ignored):

```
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
navigation/  Destination, FramedRoot
```

## Stage plan

| Stage | Scope | State |
|---|---|---|
| 1 | Project, architecture, theme, navigation | Done |
| 2 | Live CameraX preview and capture | Next |
| 3 | Camera controls, aspect ratios, manual controls | |
| 4 | AI composition, subject detection and tracking | |
| 5 | Film presets and image processing | |
| 6 | Photo editor | |
| 7 | Frames and date stamps | |
| 8 | Gallery and export | |
| 9 | Settings and performance mode | |
| 10 | Testing, fixes, APKs | |

Sections not yet built show a "built in Stage N" pane. These are removed as each stage lands.

## Privacy

Camera and editing work offline. Photos are processed on device and never uploaded. No analytics or tracking. Any future feature needing internet access will be listed here.
