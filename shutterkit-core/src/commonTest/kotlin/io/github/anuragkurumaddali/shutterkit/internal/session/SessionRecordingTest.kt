// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.session

import io.github.anuragkurumaddali.shutterkit.CameraConfig
import io.github.anuragkurumaddali.shutterkit.CameraError
import io.github.anuragkurumaddali.shutterkit.CameraState
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.SaveLocation
import io.github.anuragkurumaddali.shutterkit.VideoOptions
import io.github.anuragkurumaddali.shutterkit.VideoResult
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendException
import io.github.anuragkurumaddali.shutterkit.internal.backend.FailureReason
import io.github.anuragkurumaddali.shutterkit.internal.backend.RecordingEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SessionRecordingTest {
    private val backend = FakeBackend()

    private fun TestScope.readySession(): DefaultCameraSession {
        val session = DefaultCameraSession(backend, CameraConfig(), StandardTestDispatcher(testScheduler))
        advanceUntilIdle()
        assertIs<CameraState.Ready>(session.state.value)
        backend.calls.clear()
        return session
    }

    @Test
    fun recording_startPauseResumeStop_savesTheVideo() = runTest {
        val session = readySession()
        val recording = session.startRecording(VideoOptions(saveTo = SaveLocation.Directory("/videos"), withAudio = true))
        advanceUntilIdle()
        backend.recorded(1200)
        recording.pause()
        recording.resume()

        assertEquals(VideoResult.Saved("file:///videos/1.mp4", 1200), recording.stop())
        assertEquals(listOf("startRecording", "pauseRecording", "resumeRecording", "stopRecording"), backend.calls)
        val request = backend.videoRequests.single()
        assertEquals(SaveLocation.Directory("/videos"), request.saveTo)
        assertTrue(request.withAudio)
    }

    @Test
    fun recording_reportsTheTimeRecorded() = runTest {
        val session = readySession()
        val recording = session.startRecording()
        advanceUntilIdle()
        assertEquals(0L, recording.elapsedMs.value)
        backend.recorded(400)
        assertEquals(400L, recording.elapsedMs.value)
        backend.recorded(900)
        recording.stop()
        assertEquals(900L, recording.elapsedMs.value)
    }

    @Test
    fun recording_pauseAndResume_onlyActWhenTheyChangeSomething() = runTest {
        val session = readySession()
        val recording = session.startRecording()
        recording.resume()
        recording.pause()
        recording.pause()
        recording.resume()
        recording.resume()
        recording.stop()
        recording.pause()
        recording.resume()
        advanceUntilIdle()
        assertEquals(listOf("startRecording", "pauseRecording", "resumeRecording", "stopRecording"), backend.calls)
    }

    @Test
    fun recording_stopTwice_returnsTheSameResult() = runTest {
        val session = readySession()
        val recording = session.startRecording()
        val first = recording.stop()
        assertIs<VideoResult.Saved>(first)
        assertEquals(first, recording.stop())
        assertEquals(1, backend.calls.count { it == "stopRecording" })
    }

    @Test
    fun recording_reachingMaxDuration_stopsAndSaves() = runTest {
        val session = readySession()
        val recording = session.startRecording(VideoOptions(maxDurationMs = 1000))
        advanceUntilIdle()
        backend.recorded(999)
        advanceUntilIdle()
        assertEquals(listOf("startRecording"), backend.calls)

        backend.recorded(1000)
        backend.recorded(1000)
        advanceUntilIdle()
        assertEquals(listOf("startRecording", "stopRecording"), backend.calls)
        assertEquals(VideoResult.Saved("file:///videos/1.mp4", 1000), recording.stop())
    }

    @Test
    fun recording_maxDurationOfZeroOrLess_throws() = runTest {
        val session = readySession()
        assertFailsWith<IllegalArgumentException> { session.startRecording(VideoOptions(maxDurationMs = 0)) }
        assertFailsWith<IllegalArgumentException> { session.startRecording(VideoOptions(maxDurationMs = -5)) }
    }

    @Test
    fun recording_beforeReady_failsNotReady() = runTest {
        backend.openImmediately = false
        val session = DefaultCameraSession(backend, CameraConfig(), StandardTestDispatcher(testScheduler))
        assertEquals(VideoResult.Failed(CameraError.NotReady), session.startRecording().stop())
        assertTrue("startRecording" !in backend.calls)
    }

    @Test
    fun recording_secondWhileOneIsRunning_fails() = runTest {
        val session = readySession()
        val first = session.startRecording()
        val second = session.startRecording()
        assertIs<CameraError.Unsupported>((second.stop() as VideoResult.Failed).error)
        assertIs<VideoResult.Saved>(first.stop())
        assertEquals(1, backend.calls.count { it == "startRecording" })

        // Once the first is saved, a new one can start.
        assertIs<VideoResult.Saved>(session.startRecording().stop())
    }

    @Test
    fun recording_backendFailure_mapsToCameraError() = runTest {
        val session = readySession()
        backend.recordingFailure = BackendException(FailureReason.PERMISSION_DENIED, "no microphone")
        assertEquals(VideoResult.Failed(CameraError.PermissionDenied), session.startRecording(VideoOptions(withAudio = true)).stop())

        backend.recordingFailure = null
        val recording = session.startRecording()
        advanceUntilIdle()
        backend.endRecording(RecordingEvent.Failed(BackendException(FailureReason.STORAGE, "disk full")))
        assertEquals(VideoResult.Failed(CameraError.StorageFailed("disk full")), recording.stop())
        assertIs<CameraState.Ready>(session.state.value)
    }

    @Test
    fun recording_endingOnItsOwn_isWhatStopReturns() = runTest {
        val session = readySession()
        val recording = session.startRecording()
        advanceUntilIdle()
        backend.recorded(300)
        backend.endRecording()
        assertEquals(VideoResult.Saved("file:///videos/1.mp4", 300), recording.stop())
        assertTrue("stopRecording" !in backend.calls)
    }

    @Test
    fun recording_isStoppedAndSaved_beforeTheCameraRestarts() = runTest {
        val session = readySession()
        val restarts = listOf<Pair<String, () -> Unit>>(
            "setMode(NIGHT)" to { session.setMode(CaptureMode.NIGHT) },
            "setFrameAnalysis" to { session.setFrameAnalyzer({}, longSide = 320) },
            "open(front)" to { session.setLens(FakeBackend.FRONT) },
        )
        for ((restart, call) in restarts) {
            val recording = session.startRecording()
            advanceUntilIdle()
            backend.calls.clear()
            call()
            advanceUntilIdle()
            assertEquals(listOf("stopRecording", restart), backend.calls.take(2), restart)
            assertIs<VideoResult.Saved>(recording.stop(), restart)
        }

        // Settings that don't restart the camera leave the recording alone.
        val recording = session.startRecording()
        advanceUntilIdle()
        backend.calls.clear()
        session.setZoom(2f)
        session.setFrameAnalyzer({}, longSide = 320)
        session.setMode(CaptureMode.AUTO)
        advanceUntilIdle()
        assertTrue("stopRecording" !in backend.calls)
        recording.stop()
    }

    @Test
    fun close_stopsAndSavesActiveRecording() = runTest {
        val session = readySession()
        val recording = session.startRecording()
        advanceUntilIdle()
        backend.recorded(800)
        session.close()
        advanceUntilIdle()
        assertEquals(VideoResult.Saved("file:///videos/1.mp4", 800), recording.stop())
        assertEquals(listOf("startRecording", "stopRecording", "close"), backend.calls)
    }

    @Test
    fun close_whileStopping_stillSaves() = runTest {
        val session = readySession()
        val recording = session.startRecording()
        advanceUntilIdle()
        val gate = CompletableDeferred<Unit>()
        backend.stopGate = gate
        val result = async { recording.stop() }
        advanceUntilIdle()
        session.close()
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()
        assertIs<VideoResult.Saved>(result.await())
        assertEquals("close", backend.calls.last())
    }

    @Test
    fun close_releasesTheCamera_evenIfTheRecordingNeverFinishes() = runTest {
        val session = readySession()
        val recording = session.startRecording()
        advanceUntilIdle()
        backend.stopGate = CompletableDeferred()
        session.close()
        advanceUntilIdle()
        assertEquals(VideoResult.Failed(CameraError.SessionClosed), recording.stop())
        assertEquals("close", backend.calls.last())
    }

    @Test
    fun close_failsARecordingThatHadNotStarted() = runTest {
        val session = readySession()
        val recording = session.startRecording()
        session.close()
        assertEquals(VideoResult.Failed(CameraError.SessionClosed), recording.stop())
        advanceUntilIdle()
        assertEquals(listOf("close"), backend.calls)
    }
}
