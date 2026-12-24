# Contributing to ShutterKit

Thanks for helping out. Bug reports, fixes and new camera features are all welcome. For anything bigger than a small fix, open an issue first so we can agree on the approach before you write the code.

## Building

You need JDK 17, the Android SDK and, for the iOS side, a Mac with Xcode.

```sh
# Android: unit tests for every module, plus the sample app
./gradlew :shutterkit-core:testDebugUnitTest :shutterkit-compose:testDebugUnitTest :shutterkit-testing:testDebugUnitTest :sample:androidApp:assembleDebug

# Android: the CameraX backend end to end, on a running emulator or a connected phone
./gradlew :shutterkit-core:connectedDebugAndroidTest

# iOS: tests on the simulator
./gradlew :shutterkit-core:iosSimulatorArm64Test :shutterkit-compose:iosSimulatorArm64Test :shutterkit-testing:iosSimulatorArm64Test

# iOS sample app (or open sample/iosApp/iosApp.xcodeproj in Xcode)
xcodebuild -project sample/iosApp/iosApp.xcodeproj -scheme iosApp -destination 'generic/platform=iOS Simulator' build

# API reference, written to build/dokka/html
./gradlew dokkaGenerate

# Snapshot build of the libraries into ~/.m2, handy for trying a change in your own app
./gradlew publishToMavenLocal
```

## Rules for changes

- **Architecture.** Read [docs/architecture.md](docs/architecture.md) before changing code. It sets out the modules, layers, threading, error and coordinate rules, and how each one is checked. Design decisions are recorded in [docs/adr/](docs/adr/). The pull request template has the checklist reviewers go through.

- **Licence header.** Every `.kt`, `.kts` and `.swift` file starts with these two lines. CI runs `scripts/check-headers.sh` and fails without them.
  ```
  // Copyright 2026 Anurag Kurumaddali
  // SPDX-License-Identifier: Apache-2.0
  ```
- **Tests.** New behaviour comes with a test that fails without the change. Keep pixel and platform code thin so most logic can be tested in `commonTest`.
- **Commits.** Use [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `test:`, `docs:`, `chore:`), one logical change per commit, written so someone reading the log a year from now understands why.
- **Public API.** Both library modules use Kotlin's explicit API mode, so every public declaration needs a visibility modifier and should have a KDoc comment. Public API is removed only after a deprecation with a `ReplaceWith`; see §14 of [docs/architecture.md](docs/architecture.md).
- **Behaviour changes are opt-in.** Apps that upgrade without changing their code must see the same behaviour. A new feature that would change what an existing one does ships off by default, with a way to turn it on. If that can't be done, it's a breaking change and needs an ADR. See §14 of [docs/architecture.md](docs/architecture.md).
- **Changelog.** Add a line under `Unreleased` in `CHANGELOG.md` for anything a user of the library would notice.
- **Your own work.** Only contribute code you wrote or have the right to submit under Apache-2.0. Please don't copy code from other camera libraries.

## Releasing

Releases go to Maven Central under `io.github.anuragkurumaddali`. Release builds are signed, so publishing a non-snapshot version needs these repository secrets, passed to Gradle as `ORG_GRADLE_PROJECT_<name>` environment variables:

| Secret | What it is |
|---|---|
| `mavenCentralUsername` | Central Portal user token name |
| `mavenCentralPassword` | Central Portal user token password |
| `signingInMemoryKey` | ASCII-armoured GPG private key |
| `signingInMemoryKeyId` | Last 8 characters of the key ID |
| `signingInMemoryKeyPassword` | Passphrase for the key |

To release, set `VERSION_NAME` in `gradle.properties`, move the `Unreleased` entries in `CHANGELOG.md` under the new version, tag `vX.Y.Z`, and run `./gradlew publishToMavenCentral` with the secrets set.

Patch releases for older lines are cut from `release/X.Y` branches, which take cherry-picked fixes only. The steps are under "Maintenance releases" in §14 of [docs/architecture.md](docs/architecture.md).
