# 0001: Three published modules

Date: 2026-12-22 · Status: accepted

## Decision
Publish `shutterkit-core`, `shutterkit-compose` and `shutterkit-testing`. Core has no Compose dependency. Compose and testing depend on core only.

## Why
Apps that don't use Compose can still use the camera. A test artifact lets apps test their camera code without a device, the way `kotlinx-coroutines-test` does for coroutines. More modules (per feature, per platform) would add publishing and versioning work without helping anyone pick what they need.

## Consequences
Compose needs a few hooks into core, which are public but marked `@InternalShutterKitApi` (opt-in level error) and live under `.internal`.
