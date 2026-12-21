# PIXORA

<p align="center">
  <img src="https://raw.githubusercontent.com/phoenix001op/PIXORA/main/app/src/main/res/drawable-nodpi/ic_launcher_foreground.png" alt="PIXORA app logo" width="180" />
</p>

A native Android photography app. Kotlin, Jetpack Compose, Material 3, CameraX and ML Kit. Original UI and branding.

- **Download:** [latest APK](https://github.com/phoenix001op/PIXORA/releases/download/latest/PIXORA.apk) (debug build, rebuilt on every push to `main`)
- **Website:** [pixora-app-henna.vercel.app](https://pixora-app-henna.vercel.app) (from `website/`) and [GitHub Pages](https://phoenix001op.github.io/PIXORA/) (from `docs/`)

If the new APK will not install over an older one, uninstall the old app first. Your photos stay on the phone.

## Status

| Part | State |
|---|---|
| Camera preview, capture and controls (Stages 2 and 3) | Done, tested on a phone by the owner (2026-12-10) |
| Grid, level, face and object detection, tap-to-track, composition hints (Stage 4) | Built, **not yet tested on a phone** |
| Gallery and export (Stage 8, built ahead of 6 and 7) | Done, tested on a phone by the owner (2026-12-18) |
| Film looks (Stage 5): 11 looks, strength slider, saved as a copy from the gallery viewer | Built, **not yet tested on a phone** |
| New app icon (aperture logo from the website) | Built, **not yet tested on a phone** |
| Pro-camera screen layout | Built, **not yet tested on a phone** |
| Edit screen (Stage 6 initial implementation) | Implemented (merged to main); device validation pending |
| Settings screen and performance mode (Stage 9) | Built, CI passing; **not yet tested on a phone** |
| AI Shot Finder (Stage 11): scene analysis, framing recommendations and live alignment guidance | Planned |

CI runs the unit tests and builds the APK. It cannot test camera or screen behaviour. See [NOTES.md](NOTES.md) for the development log, device test steps and next work, and [BUGS.md](BUGS.md) for bugs and known limits.

## Requirements

- Android Studio Ladybug (2024.2) or newer
- JDK 17
- Android SDK 35 (installed through Android Studio)
- Min Android version: 8.0 (API 26)

## Build

Open the project folder in Android Studio and let Gradle sync, or from a terminal with the Android SDK configured (`ANDROID_HOME` or `local.properties`):

```bash
./gradlew testDebugUnitTest  # unit tests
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

Package `com.framed.app`. Screens are Compose; camera and photo-library work sit in `data/`; logic with no Android dependency sits in `ai/` and `image/` and is unit-tested.

```
data/        camera (CameraX), gallery (MediaStore)
ai/          detection, composition, tracking
image/       gallery logic (grouping, export sizes, zoom limits), processing (film looks)
ui/          camera, gallery, editor, settings, components, theme
navigation/  Destination, FramedRoot
```

## Stage plan

| Stage | Scope | State |
|---|---|---|
| 1 | Project, architecture, theme, navigation | Done |
| 2 | Live CameraX preview and capture | Done (device tested) |
| 3 | Camera controls, aspect ratios, manual controls | Done (device tested) |
| 4 | AI composition, subject detection and tracking | Implemented, CI passing; device validation pending |
| 5 | Film presets and image processing | Implemented (gallery viewer > Film); device validation pending |
| 6 | Photo editor: crop presets, rotate/flip, brightness/contrast/saturation, undo/redo, save as a new copy | Implemented; device validation pending |
| 7 | Frames and date stamps (gallery viewer > Frame) | Built, CI passing; **not yet tested on a phone** |
| 8 | Gallery and export | Done (device tested) |
| 9 | Settings and performance mode | Built, CI passing; device validation pending |
| 10 | Testing, fixes, APKs | In progress: combined device test script in NOTES.md; release build and lint not yet checked |
| 11 | AI Shot Finder: scene-aware shot suggestions and guided composition | Written (Guides panel > Start AI Shot Finder); not yet built or tested |

## Privacy

- Face and object detection run on the phone with ML Kit models bundled in the app. PIXORA never stores or uploads camera frames, and detection only runs while a detection switch is on.
- The gallery reads only PIXORA photos. Photo access is optional on Android 10+. A photo leaves the app only when you share it.
- PIXORA adds no analytics or tracking of its own. **ML Kit does send diagnostic and usage data to Google** (such as device and app information, a per-installation identifier, performance figures and error codes), which is why the app has internet permission. See [Google's ML Kit data disclosure](https://developers.google.com/ml-kit/android-data-disclosure).
