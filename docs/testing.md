---
title: Testing camera code in Kotlin Multiplatform
description: Unit test Compose Multiplatform camera screens and frame analysis without a camera, using FakeCameraSession and testFrame from ShutterKit's testing module.
---

# Testing your app

`shutterkit-testing` lets you test code that uses a camera without one, in plain `commonTest` unit tests.

```kotlin
commonTest.dependencies {
    implementation("io.github.anuragkurumaddali:shutterkit-testing:0.1.0")
}
```

## FakeCameraSession

`FakeCameraSession` is a `CameraSession` that starts `Ready` on the first lens in its capabilities, records every call, and answers captures straight away.

```kotlin
@Test
fun shutterButton_takesOnePhoto() = runTest {
    val session = FakeCameraSession()
    val screen = CameraScreenModel(session)

    screen.onShutterPressed()

    assertEquals(listOf("takePhoto"), session.calls)
}
```

- **`calls`** lists every call in order, written like `setZoom(2.0)`, `setMode(HDR)` or `takeBurst(3)`.
- **`emitFrame(frame)`** hands a frame to the current analyzer, the way a real session would.
- **`fail(error)`** moves the session to `CameraState.Failed`. A later `setLens` makes it ready again.
- **Captures** return `PhotoResult.Saved` with a `fake://` URI, or the error a real session would give: `NotReady` while failed, `SessionClosed` after `close()`.
- **`setMode`** accepts only modes in the capabilities, like a real session. The defaults list `AUTO` and `NATURAL`; pass your own to test the others:

```kotlin
val session = FakeCameraSession(
    FakeCameraSession.defaultCapabilities.copy(
        captureModes = setOf(CaptureMode.AUTO, CaptureMode.NATURAL, CaptureMode.NIGHT),
    ),
)
```

`FakeCameraSession.defaultCapabilities` is a typical phone: a back and a front lens, 1x to 10x zoom, ±2 EV in thirds, flash and torch.

The fake is meant for single-threaded tests. Unlike a real session, it isn't safe to call from several threads at once.

## testFrame

`testFrame` builds a `Frame` from a function that gives each pixel's colour as `0xRRGGBB`:

```kotlin
@Test
fun brightnessMeter_readsAWhiteFrameAsFull() {
    val session = FakeCameraSession()
    val meter = BrightnessMeter(session)

    session.emitFrame(testFrame(width = 64, height = 48) { _, _ -> 0xFFFFFF })

    assertEquals(1f, meter.level.value, absoluteTolerance = 0.01f)
}
```

Test frames come from the back lens at timestamp 0 and have no platform image, so code that reads `frame.platformImage` throws `IllegalStateException` with them. Keep that code behind an interface you can swap in tests.
