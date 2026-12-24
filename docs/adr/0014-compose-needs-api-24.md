# 0014: shutterkit-compose needs Android API 24

Date: 2026-12-24 · Status: accepted

## Decision
`shutterkit-compose` moves to Compose Multiplatform 1.13 and its Android minSdk goes from 23 to 24. The sample moves with it. `shutterkit-core` and `shutterkit-testing` don't use Compose and stay on API 23. Every module compiles against Android 37.1, which Compose 1.13 also requires; compileSdk doesn't change what callers see.

## Why
Compose Multiplatform 1.13 sets its own minimum to API 24, so any app that uses it is already on 24 or higher. Holding `shutterkit-compose` at 23 would mean staying on Compose 1.12 for good and missing its fixes. Declaring 23 anyway with `tools:overrideLibrary` would only move the failure from build time to a crash on API 23 devices.

## Consequences
This changes what an existing caller sees and can't be made opt-in: an app on minSdk 23 that upgrades `shutterkit-compose` stops building. Under ADR 0012 it's a breaking change, listed under **Breaking** in `CHANGELOG.md`, and the next release is 0.2.0. Apps that need API 23 can keep using `shutterkit-core` on its own, or stay on 0.1.x, where a `release/0.1` branch can carry fixes if one is needed.
