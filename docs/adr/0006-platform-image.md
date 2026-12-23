# 0006: Platform image access as a delicate API

Date: 2026-12-22 · Status: accepted, amended by 0008

## Decision
Keep `Frame.platformImage` (`ImageProxy` on Android, `CVPixelBufferRef` on iOS) but mark it `@DelicateShutterKitApi`.

## Why
Some ML libraries take the platform image directly and avoid a copy, which matters at 15 fps. But it is only valid inside `analyze()` and ties the caller to one platform, so it must be a deliberate choice.

## Consequences
The RGBA buffer stays the normal, portable way to read frames.
