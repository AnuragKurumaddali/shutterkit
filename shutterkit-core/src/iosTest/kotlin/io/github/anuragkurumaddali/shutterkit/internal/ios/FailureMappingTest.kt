// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.ios

import io.github.anuragkurumaddali.shutterkit.CameraError
import io.github.anuragkurumaddali.shutterkit.internal.policy.cameraErrorFor
import platform.AVFoundation.AVErrorApplicationIsNotAuthorizedToUseDevice
import platform.AVFoundation.AVErrorDeviceNotConnected
import platform.AVFoundation.AVErrorDeviceWasDisconnected
import platform.AVFoundation.AVErrorUnknown
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class FailureMappingTest {
    @Test
    fun noUsableCamera_failsWithNoCamera() {
        // The Simulator lists a stub camera whose session fails with an unknown error before any frame arrives.
        assertEquals(CameraError.NoCamera, cameraErrorFor(runtimeFailure("The operation could not be completed", delivered = false)))
        assertEquals(CameraError.NoCamera, cameraErrorFor(inputFailure(AVErrorDeviceNotConnected, "gone")))
        assertEquals(CameraError.NoCamera, cameraErrorFor(inputFailure(AVErrorDeviceWasDisconnected, "gone")))
    }

    @Test
    fun otherFailures_keepTheirMeaning() {
        assertIs<CameraError.Platform>(cameraErrorFor(runtimeFailure("The camera stopped", delivered = true)))
        assertEquals(CameraError.PermissionDenied, cameraErrorFor(inputFailure(AVErrorApplicationIsNotAuthorizedToUseDevice, null)))
        assertIs<CameraError.Platform>(cameraErrorFor(inputFailure(AVErrorUnknown, null)))
    }
}
