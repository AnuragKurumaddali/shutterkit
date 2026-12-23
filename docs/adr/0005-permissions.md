# 0005: The app asks for permissions, not the library

Date: 2026-12-22 · Status: accepted

## Decision
`shutterkit-core` never shows a permission prompt. A missing permission is reported as `CameraError.PermissionDenied`. `shutterkit-compose` may offer an optional helper.

## Why
The app knows when to ask and how to explain why. A library that prompts on its own takes that choice away and makes onboarding flows awkward.

## Consequences
The README shows how to ask for the camera and microphone permissions on both platforms.
