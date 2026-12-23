# Changelog

All notable changes to ShutterKit are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- Project setup: `shutterkit-core` and `shutterkit-compose` modules for Android and iOS, a sample app, CI and Maven Central publishing configuration.
- The camera API: `CameraSession` with lens switching (wide, ultra-wide and telephoto where the phone has them), zoom, flash, torch, exposure compensation, focus and metering point, exposure and white balance lock, photos and bursts saved to the gallery or a directory, and a frame analyzer that hands over upright RGBA frames at a capped rate.
- The Android implementation on CameraX, following the device's orientation for photos and frames.
- `CameraPreview` and `rememberCameraSession` in `shutterkit-compose`, with taps converted to image coordinates. Android only for now.
- `shutterkit-testing` with `FakeCameraSession` and `testFrame`.
- The sample app shows the preview with lens, flash and zoom controls and a capture button.

### Changed

- `shutterkit-compose` needs Android API 24, because Compose Multiplatform 1.13 does. `shutterkit-core` and `shutterkit-testing` still run on API 23.

### Not yet

- iOS sessions fail with `CameraError.Unsupported` until the AVFoundation backend lands.
- Only `CaptureMode.AUTO` is offered, and `startRecording` returns `VideoResult.Failed(Unsupported)`.
