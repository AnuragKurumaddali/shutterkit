---
title: Getting started with the Kotlin Multiplatform camera
description: Add ShutterKit to a Kotlin Multiplatform project, show a Compose Multiplatform camera preview and take a photo on Android (CameraX) and iOS (AVFoundation).
---

# Getting started

## Requirements

| | Minimum |
|---|---|
| Android | API 23 (API 24 for `shutterkit-compose`), built on CameraX |
| iOS | 16.0, built on AVFoundation |
| Kotlin | 2.5 |
| Compose Multiplatform | 1.13, for `shutterkit-compose` |

## Add the dependency

ShutterKit is published under the group `io.github.anuragkurumaddali`. There are three artifacts:

| Artifact | What it is |
|---|---|
| `shutterkit-core` | The camera API: sessions, capture, video and frames. No Compose dependency. |
| `shutterkit-compose` | `CameraPreview` and `rememberCameraSession` for Compose Multiplatform. Brings in `shutterkit-core`. |
| `shutterkit-testing` | `FakeCameraSession` and `testFrame`, for your unit tests. |

```kotlin
// build.gradle.kts of your shared module
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.anuragkurumaddali:shutterkit-compose:0.1.0")
        }
        commonTest.dependencies {
            implementation("io.github.anuragkurumaddali:shutterkit-testing:0.1.0")
        }
    }
}
```

!!! note "Before the first release"
    0.1.0 isn't on Maven Central yet. Until it is, check out the `v0.1.0` tag in a clone of this repo, run `./gradlew publishToMavenLocal -PRELEASE_SIGNING_ENABLED=false` (release builds are signed for Maven Central, and the flag skips that), add `mavenLocal()` to your repositories, and use `0.1.0`.

## Ask for permission

ShutterKit never shows a permission prompt. Your app asks, at the moment that makes sense to your users. Declare the camera permission on Android and the usage descriptions on iOS, then ask before you open the camera. The [Permissions](permissions.md) page has the full code for both platforms.

If you open a session without permission, its state goes to `CameraState.Failed(CameraError.PermissionDenied)`. Nothing crashes.

## Show the preview and take a photo

```kotlin
@Composable
fun CameraScreen() {
    val session = rememberCameraSession()
    val state by session.state.collectAsState()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }

    Box(Modifier.fillMaxSize()) {
        CameraPreview(
            session = session,
            modifier = Modifier.fillMaxSize(),
            fill = PreviewFill.CROP,
            onTap = { point -> session.setFocusPoint(point) },
        )
        Text(message, Modifier.align(Alignment.TopCenter).padding(24.dp))
        Button(
            enabled = state is CameraState.Ready,
            onClick = {
                scope.launch {
                    message = when (val result = session.takePhoto()) {
                        is PhotoResult.Saved -> "Saved ${result.width} x ${result.height}"
                        is PhotoResult.Failed -> "Couldn't take the photo: ${result.error}"
                    }
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp),
        ) { Text("Take photo") }
    }
}
```

`rememberCameraSession` opens the camera when it enters the composition and closes it when it leaves. On Android it follows the screen's `LifecycleOwner`, so the camera is released when the app goes to the background and opened again when it comes back. On iOS it follows the app moving to the background and back.

## Pick a camera and a mode

```kotlin
val session = rememberCameraSession(
    CameraConfig(
        lens = Lens(Facing.FRONT),
        mode = CaptureMode.NATURAL,
        logger = { level, message, error -> println("ShutterKit $level: $message") },
    ),
)
```

Once the session is ready, `CameraState.Ready` carries the lens in use and its `CameraCapabilities`. Build your controls from them, so a phone without a telephoto lens or a flash simply doesn't show those buttons:

```kotlin
val ready = state as? CameraState.Ready ?: return
val caps = ready.capabilities

caps.lenses                    // every lens you can pass to setLens
caps.zoomRange                 // for example 0.5..10.0 on a phone with an ultra-wide
caps.exposureRangeEv           // 0..0 when the lens has no exposure compensation
caps.exposureStepEv
caps.flashModes                // always contains FlashMode.OFF
caps.hasTorch
caps.captureModes              // always contains AUTO and NATURAL
caps.supportsExposureLock
caps.supportsWhiteBalanceLock
```

## Controls

Every setter returns straight away and can be called from any thread. Calls made before the camera is ready are remembered and applied once it is.

```kotlin
session.setLens(Lens(Facing.BACK, LensType.ULTRA_WIDE))
session.setZoom(2f)                          // clamped to zoomRange
session.setFlash(FlashMode.AUTO)
session.setTorch(true)
session.setExposureCompensation(-0.7f)       // clamped and rounded to exposureStepEv
session.setFocusPoint(NormalizedPoint(0.5f, 0.3f))
session.setFocusPoint(null)                  // back to the camera's own choice
session.setExposureAndWhiteBalanceLock(true) // keeps a series of shots consistent
val accepted: Boolean = session.setMode(CaptureMode.HDR)
```

## Photos and bursts

```kotlin
val photo = session.takePhoto(
    PhotoOptions(
        saveTo = SaveLocation.Gallery(album = "My App"),
        mirrorFrontCamera = false,
        keepMetadata = true,
    ),
)

val burst: List<PhotoResult> = session.takeBurst(count = 5, PhotoOptions(saveTo = SaveLocation.Directory(path)))
```

`SaveLocation.Gallery` writes to MediaStore on Android and the Photos library on iOS. `SaveLocation.Directory` writes to a directory your app can write to, and ShutterKit picks the file name. `PhotoResult.Saved.uri` is a `content://` or `file://` URI on Android, and a `ph://` asset identifier or a `file://` URI on iOS.

## Without Compose

`shutterkit-core` works without Compose. You create the session yourself and close it when you're done:

```kotlin
// Android
val session = CameraSession(CameraContext(context, lifecycleOwner))

// iOS
val session = CameraSession(CameraContext())

// ... later
session.close()
```

The core module gives you captures, video and frames. The live preview is a composable, so it lives in `shutterkit-compose`.
