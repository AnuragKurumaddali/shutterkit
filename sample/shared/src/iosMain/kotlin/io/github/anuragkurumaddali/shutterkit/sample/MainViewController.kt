// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.sample

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSURL
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHPhotoLibrary
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIViewController
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

fun MainViewController(): UIViewController = ComposeUIViewController {
    var granted by remember { mutableStateOf(cameraAllowed()) }
    // ShutterKit never asks for permissions itself; the app does, before opening the camera.
    LaunchedEffect(Unit) { if (!granted) granted = askForAccess() }
    if (granted) {
        App()
    } else {
        PermissionNeeded(onAsk = {
            // iOS asks only once; after a refusal the switch is in Settings.
            NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let {
                UIApplication.sharedApplication.openURL(it, options = emptyMap<Any?, Any>(), completionHandler = null)
            }
        })
    }
}

private fun cameraAllowed() = AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) == AVAuthorizationStatusAuthorized

private suspend fun askForAccess(): Boolean {
    if (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) == AVAuthorizationStatusNotDetermined) {
        suspendCoroutine { done -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { done.resume(Unit) } }
    }
    // Videos with sound need the microphone; without it the camera still works and sound stays off.
    if (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeAudio) == AVAuthorizationStatusNotDetermined) {
        suspendCoroutine { done -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeAudio) { done.resume(Unit) } }
    }
    // Photos and videos go to the library, which needs add-only access.
    suspendCoroutine { done -> PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { done.resume(Unit) } }
    return cameraAllowed()
}
