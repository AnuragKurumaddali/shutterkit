---
title: Camera frame analysis for ML Kit and MediaPipe
description: Get upright RGBA camera frames in common Kotlin code with ShutterKit, the Kotlin Multiplatform camera library, and feed them to ML Kit, MediaPipe or your own analysis on Android and iOS.
---

# Frame analysis

A frame analyzer receives camera frames while the preview runs. Use it for anything that looks at the picture: face or barcode detection with ML Kit or MediaPipe, a brightness meter, your own model.

```kotlin
session.setFrameAnalyzer(
    analyzer = { frame -> meter.update(averageBrightness(frame)) },
    maxFps = 15,
    longSide = 640,
)

// Stop
session.setFrameAnalyzer(null)
```

## What a frame looks like

`Frame` is the same on Android and iOS:

| Property | |
|---|---|
| `width`, `height` | Size of the upright frame in pixels. The long side is the `longSide` you asked for. |
| `rgba` | Pixels as RGBA_8888, row by row from the top left, `width * height * 4` bytes. |
| `timestampNanos` | When the frame was captured, on the platform's monotonic camera clock. |
| `lens` | The lens that captured it. |

Frames are always **upright and unmirrored**, for every lens and however the phone is held. The front camera's frames aren't mirrored, even though its preview is. Your analysis code never has to rotate or flip anything.

```kotlin
fun averageBrightness(frame: Frame): Float {
    val px = frame.rgba
    var sum = 0L
    for (i in px.indices step 4) {
        val r = px[i].toInt() and 0xFF
        val g = px[i + 1].toInt() and 0xFF
        val b = px[i + 2].toInt() and 0xFF
        sum += (r * 299 + g * 587 + b * 114) / 1000
    }
    return sum.toFloat() / (frame.width * frame.height) / 255f
}
```

## Rules to know

- **A frame is only valid inside `analyze()`.** ShutterKit reuses one buffer for every frame, so nothing is allocated per frame. Copy `rgba` if you need it after `analyze()` returns: `frame.rgba.copyOf()`.
- **Frames arrive on one analysis thread**, never the main thread, one at a time. Post results to your UI yourself, for example through a `MutableStateFlow`.
- **Slow analyzers drop frames, they don't queue them.** If `analyze()` is still running when the next frame is ready, that frame is dropped and you get the latest one next. `maxFps` is a ceiling, not a promise.
- **`maxFps` must be 1..60 and `longSide` 64..4096.** Anything else throws `IllegalArgumentException` at the call.
- **Changing `longSide` restarts the camera streams**, so the state goes through `CameraState.Opening` again. Changing only `maxFps` or the analyzer doesn't.
- **No frames arrive while a recording runs.** Many cameras can't stream frames and video together, so frames pause on every platform and come back when the recording stops.

## From a frame to a focus point

Frames use the same coordinates as `NormalizedPoint`: 0..1, origin top left, upright and unmirrored. So something you find in a frame can go straight to `setFocusPoint`:

```kotlin
session.setFrameAnalyzer({ frame ->
    val face = detector.findFace(frame.rgba, frame.width, frame.height) ?: return@setFrameAnalyzer
    session.setFocusPoint(NormalizedPoint(face.centerX / frame.width, face.centerY / frame.height))
})
```

See [Orientation and coordinates](orientation.md) for the details.

## The platform image

Some ML libraries take the camera's own image directly and skip a copy. `Frame.platformImage` gives you that: a `PlatformImage` holding an `androidx.camera.core.ImageProxy` on Android or a `CVPixelBufferRef` on iOS. It's marked `@DelicateShutterKitApi`, because it's easy to misuse:

- It's only valid inside `analyze()`. Don't close or release it; ShutterKit does that once `analyze()` returns.
- It ties that code to one platform, so it goes in `androidMain` or `iosMain`.
- It's the camera's raw buffer, so the upright, unmirrored guarantee doesn't cover it. Check its orientation yourself. `rgba` is the upright copy.
- Frames you build with `testFrame` have no platform image; reading it throws `IllegalStateException`.

```kotlin
// androidMain
@OptIn(DelicateShutterKitApi::class)
fun analyzeWithMlKit(frame: Frame) {
    val proxy = frame.platformImage.imageProxy
    // hand proxy to your ML library, using proxy.imageInfo.rotationDegrees for its orientation
}

// iosMain
@OptIn(DelicateShutterKitApi::class)
fun analyzeWithVision(frame: Frame) {
    val buffer = frame.platformImage.pixelBuffer
    // hand buffer to a Vision or Core ML request
}
```

Prefer `rgba` unless the copy really matters. It's the same on both platforms and works with `testFrame` in tests.
