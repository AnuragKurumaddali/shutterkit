---
title: Device testing
description: How ShutterKit is tested by hand on real phones, how to report a test session or a bug, and how bugs are triaged and verified.
---

# Device testing

Unit tests and the emulator cover the engine. They can't show how a lens switch feels on a real phone, whether night mode is brighter in a dark room, or whether a video plays the right way up. That needs someone holding a phone, and this page describes how those sessions are reported and how the bugs they find get fixed.

## A test session

1. Build and install the sample app from the commit or release under test: `./gradlew :sample:androidApp:installDebug` for Android, or run `sample/iosApp/iosApp.xcodeproj` from Xcode for iOS.
2. Follow the test script, step by step, and note the result of every step.
3. Open one [test report](https://github.com/AnuragKurumaddali/shutterkit/issues/new?template=test-report.yml) for the session. Every step goes in the results table, passes included. Screenshots and recordings go in the attachments field, with the step they belong to.
4. For each failure, open one [bug report](https://github.com/AnuragKurumaddali/shutterkit/issues/new?template=bug-report.yml) and link it from the results table. Link the bug back to the report.

You don't need a test session to report a bug. If something goes wrong in your own app, the bug form works the same way; the smallest code that shows the problem helps most.

## How to test

Every issue says how to check it on a phone: the bug form's steps to reproduce and expected result, and the [feature request](https://github.com/AnuragKurumaddali/shutterkit/issues/new?template=feature-request.yml) form's How to test section. That section has three parts:

- **Setup:** the phone or emulator, the sample app or your own app, and anything else the steps assume.
- **Steps:** numbered, each with the result you expect to see.
- **Related re-checks:** nearby behaviour the change could break, such as a lens switch or the app going to the background.

The pull request that closes the issue uses the same steps, and they become the script for the next test session.

## Triage

A maintainer goes through new bugs and test reports:

- tries to reproduce the bug, on the emulator, with `FakeCameraSession`, or by reading the code path;
- checks the severity, sets the priority, and adds the labels: `severity:S1`..`S4`, `platform:android` or `platform:ios`, one or more `area:*`, and `from-device-test` if it came from a test session;
- comments with what the reproduction showed and who is picking it up.

## Fix and re-test

1. The fix comes in a pull request that refers to the bug with `Refs #<bug>`, not `Closes`, so the bug stays open until it's checked on a phone. The pull request adds a test that fails before the fix.
2. Once it's merged, the bug gets `needs-retest`.
3. Whoever found it repeats the steps on `main` or the next release and comments with the result and the commit or version.
   - Fixed: `needs-retest` comes off, `verified-fixed` goes on and the bug is closed.
   - Still broken: `needs-retest` comes off and the bug stays open, or is reopened.

## Severity and priority

| Severity | Meaning | Example |
|---|---|---|
| S1 blocker | The camera can't be used, the app crashes, or photos or video are lost. | Opening the session crashes on a particular phone. |
| S2 major | A feature is broken and there's no easy way round it. | Night mode is listed but every capture in it fails. |
| S3 minor | A feature misbehaves, but there's a way round it. | Tap to focus is ignored until the preview has been shown for a second. |
| S4 cosmetic | Looks or reads wrong, works fine. | A mode chip in the sample app is cut off on a small screen. |

Priority is set at triage: **P1** before the next release, **P2** in the next few releases, **P3** later. Severity is how bad it is, priority is how soon.

## Labels

| Label | Used for |
|---|---|
| `bug` | A defect. Added by the bug form. |
| `test-report` | A test session report. Added by the report form. |
| `from-device-test` | A bug found in a test session. Added at triage. |
| `severity:S1` to `severity:S4` | Set at triage. |
| `platform:android`, `platform:ios` | Set at triage. |
| `area:camera`, `area:capture`, `area:ui` | Set at triage, one or more. |
| `needs-retest` | Fixed on `main`, waiting for a re-test on a phone. |
| `verified-fixed` | Confirmed fixed on a phone. |
