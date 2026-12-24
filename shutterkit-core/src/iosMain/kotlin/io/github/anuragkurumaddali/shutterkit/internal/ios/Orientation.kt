// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.ios

import platform.AVFoundation.AVCaptureVideoOrientation
import platform.AVFoundation.AVCaptureVideoOrientationLandscapeLeft
import platform.AVFoundation.AVCaptureVideoOrientationLandscapeRight
import platform.AVFoundation.AVCaptureVideoOrientationPortrait
import platform.AVFoundation.AVCaptureVideoOrientationPortraitUpsideDown
import platform.UIKit.UIDeviceOrientation

/**
 * The display rotation, as the engine counts it (degrees the phone is turned anticlockwise from upright), for a
 * physical orientation. Null when the phone lies flat or the reading is unknown, so the last one is kept.
 */
internal fun deviceRotationFor(orientation: UIDeviceOrientation): Int? = when (orientation) {
    UIDeviceOrientation.UIDeviceOrientationPortrait -> 0
    // Landscape left has the home button on the right: the phone was turned anticlockwise, its top to the left.
    UIDeviceOrientation.UIDeviceOrientationLandscapeLeft -> 90
    UIDeviceOrientation.UIDeviceOrientationPortraitUpsideDown -> 180
    UIDeviceOrientation.UIDeviceOrientationLandscapeRight -> 270
    else -> null
}

/**
 * How far, in degrees clockwise, sensor buffers have to be turned to be upright. With mirroring off, both lenses
 * deliver them as the phone sees the scene when held sideways with the top on the left, whatever way it is held.
 */
internal fun sensorRotation(deviceRotation: Int): Int = (90 - deviceRotation).mod(360)

/** The capture orientation that makes photos upright for [deviceRotation]. */
internal fun videoOrientationFor(deviceRotation: Int): AVCaptureVideoOrientation = when (deviceRotation.mod(360)) {
    90 -> AVCaptureVideoOrientationLandscapeRight
    180 -> AVCaptureVideoOrientationPortraitUpsideDown
    270 -> AVCaptureVideoOrientationLandscapeLeft
    else -> AVCaptureVideoOrientationPortrait
}
