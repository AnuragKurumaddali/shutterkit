---
title: Camera permissions on Android and iOS
description: Camera, microphone and photo library permissions for ShutterKit, the Kotlin Multiplatform camera library. What to declare and how to ask on Android and iOS (AVFoundation) from Kotlin.
---

# Permissions

ShutterKit never shows a permission prompt. Your app knows when to ask and how to explain why, so the asking is yours. ShutterKit checks the permissions it needs and reports a missing one as `CameraError.PermissionDenied`:

| Missing | What you see |
|---|---|
| Camera | The session state goes to `CameraState.Failed(CameraError.PermissionDenied)`. |
| Microphone, when recording with `withAudio = true` | `VideoResult.Failed(CameraError.PermissionDenied)` |
| Storage, when saving to the gallery on Android 9 and older | `PhotoResult.Failed(CameraError.PermissionDenied)` or `VideoResult.Failed(CameraError.PermissionDenied)` |

`CameraState.Failed` isn't final. Once the user grants access, call `setLens` with the current lens to retry, or create the session again. With `rememberCameraSession`, showing the camera screen only after permission is granted does this for you.

## Android

Declare what you use in your app's `AndroidManifest.xml`. ShutterKit's own manifest declares nothing, so you only ask for what your app needs:

```xml
<uses-feature android:name="android.hardware.camera.any" android:required="false" />

<uses-permission android:name="android.permission.CAMERA" />
<!-- Only if you record video with sound -->
<uses-permission android:name="android.permission.RECORD_AUDIO" />
<!-- Only if you save to the gallery and support Android 9 or older -->
<uses-permission
    android:name="android.permission.WRITE_EXTERNAL_STORAGE"
    android:maxSdkVersion="28" />
```

Then ask at runtime, before showing the camera:

```kotlin
class MainActivity : ComponentActivity() {
    private val granted = mutableStateOf(false)

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted.value = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        granted.value = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!granted.value) ask.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        setContent {
            if (granted.value) CameraScreen() else Text("Camera access is needed to take photos.")
        }
    }
}
```

## iOS

Add a usage description to your app's `Info.plist` for each thing you use. iOS shows the text in its prompt and stops the app if a description is missing:

```xml
<key>NSCameraUsageDescription</key>
<string>The camera is used to take photos.</string>
<!-- Only if you save to the Photos library -->
<key>NSPhotoLibraryAddUsageDescription</key>
<string>Photos you take are saved to your library.</string>
<!-- Only if you record video with sound -->
<key>NSMicrophoneUsageDescription</key>
<string>The microphone records sound with your videos.</string>
```

Then ask before showing the camera. This works from Kotlin in `iosMain`:

```kotlin
suspend fun askForCamera(): Boolean {
    if (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) == AVAuthorizationStatusNotDetermined) {
        suspendCoroutine { done -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { done.resume(Unit) } }
    }
    // Saving to the Photos library needs at least add-only access.
    suspendCoroutine { done -> PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { done.resume(Unit) } }
    return AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) == AVAuthorizationStatusAuthorized
}
```

iOS asks only once. After the user says no, the only way back is the Settings app, so offer a button that opens it:

```kotlin
NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let {
    UIApplication.sharedApplication.openURL(it, options = emptyMap<Any?, Any>(), completionHandler = null)
}
```

Saving to a named album with `SaveLocation.Gallery(album = "...")` needs full photo library access (`NSPhotoLibraryUsageDescription` and `PHAccessLevelReadWrite`). With add-only access the photo is still saved, just not into the album.

## The sample app

The sample in [`sample/`](https://github.com/AnuragKurumaddali/shutterkit/tree/main/sample) asks for permissions this way on both platforms, if you'd like to see it working.
