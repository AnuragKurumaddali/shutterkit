# 0010: Video recording pauses frames and restarts the streams

Date: 2026-12-24 · Status: accepted

## Decision
- **No frames while recording.** While a recording runs, the frame analyzer gets no frames, on every platform. Frames come back once the recording ends.
- **Starting and stopping a recording restarts the camera streams.** The state goes through `Opening` to `Ready` each time. A photo asked for during that gap returns `Failed(NotReady)`, as it would at any other `Opening`.
- **A recording may use the plain camera.** A platform whose processing for a capture mode can't record video records without it. Photos taken during the recording are plain too. `mode` keeps showing the mode the session goes back to once the recording ends.
- **Videos have the same aspect ratio as the preview and photos (4:3),** so a video shows what the preview showed.
- **`maxDurationMs` of 0 or less is a programmer error** and throws `IllegalArgumentException` (§7). The engine enforces the limit from the time the backend reports recorded, so the behaviour is the same everywhere. A video can run a frame or two over.

## Why
On Android, CameraX can't bind ImageAnalysis and VideoCapture together on many cameras: the API 34 emulator rejects every such combination with "No supported surface combination". Preview, ImageCapture and VideoCapture together work. Making frames pause on some phones but not others would break goal 1, so frames pause everywhere and iOS follows the same rule.

Binding VideoCapture all the time would cost photo resolution and frames on every phone, all the time, for a feature most sessions never use. So the video stream is bound only while recording, which needs a restart at each end.

CameraX extensions (HDR, Night, Bokeh, Auto) support Preview, ImageCapture and ImageAnalysis but not VideoCapture, so a recording in one of those modes has to bind without the extension.

## Consequences
An app that analyses frames, a face tracker for example, sees no frames while recording and should say so or stop relying on them. The brief `Opening` at each end of a recording is visible to apps that show the state. If a later CameraX release supports analysis next to video on the cameras we care about, this ADR is revisited rather than the rule being quietly dropped on one platform.
