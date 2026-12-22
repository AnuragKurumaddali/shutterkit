# 0004: Results for runtime failures, exceptions only for misuse

Date: 2026-12-22 · Status: accepted

## Decision
Runtime failures (no permission, camera in use, storage full, platform errors) come back as `CameraState.Failed`, `PhotoResult.Failed` and `VideoResult.Failed` with a `CameraError`. Only programmer errors (an argument outside its documented range) throw `IllegalArgumentException`. Out-of-range settings such as zoom are clamped.

## Why
Camera failures are normal events an app must handle, and exceptions from a camera callback are easy to lose. A sealed error type makes every case visible to the compiler.

## Consequences
Every platform exception is mapped in the backend; unmapped ones become `CameraError.Platform`.
