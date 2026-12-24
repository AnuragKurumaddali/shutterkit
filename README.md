# ShutterKit

**A Kotlin Multiplatform camera library for Compose Multiplatform.** One camera API for Android and iOS: CameraX underneath on Android, AVFoundation on iOS.

> ShutterKit is in early development. The first release, 0.1.0, is on its way. Watch the repo to hear when it lands.

## What it does

- Camera preview as a Compose Multiplatform composable
- Photo capture to the gallery or a file, with metadata kept
- Burst capture
- Video recording with pause and resume
- Front and back cameras, plus ultra-wide and telephoto where the phone has them
- Zoom, flash and torch
- Tap to focus, metering point and exposure compensation
- Exposure and white balance lock, for consistent shots in a series
- Capture modes: Auto, Natural, HDR, Night and Portrait, where the phone supports them (see [Capture modes on iOS](#capture-modes-on-ios))
- A frame analyzer that hands you upright RGBA frames at the rate and size you choose, ready for ML Kit, MediaPipe or your own code
- Portrait and landscape capture that follows how the phone is held

## Platforms

| Platform | Minimum | Built on |
|---|---|---|
| Android | API 23 (API 24 for `shutterkit-compose`) | CameraX |
| iOS | 16.0 | AVFoundation |

### Capture modes on iOS

iOS has no public API for the night mode the Camera app uses. `NIGHT` on iOS is low-light boost with quality-first capture, so it is only listed on cameras that support low-light boost, which many iPhones don't. `PORTRAIT` embeds the depth data in the photo; ShutterKit doesn't blur the background itself, but apps that read depth can, and it is only listed on cameras that can deliver depth. `HDR` uses the camera's automatic HDR with quality-first capture, and `NATURAL` turns HDR off and captures speed-first.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to build the project, run the tests and send a change.

## How it's built

ShutterKit keeps every camera decision in shared Kotlin code and uses CameraX and AVFoundation only for what they're needed for, so both platforms behave the same and the logic is tested without a camera. See [docs/architecture.md](docs/architecture.md).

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
