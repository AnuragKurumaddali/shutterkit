---
title: Orientation, mirroring and coordinates
description: How ShutterKit, the Kotlin Multiplatform camera library, handles orientation, front camera mirroring and tap to focus coordinates on Android (CameraX) and iOS (AVFoundation).
---

# Orientation and coordinates

Cameras are mounted sideways, front cameras are mirrored on screen, and every platform has its own idea of where (0, 0) is. ShutterKit settles all of that once, so you deal with one picture: the upright, unmirrored image of the current lens.

## One coordinate space

Every `NormalizedPoint` in the API is:

- **0..1 on each axis**, so it doesn't depend on resolution;
- **origin at the top left**;
- **in the upright, unmirrored image** of the current lens, the way a photo of the scene would look.

Frames use the same space. So a point found by analysing a frame can be passed straight to `setFocusPoint`, and a tap on the preview lands where you tapped.

A point outside 0..1 is a programmer error: `setFocusPoint` throws `IllegalArgumentException`.

## Taps on the preview

`CameraPreview` converts taps for you. The position it hands to `onTap` is already in image space, whichever lens is in use and however the preview is cropped:

```kotlin
CameraPreview(session, Modifier.fillMaxSize(), onTap = { point -> session.setFocusPoint(point) })
```

With `PreviewFill.CROP` (the default) the image fills the view and the edges are trimmed. With `PreviewFill.FIT` the whole image shows, with bars where the shapes differ, and taps on the bars are ignored.

The focus point is cleared when the lens changes, because it belongs to the old lens's image.

## The front camera

The front camera's preview is mirrored, because that's what people expect to see. Only the display is mirrored:

- taps from `onTap` come back unmirrored;
- frames are unmirrored;
- saved photos are unmirrored, so text in them reads the right way round. Pass `PhotoOptions(mirrorFrontCamera = true)` if you want photos to look like the preview.

## Photos, videos and frames

- **Photos and videos follow how the phone is physically held.** Turn the phone sideways on a tripod and you get a landscape photo, even if your app's screen is locked to portrait.
- **Frames are always upright**, so your analysis code never rotates anything.
- **Photos, videos and the preview share a 4:3 aspect ratio**, so what the preview shows is what gets saved.
- `PhotoResult.Saved.width` and `height` are the size of the upright photo.
