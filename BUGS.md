# PIXORA Bugs

One file for every bug: open ones, fixed ones, things that look like bugs but are not, and known limits. Development history and stage checklists live in [NOTES.md](NOTES.md). Add a bug here when it is found and move it to "Fixed" when it is resolved.

## Open / needs a re-test on a real phone

- EV dial: confirm the red "Cancelled by another setExposureCompensationIndex()" toast is gone while dragging (fixed in Step T, CI only).
- Gallery viewer: confirm the six action buttons fit on a 360 dp and a narrower screen (fixed in Step T, CI only).
- Watch for `W/System: A resource failed to call end.` (a CloseGuard warning seen once on a cloud phone; something may not be closed).
- Stages 4 to 9 have not been validated by the owner on a real camera (see the combined device test script in NOTES.md).
- Lint: 8 `ProduceStateDoesNotAssignValue` errors remain and look like false positives (see "QA and lint" below). Lint does not gate CI.
- Unit tests for the Stage 6 editor maths are still missing.

## Open bugs from source review (2026-12-21)

All 10 bugs from the 2026-12-21 source review are fixed in code (see "Fixed bugs" below). Phone re-test still pending.

### Build and release notes (not app bugs)
- Debug APK: `com.framed.app.debug`, versionCode 1, 0.1.0-debug; min SDK 26, target and compile SDK 35; debug-signed; zipalign OK; 4 ABIs bundled (arm64-v8a, armeabi-v7a, x86, x86_64); about 100 MB with 16 DEX files and `debuggable=true`. `PreviewActivity` is exported, which is normal for a debug build. INTERNET and ACCESS_NETWORK_STATE come from ML Kit.
- A signed release build (R8 on, ABI splits or arm64-v8a only) would shrink the APK a lot and may help the 5 to 7 s cold start.
- Lint warnings seen: 51 `GradleDependency`, 6 `UnusedResources` (`ic_launcher_round`, `camera_title`, `camera_rear_lens`, `camera_front_lens`, `pending_stage_title`, `pending_stage_body`), 3 `AndroidGradlePluginVersion`, 1 `DataExtractionRules` (`allowBackup="false"` is deprecated on Android 12+), 1 `OldTargetApi`.
- Lint errors still show 8 `ProduceStateDoesNotAssignValue` false positives at `FilmEditor.kt` (77, 88, 101), `FrameEditor.kt` (78, 89), `GalleryDialogs.kt`, `GalleryScreen.kt` and `PhotoViewer.kt`. A newer Compose BOM, a suppression or a lint baseline would clear them.
- CI publish run 50501235609 failed once with "Multiple artifacts named github-pages were unexpectedly found" and passed on a manual re-run (transient).

### Reported but not a bug
- **Zoom pan limit in `ZoomableImage.kt`** was reported as passing `bitmap.width` and `bitmap.height` unswapped for `maxY`. Checked: the current code already passes `(height, width, bitmap.height, bitmap.width)` for Y, which matches `ZoomMath.maxPan(container, containerOther, image, other, scale)`. Do not change it.

## Fixed bugs (newest first)

### Source review fixes (2026-12-21) — CI green (run 50841297401), not tested on a phone
- **Delete after MediaStore consent crash:** `PhotoViewer.kt` now wraps the delete in try/catch and shows "Could not delete this photo."
- **Editor could not save on Android 8 and 9:** `EditorScreen.kt` now asks for `WRITE_EXTERNAL_STORAGE` on API 26 to 28 before saving, then saves; a refusal shows a message.
- **Camera marked required:** manifest now also declares `android.hardware.camera` with `required="false"`.
- **Race when leaving the camera screen:** `SubjectAnalyzer.kt` guards the detectors with a lock; after `close()` no new detector is created, and results are dropped.
- **Shot Finder left detection on in saved settings:** `CameraScreen.kt` saves faces and objects as off while Shot Finder is the one that turned them on.
- **Endless "Loading...":** `FrameEditor.kt` and `FilmEditor.kt` show "Could not load this photo." when decoding fails.
- **Frame choice lost on rotation:** `PhotoViewer.kt` keeps the pending frame, stamp corner, format and colour with `rememberSaveable`.
- **Bitmaps not recycled:** intermediate bitmaps are recycled in `EditorScreen.kt` (`applyGeometry`, `renderEdited`, preview) and `FilmEditor.kt` (thumbnail source). `PhotoLoader.kt` and recycling the source on re-pick were not changed.
- **Level Calibrate snap-back:** `CompositionOverlays.kt` keeps the smoothed value as state and sets it to 0 on Calibrate (and clears it on Reset).
- **Crop buttons crowded on 360 dp:** `EditorScreen.kt` uses 4 dp side padding and one-line text.
- **Check on a phone:** Android 8/9 editor save, delete after consent, rotating during the permission prompt, Calibrate, crop buttons on a 360 dp screen, Shot Finder then reopening the app.

### Step T — cloud-device recordings (2026-12-18)
- **Bug fixed 1 — raw CameraX error toast:** dragging the exposure dial showed a red toast "Cancelled by another setExposureCompensationIndex()". CameraX cancels the older exposure future when a newer value arrives and reports `CameraControl.OperationCanceledException` wrapped in an `ExecutionException`. `setExposure` only ignored `CancellationException`, so the message reached the user. New `data/camera/SupersededRequest.kt` (`isSupersededRequest`, walks the cause chain); `setExposure`, `setZoom` and the existing focus/manual handlers now all use it. Unit test: `SupersededRequestTest`.
- **Bug fixed 2 — viewer action row did not fit narrow screens:** Share / Film / Frame / Export / Details / Delete used fixed-width buttons, so "Delete" wrapped to "Dele / te" on the Xiaomi-style phone and was pushed off the edge on the 360 dp Samsung. The six actions now share the width equally (`ViewerAction`, weight 1, one line, small padding) in `PhotoViewer.kt`.
- **Not bugs (checked, do not "fix"):** (a) the Gallery showing "No photos yet" in the Xiaomi recording was correct: the tester had just deleted the only photo through the viewer's Delete button. (b) The Film "Vivid Slide" toast after Cine Teal was highlighted: `onSave` uses the `selected` state, the recording only caught a frame mid-tap.
- **Log lines judged harmless (system or library noise):** Samsung `IS_ALGO` gyro timestamps, `minksocket`, `HWDeviceDRM`, ArcSoft/`faceservice`, `avc: denied` from system processes, BrowserStack services, ML Kit / MediaPipe warnings ("No input video header found", "Requested image format ... Overriding", "Failed to get app version for libraryName"), CameraX "ignore the torch status update" / "Camera 4 is not available" / "ScreenFlashWrapper ... none pending" / "Pipeline is reset". One to watch: `W/System: A resource failed to call end.` appeared once (a CloseGuard warning that something may not have been closed).

### Step Q — Stage 6 editor review
- **Bug fixed:** the preview showed only brightness/contrast/saturation; crop, rotate and flip were invisible until saved. The preview now renders those on a reduced copy (max 1280 px), so it matches the saved copy.
- **Bug fixed:** the picker decoded with `BitmapFactory`, which ignores EXIF orientation (camera photos could open sideways and save wrong) and had no size limit. It now uses `PhotoLoader.decode` (upright, long side max 4096).
- **Known, not fixed:** every slider drag step is an undo step (30 max); the editor picks via the system picker, not the gallery; no EXIF copied; no unit tests for the editor maths (it lives in the composable file).

### Step K — Stage 4 code review
- Focus ring was offset by half the frame (positioned from the frame centre, not its top-left).
- Level Calibrate / Reset could not be tapped (drawn under the gesture layer).
- Tap-to-track sent two focus requests; the cancelled one could show as a focus failure. A superseded request is now ignored, the tap itself sets the held region, and a tap elsewhere pauses following for 3 s.
- A subject filling the frame top to bottom said "Tilt up" instead of "Try a wider composition."
- Grid / Level / Faces / Objects / Hints switches were reset by rotating the phone; now saved across rotation.

### Step D — Manual mode started far too dark
- **Finding:** a user screenshot after Step C showed no error: the camera was running and the scene was faintly visible, but extremely dark right after enabling Manual. Cause: manual mode seeded fixed values (ISO 100, 10 ms) which are far too dark indoors, so it looked like a black screen. (The earlier black screen *with an error* was the old rebind design; see Step C.)
- **Fix:** `CameraController` now records the automatic ISO / exposure time / focus distance from live capture results (`Camera2Interop.Extender` session capture callback on `Preview`) and `autoSnapshot()` exposes them. Enabling Manual seeds the sliders from that snapshot (fallback ISO 400, 1/30 s), so the picture keeps the same brightness when you switch to Manual. Sliders then adjust from there.

### Step C — manual-mode black screen
- **Manual-mode black screen (reported by the user; exact error text was not available, so the cause is inferred, not reproduced):** the old design rebound the whole camera every time Manual was toggled or Apply was pressed, with Camera2 interop options baked into the `Preview`/`ImageCapture` builders. That rebind is the most likely source of the failed bind and black preview. Manual settings are now applied at runtime by `CameraController.setManual()` via `Camera2CameraControl.setCaptureRequestOptions(...)`, so toggling or dragging a slider never rebinds or restarts the preview, and values apply live (no Apply button). `DisposableEffect` now only rebinds on lens, ratio or orientation changes.
- If a black screen with an error still appears, the error message text is shown in the preview area: record it here and in the device test log.

### Step B — Stage 3 correctness fixes
- **Tap-to-focus** always showed "Focus updated" even when focus failed. Now `CameraController.focus` checks `CameraInfo.isFocusMeteringSupported`, reports `FocusMeteringResult.isFocusSuccessful`, and the screen draws a ring at the tap point (amber while focusing, green on lock, red on failure) plus a message. While manual focus is active (autofocus off) taps are ignored with an explanation instead of pretending to focus.
- **Manual capability gating tightened:** manual exposure now also requires `CONTROL_AE_MODE_OFF` in `CONTROL_AE_AVAILABLE_MODES`; manual focus requires `CONTROL_AF_MODE_OFF` in `CONTROL_AF_AVAILABLE_MODES` plus a positive `LENS_INFO_MINIMUM_FOCUS_DISTANCE`. Otherwise the control is hidden and the camera stays automatic.
- **Shutter slider** was linear up to the sensor maximum (can be 30 s, unusable). It is now logarithmic, capped at 250 ms (`MAX_MANUAL_SHUTTER_NS`), and shown as `1/x s`.
- **Flash vs manual exposure:** flash cannot fire with AE off, so the capture use case is forced to flash OFF whenever manual mode is enabled (previously a stale Auto/On flash mode was reapplied).
- **Manual values are verified on real output:** in manual mode, after saving, the JPEG's EXIF ISO and exposure time are read back and appended to the "Photo saved" message (`file EXIF ISO … · 1/… s`). If the numbers do not match the sliders on a device, manual exposure is NOT applying to still capture on that device — record this in the device test log.
- **Lenses:** `bind` reports which lenses exist (`onLenses`). The switch-camera button is hidden unless both exist; if the requested lens is missing but the other exists the screen switches to it. Devices with no camera at all get "This device does not have a camera." (`FEATURE_CAMERA_ANY` check).
- Status colour no longer compares full strings (`startsWith` on the saved message).
- EXIF reading uses `androidx.exifinterface` (alias already in `libs.versions.toml`, now an `implementation` dependency); the framework `android.media.ExifInterface` lacks `TAG_PHOTOGRAPHIC_SENSITIVITY`. First CI attempt (run 48497354394) failed on exactly that; the new annotation step surfaced the error.

### Step A — Aspect ratio mismatch
- **Bug found:** preview box was a fixed 160–260dp-tall landscape rectangle whatever ratio was chosen, and the photo was cropped separately with `ImageCapture.setCropAspectRatio(Rational(4,3))` (landscape-oriented ratio on a portrait phone). Preview and saved photo could not match.
- **Fix:** new `data/camera/CameraAspect.kt` (4:3, 16:9, 1:1; labels follow phone convention, so portrait 4:3 is 3 wide x 4 tall). `CameraController.bind` now builds one CameraX `ViewPort` (orientation-aware ratio, `FILL_CENTER`) shared by `Preview` and `ImageCapture` through a `UseCaseGroup`, and requests the matching sensor stream (16:9 stream for 16:9, 4:3 stream for 4:3 and 1:1). `setCropAspectRatio` was removed.

## Known limits

### Stage 4 (state these honestly in any UI or docs)
- The base ML Kit object detector outlines a few prominent objects and does not name them; it is not a person/pet/vehicle recogniser. People are found through the face detector only (no body detection).
- "Tracking" follows a box on screen and re-aims CameraX focus/metering at it. It is not hardware subject-lock autofocus.
- Horizon help is the accelerometer level. There is no image-based horizon detection.
- Hint thresholds are heuristics (see Step F). They are tuned by reasoning, not by data; expect to adjust them after device testing.
- Toggles are in memory; Settings (Stage 9) will persist them and add the performance-mode interval for `SubjectAnalyzer.minIntervalMs`.

### Stage 8 (gallery and export)
- A full-size export of a very large photo can run out of memory; the app says so and suggests a smaller size.
- Only photos named `PIXORA_*` or stored in `Pictures/PIXORA` are listed.

## QA and lint results

### QA workflow result (run 50248885675, 2026-12-18)
- `qa-checks.yml` is on `main` and was run. **Unit tests pass. The release build (unsigned, code shrinking on) succeeds**, so R8 did not break ML Kit / CameraX at build time; whether the release APK *runs* is untested (it is unsigned, so it cannot be installed).
- **Lint (debug): 34 errors, 62 warnings.**
  - 26 `UnsafeOptInUsageError` in `CameraController.kt` (Camera2 interop used without lint's `androidx.annotation.OptIn` marker). Fixed with a class-level `@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)`; re-run to confirm.
  - 8 `ProduceStateDoesNotAssignValue` (FilmEditor, FrameEditor, GalleryDialogs, GalleryScreen, PhotoViewer). The code does assign `value` in each, and the gallery and film screens work on the owner's phone, so these look like lint false positives. Not changed; the lint step does not gate CI.
  - Warnings: 51 `GradleDependency` (newer library versions exist), 6 `UnusedResources`, 3 `AndroidGradlePluginVersion`, 1 `OldTargetApi`, 1 `DataExtractionRules`. None looked at yet; dependency upgrades need the owner's approval.

### QA re-check after the owner's fixes (run 50497618364, 2026-12-19)
- Unit tests: **pass**. Release build (unsigned, shrunk): **succeeds**. Lint errors: **34 down to 8** (the 26 `UnsafeOptInUsageError` are fixed by the class-level `@androidx.annotation.OptIn` on `CameraController`).
- The remaining 8 `ProduceStateDoesNotAssignValue` errors are **lint false positives**: e.g. `GalleryScreen.kt` assigns `value = PhotoLoaderState(...)` directly and is still flagged. Left as is; not suppressed or baselined. Lint does not gate CI.
- Still not checked: the 62 warnings (51 newer-dependency notices, 6 unused resources, AGP version, target SDK, data-extraction rules). Dependency upgrades need the owner's approval.
- Still **not device validated** by the owner on a real camera: Stages 4 to 9 (see the combined device test script above).

### Open QA work
- Put `qa-checks.yml` on `main`, run it, fix lint errors and any release-only crash (start with ProGuard rules for ML Kit).
- Release APKs need a signing key (`keystore.properties`, never committed); the owner has not set one, so only the debug APK is published.
- Unit tests for the Stage 6 editor maths are still missing.
