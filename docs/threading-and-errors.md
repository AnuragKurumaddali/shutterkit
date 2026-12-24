---
title: Threads, lifecycle and errors
description: What you can rely on when you call ShutterKit, the Kotlin Multiplatform camera library. Threading, the camera session lifecycle and error handling on Android and iOS.
---

# Threads, lifecycle and errors

## Threads

- **Call anything from any thread.** No public call blocks. Setters queue a command and return straight away.
- **Commands run in the order you call them**, one at a time, on a queue that belongs to the session. ShutterKit moves to the main thread itself where CameraX or AVFoundation need it.
- **`state` and `mode` are `StateFlow`s** you can collect on any dispatcher. They're conflated: a collector sees the latest value, not every step in between.
- **`takePhoto`, `takeBurst` and `Recording.stop` are main-safe and cancellable.** Call them from `rememberCoroutineScope()` or a view model scope. If `takePhoto` is cancelled before the photo is written, nothing is saved. If it's cancelled after, the photo stays.
- **Frames arrive on one analysis thread per session**, never the main thread. See [Frame analysis](frame-analysis.md).

## Lifecycle

```
Closed ──open──▶ Opening ──ready──▶ Ready ──(setLens)──▶ Opening ──▶ Ready
   ▲                │                 │
   │                └──fail──▶ Failed ◀─fail─┘
   └──────────── close() from any state ─────────────────────────────┘
```

- **A session opens the camera as soon as it's created.** `rememberCameraSession` creates it when it enters the composition and closes it when it leaves.
- **It follows the app.** On Android the camera is released when the `LifecycleOwner` stops and opened again on start. On iOS it follows the app going to the background and back. Either way the state goes back through `Opening`.
- **Setters before `Ready` are remembered** and applied once the camera is ready. **Captures before `Ready`** return `Failed(CameraError.NotReady)`.
- **`Failed` isn't final.** Calling `setLens`, or the app coming back to the foreground, tries again.
- **`close()` can be called any number of times.** It fails a photo in progress with `CameraError.SessionClosed`, stops and saves a recording, releases the camera and moves to `Closed`. After it, setters do nothing, captures return `Failed(CameraError.SessionClosed)` and `setMode` returns `false`.
- **Some changes restart the camera streams** and pass through `Opening`: a lens change, some mode changes, a new frame analyzer `longSide`, and starting or stopping a recording.

## Errors

**Runtime failures never throw.** They come back as values, and are logged through your `ShutterKitLogger`:

- `CameraState.Failed(error)` for the session as a whole;
- `PhotoResult.Failed(error)` for a photo;
- `VideoResult.Failed(error)` for a recording.

Each carries a `CameraError`:

| Error | Meaning |
|---|---|
| `PermissionDenied` | A permission the call needs is missing. See [Permissions](permissions.md). |
| `NoCamera` | The device has no camera ShutterKit can use. |
| `CameraInUse` | Another app holds the camera. |
| `SessionClosed` | The session was closed before or during the call. |
| `NotReady` | A capture was asked for before the camera was `Ready`. |
| `Unsupported(what)` | The phone or lens can't do this, such as a lens it doesn't have. |
| `StorageFailed(message)` | The photo or video couldn't be written. |
| `Platform(message)` | Anything else the platform reported. |

```kotlin
when (val s = state) {
    is CameraState.Failed -> when (s.error) {
        CameraError.PermissionDenied -> Text("Camera access is off. Turn it on in Settings.")
        CameraError.CameraInUse -> Text("Another app is using the camera.")
        else -> Text("The camera stopped: ${s.error}")
    }
    CameraState.Opening, CameraState.Closed -> CircularProgressIndicator()
    is CameraState.Ready -> Unit
}
```

**Programmer errors throw `IllegalArgumentException` at the call**, so you find them while writing the code:

- `takeBurst` with a count outside 1..10;
- `setFrameAnalyzer` with `maxFps` outside 1..60 or `longSide` outside 64..4096;
- a `NormalizedPoint` outside 0..1;
- `VideoOptions.maxDurationMs` of 0 or less.

**Out-of-range settings are clamped, not rejected.** Zoom is clamped to `zoomRange`; exposure is clamped to `exposureRangeEv` and rounded to the nearest `exposureStepEv`.

## Logging

ShutterKit is silent by default. Pass a `ShutterKitLogger` to see what it's doing:

```kotlin
val config = CameraConfig(
    logger = { level, message, error ->
        if (level >= LogLevel.INFO) myLogger.log(level.name, message, error)
    },
)
```

Only sizes, timings and error messages are logged, never anything from images or frames. ShutterKit makes no network calls and has no analytics.
