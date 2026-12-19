# PIXORA Development Notes

This is the project handoff for the next development session. Read it before changing the app.

## Current verified state

- Repository: `phoenix001op/PIXORA`; default branch: `main`.
- Current state: **Stages 1, 2 and 3 are complete** (Stage 2 and 3 validated on a physical phone by the owner on 2026-12-10; device model not recorded). **Stage 4 is implemented (Steps E to H) and CI passes (unit tests + debug APK), but it has never run on a phone, so it is NOT marked complete.** The owner must run the "Stage 4 device test script" below.
- GitHub Actions has successfully compiled the current scaffold. This confirms compilation only; it does not prove camera behavior or physical-device functionality.
- Kotlin, Jetpack Compose, Material 3; Gradle wrapper 8.14.3; AGP 8.7.3; Kotlin 2.0.21; compile/target SDK 35; min SDK 26; Java 17.
- Namespace/application ID remain `com.framed.app`; the visible app name is PIXORA. Do not casually change the application ID during Stages 2–3 because that changes the installed app identity.
- Source root: `app/src/main/java/com/framed/app/`.
- Stage 6 editor is merged to `main` (Steps P and Q); CI passes, device behaviour unverified.
- Camera now uses CameraX for live preview, front/back lens selection, still capture, and MediaStore gallery saving. Gallery and export are built (Step L, not device tested). Settings is built (Step S). ML Kit adds internet permission and sends diagnostics to Google (see README, Privacy).
- `PendingStagePane.kt` is temporary. Remove it only after all screens using it have been implemented.
- `CLAUDE_NOTES.md` is an older file and may contain stale status. This file is the current handoff.

## Development log (newest first — add an entry after every step)

### Step T — fixes from two cloud-device test recordings (2026-12-18)
- **What was tested:** the owner recorded two BrowserStack real-device sessions of the debug APK: a Samsung Galaxy S23 (SM-S911B, Android 13) and a Xiaomi-style phone. Both cover permissions, camera, guides/assist, capture, Gallery viewer, Film looks (Save copy), Frame, Edit tab and Settings.
- **What worked on screen:** permission flow (camera, then photos), capture with the "Photo saved" toast, Settings, Film looks Save copy, Gallery grid, tab navigation, delete with confirmation. No FATAL EXCEPTION / AndroidRuntime / ANR line in the Logcat panel (read by OCR at 3 frames per second, filter Warn and above, so a very short line could be missed).
- **Bug fixed 1 — raw CameraX error toast:** dragging the exposure dial showed a red toast "Cancelled by another setExposureCompensationIndex()". CameraX cancels the older exposure future when a newer value arrives and reports `CameraControl.OperationCanceledException` wrapped in an `ExecutionException`. `setExposure` only ignored `CancellationException`, so the message reached the user. New `data/camera/SupersededRequest.kt` (`isSupersededRequest`, walks the cause chain); `setExposure`, `setZoom` and the existing focus/manual handlers now all use it. Unit test: `SupersededRequestTest`.
- **Bug fixed 2 — viewer action row did not fit narrow screens:** Share / Film / Frame / Export / Details / Delete used fixed-width buttons, so "Delete" wrapped to "Dele / te" on the Xiaomi-style phone and was pushed off the edge on the 360 dp Samsung. The six actions now share the width equally (`ViewerAction`, weight 1, one line, small padding) in `PhotoViewer.kt`.
- **Not bugs (checked, do not "fix"):** (a) the Gallery showing "No photos yet" in the Xiaomi recording was correct: the tester had just deleted the only photo through the viewer's Delete button. (b) The Film "Vivid Slide" toast after Cine Teal was highlighted: `onSave` uses the `selected` state, the recording only caught a frame mid-tap.
- **Test-environment limits (not app bugs):** cloud phones have no real camera feed, so the viewfinder and every saved photo are black. Face/object detection, composition hints, how the film looks and frames look, and focus cannot be judged from these recordings. Faded 90s showed a slight green tint on black, so the look pipeline is at least running. Test those on a real phone.
- **Log lines judged harmless (system or library noise):** Samsung `IS_ALGO` gyro timestamps, `minksocket`, `HWDeviceDRM`, ArcSoft/`faceservice`, `avc: denied` from system processes, BrowserStack services, ML Kit / MediaPipe warnings ("No input video header found", "Requested image format ... Overriding", "Failed to get app version for libraryName"), CameraX "ignore the torch status update" / "Camera 4 is not available" / "ScreenFlashWrapper ... none pending" / "Pipeline is reset". One to watch: `W/System: A resource failed to call end.` appeared once (a CloseGuard warning that something may not have been closed).
- **Verification:** Gradle cannot run in the cloud sandbox (Gradle, Google Maven and Maven Central hosts are blocked), so GitHub Actions `Build PIXORA APK` (`testDebugUnitTest assembleDebug`) is the build check; CI run **50255580003** (commit 5c10be8) passed: unit tests including `SupersededRequestTest`, and `assembleDebug`. **Not verified on a phone:** that the red toast is gone while dragging the EV dial, and how the viewer action row looks on a 360 dp and a narrower screen. The owner should re-test both with the new APK.

### Step Q — Stage 6 review and fixes (merged to main)
- Reviewed the `stage6-photo-editor` branch (Step P). CI on the branch passed (run 50061579874).
- **Bug fixed:** the preview showed only brightness/contrast/saturation; crop, rotate and flip were invisible until saved. The preview now renders those on a reduced copy (max 1280 px), so it matches the saved copy.
- **Bug fixed:** the picker decoded with `BitmapFactory`, which ignores EXIF orientation (camera photos could open sideways and save wrong) and had no size limit. It now uses `PhotoLoader.decode` (upright, long side max 4096).
- **Known, not fixed:** every slider drag step is an undo step (30 max); the editor picks via the system picker, not the gallery; no EXIF copied; no unit tests for the editor maths (it lives in the composable file).
- **Verification:** CI only (compile + existing tests). **Not verified on a phone.** Stage 6 stays "implemented, device validation pending".

### Step P — Stage 6: non-destructive photo editor (initial implementation)
- Replaced the Edit placeholder with a working editor screen. Users can select an image through Android's photo picker, preview edits, choose Original / 1:1 / 4:3 / 16:9 centre crops, rotate in 90-degree steps, flip horizontally/vertically, and adjust brightness, contrast and saturation.
- Added undo/redo (bounded history), reset, and Save as new photo. Saving writes a separate JPEG to `Pictures/PIXORA`; the source image is never overwritten. The editor uses Android graphics APIs and adds no image-processing dependency.
- Honest limits: crop is centred rather than freehand; there are no frames/date stamps in this stage; no EXIF metadata is copied into the edited copy; slider history currently records drag updates and should be reviewed for usability.
- **Verification:** source committed on a separate branch. **Not yet verified:** Gradle compilation, unit tests, APK build, image orientation/crop correctness, memory use on large photos, and physical-device UI. Do not mark Stage 6 complete until CI and device checks pass.

Each entry: what changed, how it was verified, what is still unverified. CI = GitHub Actions `Build PIXORA APK` (compile only).

### Step S — Stage 9: settings and performance mode (CI green, not device tested)
- **Scope (chosen by the assistant, no spec existed):** the Settings tab replaces its placeholder. It holds: Grid, Level, Face detection, Object detection and Composition hints (how the camera opens), the default photo ratio, **Performance mode**, an About/privacy note and Reset settings (asks first, photos untouched).
- **Persistence:** `data/settings/AppSettings.kt` (SharedPreferences `pixora_settings`, on the phone only). The camera now starts from these values and writes them back when the user changes a switch or the ratio, so it opens the way it was left. Detection switches that were "in memory only" in Stage 4 are therefore now saved.
- **Performance mode:** `ai/detection/PerformanceMode.kt` (unit-tested). Standard = analyse a frame every 120 ms (the Stage 4 value); Battery saver = every 500 ms. It only sets `SubjectAnalyzer.minIntervalMs`; it does not touch preview, capture or photo quality. Read when the camera screen opens, so a change in Settings applies the next time the camera is opened.
- `PendingStagePane.kt` removed (no screen uses it any more).
- **Honest limits:** no dark/light theme switch, no language, no save-quality or location settings; the focus-follow interval (1.2 s) is not changed by Battery saver; detection left on can use battery (that is why it can be turned off here).
- **Verification:** CI run 50244873154 passed first time (unit tests incl. `PerformanceModeTest`, and `assembleDebug`). **Not verified on a phone:** that the camera opens with the saved state, that Battery saver lowers heat while boxes still follow, that Reset works.

### Step R — Stage 7: frames and date stamps (CI green, not device tested)
- **Scope (chosen by the assistant, no spec existed):** from the gallery viewer, **Frame** button opens `ui/gallery/FrameEditor.kt`: 5 frames (None, Thin White, Gallery White, Black, Instant with a deeper bottom strip) and an optional date stamp (4 corners, 2 formats, amber or white) using the photo's capture date. Save copy writes `PIXORA_..._frame_<id>[_date].jpg`; the original is never changed.
- **Code:** pure logic in `image/frames/Frames.kt` (border sizes as a share of the shorter side, frame layout, stamp text and position; unit-tested in `FramesTest`), drawing in `data/gallery/FrameBitmap.kt`, saving in `PhotoRepository.applyFrame` (shared writer, long side up to 4096 px before framing), `frameName` in `GalleryLogic.kt`.
- **Honest limits:** the date is the capture date from the media library, not read from the picture; no custom text, fonts or frame colours; the editor does not frame photos from the Edit tab (Stage 6) in one step, save the edit first, then frame the copy; no frames in the live camera.
- **Verification:** written without a compiler. First CI run (50241591539) failed: a parameter named `style` clashed with `Paint.style` in `FrameBitmap`; renamed. Re-run **50241842687 passed** (unit tests incl. `FramesTest`, and `assembleDebug`). **Not verified on a phone:** how the frames and stamp look, stamp size and position, memory on large photos.

### Step O — owner feedback after device test: slider lag, slow start, permissions first
- **Owner result:** Stage 5 and the new icon work on the phone. Reported: slight lag on the film strength slider, and a 5 to 7 s black screen when opening the app.
- **Slider:** the look is now processed once per look at full strength and the slider only changes the alpha it is drawn with over the original (identical to processing at that strength). Dragging no longer processes anything. Saving still uses the processor at the chosen strength.
- **Start-up:** added `androidx.core:core-splashscreen`; the logo on the app's dark background shows the instant the app is tapped instead of a black window. This hides the wait; it does not make the app start faster. The likely cause of the wait is the debug build (about 100 MB, no code shrinking, no baseline profile) plus first launch after an install, when Android is still optimising the app. **Not measured** (no device here). If it is still slow on the second launch, next step is an optimised (R8 + baseline profile) build for the download.
- **Permissions first:** new `ui/onboarding/StartupPermissions.kt` is the first screen. It asks for camera and photos in one prompt, explains each, requires camera, treats photos as optional (the app opens anyway and the Gallery explains how to allow it later), and is shown once unless camera access is lost. Other start-up messages were reworded (camera gate, gallery banner, placeholder panes).
- **Verification:** CI. **Not verified on device.**

### Step N — Stage 5: film looks and image processing (owner asked to "complete stage 5"; no separate spec was agreed, so this default scope was chosen)
- **Engine (`image/processing/`, pure Kotlin, 14 unit tests):** `FilmLook` (exposure, contrast, saturation, warmth, tint, fade, split-toning, grain, vignette), `FilmLooks` (Original + 11 looks with original names, none copying a commercial film), `FilmProcessor` (lookup tables per channel, then saturation, toning, vignette, grain; blended with the original by strength; processed in bands so the result is identical to whole-image processing).
- **Android side:** `data/gallery/FilmBitmap.kt` (banded bitmap processing), `PhotoRepository.applyLook` (saves a new JPEG copy up to 4096 px on the long side with date and exposure data carried over; the original is never changed; shared writer with Export).
- **UI:** gallery viewer has a new **Film** button. `ui/gallery/FilmEditor.kt`: live preview, a thumbnail strip of every look, strength slider, Save copy. Copies are named `PIXORA_..._film_<look>.jpg` and show up in the gallery.
- **Not included (honest limits):** looks are not shown live in the camera viewfinder and are not applied to photos as they are taken; the Edit tab is still a placeholder (Stage 6 will reuse this engine); no OpenCV (not needed, keeps the APK small).
- **Verification:** CI (unit tests + APK). **Not verified on device:** how the looks actually look on real photos (values were chosen by reasoning, expect to tune them), speed and memory on a 12 MP+ photo.

### Step M — App icon from the website logo
- The launcher icon is now the aperture-iris logo from `website/index.html` (it only exists there as a 128 px embedded image). Adaptive icon: gradient background (`drawable/ic_launcher_background.xml`), the ring and iris as the foreground (`drawable-nodpi/ic_launcher_foreground.png`, enlarged to 432 px so it is slightly soft), and a one-colour vector for themed icons (`ic_launcher_monochrome.xml`, drawn by hand, not traced from the logo). The old brackets-and-ring vector was removed.
- If the owner has a larger or vector version of the logo, replace the foreground PNG with it.
- **Verification:** previewed as a circle and rounded square on the build machine. **Not verified on a phone.**

### Step L — Stage 8: gallery and export (done before Stages 5 to 7 at the owner's request)
- New: `data/gallery/PhotoRepository.kt` (MediaStore list, details, delete, export), `data/gallery/PhotoLoader.kt` (upright decoding, thumbnail cache), `image/gallery/` (day grouping, sizes, names, zoom limits; unit-tested), `ui/gallery/` (grid, viewer, zoom, dialogs, permissions).
- The camera thumbnail now shows the newest saved photo (also after a restart) and opens it in the gallery. `ui/camera/PhotoThumbnail.kt` was removed.
- No Room database and no image-loading library: MediaStore holds everything these features need.
- **Verification:** CI (unit tests + APK). **Not verified on device** (checklist in "Stage 8").

### Step K — Stage 4 code review fixes (no device)
Found by reading the code against the Stage 4 checklist:
- Focus ring was offset by half the frame (positioned from the frame centre, not its top-left).
- Level Calibrate / Reset could not be tapped (drawn under the gesture layer).
- Tap-to-track sent two focus requests; the cancelled one could show as a focus failure. A superseded request is now ignored, the tap itself sets the held region, and a tap elsewhere pauses following for 3 s.
- A subject filling the frame top to bottom said "Tilt up" instead of "Try a wider composition."
- Grid / Level / Faces / Objects / Hints switches were reset by rotating the phone; now saved across rotation.
- **Verification:** CI (unit tests + APK). **Not verified on device.**

### Website: kitty support bubble
- `website/index.html`: fixed bottom-right widget, shown only after scrolling 80px (animated inline-SVG kitty, message linking to the GitHub repo, round button with the owner's profile picture (`website/avatar.png`, cropped from the `My-website` repo, PIXORA logo as fallback) to show/hide). `docs/index.html` unchanged.
- **Verification:** headless Chromium at 1366px and 390px (hidden at top, appears on scroll, button toggles the message). Not checked on a real phone or on the live deployment.

### Step H — Stage 4: tap-to-track, focus follows subject, composition hints
- **Select a subject:** with Faces and/or Objects on, tapping a detected box selects it (`DetectionHub.selectAt` -> `SubjectTracker.selectAt`, smallest box under the finger wins, 2% tap padding). The tap then focuses on the subject centre. A tap anywhere else is the normal tap-to-focus from Stage 3, unchanged.
- **Follow it:** `SubjectTracker` matches by ML Kit tracking id, falls back to overlap/proximity, smooths the box. If the subject is missing the box is kept but drawn dimmed with "Subject out of view… tap to stop"; after 1.5 s it is dropped and "Subject lost" shows for 2 s. No stale box is presented as live.
- **Focus follows it:** an effect in `CameraScreen` collects the hub state; `FocusAimPolicy` re-aims only when the subject moved >= 8% of the frame and >= 1.2 s passed. Uses `CameraController.focus(..., keepLocked = true)` (`disableAutoCancel`, so the region persists instead of reverting after 3 s) and `releaseFocusLock()` (`cancelFocusAndMetering`) when tracking ends. Skipped while the subject is not visible and while Manual focus is active (tap message says so). This is metering/focus re-aiming by CameraX, NOT hardware subject-lock autofocus; the app does not claim more.
- **Hints:** new "Composition hints" switch (enabled only when Faces or Objects is on). `DetectionHub` runs `CompositionAdvisor` on the tracked subject, else the largest face, else the largest object, then `HintStabilizer`. New `ui/camera/DetectionChips.kt` shows the hint on the opposite half of the frame from the subject, plus the tappable "Tracking · tap to stop" chip. Chips are drawn above the gesture layer so taps reach them. No subject = no hint.
- **Horizon:** the existing accelerometer level (Step E) is the horizon aid. The app does not detect horizons from the image; do not claim it does.
- **Lens switch / rebind** resets detection and tracking (analyzer is detached while capabilities reload), so a tracked subject does not survive a camera switch.
- **Verification:** CI result below. **Not verified on device:** everything in the Stage 4 checklist that involves real faces/objects (see "Stage 4 device test script" in this file).

### Step G — Stage 4: live face + object detection and overlays
- **Camera:** `CameraController.bind` now adds a third use case, `ImageAnalysis` (YUV, about 640x480, `STRATEGY_KEEP_ONLY_LATEST`, target rotation = display rotation), to the same `UseCaseGroup` and shared `ViewPort` as Preview and ImageCapture, so analysis frames are cropped to exactly the preview frame. If a camera rejects the 3-use-case combination (`IllegalArgumentException`, seen on some LEGACY-level devices) the controller rebinds without analysis and reports `CameraCapabilities.supportsAnalysis = false`; the camera still works and the panel says detection is unavailable.
- `setAnalyzer(analyzer | null)` attaches or detaches the analyzer (stored, so it survives rebinds on ratio/lens/rotation change). **With no analyzer CameraX delivers no frames, so turning detection off costs no analysis work.** New `release()` shuts down the executors; `CameraScreen` calls it when the screen is left (together with `SubjectAnalyzer.close()`).
- **New `ai/detection/SubjectAnalyzer.kt`:** ML Kit face detector (fast mode, no landmarks/classification, min face 8%, tracking ids on) and object detector (stream mode, multiple objects, no classification). Runs on the analysis executor using `Tasks.await`, throttled to one run per 120 ms (`minIntervalMs`, raised by Stage 9 performance mode). Boxes go through `FrameGeometry` (crop rect + rotation + front-camera mirror). Three consecutive failures show one status message.
- **New `ai/detection/DetectionHub.kt`:** owns tracker, advisor and stabilizer; publishes a `DetectionSnapshot` StateFlow. Written fully now (tracking and hint fields are populated by Step H wiring) so `CameraScreen` state does not grow.
- **New `ui/camera/DetectionOverlay.kt`:** draws faces (white), objects (amber), tracked subject (green, dimmed when missing) on a canvas that fills exactly the preview frame. Only this composable recomposes per detection frame.
- **Advanced panel:** new "Detection (on this phone)" section with Faces and Objects switches (in-memory; persistence is Stage 9) and an honest limits note: the object model is coarse, outlines prominent objects, does not name them and misses many. Switches are replaced by an explanation when `supportsAnalysis` is false.
- **Verification:** CI run 48506022570 (commit f4c34ce) passed: ML Kit + ImageAnalysis code compiles and the unit tests still pass. Compile only. **Not verified on device:** that boxes line up at 4:3, 16:9, 1:1, rear and front (front mirroring, rotation and `cropRect` are the three assumptions to check first); that three simultaneous use cases bind on the owner's phone; detection frame rate and heat.
- If boxes are offset or mirrored wrong on device, the fix is in `FrameGeometry` / `SubjectAnalyzer.analyze` only; the maths is covered by `FrameGeometryTest`, so add a failing test for the observed case first.

### Step F — Stage 4: pure logic for geometry, tracking, hints (+ unit tests in CI)
- **Why first:** detection results are only useful if they land on the right pixel of the preview and the hint text is derived from real numbers. That math has no Android dependency, so it is written and tested before any ML Kit code.
- **New files (`ai/`):**
  - `detection/DetectedSubject.kt`: `NormBox` (frame coordinates, 0..1, deliberately NOT clamped so "cut off" is detectable), `SubjectKind` (FACE, OBJECT), `DetectedSubject`.
  - `detection/FrameGeometry.kt`: maps ML Kit boxes (upright, rotated image) into the preview frame using the ImageProxy `cropRect` + `rotationDegrees`, with front-camera mirroring. Relies on the shared ViewPort: the analysis crop rect equals the preview frame.
  - `tracking/SubjectTracker.kt`: follow one selected subject (ML Kit tracking id first, IoU / centre distance fallback), smoothing, `stale` while missing, `Lost` reported once after 1.5 s. Never keeps a lost subject alive.
  - `tracking/FocusAimPolicy.kt`: throttles focus re-aim (moved >= 0.08 of frame AND >= 1.2 s since last).
  - `composition/CompositionAdvisor.kt`: hints from real boxes only. Order: cut off at an edge > too close/too far > face headroom > alignment to thirds/centre > "Good composition.". No subject = no hint.
  - `composition/HintStabilizer.kt`: a new hint must hold 450 ms before it replaces the shown one; cleared after 700 ms with no subject. Stops flicker.
- **Thresholds (tunable, all in `CompositionAdvisor`):** edge margin 1%; face too close > 45% of frame area, too far < 1.2%; object too close > 70%, too far < 1.5%; face headroom < 6% or top > 40%; alignment tolerance 0.08 of frame width around 1/3, 1/2, 2/3. These are heuristics, not learned values; adjust after device testing.
- **Tests:** `app/src/test/java/com/framed/app/ai/**` (JUnit 4, 40+ cases). CI now runs `./gradlew testDebugUnitTest assembleDebug`, and the failure annotation also greps `FAILED` / `AssertionError`.
- **Dependencies added:** `junit` (test), ML Kit face-detection + object-detection (declared in the catalog earlier, now wired in `app/build.gradle.kts`; models are bundled, no network).
- **Verification:** expected values were derived by hand from the code (rotation maths for 90/180/270, mirror, partial crop). First CI run (48505162897) failed in the build script, not in the tests: the catalog alias `mlkit-object-detection` became `libs.mlkit.object.detection` and `object` is a Kotlin keyword. Renamed to `mlkit-objectdetection`. Re-run **48505522186 passed**: `:app:testDebugUnitTest` executed (44 tests) and `assembleDebug` succeeded.
- **Not verified:** that CameraX really reports the ViewPort crop in `ImageProxy.cropRect` for ImageAnalysis on every device (checked on device in Step G).

### Step E — Stage 4 started: spec + composition guides (grid, level)
- Stage 4 spec and acceptance checklist added to this file (see "Stage 4"). Scope = all four parts because the owner asked to "complete stage 4" without narrowing it.
- New `ui/camera/CompositionOverlays.kt`: `GridOverlay` (lines at 1/3 and 2/3 of the exact-ratio preview frame) and `LevelIndicator` (accelerometer; roll measured from the nearest upright orientation so it works in portrait and landscape; horizon line rotates against tilt, turns green within 1 degree; hidden with a message when the phone is flat or has no accelerometer).
- Advanced panel gained a "Composition aids" section with Grid and Level switches (in-memory only; persistence is Stage 9).
- **Not verified on device.**

### Step J — Pro-camera UI redesign (owner reference screenshot) — CI green, not device tested
- Owner asked for the UI to look like a pro-camera reference (layout only; all visuals/assets original). Palette is now warm near-black with amber accent (`ui/theme/Color.kt`, `res/values/colors.xml`).
- New files: `data/camera/DialScale.kt` (+ `DialScaleTest`, 13 tests), `ui/camera/PhotoThumbnail.kt`, `ui/camera/CameraControls.kt` (RatioChip, TopIconButton, ShutterButton, ThumbnailButton, AssistButton, ZoomPills), `ui/camera/ExposureDial.kt` (AUTO | EV | SHUTTER | ISO | FOCUS chips + draggable ruler).
- `CameraScreen.kt` rewritten: top bar = ratio chip ("3:4 JPEG"), flash, switch lens, "···" menu (Guides and assist, Edit, Gallery, Settings); preview; dial; hint line; zoom pills; bottom row thumbnail | shutter | sparkle (composition assist toggle: faces + objects + hints together). Old Advanced panel removed; Grid/Level/Faces/Objects/Hints now live in "Guides and assist". All capture/bind/manual/detection/focus-follow logic is unchanged.
- `FramedRoot.kt`: bottom tab bar hidden while the live camera is showing (shown again if camera permission is missing); camera gets `onNavigate`.
- Behaviour: AUTO/EV keep automatic exposure; SHUTTER/ISO/FOCUS switch manual mode on (seeded from auto values); tapping a dimmed chip explains why the camera does not support it. Zoom pills only show stops inside the camera's real zoom range.
- Honest limits: no RAW / 48 MP (the reference app's "RAW" badge is replaced by "JPEG" since only JPEG is saved); thumbnail shows only photos taken this session (otherwise opens Gallery); pre-Android-10 thumbnails ignore EXIF rotation.
- **Device test:** dial chips gate by camera support; dragging ISO/SHUTTER/FOCUS/EV rulers changes the real preview and EXIF; zoom pills; thumbnail opens last photo; sparkle toggles detection; "···" menu navigation; tab bar hidden on live camera.
- Owner independently fixed level calibration (commits 3219053, 042c7ce); not modified by me.

### Step D — Manual mode started far too dark (user screenshot)
- **Finding:** a user screenshot after Step C showed no error: the camera was running and the scene was faintly visible, but extremely dark right after enabling Manual. Cause: manual mode seeded fixed values (ISO 100, 10 ms) which are far too dark indoors, so it looked like a black screen. (The earlier black screen *with an error* was the old rebind design; see Step C.)
- **Fix:** `CameraController` now records the automatic ISO / exposure time / focus distance from live capture results (`Camera2Interop.Extender` session capture callback on `Preview`) and `autoSnapshot()` exposes them. Enabling Manual seeds the sliders from that snapshot (fallback ISO 400, 1/30 s), so the picture keeps the same brightness when you switch to Manual. Sliders then adjust from there.
- **Not verified on device.** If Manual still looks wrong, check the sliders' ISO/shutter against the EXIF line shown after a photo.

### Step C — Normal-camera layout, pinch zoom, Advanced button, manual-mode black screen
- **Layout:** `CameraScreen.kt` rewritten. Compact top bar (`PIXORA`, ratio pill that cycles 4:3 / 16:9 / 1:1, flash when supported, switch-camera, then the **Advanced (tune) button on the far right, next to switch-camera**). The preview takes all remaining space with the exact-ratio frame inside it; the only thing at the bottom is the shutter. Zoom, exposure and manual controls live in an overlay panel opened by the Advanced button, so the bottom stays clear. Status/focus messages are short-lived toasts floating over the preview (no layout jumping).
- **Pinch to zoom:** a transparent gesture layer over the preview uses `detectTransformGestures` (zoom clamped to the active camera's min/max) and a second `pointerInput` for tap-to-focus. A zoom pill (e.g. `2.3×`) shows while zoomed. The Advanced panel zoom slider stays in sync.
- **Manual-mode black screen (reported by the user; exact error text was not available, so the cause is inferred, not reproduced):** the old design rebound the whole camera every time Manual was toggled or Apply was pressed, with Camera2 interop options baked into the `Preview`/`ImageCapture` builders. That rebind is the most likely source of the failed bind and black preview. Manual settings are now applied at runtime by `CameraController.setManual()` via `Camera2CameraControl.setCaptureRequestOptions(...)`, so toggling or dragging a slider never rebinds or restarts the preview, and values apply live (no Apply button). `DisposableEffect` now only rebinds on lens, ratio or orientation changes.
- If a black screen with an error still appears, the error message text is shown in the preview area: record it here and in the device test log.
- **Not verified:** pinch feel, panel layout on small/tall screens, whether `Camera2CameraControl` options reach the still-capture request on each device (use the EXIF readback), whether the black screen is actually gone. All need a physical device.

### Step B — Stage 3 correctness fixes (review of the user-written Stage 3)
- **Tap-to-focus** always showed "Focus updated" even when focus failed. Now `CameraController.focus` checks `CameraInfo.isFocusMeteringSupported`, reports `FocusMeteringResult.isFocusSuccessful`, and the screen draws a ring at the tap point (amber while focusing, green on lock, red on failure) plus a message. While manual focus is active (autofocus off) taps are ignored with an explanation instead of pretending to focus.
- **Manual capability gating tightened:** manual exposure now also requires `CONTROL_AE_MODE_OFF` in `CONTROL_AE_AVAILABLE_MODES`; manual focus requires `CONTROL_AF_MODE_OFF` in `CONTROL_AF_AVAILABLE_MODES` plus a positive `LENS_INFO_MINIMUM_FOCUS_DISTANCE`. Otherwise the control is hidden and the camera stays automatic.
- **Shutter slider** was linear up to the sensor maximum (can be 30 s, unusable). It is now logarithmic, capped at 250 ms (`MAX_MANUAL_SHUTTER_NS`), and shown as `1/x s`.
- **Flash vs manual exposure:** flash cannot fire with AE off, so the capture use case is forced to flash OFF whenever manual mode is enabled (previously a stale Auto/On flash mode was reapplied).
- **Manual values are verified on real output:** in manual mode, after saving, the JPEG's EXIF ISO and exposure time are read back and appended to the "Photo saved" message (`file EXIF ISO … · 1/… s`). If the numbers do not match the sliders on a device, manual exposure is NOT applying to still capture on that device — record this in the device test log.
- **Lenses:** `bind` reports which lenses exist (`onLenses`). The switch-camera button is hidden unless both exist; if the requested lens is missing but the other exists the screen switches to it. Devices with no camera at all get "This device does not have a camera." (`FEATURE_CAMERA_ANY` check).
- Status colour no longer compares full strings (`startsWith` on the saved message).
- EXIF reading uses `androidx.exifinterface` (alias already in `libs.versions.toml`, now an `implementation` dependency); the framework `android.media.ExifInterface` lacks `TAG_PHOTOGRAPHIC_SENSITIVITY`. First CI attempt (run 48497354394) failed on exactly that; the new annotation step surfaced the error.
- **Not verified:** everything above is compile-checked only (see CI entry below). Needs a physical device.

### Step A — Aspect ratio fix + CI error annotations
- **Bug found:** preview box was a fixed 160–260dp-tall landscape rectangle whatever ratio was chosen, and the photo was cropped separately with `ImageCapture.setCropAspectRatio(Rational(4,3))` (landscape-oriented ratio on a portrait phone). Preview and saved photo could not match.
- **Fix:** new `data/camera/CameraAspect.kt` (4:3, 16:9, 1:1; labels follow phone convention, so portrait 4:3 is 3 wide x 4 tall). `CameraController.bind` now builds one CameraX `ViewPort` (orientation-aware ratio, `FILL_CENTER`) shared by `Preview` and `ImageCapture` through a `UseCaseGroup`, and requests the matching sensor stream (16:9 stream for 16:9, 4:3 stream for 4:3 and 1:1). `setCropAspectRatio` was removed.
- `CameraScreen` preview frame uses `Modifier.aspectRatio(aspect.widthOverHeight(portrait))`, so the on-screen frame equals the saved crop. The outer vertical scroll was removed (a weighted preview needs bounded height); controls now scroll inside a bounded 200dp panel so preview and shutter always stay visible. Orientation changes rebind with the new ratio.
- CI workflow now tees the Gradle log and, on failure, publishes compile errors as a check-run annotation (readable with `curl https://api.github.com/repos/phoenix001op/PIXORA/check-runs/<id>/annotations`). No local Gradle/Android SDK is available in the cloud sandbox, so CI is the only compile check there.
- CI result: run 48496946945 (commit 2676c00) passed `assembleDebug`.
- **Not verified:** physical-device framing match (preview vs saved JPEG) for each ratio on rear and front cameras.

## Implementation rules

1. Implement real functionality. Never show controls that do nothing or claim support the active camera does not have.
2. Keep controller, ViewModel, preview UI, capture/storage, and controls in separate files.
3. Make camera binding lifecycle-aware; release/unbind resources when leaving the camera screen.
4. Handle permission denial, missing hardware, unsupported capabilities, capture errors, and storage errors.
5. Keep photo processing local. Do not upload photos.
6. Preserve PIXORA branding/theme and bottom navigation unless a necessary change is documented.
7. Update this file and README stage statuses at the end of each stage.
8. Run Gradle build and test on a physical Android device. Compilation alone is not a complete test.
9. Do not mark a stage complete until its acceptance checklist passes.

---

## Stage 2 — Live CameraX preview and photo capture

**Status: Implemented; CI build passed. Physical-device validation pending.**

### Goal

Replace the Camera placeholder with a live rear/front camera preview and a working shutter. Save captured images to the device gallery using MediaStore.

### Required work

- Add compatible CameraX dependencies using the existing version catalog at `gradle/libs.versions.toml`. Use one consistent version for `camera-core`, `camera-camera2`, `camera-lifecycle`, and `camera-view`; check for existing aliases before adding duplicates.
- Add a data layer under `data/camera/`:
  - Camera controller/manager that obtains `ProcessCameraProvider`.
  - Bind `Preview` and `ImageCapture` to the current `LifecycleOwner`.
  - Support front/back lens selection, handling a missing lens gracefully.
  - Avoid binding on every Compose recomposition. Unbind safely before rebinding.
  - Keep UI state out of the controller; expose state/results/errors to the presentation layer.
- Camera UI loading/ready/error, selected lens, capture progress, and result messages are currently kept as Compose state in `CameraScreen.kt`; consider extracting a ViewModel if camera state grows in later stages.
- Implement `CameraScreen.kt` with a real CameraX preview, e.g. `PreviewView` hosted by Compose `AndroidView` with lifecycle-safe setup.
- Ensure the preview is not stretched. Add a shutter button, progress state, and duplicate-capture protection.
- Save images through `MediaStore.Images`:
  - Use a valid display name and `image/jpeg` MIME type.
  - Android 10+ (API 29+) should use scoped-storage MediaStore insertion and clear `IS_PENDING` after a successful write.
  - Android 8–9 (API 26–28) shared-gallery writes may require legacy storage permission; request it only on those OS versions and only if needed by the chosen implementation.
  - Delete a partially-created MediaStore row if writing fails.
  - Return the final content URI and only report success after the write completes.
- Keep the existing runtime camera permission explanation/gate; refresh permission state after returning from system settings or a permission prompt.
- Handle camera provider initialization failure, no camera hardware, camera-in-use errors, capture failures, and save failures.
- Release camera resources on leaving Camera and rebind safely on return.

### Suggested file layout

```
data/camera/CameraController.kt
data/camera/MediaStorePhotoSaver.kt
ui/camera/CameraScreen.kt
```

Adapt names to the existing architecture, but keep responsibilities separate.

### Stage 2 acceptance checklist

- [x] Camera permission gate is retained; denial remains on the explanation screen.
- [x] Live preview appears on a physical Android device. (owner-reported 2026-12-10; screenshot confirms preview)
- [x] Front/back switching works when both lenses exist. (owner-reported)
- [x] Shutter captures a real still image. (owner-reported)
- [x] Saved photo appears in the device gallery and opens from its content URI. (owner-reported)
- [x] Camera initialization and capture/save failures are surfaced as UI messages.
- [x] Leaving/reopening Camera does not leak or duplicate camera bindings. (owner-reported)
- [ ] Devices without a camera show a graceful unavailable state. (implemented; cannot be tested on the owner's phone, so left open)
- [x] `./gradlew assembleDebug` succeeds in GitHub Actions (run 48329700340).
- [x] Physical-device test result is recorded below (owner-reported pass; device model not recorded).

**Stage 2 status: validated on a physical device by the owner (2026-12-10). Only the no-camera-hardware case remains untested.**

---

## Stage 3 — Camera controls, aspect ratios, and manual controls

**Status: Complete. Implemented, CI build passes, and the owner reported all checklist items passing on a physical phone (2026-12-10).**

### Landed implementation

- Camera screen exposes 4:3, 16:9, and 1:1 composition choices. Preview and ImageCapture share one CameraX `ViewPort` and the preview frame has the same ratio (see Step A).
- Flash Off / Auto / On is shown only when the active CameraX camera reports a flash unit.
- Zoom slider uses the active camera's reported zoom range and applies CameraControl zoom.
- Exposure compensation is shown only for a non-zero supported range and applies valid compensation indices.
- Preview taps create CameraX metering points and submit focus/metering actions; failures are surfaced in the preview status.
- Advanced manual settings are capability-gated using Camera2 characteristics. ISO and exposure-time controls use the reported ranges; manual focus distance is shown only when a positive minimum-focus-distance capability exists. Settings are applied live to the running camera through `Camera2CameraControl` (no rebind; see Step C). Switching manual off calls `clearCaptureRequestOptions()` to restore automatic exposure and focus.
- Camera capabilities are refreshed after lens changes. Unsupported flash/manual settings are hidden or remain in automatic mode.
- Camera state and use-case ownership remain in CameraController and CameraScreen; no photo uploads were introduced.

**Implementation caveats:** The ViewPort crop is applied to both use cases. Physical testing is required to confirm that preview framing and saved output match on each tested device. Manual sensor support varies by device and may be absent.

### Goal

Add useful controls that genuinely affect preview/capture. Only show controls supported by the active camera.

### Required controls

1. **Aspect ratios**
   - Offer common composition ratios (at least 4:3, 16:9, and 1:1 where feasible).
   - Apply the selected ratio consistently to preview framing and captured output. Do not show a decorative crop frame while silently saving a different composition.
   - If CameraX cannot guarantee an exact ratio on a device, document that and implement a real crop/output strategy rather than claiming exact support.
   - Preserve selection across lens changes where possible.

2. **Flash**
   - Read flash availability from the active camera.
   - Offer Off / Auto / On only when supported by the active capture use case.
   - Hide or disable flash when unavailable. Do not confuse torch (continuous light) with flash.

3. **Zoom**
   - Use CameraX `CameraControl.setZoomRatio` or linear zoom.
   - Read min/max values from the active `ZoomState`.
   - Keep slider/discrete values within the actual supported range and synchronize UI with camera state.

4. **Tap-to-focus / metering**
   - Convert preview touch coordinates with CameraX `MeteringPointFactory`.
   - Use `FocusMeteringAction`; show a brief focus indicator.
   - Handle unsupported or failed metering safely.

5. **Exposure compensation**
   - Read the active camera's `ExposureState` range and step.
   - Show the control only if the supported range is non-zero.
   - Map UI values to valid indices and apply with `CameraControl.setExposureCompensationIndex`.
   - Clamp/reset when switching to a camera with a different range.

6. **Manual controls using Camera2 interop (capability-gated)**
   - Inspect actual `CameraCharacteristics` for the active camera before displaying manual settings.
   - For manual ISO and shutter/exposure time, check `REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR`, `SENSOR_INFO_SENSITIVITY_RANGE`, `SENSOR_INFO_EXPOSURE_TIME_RANGE`, and AE support.
   - For manual focus distance, check `LENS_INFO_MINIMUM_FOCUS_DISTANCE`; absent/zero support means do not offer manual focus distance.
   - Use Camera2 interop only when supported and verify values actually apply. Restore auto exposure/focus when returning to automatic mode.
   - Camera2 interop may require rebuilding/rebinding a CameraX use case with updated `Camera2Interop.Extender`; do not assume modifying an extender after binding changes the active session.
   - If manual sensor controls are unavailable, keep automatic mode and explain that the device does not support that control. Never add fake sliders or silently ignore input.
   - Keep advanced controls collapsible/optional.

### Suggested design

Separate capability discovery from Compose UI. A camera-capabilities model/repository should expose supported flags and ranges; the ViewModel exposes UI state; the screen renders only available controls. Refresh capabilities when switching lenses.

### Stage 3 acceptance checklist

- [x] Aspect ratio visibly changes composition and saved-output behavior is consistent/documented.
- [x] Flash options match device support and work during capture.
- [x] Zoom range comes from the active camera and changes preview.
- [x] Tap-to-focus works where supported and fails safely otherwise.
- [x] Exposure compensation uses the real supported range/step.
- [x] Manual ISO, shutter, and focus controls appear only when supported and affect actual capture.
- [x] Lens switching refreshes capabilities and clamps/resets invalid settings.
- [x] Automatic mode can be restored reliably.
- [x] Unsupported features are hidden or clearly disabled; no fake controls.
- [x] `./gradlew assembleDebug` succeeds in GitHub Actions (run 48497535301).
- [x] Physical-device test result is recorded below.

All items above were reported as passing on a physical phone by the owner on 2026-12-10 (device model not recorded). **Stage 3 status: validated on device by the owner.**

---

## Next steps for the next developer/AI

1. **Stage 4 needs the owner's device test** (script above). Do not mark it complete or start Stage 5 as "done" work on top of unverified Stage 4 assumptions; Stage 5 (presets and image processing) does not depend on the camera overlays, so it may be started in parallel if the owner asks.
2. If the device test finds offset/mirrored boxes, the three assumptions to check first are listed in Step G; fix `FrameGeometry`/`SubjectAnalyzer` with a failing unit test first.
3. Known gaps carried over (not bugs): no front-camera screen flash; camera UI state still lives in `CameraScreen.kt` (detection state was kept out of it by `DetectionHub`, but a ViewModel extraction is still worthwhile before Stage 5/9 add more state); `PendingStagePane.kt` stays until Edit/Gallery/Settings exist; the no-camera-hardware message is untested; the 3-use-case fallback (`supportsAnalysis = false`) is untested because the owner's phone binds all three.
4. Optional: record the test phone's model and Android version in the device test log.
5. Keep the rules: no fake features, update this file after each step, CI must pass (`testDebugUnitTest assembleDebug`), and read the annotations on a failed CI run for compile errors: `gh api repos/phoenix001op/PIXORA/check-runs/<job id>/annotations`. Gradle Kotlin DSL catalog aliases cannot contain Kotlin keywords as a segment (`object`, `class`, `in`, ...): that broke run 48505162897.

---

## Stage 4 — Composition aids, subject detection and tracking

**Status: Implemented (Steps E to H). CI passing (run 48506332612: 44 unit tests + `assembleDebug`). Waiting for physical-device validation; not complete until the device items below are ticked.**

### Scope decision
README only said "AI composition, subject detection and tracking". The owner asked to "complete stage 4" without choosing options, so the agreed default scope is all four parts below. Everything must be real, on-device and genuinely working; nothing is mocked.

1. **Composition guides:** rule-of-thirds grid and a level/horizon indicator driven by the accelerometer. Each is a toggle in the Advanced panel.
2. **Face detection:** ML Kit face detector on live preview frames; boxes drawn aligned with the preview frame (toggle).
3. **Subject detection and tracking:** ML Kit object detector in stream mode with tracking IDs. Tap a detected subject to track it; the box follows it and camera focus/metering is re-aimed at it (throttled). A lost subject is reported, not faked.
4. **Composition hints:** computed from real detections only (subject cut off at an edge, too small / too large in frame, headroom for faces, centred vs rule-of-thirds). No subject detected means no hint.

### Rules for this stage
- ML Kit models are bundled in the app (no network). Analysis frames are never stored or uploaded.
- Analysis runs only while at least one detection feature is switched on.
- Detection overlays must align with the preview frame at 4:3, 16:9 and 1:1 (`CameraController` shares one `ViewPort`; overlay coordinates are in PreviewView/frame pixels).
- Pure logic (composition hints, tracking selection) lives in `ai/` with no Android UI dependencies and has JUnit tests that CI runs.
- Toggles are in-memory only for now; persistence comes with Settings (Stage 9).
- Planned layout: `ai/detection/` (detector wrapper + result types), `ai/composition/` (hint logic), `ai/tracking/` (tracked-subject selection), `ui/camera/CompositionOverlays.kt` (grid, level, boxes, hint chip).

### Stage 4 acceptance checklist
- [ ] Rule-of-thirds grid toggles on/off and lines sit at exactly 1/3 and 2/3 of the preview frame at every ratio.
- [ ] Level indicator moves with the phone, turns green near level, and is hidden/explained when the phone is flat or has no sensor.
- [ ] Face boxes appear on real faces and line up with them in the preview (rear and front camera, all three ratios).
- [ ] Object detection finds real subjects; tapping one selects it and the box follows it as it moves.
- [ ] Tracked subject re-aims focus; losing the subject shows a message instead of a stale box.
- [ ] Composition hints appear only when a subject is detected and match what is on screen.
- [ ] Turning every detection feature off stops analysis (no boxes, no hints, no CPU use).
- [ ] Photo capture, zoom, focus, ratios and manual mode from Stage 2/3 still work with detection on.
- [x] `./gradlew assembleDebug` and unit tests succeed in GitHub Actions. (run 48506332612, commit f566c6f)
- [ ] Physical-device test result is recorded in the device test log.

### Stage 4 device test script (owner)

Install the latest debug APK from the GitHub Actions run (artifact `PIXORA-debug-APK`), open Camera, tap the "···" button (top right) and choose "Guides and assist" (the sparkle button next to the shutter switches Faces, Objects and Hints together).

1. **Grid:** switch Grid on. Lines should split the preview into thirds. Cycle 4:3 / 16:9 / 1:1 with the ratio chip; the lines must stay at 1/3 and 2/3 of the visible frame each time.
2. **Level:** switch Level on, hold the phone upright and tilt it. The line should tilt against you and turn green near level. Lay the phone flat: a message should replace the line.
3. **Faces:** switch Faces on, point at a person (or a photo of a face). A white box should sit on the face. Check it lines up at all three ratios, then repeat with the front camera (the box must not be mirrored the wrong way: move your head left and the box should move left on screen).
4. **Objects:** switch Objects on, point at a mug, phone or book on a plain table. An amber box should appear on prominent objects. It will miss some things; that is a model limit, not a bug. Tell me which common objects it never finds.
5. **Track:** tap a box. It turns green and "Tracking · tap to stop" appears. Move the phone or the object slowly: the box should follow. Cover the object: the box dims ("out of view"), then "Subject lost" appears after about 1.5 s.
6. **Focus follows:** while tracking something at a different distance from the centre, the focus on it should stay sharp as it moves. If you cannot tell, say so; this is hard to see on a phone with a very deep depth of field.
7. **Hints:** switch Composition hints on with a subject in view. Put the subject far left, far right, very small, filling the frame, and cut off by an edge. The text should match each case ("Move slightly to the left.", "Try a wider composition.", "Subject is small. Move closer or zoom in.", "Subject is cut off on the left…"). No subject must mean no hint. Hints should not flicker.
8. **Off means off:** switch Faces, Objects and Hints off. All boxes and chips disappear. Phone should stop warming from detection.
9. **No regressions:** with Faces and Objects on, take photos; use pinch zoom, tap-to-focus on empty space, exposure, flash, Manual mode and all three ratios; switch front/back. Everything from Stage 3 must still work.
10. **Heat / speed:** leave detection on for 2 minutes. Note whether the preview stays smooth and the phone gets noticeably warm.

Record the result (pass/fail per item, phone model, Android version) in the Device test log below and tick the checklist items. Report offsets or mirroring exactly (e.g. "front camera, portrait, box is vertically flipped") so the fix can start from a failing unit test in `FrameGeometryTest`.

### Stage 4 known limits (state these honestly in any UI or docs)

- The base ML Kit object detector outlines a few prominent objects and does not name them; it is not a person/pet/vehicle recogniser. People are found through the face detector only (no body detection).
- "Tracking" follows a box on screen and re-aims CameraX focus/metering at it. It is not hardware subject-lock autofocus.
- Horizon help is the accelerometer level. There is no image-based horizon detection.
- Hint thresholds are heuristics (see Step F). They are tuned by reasoning, not by data; expect to adjust them after device testing.
- Toggles are in memory; Settings (Stage 9) will persist them and add the performance-mode interval for `SubjectAnalyzer.minIntervalMs`.

---

## Stage 5 — Film looks and image processing

**Status: Implemented (Step N). Waiting for device testing; not complete.** Scope chosen by the assistant (see Step N); change it if you want something else.

### Acceptance checklist
- [ ] Viewer > Film opens the preview; every look changes the picture and Original shows it unchanged.
- [ ] The strength slider fades smoothly between the original and the full look.
- [ ] Save copy makes a new photo in the gallery, upright, named `..._film_<look>.jpg`; the original is unchanged.
- [ ] Black and white looks are really black and white; grain looks like film, not coloured noise; vignette darkens only the corners.
- [ ] A large photo (12 MP or more) saves without crashing; if memory runs out, the message says so.
- [ ] The looks are pleasant enough to ship. Tell the assistant which to retune or drop.

---

## Stage 8 — Gallery and export

**Status: Complete. Implemented (Step L); the owner reported on a physical phone on 2026-12-18 that Stage 8 works perfectly (device model and Android version not recorded; per-item results not itemised).** Spec agreed with the owner on 2026-12-14.

### Scope
- Grid of PIXORA photos, newest first, grouped by day.
- Full-screen viewer: swipe, pinch and double-tap zoom, share, delete with confirmation, details (date, size, dimensions, ISO, shutter, aperture, focal length).
- Export a copy: full, 2048 px or 1080 px long side; JPEG quality 95, 85 or 70. The original is not changed.
- The camera thumbnail opens the latest photo in the viewer.
- Photo access is optional on Android 10+ (needed only to list photos from an earlier install).
- Not included: favourites, albums, video. Exporting edited photos waits for the editor (Stage 6).

### Acceptance checklist
- [x] Grid lists PIXORA photos newest first under the right day headings.
- [x] Viewer shows photos upright; swipe, pinch, pan and double-tap work.
- [x] Share opens the system sheet and the receiving app gets the picture.
- [x] Delete asks first, removes the photo from the phone and moves to the next one.
- [x] Details match the photo.
- [x] Each export size and quality saves an upright copy with its date and exposure data; the original is unchanged.
- [x] The camera thumbnail opens the latest photo, also after restarting the app.
- [x] After a reinstall, "Allow access" brings back older photos.

### Known limits
- A full-size export of a very large photo can run out of memory; the app says so and suggests a smaller size.
- Only photos named `PIXORA_*` or stored in `Pictures/PIXORA` are listed.

---

## Stage 11 — AI Shot Finder (Framed-style guided composition)

**Status: Implemented (Step U), not pushed or built yet. Not device-tested.** Build it as a new stage without changing or duplicating the existing Stage 4 detection/tracking pipeline.

### Step U — What was built (2026-12-19)

- **Reused, not duplicated:** the Stage 4 `SubjectAnalyzer` (the only ImageAnalysis use case and ML Kit detectors), `DetectionHub`, `SubjectTracker` and `CompositionAdvisor.mainSubject`. The hub gained a `shotFinderEnabled` flag and a `shot` field in `DetectionSnapshot`; the engine runs on the same frame's detections. No second detector, analysis stream or tracker.
- **Pure logic (`ai/shotfinder/ShotFinder.kt`, unit-tested in `ShotFinderTest` and `ShotFinderEngineTest`):**
  - `ShotFinder.target`: keeps the subject's own shape, moves its centre to a rule-of-thirds line (faces: centre at 38% height for headroom; objects: vertical centre), and changes size only when the box is far outside a comfortable range (face 3 to 25% of the frame, object 6 to 45%). Subjects under 0.4% of the frame get no guidance ("too small").
  - `ShotFinder.measure`: dx, dy and size difference between the subject box and the target; `score` = 0.7 x position + 0.3 x size (0 to 1). `nextMove`: the single biggest error beyond tolerance (4% of the frame for position, ratio 1.25 for size), else ready. Directions follow Stage 4 (camera moves left when the subject should move right; tilt up when it should sit lower).
  - `ShotFinderEngine`: left/right third has hysteresis (no flip near the middle); a different instruction must hold 450 ms; guidance is kept 800 ms after the subject disappears; score lightly smoothed. Honest states: no subject, too small, guiding, ready.
- **UI (`ui/camera/ShotFinderOverlay.kt`, `CameraScreen.kt`):** start with the "Start AI Shot Finder" switch at the top of the Guides panel (off at every app start, never saved). While on: dashed target frame (solid + "Ready" when aligned, so not colour only), centre cross, and a card at the bottom of the preview with the instruction, an alignment bar with a percentage, and a **Stop** button. It is drawn in the same frame coordinates as the detection boxes, so it follows the ratio, lens and mirroring that Stage 4 handles. The shutter is never triggered by the app. The Stage 4 hint line is paused while it runs, so there is only one instruction. Starting it switches Faces and Objects on if they were off, and stopping restores that. If the camera cannot analyse during photos, it explains that and nothing else changes.
- **Honest limits:** one subject at a time (the tracked one, else the largest face, else the largest object); the object model is coarse and does not name things, so objects are treated by size and position only; no scene, horizon or background understanding; the target is a rule-of-thirds suggestion, not a "best shot".
- **Verification so far:** none. Written without a compiler; CI has not run. **Not verified:** that it compiles, the unit tests pass, the target frame lines up on screen, the card fits the 1600x720 screen at all ratios, front/rear lens, rotation, guidance stability on a moving subject, battery use.
- **Device test script:** (1) Guides panel > Start AI Shot Finder; the card appears with "Looking for a subject". (2) Point at a face: a dashed frame appears on a third, the card says which way to move; follow it and the bar rises to Ready (solid frame, tick). (3) Press the shutter yourself; the photo is saved as usual. (4) Try 4:3, 16:9, 1:1, the front camera, landscape; the frame must sit on the same place the detection boxes would. (5) Point at nothing: the message says no subject found. (6) Stop button and the switch both end it; Faces/Objects return to what they were. (7) Zoom, tap-to-focus, manual controls, flash still work with it on.

### Goal

Help the user find a strong camera angle and composition for the scene in front of them. The feature should analyse the live camera view, suggest a useful framing/angle, and guide the user to reposition the phone until the composition is close to the suggestion. It is a camera assistant, not an automatic shutter: the user remains in control and takes the photo.

### Core experience

1. **Start scanning:** Add a clearly labelled AI Shot Finder entry point in the camera UI. The user explicitly starts and stops scanning.
2. **Analyse the scene on-device:** Reuse the existing CameraX preview frames and Stage 4 detection/tracking services where suitable. Identify available subjects and scene layout from real detections. Do not pretend the app understands objects or scene details that the available models cannot recognise.
3. **Recommend a shot:** Present one or more practical composition suggestions when enough information is available, such as subject placement, headroom, distance/framing, or a wider/tighter composition. Explain recommendations in short, understandable language. If confidence is low or no suitable subject is found, say so rather than inventing a recommendation.
4. **Show a target guide:** Display a subtle target frame/subject-position guide over the live preview. The guide should communicate the suggested placement and remain aligned with the actual preview crop at 4:3, 16:9 and 1:1, and with front/rear camera mirroring and rotation.
5. **Guide phone movement:** Compare the current composition with the suggested target and provide simple directional guidance (for example, move left/right, tilt slightly up/down, move closer/farther, or widen the framing) only when supported by the measured difference. Avoid rapidly changing instructions; stabilise recommendations so the guidance does not flicker.
6. **Alignment feedback:** Show a clear, accessible alignment/progress indicator that improves as the live composition approaches the target. Define and test the scoring logic; do not display arbitrary scores unrelated to the actual frame.
7. **Capture remains user-controlled:** When alignment is good, show a ready/steady state and let the user press the normal shutter. Do not silently take a photo. Keep ordinary camera controls available and provide an obvious way to exit the assistant.
8. **Graceful fallback:** If detection is unavailable, the camera cannot provide analysis frames, or no useful subject can be tracked, explain the limitation and allow normal camera use without crashing or blocking capture.

### Engineering requirements

- First inspect the current repository implementation before coding. Reuse Stage 4 `SubjectAnalyzer`, `DetectionHub`, `SubjectTracker`, `CompositionAdvisor`, `FrameGeometry`, and CameraX analysis plumbing where appropriate. Extend existing abstractions only when needed; do not create a second ML Kit detector, second ImageAnalysis use case, or duplicate tracking pipeline.
- Keep analysis on-device. Do not upload camera frames, images, or scene data to a server.
- Keep camera lifecycle, frame ownership/closing, and executor use safe. Analysis must not interfere with preview, capture, focus, zoom, ratios, or manual camera controls.
- Separate pure shot-recommendation/scoring logic from Android UI where practical and cover it with unit tests.
- Make overlays use the same preview-frame coordinate system and crop assumptions as Stage 4. Verify portrait/landscape, 4:3, 16:9, 1:1, front and rear cameras.
- Keep UI usable on the owner's reported 1600×720 phone screen: no clipped controls, hidden instructions, or overlays that cover the shutter.
- Respect accessibility: readable text, sufficient contrast, and guidance that does not rely on colour alone.
- Keep scanning opt-in, provide a visible scanning state and stop control, and avoid unnecessary continuous analysis when the feature is off.
- Do not claim professional/AI-level scene understanding unless the implementation and tests demonstrate it. Document model limitations honestly.

### Acceptance checklist

- [ ] User can start and stop AI Shot Finder from the camera screen.
- [ ] Live scene analysis uses the existing Stage 4 pipeline where possible; no duplicate detector or analysis stream is introduced.
- [ ] A real detected subject can be selected/recommended, and the recommendation is based on measured frame data.
- [ ] Suggested target framing/placement is drawn accurately over the preview at every supported ratio and lens.
- [ ] Directional guidance corresponds to the measured difference between current and target composition and remains stable.
- [ ] Alignment score/progress changes consistently with actual alignment; thresholds are covered by unit tests.
- [ ] A clear ready state appears when the target is reached; photo capture still requires the user's shutter tap.
- [ ] No-subject, low-confidence, and unsupported-analysis cases show honest fallback messages and preserve normal camera use.
- [ ] Existing preview, capture, focus, zoom, flash, aspect ratios, manual controls, Stage 4 detection and tracking continue to work.
- [ ] Layout is checked on the owner's 1600×720 screen; all controls and guidance remain visible.
- [ ] Unit tests and `./gradlew testDebugUnitTest assembleDebug` pass in CI.
- [ ] Physical-device tests cover rear/front cameras, portrait/landscape, all supported ratios, guidance stability, alignment feedback, and capture.
- [ ] NOTES.md and README.md are updated with actual implementation and device-test results; do not mark Stage 11 complete from CI alone.

### Implementation order for Claude

1. Read README.md, NOTES.md, and inspect the current Stage 4 camera/detection/composition code before editing.
2. Write a short implementation plan identifying the exact existing classes to reuse and any minimal interfaces that need extension.
3. Implement the pure recommendation/target/scoring logic first with unit tests.
4. Wire it into the existing analysis flow and camera UI without adding a parallel detector or analysis use case.
5. Add the target overlay, stable movement guidance, alignment feedback, and user-controlled capture state.
6. Run unit tests and build; fix regressions in existing camera features.
7. Record what is implemented, what CI proves, what remains unverified, and a practical device-test checklist. Keep status as planned/in progress until physical-device validation is recorded.

---

## Stage 10 — Testing, fixes, APKs

**Status: In progress. Nothing here is device-validated. CI (unit tests + debug APK) is green on `main` as of Stage 9 (run 50244873154).**

### What CI covers and does not
- Covers: Kotlin compiles; the JUnit tests in `app/src/test` pass; the debug APK builds.
- Does not cover: the release build (code shrinking is on there, so ML Kit / CameraX can break only in release), lint, any UI, camera, sensor or storage behaviour. `.github/workflows/qa-checks.yml` (manual, lint + release build) is prepared but **not yet on `main`**.
- There is no `androidTest` folder: no instrumented or UI tests exist yet.

### Combined device test script (Stages 4 to 9, one pass)
Install the latest APK, then:
1. **Startup:** splash then camera; permissions asked first. (Step O)
2. **Camera basics (Stages 2, 3):** capture, ratios 4:3 / 16:9 / 1:1, flash, pinch zoom, tap focus, exposure, manual ISO / shutter / focus, front/back switch.
3. **Stage 4:** the "Stage 4 device test script" above, items 1 to 10.
4. **Stage 9:** Settings switches and ratio are applied when the camera opens; changes made in the camera are remembered after closing the app; Battery saver keeps boxes working but slower and cooler; Reset asks first and sets everything off, 4:3, Standard.
5. **Stage 8:** gallery grid by day, viewer swipe / pinch / double-tap, share, delete with confirmation, details, export sizes and qualities, camera thumbnail opens the latest photo.
6. **Stage 5:** Gallery > photo > Film: every look changes the picture, strength slider, Save copy; the original stays unchanged.
7. **Stage 6:** Edit tab: pick a photo (upright?), crop ratios, rotate, flip (the preview must show them), brightness / contrast / saturation, undo / redo / reset, Save as new photo; a 12 MP+ photo does not crash.
8. **Stage 7:** Gallery > photo > Frame: each frame, date stamp corners / formats / colours (the date must match the photo and stay inside it), Save copy.
9. **Layout:** nothing clipped on the 1600x720 screen, in portrait and landscape.
10. **Release readiness:** note phone model, Android version, anything slow, hot or crashing.

Record pass/fail per item in the Device test log. Fix failures from a failing unit test where the logic is pure.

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

### Open work for this stage
- Put `qa-checks.yml` on `main`, run it, fix lint errors and any release-only crash (start with ProGuard rules for ML Kit).
- Release APKs need a signing key (`keystore.properties`, never committed); the owner has not set one, so only the debug APK is published.
- Unit tests for the Stage 6 editor maths are still missing.

---

## Build and test

Windows PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

macOS/Linux:

```bash
./gradlew assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

CI can verify compilation, but CameraX behavior, permissions, lens switching, focus, camera characteristics, and MediaStore saving must be tested on physical devices. Emulator results alone do not validate all Stage 3 capabilities.

## Session handoff

Stages 1 to 3 are done and device-validated. Stage 4 code (Steps E to H) is on `main`, CI is green, and the 44 pure-logic tests pass, but no Stage 4 behaviour has been seen on a phone. Next session: read the "Stage 4 device test script", ask the owner for results, fix whatever fails, then tick the checklist and mark Stage 4 complete in README. Never mark work complete based only on generated code or a successful compile.

## Device test log

- 2026-12-18, cloud devices (BrowserStack): Samsung Galaxy S23 (SM-S911B, Android 13) and a Xiaomi-style phone. Camera preview and photos were black (no real camera feed), so Stage 4 detection and the look of Film looks / Frames could not be checked. Found and fixed in Step T: EV dial error toast, viewer action row too wide. No crash seen. Everything else in "Step T" above.

- Stage 8: on 2026-12-18 the owner reported Stage 8 (gallery and export) works perfectly on a physical phone. Device model and Android version not recorded; checklist items ticked on that basis.
- Stage 2: GitHub Actions debug build passed; on 2026-12-10 the owner reported on a physical phone that Stage 2 (preview, capture, gallery saving, lens switching) works perfectly. Device model and Android version were not recorded; add them if known.
- Stage 3: on 2026-12-10 the owner reported all Stage 3 checklist items passing on a physical phone (ratios, flash, zoom/pinch, tap-to-focus, exposure, manual ISO/shutter/focus, lens switching, auto restore). Device model and Android version not recorded.
- Stage 4: implemented in Steps E to H; CI passed (run 48506332612). **Not yet tested on a device.** Results go here after the owner runs the Stage 4 device test script.
