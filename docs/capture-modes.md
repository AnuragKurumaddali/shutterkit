---
title: HDR, night and portrait capture modes
description: Capture modes in ShutterKit, the Kotlin Multiplatform camera library. HDR, Night and Portrait with CameraX Extensions on Android and AVFoundation on iOS, and how to tell what a phone supports.
---

# Capture modes

`CaptureMode` decides how a photo is processed:

| Mode | What it's for |
|---|---|
| `AUTO` | The phone chooses its own processing, or none if it has no automatic mode. The default. |
| `NATURAL` | No extra processing. What the sensor saw, quickly. |
| `HDR` | High dynamic range, for scenes with bright and dark areas together. |
| `NIGHT` | Low light. |
| `PORTRAIT` | People, with the background separated from the subject. |

`AUTO` and `NATURAL` work on every camera. `HDR`, `NIGHT` and `PORTRAIT` use the phone's own processing, so they're only offered where the phone really has it.

## Check what the phone supports

`CameraCapabilities.captureModes` lists the modes the current lens supports. Build your mode picker from it rather than from `CaptureMode.entries`:

```kotlin
val ready = state as? CameraState.Ready ?: return
val mode by session.mode.collectAsState()

Row {
    ready.capabilities.captureModes.forEach { option ->
        FilterChip(
            selected = option == mode,
            onClick = { session.setMode(option) },
            label = { Text(option.name.lowercase()) },
        )
    }
}
```

`setMode` returns `false` and changes nothing if the current lens doesn't support the mode, or if the session is closed:

```kotlin
if (!session.setMode(CaptureMode.NIGHT)) {
    showMessage("Night mode isn't available on this phone.")
}
```

Before the session is ready, `setMode` remembers the mode and returns `true`. When the camera opens, the mode is applied if the lens supports it. The `mode` flow always shows the mode really in use.

You can also open the camera straight into a mode, which saves a restart:

```kotlin
val session = rememberCameraSession(CameraConfig(mode = CaptureMode.HDR))
```

## Switching lenses

A mode you asked for survives a lens switch. Say you pick `NIGHT` on the back camera and switch to a front camera without night mode: the front camera runs in `AUTO`, and `mode` says so. Switch back and night mode comes back.

## On Android

`HDR`, `NIGHT` and `PORTRAIT` use [CameraX Extensions](https://developer.android.com/media/camera/camera-extensions) (`HDR`, `NIGHT` and `BOKEH`). `AUTO` uses the phone's automatic extension where there is one, and the plain camera where there isn't. `NATURAL` uses no extension and quality-first capture.

A mode is listed only if the phone supports it together with frame analysis, because ShutterKit always streams frames. Many phones offer only `AUTO` and `NATURAL`. That's the phone, not a bug.

Extensions can't record video, so a recording made in one of these modes uses the plain camera. See [Video](video.md).

## On iOS

iOS has no public API for everything the Camera app does, so the modes map onto what AVFoundation offers:

- **`HDR`** turns on the camera's automatic HDR and quality-first capture.
- **`NIGHT`** is low-light boost with quality-first capture. It's listed only on cameras that support low-light boost, and many iPhones don't. It isn't the Camera app's night mode, which has no public API.
- **`PORTRAIT`** embeds depth data in the photo. ShutterKit doesn't blur the background itself, but apps that read depth can. It's listed only on cameras that can deliver depth.
- **`NATURAL`** turns HDR off and captures speed-first.
- **`AUTO`** leaves the camera as AVFoundation sets it up by default.
