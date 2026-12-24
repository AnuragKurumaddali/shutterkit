// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.session

import io.github.anuragkurumaddali.shutterkit.CameraConfig
import io.github.anuragkurumaddali.shutterkit.CameraError
import io.github.anuragkurumaddali.shutterkit.CameraState
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.FlashMode
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.LensType
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.PhotoOptions
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.VideoResult
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendEvent
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendException
import io.github.anuragkurumaddali.shutterkit.internal.backend.CameraDescriptor
import io.github.anuragkurumaddali.shutterkit.internal.backend.FailureReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultCameraSessionTest {
    private val backend = FakeBackend()

    private fun TestScope.session(config: CameraConfig = CameraConfig()) =
        DefaultCameraSession(backend, config, StandardTestDispatcher(testScheduler))

    private fun TestScope.readySession(config: CameraConfig = CameraConfig()): DefaultCameraSession {
        val session = session(config)
        advanceUntilIdle()
        assertIs<CameraState.Ready>(session.state.value)
        backend.calls.clear()
        backend.zooms.clear()
        backend.exposures.clear()
        return session
    }

    @Test
    fun exposure_roundsToNearestStepAndClamps() = runTest {
        val session = readySession()
        for (ev in listOf(0.4f, -0.2f, 5f, -9f, 1.9f)) session.setExposureCompensation(ev)
        advanceUntilIdle()
        val expected = listOf(1f / 3, -1f / 3, 2f, -2f, 2f)
        assertEquals(expected.size, backend.exposures.size)
        expected.zip(backend.exposures).forEach { (want, got) -> assertTrue(abs(want - got) < 1e-5f, "$got != $want") }
    }

    @Test
    fun exposure_isZeroOnALensWithoutCompensation() = runTest {
        backend.capabilities = FakeBackend.CAPABILITIES.copy(exposureRangeEv = 0f..0f, exposureStepEv = 0f)
        val session = readySession()
        session.setExposureCompensation(1.5f)
        advanceUntilIdle()
        assertEquals(listOf(0f), backend.exposures)
    }

    @Test
    fun zoom_isClampedToRange() = runTest {
        val session = readySession()
        session.setZoom(0.5f)
        session.setZoom(20f)
        session.setZoom(2.5f)
        advanceUntilIdle()
        assertEquals(listOf(1f, 8f, 2.5f), backend.zooms)
    }

    @Test
    fun setMode_unsupported_returnsFalseAndKeepsMode() = runTest {
        val session = readySession()
        assertFalse(session.setMode(CaptureMode.HDR))
        advanceUntilIdle()
        assertEquals(CaptureMode.AUTO, session.mode.value)

        assertTrue(session.setMode(CaptureMode.NIGHT))
        advanceUntilIdle()
        assertEquals(CaptureMode.NIGHT, session.mode.value)

        assertFalse(session.setMode(CaptureMode.PORTRAIT))
        advanceUntilIdle()
        assertEquals(CaptureMode.NIGHT, session.mode.value)
        assertEquals(listOf("setMode(NIGHT)"), backend.calls)
    }

    @Test
    fun captureModes_listOnlySupported() = runTest {
        backend.cameraList = listOf(
            CameraDescriptor("back", Facing.BACK, 1f, modes = setOf(CaptureMode.HDR, CaptureMode.PORTRAIT)),
            CameraDescriptor("front", Facing.FRONT, 1f),
        )
        val session = readySession()
        val modes = setOf(CaptureMode.AUTO, CaptureMode.NATURAL, CaptureMode.HDR, CaptureMode.PORTRAIT)
        assertEquals(modes, session.capabilities().captureModes)
        assertFalse(session.setMode(CaptureMode.NIGHT))

        session.setLens(FakeBackend.FRONT)
        advanceUntilIdle()
        assertEquals(setOf(CaptureMode.AUTO, CaptureMode.NATURAL), session.capabilities().captureModes)
    }

    @Test
    fun setMode_switchesAndReportsInModeFlow() = runTest {
        backend.cameraList = listOf(CameraDescriptor("back", Facing.BACK, 1f, modes = setOf(CaptureMode.AUTO, CaptureMode.HDR)))
        val session = readySession()
        for (mode in listOf(CaptureMode.HDR, CaptureMode.NATURAL, CaptureMode.AUTO)) {
            assertTrue(session.setMode(mode))
            advanceUntilIdle()
            assertEquals(mode, session.mode.value)
        }
        assertEquals(listOf("setMode(HDR)", "setMode(NATURAL)", "setMode(AUTO)"), backend.calls)
    }

    @Test
    fun autoMode_usesThePlainCamera_whenThePlatformHasNoAutoProcessing() = runTest {
        backend.cameraList = listOf(CameraDescriptor("back", Facing.BACK, 1f, modes = setOf(CaptureMode.NIGHT)))
        val session = readySession()
        assertEquals(listOf<CaptureMode?>(null), backend.openModes)
        assertEquals(CaptureMode.AUTO, session.mode.value)

        session.setMode(CaptureMode.NIGHT)
        session.setMode(CaptureMode.AUTO)
        advanceUntilIdle()
        assertEquals(listOf("setMode(NIGHT)", "setMode(null)"), backend.calls)
        assertEquals(CaptureMode.AUTO, session.mode.value)
    }

    @Test
    fun open_bindsTheRequestedModeStraightAway() = runTest {
        val session = session(CameraConfig(mode = CaptureMode.NIGHT))
        advanceUntilIdle()
        assertEquals(listOf<CaptureMode?>(CaptureMode.NIGHT), backend.openModes)
        assertEquals(CaptureMode.NIGHT, session.mode.value)
        // Switching after Ready would restart a camera that just opened.
        assertFalse(backend.calls.any { it.startsWith("setMode") }, "${backend.calls}")
    }

    @Test
    fun setLens_keepsTheModeOnLensesThatHaveIt() = runTest {
        val session = readySession()
        session.setMode(CaptureMode.NIGHT)
        session.setLens(FakeBackend.FRONT)
        advanceUntilIdle()
        assertEquals(CaptureMode.AUTO, session.mode.value)
        assertEquals(null, backend.openModes.last())

        session.setLens(FakeBackend.BACK)
        advanceUntilIdle()
        assertEquals(CaptureMode.NIGHT, session.mode.value)
        assertEquals(CaptureMode.NIGHT, backend.openModes.last())
    }

    @Test
    fun setMode_failingInTheBackend_failsTheSession() = runTest {
        val session = readySession()
        backend.modeFailure = BackendException(FailureReason.PLATFORM, "rebind failed")
        session.setMode(CaptureMode.NIGHT)
        advanceUntilIdle()
        assertEquals(CameraState.Failed(CameraError.Platform("rebind failed")), session.state.value)
    }

    @Test
    fun setMode_beforeReady_fallsBackToAutoWhenTheLensLacksIt() = runTest {
        val session = session(CameraConfig(mode = CaptureMode.HDR))
        advanceUntilIdle()
        assertEquals(CaptureMode.AUTO, session.mode.value)
    }

    @Test
    fun commands_runInCallOrder() = runTest {
        val session = readySession()
        // A slow first command must not be overtaken by the quick ones queued behind it.
        backend.zoomDelayMs = 500
        session.setZoom(2f)
        session.setFlash(FlashMode.ON)
        session.setTorch(true)
        session.setExposureCompensation(1f)
        advanceUntilIdle()
        assertEquals(listOf("setZoom(2.0)", "setFlash(ON)", "setTorch(true)", "setExposureCompensation(1.0)"), backend.calls)
    }

    @Test
    fun close_isIdempotent() = runTest {
        val session = readySession()
        session.close()
        session.close()
        advanceUntilIdle()
        session.close()
        advanceUntilIdle()
        assertEquals(CameraState.Closed, session.state.value)
        assertEquals(listOf("close"), backend.calls)
    }

    @Test
    fun close_failsPendingCapture() = runTest {
        val session = readySession()
        backend.photoGate = CompletableDeferred()
        val photo = async { session.takePhoto() }
        advanceUntilIdle()
        assertEquals(listOf("takePhoto"), backend.calls)

        session.close()
        advanceUntilIdle()
        assertEquals(PhotoResult.Failed(CameraError.SessionClosed), photo.await())
        assertEquals(listOf("takePhoto", "close"), backend.calls)
    }

    @Test
    fun afterClose_settersDoNothing() = runTest {
        val session = readySession()
        session.close()
        advanceUntilIdle()
        backend.calls.clear()

        session.setLens(FakeBackend.FRONT)
        session.setZoom(2f)
        session.setFlash(FlashMode.ON)
        session.setTorch(true)
        session.setExposureCompensation(1f)
        session.setFocusPoint(NormalizedPoint(0.5f, 0.5f))
        session.setExposureAndWhiteBalanceLock(true)
        session.setFrameAnalyzer({})
        assertFalse(session.setMode(CaptureMode.NIGHT))
        assertEquals(PhotoResult.Failed(CameraError.SessionClosed), session.takePhoto())
        assertEquals(List(2) { PhotoResult.Failed(CameraError.SessionClosed) }, session.takeBurst(2))
        assertEquals(VideoResult.Failed(CameraError.SessionClosed), session.startRecording().stop())
        advanceUntilIdle()

        assertEquals(emptyList(), backend.calls)
        assertEquals(CameraState.Closed, session.state.value)
    }

    @Test
    fun captureBeforeReady_failsNotReady() = runTest {
        backend.openImmediately = false
        val session = session()
        assertEquals(PhotoResult.Failed(CameraError.NotReady), session.takePhoto())
        assertEquals(List(3) { PhotoResult.Failed(CameraError.NotReady) }, session.takeBurst(3))
        assertEquals(CameraState.Opening, session.state.value)
        assertFalse("takePhoto" in backend.calls)
    }

    @Test
    fun settersBeforeReady_areAppliedWhenReady() = runTest {
        backend.openImmediately = false
        val session = session()
        session.setZoom(3f)
        session.setFlash(FlashMode.AUTO)
        session.setTorch(true)
        session.setExposureCompensation(1f)
        session.setExposureAndWhiteBalanceLock(true)
        session.setFocusPoint(NormalizedPoint(0.25f, 0.75f))
        advanceUntilIdle()
        assertEquals(listOf("open(back)"), backend.calls)

        backend.emit(BackendEvent.Open)
        advanceUntilIdle()
        assertIs<CameraState.Ready>(session.state.value)
        assertEquals(
            listOf(
                "open(back)",
                "setZoom(3.0)",
                "setFlash(AUTO)",
                "setTorch(true)",
                "setExposureCompensation(1.0)",
                "setFocusPoint(NormalizedPoint(x=0.25, y=0.75))",
                // The fake lens can lock exposure but not white balance.
                "setLocks(true, false)",
            ),
            backend.calls,
        )
    }

    @Test
    fun backendFailure_mapsToCameraError() = runTest {
        val cases = mapOf(
            BackendException(FailureReason.PERMISSION_DENIED, "no") to CameraError.PermissionDenied,
            BackendException(FailureReason.NO_CAMERA, "none") to CameraError.NoCamera,
            BackendException(FailureReason.CAMERA_IN_USE, "busy") to CameraError.CameraInUse,
            BackendException(FailureReason.UNSUPPORTED, "odd lens") to CameraError.Unsupported("odd lens"),
            BackendException(FailureReason.STORAGE, "full") to CameraError.StorageFailed("full"),
            BackendException(FailureReason.PLATFORM, "driver") to CameraError.Platform("driver"),
            IllegalStateException("boom") to CameraError.Platform("boom"),
        )
        for ((failure, error) in cases) {
            backend.openFailure = failure
            val session = session()
            advanceUntilIdle()
            assertEquals(CameraState.Failed(error), session.state.value)
            session.close()
        }

        backend.openFailure = null
        val session = readySession()
        backend.emit(BackendEvent.Failed(BackendException(FailureReason.CAMERA_IN_USE, "taken")))
        advanceUntilIdle()
        assertEquals(CameraState.Failed(CameraError.CameraInUse), session.state.value)

        backend.emit(BackendEvent.Open)
        advanceUntilIdle()
        assertIs<CameraState.Ready>(session.state.value)
        backend.photoFailure = BackendException(FailureReason.STORAGE, "disk full")
        assertEquals(PhotoResult.Failed(CameraError.StorageFailed("disk full")), session.takePhoto())
    }

    @Test
    fun focusPoint_outsideUnitRange_throws() = runTest {
        val session = readySession()
        for (point in listOf(NormalizedPoint(-0.1f, 0.5f), NormalizedPoint(0.5f, 1.01f), NormalizedPoint(Float.NaN, 0f))) {
            assertFailsWith<IllegalArgumentException> { session.setFocusPoint(point) }
        }
        session.setFocusPoint(NormalizedPoint(0f, 1f))
        session.setFocusPoint(null)
        advanceUntilIdle()
        assertEquals(listOf("setFocusPoint(NormalizedPoint(x=0.0, y=1.0))", "setFocusPoint(null)"), backend.calls)
    }

    @Test
    fun invalidArguments_throw() = runTest {
        val session = readySession()
        assertFailsWith<IllegalArgumentException> { session.takeBurst(0) }
        assertFailsWith<IllegalArgumentException> { session.takeBurst(11) }
        assertFailsWith<IllegalArgumentException> { session.setFrameAnalyzer({}, maxFps = 0) }
        assertFailsWith<IllegalArgumentException> { session.setFrameAnalyzer({}, maxFps = 61) }
        assertFailsWith<IllegalArgumentException> { session.setFrameAnalyzer({}, longSide = 63) }
        assertFailsWith<IllegalArgumentException> { session.setFrameAnalyzer({}, longSide = 4097) }
    }

    @Test
    fun setLens_reopensAndClearsTheFocusPoint() = runTest {
        val session = readySession()
        session.setFocusPoint(NormalizedPoint(0.1f, 0.1f))
        session.setLens(FakeBackend.FRONT)
        advanceUntilIdle()
        assertEquals(CameraState.Ready(FakeBackend.FRONT, session.capabilities()), session.state.value)
        assertTrue("open(front)" in backend.calls)
        assertEquals("setFocusPoint(null)", backend.calls.last { it.startsWith("setFocusPoint") })
    }

    @Test
    fun missingLens_failsUnsupported_andNoCameraAtAll_failsNoCamera() = runTest {
        val session = readySession()
        session.setLens(Lens(Facing.BACK, LensType.TELEPHOTO))
        advanceUntilIdle()
        assertIs<CameraError.Unsupported>((session.state.value as CameraState.Failed).error)

        session.setLens(FakeBackend.BACK)
        advanceUntilIdle()
        assertIs<CameraState.Ready>(session.state.value)
        session.close()

        val empty = DefaultCameraSession(FakeBackend(cameraList = emptyList()), CameraConfig(), StandardTestDispatcher(testScheduler))
        advanceUntilIdle()
        assertEquals(CameraState.Failed(CameraError.NoCamera), empty.state.value)
    }

    @Test
    fun capabilities_listEveryLensAndAlwaysAutoAndNatural() = runTest {
        backend.cameraList = listOf(CameraDescriptor("back", Facing.BACK, 1f), CameraDescriptor("front", Facing.FRONT, 1f))
        val session = readySession()
        val caps = session.capabilities()
        assertEquals(listOf(FakeBackend.BACK, FakeBackend.FRONT), caps.lenses)
        assertEquals(setOf(CaptureMode.AUTO, CaptureMode.NATURAL), caps.captureModes)
    }

    @Test
    fun restart_retriesAFailedSession() = runTest {
        backend.openFailure = BackendException(FailureReason.PERMISSION_DENIED, "no")
        val session = session()
        advanceUntilIdle()
        assertEquals(CameraState.Failed(CameraError.PermissionDenied), session.state.value)

        backend.openFailure = null
        backend.emit(BackendEvent.Restarted)
        advanceUntilIdle()
        assertIs<CameraState.Ready>(session.state.value)
    }

    @Test
    fun lifecycleStop_goesBackToOpening() = runTest {
        val session = readySession()
        backend.emit(BackendEvent.Opening)
        advanceUntilIdle()
        assertEquals(CameraState.Opening, session.state.value)
        backend.emit(BackendEvent.Open)
        advanceUntilIdle()
        assertIs<CameraState.Ready>(session.state.value)
    }

    @Test
    fun photos_areMirroredOnlyForTheFrontLensWhenAsked() = runTest {
        val session = readySession()
        session.takePhoto(PhotoOptions(mirrorFrontCamera = true))
        session.setLens(FakeBackend.FRONT)
        advanceUntilIdle()
        session.takePhoto(PhotoOptions(mirrorFrontCamera = true))
        session.takePhoto(PhotoOptions(mirrorFrontCamera = false))
        assertEquals(listOf(false, true, false), backend.photoRequests.map { it.mirror })
    }

    @Test
    fun burst_takesEveryPhotoInARow() = runTest {
        val session = readySession()
        val gate = CompletableDeferred<Unit>()
        backend.photoGate = gate
        val burst = async { session.takeBurst(3) }
        runCurrent()
        session.setZoom(2f)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(3, burst.await().filterIsInstance<PhotoResult.Saved>().size)
        assertEquals(listOf("takePhoto", "takePhoto", "takePhoto", "setZoom(2.0)"), backend.calls)
    }

    @Test
    fun flashTorchAndLocks_followTheLens() = runTest {
        backend.capabilities = FakeBackend.CAPABILITIES.copy(
            flashModes = setOf(FlashMode.OFF),
            hasTorch = false,
            supportsExposureLock = false,
        )
        val session = readySession()
        session.setFlash(FlashMode.ON)
        session.setTorch(true)
        session.setExposureAndWhiteBalanceLock(true)
        advanceUntilIdle()
        assertEquals(listOf("setFlash(OFF)", "setTorch(false)", "setLocks(false, false)"), backend.calls)
    }

    @Test
    fun frameAnalyzer_isPassedWithItsLimits() = runTest {
        val session = readySession()
        session.setFrameAnalyzer({}, maxFps = 10, longSide = 320)
        advanceUntilIdle()
        assertEquals(320, backend.frameRequest?.longSide)
        session.setFrameAnalyzer(null)
        advanceUntilIdle()
        assertEquals(null, backend.frameRequest)
    }

    private fun DefaultCameraSession.capabilities() = (state.value as CameraState.Ready).capabilities
}
