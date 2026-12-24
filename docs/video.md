---
title: Video recording in Kotlin Multiplatform
description: Record video with pause and resume from common Kotlin code with ShutterKit, the Kotlin Multiplatform camera library built on CameraX and AVFoundation.
---

# Video

!!! note "Pausing on iOS needs iOS 18"
    Before iOS 18 the iPhone's recorder can't pause, so `pause()` and `resume()` log a warning and the recording keeps going (ADR 0011). Hide your pause button there, or accept that the recording carries on.

## Record, pause, resume, stop

`startRecording` returns a `Recording` straight away. `stop()` suspends until the video is saved and returns the result.

```kotlin
var recording by remember { mutableStateOf<Recording?>(null) }

Button(onClick = {
    val active = recording
    if (active == null) {
        recording = session.startRecording(VideoOptions(withAudio = true, maxDurationMs = 60_000))
    } else {
        recording = null
        scope.launch {
            when (val result = active.stop()) {
                is VideoResult.Saved -> showMessage("Saved ${result.durationMs / 1000} s at ${result.uri}")
                is VideoResult.Failed -> showMessage("Couldn't save the video: ${result.error}")
            }
        }
    }
}) { Text(if (recording == null) "Record" else "Stop") }
```

```kotlin
recording.pause()            // does nothing if it's already paused or stopped
recording.resume()           // does nothing if it isn't paused
val ms by recording.elapsedMs.collectAsState()   // time recorded so far, not counting pauses
```

`stop()` can be called more than once and returns the same result each time.

## Options

```kotlin
VideoOptions(
    saveTo = SaveLocation.Gallery(album = "My App"),   // or SaveLocation.Directory(path)
    withAudio = false,
    maxDurationMs = null,                              // stop on its own after this long
)
```

- **`withAudio = true` needs the microphone permission.** Without it the result is `VideoResult.Failed(CameraError.PermissionDenied)`. See [Permissions](permissions.md).
- **`maxDurationMs`** must be more than 0, or `startRecording` throws `IllegalArgumentException`. The recording stops on its own when the limit is reached; a video can run a frame or two over.

## What changes while recording

- **The camera streams restart** when a recording starts and when it stops, so the state goes through `CameraState.Opening` to `Ready` each time. A photo asked for during that gap returns `PhotoResult.Failed(CameraError.NotReady)`.
- **The frame analyzer gets no frames** until the recording stops. Many cameras can't stream frames and video together, so this is the same on every phone. If your app relies on frames, tell the user while recording.
- **Capture modes may be dropped.** On Android, CameraX Extensions can't record video, so a recording in `HDR`, `NIGHT`, `PORTRAIT` or an extension-backed `AUTO` uses the plain camera. Photos taken during the recording are plain too. `session.mode` keeps showing the mode the session goes back to afterwards.
- **Videos are 4:3**, like the preview and photos, so the video shows what the preview showed.
- **On iOS**, videos are QuickTime `.mov` files at up to 1920x1440, and depth (`PORTRAIT`) is off while recording. HDR and low-light boost keep working. Android writes `.mp4`.

## When a recording ends on its own

Anything that restarts the camera stops and saves the recording first: a lens or mode change, a new frame analyzer size, the app going to the background, or `close()`. `stop()` then returns what was recorded up to that point.

One recording runs at a time. A second `startRecording` while one is running gives a recording whose result is `VideoResult.Failed(CameraError.Unsupported)`. Before the session is ready, the result is `VideoResult.Failed(CameraError.NotReady)`.
