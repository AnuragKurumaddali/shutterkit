---
title: Kotlin Multiplatform camera library for Compose Multiplatform
description: ShutterKit is a Kotlin Multiplatform camera library for Compose Multiplatform. One camera API for Android and iOS, KMP CameraX on Android and AVFoundation in Kotlin on iOS.
---

# ShutterKit

**Kotlin Multiplatform camera library for Compose Multiplatform. CameraX on Android, AVFoundation on iOS.**

ShutterKit gives you one camera API in common Kotlin code. You write the camera screen once, in Compose Multiplatform, and it runs on CameraX on Android and on AVFoundation on iOS. Both platforms behave the same for the same call. Where the hardware differs, say a phone with no telephoto lens or no night mode, you see it in `CameraCapabilities`.

```kotlin
@Composable
fun CameraScreen() {
    val session = rememberCameraSession()
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        CameraPreview(session, Modifier.fillMaxSize(), onTap = { session.setFocusPoint(it) })
        Button(
            onClick = { scope.launch { session.takePhoto() } },
            modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp),
        ) { Text("Take photo") }
    }
}
```

## What you get

- A camera preview composable for Compose Multiplatform, with tap to focus
- Photos and bursts, saved to the gallery or a directory, with metadata kept
- Video recording with pause and resume (Android for now, see [Video](video.md))
- Front and back cameras, plus ultra-wide and telephoto where the phone has them
- Zoom, flash, torch, exposure compensation, and exposure and white balance lock
- Capture modes: Auto, Natural, HDR, Night and Portrait, where the phone supports them
- A frame analyzer that hands you upright RGBA frames at the rate and size you pick, ready for ML Kit, MediaPipe or your own code
- `shutterkit-testing`, a fake camera session for unit testing your camera screens

## Where to go next

- [Getting started](getting-started.md): add the dependency, ask for permission, show the preview and take a photo.
- [Capture modes](capture-modes.md): what HDR, Night and Portrait really do on each platform.
- [Frame analysis](frame-analysis.md): feed camera frames to your own code or an ML library.
- [Video](video.md): record, pause, resume and stop.
- [Permissions](permissions.md): what to declare and when to ask, on Android and iOS.
- [Orientation and coordinates](orientation.md): how points, frames and photos line up.
- [Threads, lifecycle and errors](threading-and-errors.md): what you can rely on when you call the API.
- [Testing your app](testing.md): `FakeCameraSession` and `testFrame`.
- [API reference](https://anuragkurumaddali.github.io/shutterkit/api/): every public class and function.

ShutterKit is open source under the Apache License 2.0. The code is on [GitHub](https://github.com/AnuragKurumaddali/shutterkit).
