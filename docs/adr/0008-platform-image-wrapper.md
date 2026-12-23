# 0008: PlatformImage wraps the platform type

Date: 2026-12-23 · Status: accepted

## Decision
`PlatformImage` is a small `actual class` holding the platform image (`imageProxy` on Android, `pixelBuffer` on iOS) instead of a type alias to it.

## Why
Kotlin rejects both aliases ADR 0006 assumed: an `expect class` can't be actualised by an alias to an interface (`ImageProxy`), and the right-hand side of an `actual typealias` can't itself be an alias (`CVPixelBufferRef` is `CPointer<__CVBuffer>`). A wrapper compiles on both platforms and keeps the same meaning.

## Consequences
Callers write `frame.platformImage.imageProxy` or `frame.platformImage.pixelBuffer`. The wrapper is created only when `platformImage` is read, so frames that never touch it cost nothing extra.
