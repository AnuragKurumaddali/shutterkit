# 0011: Pausing a recording on iOS needs iOS 18

Date: 2026-12-24 · Status: accepted

## Decision
- **iOS records with `AVCaptureMovieFileOutput`.** It writes the video, sound included, to a QuickTime `.mov` file, which is moved into the Photos library when the video goes to the gallery.
- **`Recording.pause()` and `resume()` work on iOS 18 and later.** On iOS 16 and 17 they do nothing to the recording, which keeps going, and a warning is logged through `ShutterKitLogger`. `elapsedMs` keeps counting there, since nothing was paused.
- **The version is checked before the call.** Kotlin/Native compiles the call whatever the deployment target, and on an older iOS it isn't supported, so the backend asks `NSProcessInfo` for iOS 18 first.

## Why
The movie output only gained `pauseRecording` and `resumeRecording` in iOS 18; before that they were macOS only. Pausing on iOS 16 and 17 as well would mean recording through `AVAssetWriter` instead: feeding it every video and audio sample by hand, shifting their timestamps to close the gaps left by pauses, and turning the video by hand for the phone's orientation. That is two to three times the code of the movie output, none of it can run on the Simulator, and it would be the only part of the iOS backend doing that much work itself, against §3's rule that a backend only translates.

ShutterKit supports iOS 16 (README), and iOS 16 and 17 together are a small and shrinking share of iPhones. A pause that only works on newer systems is a smaller break of goal 1 than a recording path that can't be tested.

## Consequences
An app that offers pause should hide it below iOS 18, or accept that the recording carries on. If ShutterKit's minimum goes up to iOS 18, this ADR is retired and pause works everywhere. If pausing on older systems turns out to matter, the way to get it is an `AVAssetWriter` backend for recording, decided in a new ADR.
