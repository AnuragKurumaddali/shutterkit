# 0009: Android frame conversion and EXIF tests without Robolectric

Date: 2026-12-23 · Status: accepted

## Decision
Android frame conversion is tested with plain JUnit in `androidUnitTest`, against a fake `ImageProxy` built from known pixels. EXIF writing is tested on the emulator in `androidInstrumentedTest`, on photos CameraX really saved. Robolectric is not used. The frame buffer is a single reused one, not a pool of two.

## Why
The converter reads the RGBA plane as a `ByteBuffer` and never touches `Bitmap`, so it needs nothing from Android that Robolectric would provide. A plain test is faster and checks every pixel at every rotation. EXIF depends on what CameraX writes into the JPEG and on the MediaStore file descriptor path, which Robolectric can't reproduce; the emulator runs the real thing. One buffer is enough because frames are handed over one at a time on one thread and are only valid inside `analyze()`.

## Consequences
EXIF regressions show up in the `android-emulator` CI job rather than in the fast unit tests. If the converter ever starts using `Bitmap` or other Android graphics classes, its tests move to Robolectric.
