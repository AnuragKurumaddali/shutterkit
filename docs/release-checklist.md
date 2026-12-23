# Release checklist

Run on one mid-range Android phone (Pixel 6a class) and one iPhone (iPhone 12 class) before tagging a release.

1. Sample app opens the camera within 600 ms of permission being granted.
2. Back and front cameras, and ultra-wide and telephoto where the phone has them: preview, photo, burst of 3, short video.
3. Every capture mode the phone lists in `captureModes` takes a photo; modes it doesn't list are refused.
4. Phone held in portrait and in landscape: photos and videos come out the right way round. Front-camera photos aren't mirrored.
5. Tap to focus lands where tapped, on both cameras.
6. Exposure compensation moves in the device's steps and stops at its range.
7. Frame analyzer at 15 fps, 640 px: conversion time ≤ 4 ms (logged by the sample), no growth in memory over 5 minutes.
8. Background the app during a recording and during a photo: no crash, the recording is saved, the session reopens.
9. Deny the camera permission: the state goes to `Failed(PermissionDenied)`, no prompt from the library.
10. `CHANGELOG.md` has the release section, breaking changes listed, and the version in `gradle.properties` matches the tag.
