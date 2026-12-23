// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.testing

import io.github.anuragkurumaddali.shutterkit.CameraError
import io.github.anuragkurumaddali.shutterkit.CameraState
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class FakeCameraSessionTest {
    @Test
    fun recordsCallsAndAnswersCaptures() = runTest {
        val session = FakeCameraSession()
        assertEquals(CameraState.Ready(Lens(Facing.BACK), FakeCameraSession.defaultCapabilities), session.state.value)
        session.setZoom(2f)
        assertFalse(session.setMode(CaptureMode.NIGHT))
        assertIs<PhotoResult.Saved>(session.takePhoto())
        assertEquals(listOf("setZoom(2.0)", "setMode(NIGHT)", "takePhoto"), session.calls)
    }

    @Test
    fun emitFrame_reachesTheAnalyzer_untilClosed() = runTest {
        val session = FakeCameraSession()
        val seen = mutableListOf<Int>()
        session.setFrameAnalyzer({ frame -> seen += frame.rgba[0].toInt() and 0xFF })
        session.emitFrame(testFrame(2, 2) { _, _ -> 0x112233 })
        session.close()
        session.emitFrame(testFrame(2, 2) { _, _ -> 0x445566 })
        assertEquals(listOf(0x11), seen)
        assertEquals(PhotoResult.Failed(CameraError.SessionClosed), session.takePhoto())
    }

    @Test
    fun fail_makesCapturesFailNotReady() = runTest {
        val session = FakeCameraSession()
        session.fail(CameraError.CameraInUse)
        assertEquals(CameraState.Failed(CameraError.CameraInUse), session.state.value)
        assertEquals(PhotoResult.Failed(CameraError.NotReady), session.takePhoto())
    }

    @Test
    fun testFrame_writesOpaqueRgbaRowByRow() {
        val frame = testFrame(3, 2) { x, y -> if (x == 2 && y == 1) 0xAABBCC else 0 }
        assertEquals(3, frame.width)
        assertEquals(2, frame.height)
        val last = frame.rgba.takeLast(4).map { it.toInt() and 0xFF }
        assertEquals(listOf(0xAA, 0xBB, 0xCC, 0xFF), last)
    }
}
