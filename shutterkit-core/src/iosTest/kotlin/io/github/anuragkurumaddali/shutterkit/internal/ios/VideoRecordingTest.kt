// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.ios

import io.github.anuragkurumaddali.shutterkit.CameraError
import io.github.anuragkurumaddali.shutterkit.internal.policy.cameraErrorFor
import platform.AVFoundation.AVErrorDiskFull
import platform.AVFoundation.AVErrorMaximumDurationReached
import platform.AVFoundation.AVErrorSessionWasInterrupted
import platform.AVFoundation.AVErrorUnknown
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class VideoRecordingTest {
    @Test
    fun playableRecording_isKeptEvenWithAnError() {
        assertNull(recordingFailure(code = null, playable = false, message = null))
        // The app going to the background or the disk filling up ends the recording, but the file plays.
        assertNull(recordingFailure(AVErrorSessionWasInterrupted, playable = true, message = "Interrupted"))
        assertNull(recordingFailure(AVErrorDiskFull, playable = true, message = "Disk full"))
        assertNull(recordingFailure(AVErrorMaximumDurationReached, playable = true, message = "Too long"))
    }

    @Test
    fun unplayableRecording_failsWithItsReason() {
        assertEquals(CameraError.StorageFailed("Disk full"), cameraErrorFor(assertNotNull(recordingFailure(AVErrorDiskFull, playable = false, message = "Disk full"))))
        assertEquals(
            CameraError.Platform("The recording stopped"),
            cameraErrorFor(assertNotNull(recordingFailure(AVErrorUnknown, playable = false, message = "The recording stopped"))),
        )
        assertIs<CameraError.Platform>(cameraErrorFor(assertNotNull(recordingFailure(AVErrorUnknown, playable = false, message = null))))
    }

    @Test
    fun recordingFormat_isTheLargestFourByThreeVideoFormatUpTo1440p() {
        val formats = listOf(
            VideoFormat(4032, 3024, maxFps = 30.0),
            VideoFormat(640, 480, maxFps = 30.0),
            VideoFormat(1920, 1080, maxFps = 60.0),
            VideoFormat(1920, 1440, maxFps = 30.0),
            VideoFormat(1440, 1080, maxFps = 60.0),
        )
        assertEquals(3, recordingFormat(formats))
    }

    @Test
    fun recordingFormat_skipsFormatsTooSlowForVideo() {
        val formats = listOf(VideoFormat(1920, 1440, maxFps = 15.0), VideoFormat(1440, 1080, maxFps = 30.0))
        assertEquals(1, recordingFormat(formats))
    }

    @Test
    fun recordingFormat_isNullWithoutAFourByThreeVideoFormat() {
        assertNull(recordingFormat(listOf(VideoFormat(1920, 1080, maxFps = 60.0), VideoFormat(4032, 3024, maxFps = 30.0))))
    }
}
