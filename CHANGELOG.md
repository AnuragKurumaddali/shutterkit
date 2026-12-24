# Changelog

All notable changes to ShutterKit are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Breaking

- `shutterkit-compose` now needs Android API 24, because Compose Multiplatform 1.13 does (ADR 0014). `shutterkit-core` and `shutterkit-testing` still run on API 23.

## [0.1.0] - 2026-12-24

### Added

- Project setup: `shutterkit-core` and `shutterkit-compose` modules for Android and iOS, a sample app, CI and Maven Central publishing configuration.
- The camera API: `CameraSession` with lens switching (wide, ultra-wide and telephoto where the phone has them), zoom, flash, torch, exposure compensation, focus and metering point, exposure and white balance lock, photos and bursts saved to the gallery or a directory, and a frame analyzer that hands over upright RGBA frames at a capped rate.
- The Android implementation on CameraX, following the device's orientation for photos and frames.
- The iOS implementation on AVFoundation: the photo session preset, unmirrored upright frames for both lenses, the wide lens on the phone's multi-camera device so zooming out and in reaches the ultra-wide and telephoto, photos saved to the Photos library (add-only access) or a directory, and orientation following the device.
- `CameraPreview` and `rememberCameraSession` in `shutterkit-compose`, with taps converted to image coordinates.
- `shutterkit-testing` with `FakeCameraSession` and `testFrame`.
- The sample app shows the preview with lens, flash, zoom and capture mode controls and a capture button, on Android and iOS.
- Video recording on Android with pause, resume, optional sound and a maximum length, saved to the gallery or a directory. Closing the session, switching lens or mode, or the app going to the background stops and saves the recording.
- Capture modes on Android: `HDR`, `NIGHT` and `PORTRAIT` through CameraX Extensions on lenses whose phone supports them alongside frame analysis, `NATURAL` with no extra processing and quality-first capture, and `AUTO` using the phone's automatic extension where there is one. `CameraCapabilities.captureModes` lists only what the current lens supports, and a session opens straight into the requested mode.
- Video recording on iOS with optional sound and a maximum length, saved as a `.mov` file to the Photos library (add-only access) or a directory, in a 4:3 format up to 1920x1440. Pause and resume need iOS 18; before that the recording carries on (ADR 0011). The app going to the background, closing the session, or switching lens or mode stops and saves the recording.
- Capture modes on iOS: `HDR` with the camera's automatic HDR and quality-first capture, `NIGHT` with low-light boost and quality-first capture on cameras that have it, `PORTRAIT` with depth data embedded in the photo on cameras that can deliver depth, `NATURAL` with speed-first capture and HDR off, and `AUTO` as AVFoundation sets the camera up by default.
- A docs site at https://anuragkurumaddali.github.io/shutterkit/ with guides for getting started, capture modes, frame analysis, video, permissions, orientation, threading and errors, and testing, plus the API reference. The README has examples for every public API.
- The sample app's controls are at least 48 dp, have button roles and labels for screen readers, and stay clear of notches and system bars.

[Unreleased]: https://github.com/AnuragKurumaddali/shutterkit/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/AnuragKurumaddali/shutterkit/releases/tag/v0.1.0
