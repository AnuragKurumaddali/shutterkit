# 0002: All decisions in common code, behind one backend interface

Date: 2026-12-22 · Status: accepted

## Decision
The session engine in `commonMain` owns the state machine, command ordering, validation, clamping, rounding and mode support. Each platform implements one internal `CameraBackend` interface that only translates to CameraX or AVFoundation.

## Why
Camera libraries usually drift apart per platform because the same rule is written twice. Writing each rule once makes Android and iOS behave the same and lets it all be tested with a fake backend, without a camera, on every CI run.

## Consequences
The backend interface uses plain Kotlin types only. A platform `if` that isn't about a platform quirk is a review comment.
