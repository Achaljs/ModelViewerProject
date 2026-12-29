# Model Studio

Single-activity Android 3D model viewer prototype for the Infusory L1 screening task. Kotlin, min SDK 24, Google Filament with gltfio. The five supplied GLB assets are bundled in `app/src/main/assets/models`.

## Included

- Add any of the five bundled models; multiple model cards can remain on screen.
- Drag cards independently. Pinch on a card to resize it.
- The rotate toggle switches one-finger drag to Y rotation and two-finger pinch to content zoom. Label and close controls are present on each card.
- GLBs are loaded through Filament's gltfio asset loader, which handles the model's primitives and glTF materials and textures.
- A shared Filament engine and scene render all active models. Each model's root transform is centered and scaled to its card.
- Model load, resource counts, failures, and close operations are logged with the `ModelViewer` tag.

## Performance choices and trade-offs

This prototype uses one Filament engine and one render surface for all models. The glTF loader preserves source geometry and material data instead of decoding a hand-picked primitive into a flat unlit mesh.

## Profiling snapshot

A roughly one-minute Android Studio system trace was captured on a Samsung SM-X115 (Android 16, API 36). Android Studio reported 1,586 frames, of which 17 were marked janky (about 1.1%). The visible janky-frame list includes durations of 139.49 ms, 128.22 ms, 102.35 ms, 84.97 ms, and 64.54 ms. For some listed frames, app work is around 2–7 ms while composition is around 13–29 ms; other rows have unavailable stage timings. This points to occasional long frame/composition delays, but the trace alone does not establish a single cause. The capture does not document a controlled model-count scenario, so these numbers should not be treated as a benchmark for each individual model or as proof of sustained performance.

Screenshots: [all frames](docs/profiling/all-frames.png) and [janky frames](docs/profiling/janky-frames.png). The trace and memory captures were also inspected: the CPU trace contains this app's Choreographer and SurfaceView activity; the heapprofd capture includes app and Filament stacks. An earlier `dumpsys meminfo` snapshot showed approximately 424 MB TOTAL PSS with five models loaded. That is one point-in-time reading, not a memory trend. Android `gfxinfo` reported zero tracked frames for this SurfaceView/Filament renderer, so it is not used for the frame result above.

Next profiling pass: repeat the same interaction sequence after a warm-up, first with one model and then with all five, and record the model count and duration. Repeat on a 2–3 GB device if available. Compare frame/jank counts and memory before making a performance-target claim. These captures should be treated as an initial device run; verify that the profiled build matches the release candidate.

Part labels are read from node `extras.prop` values, with parent and local node transforms composed before projection through the card transform. The source changes for hierarchical label anchors have not been built and exercised on-device in this environment. Filament integration has not been build-verified here because Gradle cannot resolve Android Gradle Plugin 8.13.0.

## Runtime logs

Connect the device with USB debugging and run `adb logcat -s ModelViewer`. Android Studio users can open **View → Tool Windows → Logcat** and filter by `ModelViewer`. Loader failures include the model filename and exception stack trace. Unsupported GLB features or malformed accessors now produce an error toast and a matching log entry instead of failing silently.

## Build

Open this folder in Android Studio or run `gradle assembleDebug`. The resulting debug APK is signed with Android's standard debug key and is suitable for installation/testing, not a release submission. Create a private release key and build a signed release APK for the final application submission.

## Test status

A physical-device system trace has been collected, with 17 janky frames reported out of 1,586. This is a single, uncontrolled capture and does not replace validation of all five assets and interactions or a repeatable comparison on a low-end device. Confirm that the release candidate is the build being profiled before submission.

## Walkthrough

Record a 5–10 minute screen capture showing the app and explaining the renderer, gesture modes, limitations, and profiling plan. This repository does not include a fabricated demo-video URL.
