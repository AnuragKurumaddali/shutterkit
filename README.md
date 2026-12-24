# ShutterKit

**Kotlin Multiplatform camera library for Compose Multiplatform. CameraX on Android, AVFoundation on iOS.**

[![Maven Central](https://img.shields.io/maven-central/v/io.github.anuragkurumaddali/shutterkit-core?label=Maven%20Central)](https://central.sonatype.com/namespace/io.github.anuragkurumaddali)
[![Licence](https://img.shields.io/github/license/AnuragKurumaddali/shutterkit?label=licence)](LICENSE)
![Platforms](https://img.shields.io/badge/platforms-Android%20%7C%20iOS-blue)
[![CI](https://github.com/AnuragKurumaddali/shutterkit/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/AnuragKurumaddali/shutterkit/actions/workflows/ci.yml)

One camera API in common Kotlin code. Write your camera screen once in Compose Multiplatform and it runs on CameraX on Android and AVFoundation on iOS, with the same behaviour for the same call on both. Where the hardware differs, say no telephoto lens or no night mode, you see it in `CameraCapabilities` instead of finding out the hard way.

**Docs and guides:** <https://anuragkurumaddali.github.io/shutterkit/> · **API reference:** <https://anuragkurumaddali.github.io/shutterkit/api/>

> ShutterKit is at 0.1.0, its first release. The API can still change before 1.0; the [changelog](CHANGELOG.md) lists what changed in each version.

## Features

- Camera preview as a Compose Multiplatform composable, with tap to focus
- Photo capture to the gallery or a directory, with metadata kept
- Burst capture
- Video recording with pause, resume, optional sound and a maximum length (pause needs iOS 18 on iPhone)
- Front and back cameras, plus ultra-wide and telephoto where the phone has them
- Zoom, flash and torch
- Tap to focus, metering point and exposure compensation
- Exposure and white balance lock, for consistent shots in a series
- Capture modes: Auto, Natural, HDR, Night and Portrait, where the phone supports them
- A frame analyzer that hands you upright RGBA frames at the rate and size you choose, ready for ML Kit, MediaPipe or your own code
- Photos and videos that follow how the phone is held, and frames that are always upright
- `shutterkit-testing`: a fake camera session and frame builder for unit testing your camera code
- No network access, no analytics, nothing from images logged

## Platforms

| Platform | Minimum | Built on |
|---|---|---|
| Android | API 23 (API 24 for `shutterkit-compose`) | CameraX |
| iOS | 16.0 | AVFoundation |

### What works where

| | Android | iOS |
|---|---|---|
| Preview, photo, burst | Yes | Yes |
| Front, back, ultra-wide, telephoto | Yes, where the phone has them | Yes, where the phone has them |
| Zoom, flash, torch, exposure compensation | Yes | Yes |
| Focus and metering point | Yes | Yes |
| Exposure and white balance lock | Where the camera supports it | Where the camera supports it |
| Frame analyzer (upright RGBA) | Yes | Yes |
| Video with pause and resume | Yes, `.mp4` | Yes, `.mov`, 4:3 up to 1920x1440; pause needs iOS 18 |
| `HDR` | CameraX HDR extension, where the phone has it | Automatic HDR with quality-first capture |
| `NIGHT` | CameraX Night extension, where the phone has it | Low-light boost, on cameras that have it |
| `PORTRAIT` | CameraX Bokeh extension, where the phone has it | Depth data embedded in the photo, on cameras that deliver depth |
| `AUTO`, `NATURAL` | Always | Always |

`CameraCapabilities` tells you at runtime what the current lens really supports. See [Capture modes](https://anuragkurumaddali.github.io/shutterkit/capture-modes/) for what each mode does on each platform.

## Install

ShutterKit is published under the group `io.github.anuragkurumaddali`:

```kotlin
// build.gradle.kts of your shared module
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.anuragkurumaddali:shutterkit-compose:0.1.0") // brings in shutterkit-core
        }
        commonTest.dependencies {
            implementation("io.github.anuragkurumaddali:shutterkit-testing:0.1.0")
        }
    }
}
```

| Artifact | What it is |
|---|---|
| `shutterkit-core` | The camera API: sessions, capture, video and frames. No Compose dependency. |
| `shutterkit-compose` | `CameraPreview` and `rememberCameraSession` for Compose Multiplatform. |
| `shutterkit-testing` | `FakeCameraSession` and `testFrame` for your unit tests. |

0.1.0 isn't on Maven Central yet. Until it is, check out the `v0.1.0` tag in a clone of this repo, run `./gradlew publishToMavenLocal -PRELEASE_SIGNING_ENABLED=false` (release builds are signed for Maven Central, and the flag skips that), add `mavenLocal()` to your repositories and use `0.1.0`.

Your app declares and asks for the camera permission itself; ShutterKit never shows a prompt. See [Permissions](https://anuragkurumaddali.github.io/shutterkit/permissions/) for the manifest entries, `Info.plist` keys and code for both platforms.

## Quick start

```kotlin
@Composable
fun CameraScreen() {
    val session = rememberCameraSession()
    val state by session.state.collectAsState()
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        CameraPreview(session, Modifier.fillMaxSize(), onTap = { session.setFocusPoint(it) })
        Button(
            enabled = state is CameraState.Ready,
            onClick = { scope.launch { session.takePhoto() } },
            modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp),
        ) { Text("Take photo") }
    }
}
```

`rememberCameraSession` opens the camera when it enters the composition and closes it when it leaves. On Android it follows the screen's lifecycle, so the camera is released in the background.

## Examples

### Create a session

```kotlin
// In Compose: opened and closed with the composition
val session = rememberCameraSession(
    CameraConfig(
        lens = Lens(Facing.BACK),         // or Lens(Facing.FRONT), Lens(Facing.BACK, LensType.ULTRA_WIDE)
        mode = CaptureMode.AUTO,
        logger = ShutterKitLogger.None,   // the default: silent
    ),
)

// Without Compose: you close it yourself
val session = CameraSession(CameraContext(context, lifecycleOwner))   // Android
val session = CameraSession(CameraContext())                          // iOS
session.close()
```

### State and capabilities

```kotlin
when (val s = session.state.collectAsState().value) {
    CameraState.Closed -> Unit
    CameraState.Opening -> CircularProgressIndicator()
    is CameraState.Failed -> Text(describe(s.error))
    is CameraState.Ready -> {
        val caps: CameraCapabilities = s.capabilities
        caps.lenses                // lenses you can pass to setLens
        caps.zoomRange             // e.g. 0.5..10.0
        caps.exposureRangeEv       // 0..0 when there is no compensation
        caps.exposureStepEv
        caps.flashModes            // Set<FlashMode>, always has OFF
        caps.hasTorch
        caps.captureModes          // always has AUTO and NATURAL
        caps.supportsExposureLock
        caps.supportsWhiteBalanceLock
    }
}

fun describe(error: CameraError) = when (error) {
    CameraError.PermissionDenied -> "Camera access is off."
    CameraError.NoCamera -> "No camera on this device."
    CameraError.CameraInUse -> "Another app is using the camera."
    CameraError.SessionClosed -> "The camera was closed."
    CameraError.NotReady -> "The camera isn't ready yet."
    is CameraError.Unsupported -> "Not supported here: ${error.what}"
    is CameraError.StorageFailed -> "Couldn't save: ${error.message}"
    is CameraError.Platform -> "Camera error: ${error.message}"
}
```

### Lenses and settings

```kotlin
session.setLens(Lens(Facing.FRONT))
session.setLens(Lens(Facing.BACK, LensType.TELEPHOTO))
session.setZoom(2f)                                  // clamped to zoomRange
session.setFlash(FlashMode.AUTO)                     // OFF, AUTO, ON
session.setTorch(true)
session.setExposureCompensation(-0.7f)               // clamped and rounded to exposureStepEv
session.setFocusPoint(NormalizedPoint(0.5f, 0.3f))   // 0..1, top left, upright and unmirrored
session.setFocusPoint(null)                          // back to the camera's own choice
session.setExposureAndWhiteBalanceLock(true)
```

### Capture modes

```kotlin
val mode by session.mode.collectAsState()            // the mode really in use
if (!session.setMode(CaptureMode.NIGHT)) {
    // the current lens has no night mode; nothing changed
}
```

### Photos and bursts

```kotlin
scope.launch {
    val result = session.takePhoto(
        PhotoOptions(
            saveTo = SaveLocation.Gallery(album = "My App"),  // or SaveLocation.Directory(path)
            mirrorFrontCamera = false,
            keepMetadata = true,
        ),
    )
    when (result) {
        is PhotoResult.Saved -> println("${result.uri} ${result.width}x${result.height}")
        is PhotoResult.Failed -> println(describe(result.error))
    }

    val burst: List<PhotoResult> = session.takeBurst(count = 3)
}
```

### Video

```kotlin
val recording: Recording = session.startRecording(
    VideoOptions(saveTo = SaveLocation.Gallery(), withAudio = true, maxDurationMs = 60_000),
)
val elapsed by recording.elapsedMs.collectAsState()
recording.pause()
recording.resume()
scope.launch {
    when (val result = recording.stop()) {
        is VideoResult.Saved -> println("${result.uri}, ${result.durationMs} ms")
        is VideoResult.Failed -> println(describe(result.error))
    }
}
```

The frame analyzer gets no frames while a recording runs, and starting or stopping a recording briefly restarts the camera. See [Video](https://anuragkurumaddali.github.io/shutterkit/video/).

### Frame analysis

```kotlin
session.setFrameAnalyzer(FrameAnalyzer { frame: Frame ->
    // On the analysis thread. Upright, unmirrored RGBA_8888, frame.width * frame.height * 4 bytes.
    // The buffer is reused: copy frame.rgba if you keep it after analyze() returns.
    val topLeftRed = frame.rgba[0].toInt() and 0xFF
    println("${frame.lens} ${frame.timestampNanos} $topLeftRed")
}, maxFps = 15, longSide = 640)

session.setFrameAnalyzer(null)   // stop
```

For ML libraries that take the platform's own image:

```kotlin
@OptIn(DelicateShutterKitApi::class)
val image: PlatformImage = frame.platformImage   // only inside analyze()
image.imageProxy    // Android: androidx.camera.core.ImageProxy
image.pixelBuffer   // iOS: CVPixelBufferRef
```

### Preview

```kotlin
CameraPreview(
    session = session,
    modifier = Modifier.fillMaxSize(),
    fill = PreviewFill.CROP,                         // or PreviewFill.FIT
    onTap = { point -> session.setFocusPoint(point) }, // already in image space, unmirrored
)
```

### Logging

```kotlin
val logger = ShutterKitLogger { level: LogLevel, message, error ->
    if (level >= LogLevel.WARN) println("ShutterKit $level: $message ${error ?: ""}")
}
```

### Testing

```kotlin
@Test
fun shutter_takesAPhoto() = runTest {
    val session = FakeCameraSession(FakeCameraSession.defaultCapabilities)
    CameraScreenModel(session).onShutterPressed()
    assertEquals(listOf("takePhoto"), session.calls)
}

@Test
fun analyzer_seesFrames() {
    val session = FakeCameraSession()
    val meter = BrightnessMeter(session)
    session.emitFrame(testFrame(width = 64, height = 48) { _, _ -> 0xFFFFFF })
    session.fail(CameraError.CameraInUse)   // drive the error path too
}
```

### API markers

`@ExperimentalShutterKitApi` marks API whose shape may change in a minor release, and `@DelicateShutterKitApi` marks API that's easy to misuse, such as `PlatformImage`. Both need an opt-in. `@InternalShutterKitApi` is for ShutterKit's own modules only.

## FAQ

**Does ShutterKit ask for camera permission?**
No. Your app asks, when it suits your users. Without permission the session goes to `CameraState.Failed(CameraError.PermissionDenied)`. See [Permissions](https://anuragkurumaddali.github.io/shutterkit/permissions/).

**Can I use it without Compose?**
Yes. `shutterkit-core` has no Compose dependency and gives you sessions, captures, video and frames. The live preview is a composable, so it's in `shutterkit-compose`.

**Why doesn't my phone list `NIGHT` or `HDR`?**
Those modes use the phone's own processing, and ShutterKit lists them only where the phone really has it. On Android that means CameraX Extensions that also work alongside frame analysis, and many phones have none. On iOS, `NIGHT` needs low-light boost, which many iPhones don't have.

**Is `NIGHT` on iOS the Camera app's night mode?**
No. iOS has no public API for that. `NIGHT` on iOS is low-light boost with quality-first capture.

**Does `PORTRAIT` blur the background?**
On Android, the CameraX Bokeh extension does. On iOS, `PORTRAIT` embeds depth data in the photo; ShutterKit doesn't blur it, but apps that read depth can.

**Which thread do I call it from?**
Any. No call blocks, setters are queued in call order, and the suspend functions are main-safe. Frames arrive on a background thread.

**Why are there no frames while I record?**
Many cameras can't stream frames and video together, so frames pause during a recording on every platform, to keep both platforms behaving the same.

**Are front camera photos mirrored?**
No, so text reads the right way round. The preview is mirrored, like a mirror. Pass `PhotoOptions(mirrorFrontCamera = true)` to save what the preview shows.

**Does it send anything off the device?**
No. No network access, no analytics, and nothing from images is logged.

**Can I see it running?**
The sample app in [`sample/`](sample) runs on Android and iOS. Open the project in Android Studio and run `sample:androidApp`, or open `sample/iosApp/iosApp.xcodeproj` in Xcode.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to build the project, run the tests and send a change. ShutterKit keeps every camera decision in shared Kotlin code and uses CameraX and AVFoundation only for what they're needed for, so both platforms behave the same and the logic is tested without a camera. [docs/architecture.md](docs/architecture.md) explains how it's built.

## Licence

```
Copyright 2026 Anurag Kurumaddali

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
