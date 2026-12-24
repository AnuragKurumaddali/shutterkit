# ShutterKit architecture

This is the reference for how ShutterKit is built. Every rule here has something that enforces it: a CI check, a test, or a line in the pull request checklist. If a rule has to change, change it here first, with an ADR in `docs/adr/` explaining why, then change the code.

## 1. Goals

1. **One camera API for Android and iOS** that behaves the same on both. Differences that come from the hardware (a missing lens, no night mode) show up in `CameraCapabilities`, never as different behaviour for the same call.
2. **Safe to call from anywhere.** No public call blocks, throws for a runtime failure, or needs a particular thread.
3. **Small and stable surface.** Everything that isn't meant to be used is internal. Public API changes are visible in review and follow semantic versioning.
4. **Testable without a camera.** All decisions live in common code that runs in plain unit tests. The platform layer only translates.
5. **Lean.** Few dependencies, no allocation per frame in steady state, nothing sent off the device.

Out of scope: face detection, image processing beyond format conversion, filters, editing, cloud anything. ShutterKit hands you frames and photos; what you do with them is up to you.

## 2. Modules

```
shutterkit-core      Public camera API, the session engine, and the CameraX / AVFoundation backends.
shutterkit-compose   CameraPreview and rememberCameraSession for Compose Multiplatform. Depends on core only.
shutterkit-testing   FakeCameraSession and frame builders, for testing apps that use ShutterKit. Depends on core only.
sample               Demo app for Android and iOS. Never published.
```

- `core` has no Compose dependency, so apps using plain Android views, SwiftUI through Kotlin, or no UI at all can use it.
- `compose` and `testing` depend on `core` and nothing else from this repo.
- No other modules. A new module needs an ADR.

## 3. Layers inside `shutterkit-core`

```
              ┌──────────────────────────────────────────────┐
  public API  │  io.github.anuragkurumaddali.shutterkit      │  models, CameraSession, CameraError, CameraContext (expect)
              └───────────────────────┬──────────────────────┘
                                      │ creates
              ┌───────────────────────▼──────────────────────┐
  engine      │  ...shutterkit.internal.session              │  DefaultCameraSession: state machine, command queue,
  (common)    │  ...shutterkit.internal.policy               │  validation, clamping, rounding, mode policy, coordinates
              └───────────────────────┬──────────────────────┘
                                      │ talks only to
              ┌───────────────────────▼──────────────────────┐
  boundary    │  ...shutterkit.internal.backend.CameraBackend│  one interface, plain Kotlin types only
              └───────────┬──────────────────────┬───────────┘
                          │ implemented by       │
              ┌───────────▼─────────┐  ┌─────────▼─────────────┐
  platform    │ ...internal.android │  │ ...internal.ios       │  CameraX / AVFoundation translation, frame
              │ CameraXBackend      │  │ AvFoundationBackend   │  conversion, MediaStore / Photos writing
              └─────────────────────┘  └───────────────────────┘
```

Dependency rule: arrows point one way. Platform code depends on the boundary; the engine depends on the boundary; nothing in common code knows CameraX or AVFoundation exists.

- **Public API:** data and interfaces only, plus the `CameraSession(...)` factory. No logic beyond argument checks.
- **Engine (`internal.session`, `internal.policy`):** every decision. Exposure rounding to the device step, zoom clamping, which capture modes a lens really supports, the state machine, command ordering, what happens after `close()`, mapping backend failures to `CameraError`. Written once, tested once.
- **Boundary (`internal.backend.CameraBackend`):** what the engine needs from a platform, in plain Kotlin types: open/close a lens, report capabilities, apply settings (already validated and rounded), capture, record, deliver frames. The engine never passes a platform type through it, and the backend never makes a decision the engine should make.
- **Platform (`internal.android`, `internal.ios`):** translation only. If a backend method contains an `if` that isn't about a platform quirk, it belongs in the engine.

## 4. Public API

This section is the API contract. Names and shapes here are what L2 and later tasks build. Every public declaration carries KDoc.

```kotlin
package io.github.anuragkurumaddali.shutterkit

// Creating a session
public expect class CameraContext                    // Android: CameraContext(context: Context, lifecycleOwner: LifecycleOwner); iOS: CameraContext()
public fun CameraSession(context: CameraContext, config: CameraConfig = CameraConfig()): CameraSession

public data class CameraConfig(
    val lens: Lens = Lens(Facing.BACK),
    val mode: CaptureMode = CaptureMode.AUTO,
    val logger: ShutterKitLogger = ShutterKitLogger.None,
)

// Lenses and settings
public enum class Facing { BACK, FRONT }
public enum class LensType { WIDE, ULTRA_WIDE, TELEPHOTO }
public data class Lens(val facing: Facing, val type: LensType = LensType.WIDE)
public enum class FlashMode { OFF, AUTO, ON }
public enum class CaptureMode { AUTO, NATURAL, HDR, NIGHT, PORTRAIT }
public data class NormalizedPoint(val x: Float, val y: Float)   // see §8

public data class CameraCapabilities(
    val lenses: List<Lens>,
    val zoomRange: ClosedFloatingPointRange<Float>,
    val exposureRangeEv: ClosedFloatingPointRange<Float>,        // 0..0 when the lens has no compensation
    val exposureStepEv: Float,
    val flashModes: Set<FlashMode>,
    val hasTorch: Boolean,
    val captureModes: Set<CaptureMode>,                           // always contains AUTO and NATURAL
    val supportsExposureLock: Boolean,
    val supportsWhiteBalanceLock: Boolean,
)

// State and errors
public sealed interface CameraState {
    public data object Closed : CameraState
    public data object Opening : CameraState
    public data class Ready(val lens: Lens, val capabilities: CameraCapabilities) : CameraState
    public data class Failed(val error: CameraError) : CameraState
}
public sealed interface CameraError {
    public data object PermissionDenied : CameraError
    public data object NoCamera : CameraError
    public data object CameraInUse : CameraError                // another app holds the camera
    public data object SessionClosed : CameraError
    public data object NotReady : CameraError                   // capture called before Ready
    public data class Unsupported(val what: String) : CameraError
    public data class StorageFailed(val message: String) : CameraError
    public data class Platform(val message: String) : CameraError
}

// Capture
public sealed interface SaveLocation {
    public data class Gallery(val album: String? = null) : SaveLocation
    public data class Directory(val path: String) : SaveLocation
}
public data class PhotoOptions(
    val saveTo: SaveLocation = SaveLocation.Gallery(),
    val mirrorFrontCamera: Boolean = false,
    val keepMetadata: Boolean = true,
)
public sealed interface PhotoResult {
    public data class Saved(val uri: String, val width: Int, val height: Int) : PhotoResult
    public data class Failed(val error: CameraError) : PhotoResult
}
public data class VideoOptions(
    val saveTo: SaveLocation = SaveLocation.Gallery(),
    val withAudio: Boolean = false,
    val maxDurationMs: Long? = null,
)
public sealed interface VideoResult {
    public data class Saved(val uri: String, val durationMs: Long) : VideoResult
    public data class Failed(val error: CameraError) : VideoResult
}
public interface Recording {
    public val elapsedMs: StateFlow<Long>
    public fun pause()
    public fun resume()
    public suspend fun stop(): VideoResult
}

// Frames
public class Frame internal constructor(...) {
    public val width: Int                    // upright
    public val height: Int
    public val rgba: ByteArray               // RGBA_8888, upright, unmirrored. Reused: copy it if you keep it past analyze().
    public val timestampNanos: Long
    public val lens: Lens
}
@DelicateShutterKitApi public expect class PlatformImage        // wraps androidx.camera.core.ImageProxy on Android, CVPixelBufferRef on iOS (ADR 0008)
@DelicateShutterKitApi public val Frame.platformImage: PlatformImage // valid only inside analyze()
public fun interface FrameAnalyzer { public fun analyze(frame: Frame) }

// The session
public interface CameraSession {
    public val state: StateFlow<CameraState>
    public val mode: StateFlow<CaptureMode>                // the mode really in use (a recording may use the plain camera, ADR 0010)
    public fun setLens(lens: Lens)
    public fun setMode(mode: CaptureMode): Boolean         // false if the current lens doesn't support it; nothing changes
    public fun setZoom(ratio: Float)
    public fun setFlash(mode: FlashMode)
    public fun setTorch(on: Boolean)
    public fun setExposureCompensation(ev: Float)
    public fun setFocusPoint(point: NormalizedPoint?)
    public fun setExposureAndWhiteBalanceLock(locked: Boolean)
    public fun setFrameAnalyzer(analyzer: FrameAnalyzer?, maxFps: Int = 15, longSide: Int = 640)
    public suspend fun takePhoto(options: PhotoOptions = PhotoOptions()): PhotoResult
    public suspend fun takeBurst(count: Int, options: PhotoOptions = PhotoOptions()): List<PhotoResult>
    public fun startRecording(options: VideoOptions = VideoOptions()): Recording
    public fun close()
}

// Logging
public fun interface ShutterKitLogger {
    public fun log(level: LogLevel, message: String, error: Throwable?)
    public companion object { public val None: ShutterKitLogger }
}
public enum class LogLevel { DEBUG, INFO, WARN, ERROR }
```

```kotlin
package io.github.anuragkurumaddali.shutterkit.compose

@Composable public fun rememberCameraSession(config: CameraConfig = CameraConfig()): CameraSession   // closed when it leaves composition
@Composable public fun CameraPreview(
    session: CameraSession,
    modifier: Modifier = Modifier,
    fill: PreviewFill = PreviewFill.CROP,
    onTap: ((NormalizedPoint) -> Unit)? = null,       // tap position already converted to image space (§8)
)
public enum class PreviewFill { CROP, FIT }
```

```kotlin
package io.github.anuragkurumaddali.shutterkit.testing

public class FakeCameraSession(capabilities: CameraCapabilities = FakeCameraSession.defaultCapabilities) : CameraSession {
    public fun emitFrame(frame: Frame)                 // drives the analyzer as a real session would
    public fun fail(error: CameraError)
    public val calls: List<String>                     // every setter call, in order, for assertions
}
public fun testFrame(width: Int, height: Int, fill: (x: Int, y: Int) -> Int /* 0xRRGGBB */): Frame
```

### API markers

| Annotation | Opt-in level | Use |
|---|---|---|
| `@ExperimentalShutterKitApi` | warning | Works, but the shape may change in a minor release. |
| `@DelicateShutterKitApi` | warning | Easy to misuse. Today only `PlatformImage`, which is only valid inside `analyze()` and ties you to one platform. |
| `@InternalShutterKitApi` | error | Public only so `compose` and `testing` can reach `core`. Lives under `.internal`. Never for apps. |

## 5. Threading

- **Every public function can be called from any thread** and returns without blocking. Setters enqueue a command and return.
- **One serial queue per session.** Commands run in the order they were called, one at a time, on a single-thread view of `Dispatchers.Default`. The backend hops to the main thread itself where the platform needs it (CameraX binding, some AVFoundation configuration), and that never shows in the API.
- **`StateFlow`s** can be collected on any dispatcher. They are conflated: a collector sees the latest state, not every step.
- **`suspend` functions** are main-safe and cancellable. If `takePhoto` is cancelled before the photo is written, nothing is saved. If it's cancelled after, the photo stays and `CancellationException` is thrown as usual.
- **Frames** arrive on one dedicated analysis thread per session, never the main thread, one at a time. If your `analyze()` is still running when the next frame is ready, that frame is dropped (keep only the latest). `maxFps` is a ceiling, not a promise. No frames arrive while a recording runs (ADR 0010).
- **`Frame` is valid only during `analyze()`.** Its buffer is reused for the next frame.

## 6. Lifecycle

```
Closed ──open──▶ Opening ──ready──▶ Ready ──(setLens)──▶ Opening ──▶ Ready
   ▲                │                 │
   │                └──fail──▶ Failed ◀─fail─┘
   └──────────── close() from any state ─────────────────────────────┘
```

- `CameraSession(...)` opens the camera straight away. On Android it follows the given `LifecycleOwner`: stopped → camera released, state `Opening` again on start. On iOS it follows the app moving to the background and back.
- `close()` is idempotent. It cancels work in flight (a pending `takePhoto` returns `Failed(SessionClosed)`, an active recording is stopped and saved), releases the camera, and moves to `Closed`. After it, setters do nothing, `takePhoto` returns `Failed(SessionClosed)`, and `setMode` returns `false`.
- `Failed` is not final: a `setLens` call or the lifecycle starting again retries.
- Starting and stopping a recording restarts the camera streams, so the state passes through `Opening`. Anything that restarts the camera (a lens or mode change, a new frame size, the lifecycle stopping) stops and saves an active recording first. See ADR 0010. On iOS, pausing a recording needs iOS 18; before that `pause()` and `resume()` leave it running (ADR 0011).
- Captures before `Ready` return `Failed(NotReady)`. Setters before `Ready` are remembered and applied once ready.

## 7. Errors

- **Runtime failures never throw across the API.** They come back as `CameraState.Failed`, `PhotoResult.Failed` or `VideoResult.Failed`, and are logged through `ShutterKitLogger`.
- **Programmer errors throw `IllegalArgumentException`** immediately, at the call: `takeBurst` count outside 1..10, `maxFps` outside 1..60, `longSide` outside 64..4096, a `NormalizedPoint` outside 0..1, a `maxDurationMs` of 0 or less.
- **Out-of-range settings are clamped, not rejected:** zoom to `zoomRange`, exposure to `exposureRangeEv` and rounded to the nearest `exposureStepEv`.
- Every platform exception is mapped to a `CameraError` in the backend. Unmapped ones become `CameraError.Platform(message)`.

## 8. Coordinates and orientation

- Every `NormalizedPoint` in the API is **0..1, origin top-left, in the upright, unmirrored image of the current lens.** The same convention as `Frame`. So a point found by analysing a frame can be passed straight to `setFocusPoint`.
- The front camera's preview is mirrored for display only. `CameraPreview(onTap = …)` converts the tap back into image space, so callers never mirror anything themselves.
- Photos and videos follow how the phone is physically held: a phone turned sideways on a tripod gives a landscape photo. Frames are always upright.
- Videos have the same 4:3 aspect ratio as the preview and photos (ADR 0010).
- Saved photos are not mirrored unless `mirrorFrontCamera = true`.

## 9. Permissions

ShutterKit never shows a permission prompt from `core`. The app asks (it knows when and how to explain it). If the camera permission is missing, the session goes to `Failed(PermissionDenied)`, and recording with audio without the microphone permission returns `Failed(PermissionDenied)`. `shutterkit-compose` may offer a small helper for asking, as a convenience, never as a requirement. See ADR 0005.

## 10. Dependencies

Allowed runtime dependencies, and nothing else (`config/allowed-dependencies.txt`, checked in CI):

| Module | Allowed |
|---|---|
| core (common) | `kotlinx-coroutines-core` |
| core (Android) | `androidx.camera:camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-video`, `camera-extensions`, `androidx.lifecycle:lifecycle-runtime`, `androidx.exifinterface` |
| core (iOS) | platform frameworks only |
| compose | `core`, Compose runtime, foundation and ui, `androidx.camera:camera-view` (Android preview) |
| testing | `core`, `kotlinx-coroutines-core` |

Test-only dependencies are free to choose. A new runtime dependency needs an ADR.

## 11. Performance budgets

Measured on a mid-range phone (Android: Pixel 6a class; iOS: iPhone 12 class), recorded in the release checklist:

- Frame conversion to upright RGBA at 640 px long side: **≤ 4 ms**.
- **No allocation per frame** in steady state: one RGBA buffer is reused, since frames are delivered one at a time and are only valid inside `analyze()`.
- Camera open after permission: **≤ 600 ms** to `Ready`.
- No work on the main thread per frame.

## 12. Privacy

No network access, no analytics, no crash reporting in the library. Nothing from images or frames is ever logged, only sizes, timings and error messages. Logging goes through `ShutterKitLogger`, which is silent by default.

## 13. Testing

| Layer | How | Where |
|---|---|---|
| Engine | Plain unit tests against a `FakeBackend` | `shutterkit-core/src/commonTest` (runs on JVM and iOS simulator) |
| Policy maths | Plain unit tests | same |
| Android frame conversion | Plain JUnit against a fake `ImageProxy` (ADR 0009) | `shutterkit-core/src/androidUnitTest` |
| Android EXIF writing | Instrumented tests on real saved photos (ADR 0009) | `shutterkit-core/src/androidInstrumentedTest`, CI |
| iOS frame conversion | Tests on synthetic `CVPixelBuffer`s | `shutterkit-core/src/iosTest` |
| CameraX backend end to end | Instrumented tests on the emulator's virtual camera | `shutterkit-core/src/androidInstrumentedTest`, CI |
| Public API shape | ABI dump check | CI |
| Real devices | Release checklist (both lenses, every mode, landscape, budgets) | `docs/release-checklist.md` |

Required engine tests (names are fixed so reviewers can find them): `exposure_roundsToNearestStepAndClamps`, `zoom_isClampedToRange`, `setMode_unsupported_returnsFalseAndKeepsMode`, `commands_runInCallOrder`, `close_isIdempotent`, `close_failsPendingCapture`, `afterClose_settersDoNothing`, `captureBeforeReady_failsNotReady`, `settersBeforeReady_areAppliedWhenReady`, `backendFailure_mapsToCameraError`, `focusPoint_outsideUnitRange_throws`.

## 14. Versioning and compatibility

- Semantic versioning. Before 1.0, a minor release may break the API, and every break is listed under **Breaking** in `CHANGELOG.md`. A public API is only removed or changed through the [deprecation path](#deprecations).
- The public ABI is dumped to `shutterkit-*/api/` and checked in CI. A PR that changes it must update the dump, which makes the change visible in review.

### Deprecations

Nothing public is removed or changed without notice (ADR 0013). This covers the API itself; changes in what an existing feature does follow [Behaviour changes are opt-in](#behaviour-changes-are-opt-in).

- Before 1.0: deprecate in one minor release, remove in a later minor release, and list the removal under **Breaking** in `CHANGELOG.md`.
- From 1.0: deprecate with `WARNING` in one minor release, `ERROR` in the next, remove in the one after. Never remove without a deprecation.
- Every `@Deprecated` has a `ReplaceWith`, or a message that names the replacement, and a line under **Deprecated** in `CHANGELOG.md`.
- Patch releases (`release/X.Y`) never deprecate or remove anything.
- If a PR's ABI dump diff removes or changes a public symbol, the PR names the release that deprecated it. Without that, the PR is rejected.

### Behaviour changes are opt-in

An app that upgrades ShutterKit and changes nothing in its own code sees the same behaviour as before (ADR 0012).

- A new feature that would change what an existing feature does (its defaults, its output, its timing, which mode or setting gets picked) ships off by default. Apps turn it on through the public API.
- New things that sit beside what exists (a new API, mode or option) are fine, as long as nothing existing changes unless the app opts in.
- Improving an existing feature is fine when its contract holds: same API (nothing removed or changed outside the [deprecation path](#deprecations)), same defaults, same documented results. Bug fixes and better quality or speed go in `CHANGELOG.md` under **Changed** or **Fixed**.
- A behaviour change that can't be made opt-in is a breaking change. It needs an ADR, a **Breaking** entry in `CHANGELOG.md`, and a minor version bump before 1.0 (a major one from 1.0).

### Maintenance releases

- Every fix lands on `main` first, through a normal PR.
- When an app pinned to an older release needs a fix without everything merged since, cut `release/X.Y` from the `vX.Y.0` tag, cherry-pick the fix in a PR against that branch, tag `vX.Y.Z` from it and publish it like any other release. Release branches are cut only when needed, not for every release.
- `release/*` branches have the same protection as `main`, so they take PRs only.
- Only fixes go to release branches, never new features, deprecations or removals.
- Maintained lines before 1.0: the latest minor release, plus any older one a known app is pinned to.

## 15. Code rules

- Kotlin official style (`.editorconfig`).
- Explicit API mode in every published module.
- Implementation lives under `.internal`. In platform source sets, only `actual` declarations (files named `*.android.kt` / `*.ios.kt`) may sit outside `.internal`.
- No `!!`, `GlobalScope`, `runBlocking`, `Thread.sleep`, `println`, `android.util.Log` or `NSLog` in main sources. Use the session scope and `ShutterKitLogger`.
- No global mutable state. Everything belongs to a session.
- Every source file starts with the copyright header.
- Comments explain why, not what.

## 16. How each rule is enforced

| Rule | Enforced by |
|---|---|
| Module graph (§2) | `scripts/check-architecture.sh` (CI `architecture` job) |
| `.internal` layout, no stray public code in `.internal` (§3, §15) | `check-architecture.sh` |
| Allowed dependencies (§10) | `check-architecture.sh` against `config/allowed-dependencies.txt` |
| Banned calls (§15) | `check-architecture.sh` |
| Copyright header | `scripts/check-headers.sh` (CI `headers` job) |
| Public API shape and visibility (§4, §14) | `explicitApi()` and `checkKotlinAbi` (CI `ios` job, which has the Kotlin/Native toolchain the klib dump needs) |
| KDoc on every public declaration (§4) | Dokka with undocumented declarations reported as errors (CI `docs` job) |
| Threading, lifecycle, errors, coordinates (§5–§8) | Required engine tests (§13) and the PR checklist |
| Platform layer only translates (§3) | PR checklist |
| Performance budgets, privacy (§11, §12) | Release checklist and PR checklist |
| Behaviour changes are opt-in, fixes only on release branches (§14) | PR checklist; the `release/*` ruleset makes those branches PR only |
| No removal without a deprecation, `ReplaceWith` on every deprecation (§14) | The ABI dump diff shows every removed or changed symbol; PR checklist |
| Commit and PR text | `commit-hygiene` workflow |
