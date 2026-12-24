// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.ios

import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.internal.policy.uprightToSource
import platform.AVFoundation.AVCaptureVideoOrientationLandscapeLeft
import platform.AVFoundation.AVCaptureVideoOrientationLandscapeRight
import platform.AVFoundation.AVCaptureVideoOrientationPortrait
import platform.AVFoundation.AVCaptureVideoOrientationPortraitUpsideDown
import platform.UIKit.UIDeviceOrientation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OrientationTest {
    @Test
    fun orientation_followsTheDevice() {
        val cases = listOf(
            Case(UIDeviceOrientation.UIDeviceOrientationPortrait, rotation = 0, sensor = 90, capture = AVCaptureVideoOrientationPortrait),
            Case(UIDeviceOrientation.UIDeviceOrientationLandscapeLeft, 90, 0, AVCaptureVideoOrientationLandscapeRight),
            Case(UIDeviceOrientation.UIDeviceOrientationPortraitUpsideDown, 180, 270, AVCaptureVideoOrientationPortraitUpsideDown),
            Case(UIDeviceOrientation.UIDeviceOrientationLandscapeRight, 270, 180, AVCaptureVideoOrientationLandscapeLeft),
        )
        for (case in cases) {
            assertEquals(case.rotation, deviceRotationFor(case.device), "rotation for ${case.device}")
            assertEquals(case.sensor, sensorRotation(case.rotation), "sensor rotation at ${case.rotation}")
            assertEquals(case.capture, videoOrientationFor(case.rotation), "capture orientation at ${case.rotation}")
        }
        assertNull(deviceRotationFor(UIDeviceOrientation.UIDeviceOrientationFaceUp))
        assertNull(deviceRotationFor(UIDeviceOrientation.UIDeviceOrientationUnknown))
    }

    @Test
    fun focusPoint_mapsToSensorForAllRotations() {
        // AVFoundation's point of interest is in the sensor's own frame: the phone sideways, top on the left, (0, 0)
        // top left. The top left of an upright portrait image is the bottom left of that frame.
        val topLeft = NormalizedPoint(0f, 0f)
        assertEquals(NormalizedPoint(0f, 1f), uprightToSource(topLeft, sensorRotation(0)))
        assertEquals(NormalizedPoint(0f, 0f), uprightToSource(topLeft, sensorRotation(90)))
        assertEquals(NormalizedPoint(1f, 0f), uprightToSource(topLeft, sensorRotation(180)))
        assertEquals(NormalizedPoint(1f, 1f), uprightToSource(topLeft, sensorRotation(270)))
    }

    private data class Case(val device: UIDeviceOrientation, val rotation: Int, val sensor: Int, val capture: Long)
}
