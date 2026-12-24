// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.testing

import io.github.anuragkurumaddali.shutterkit.CameraCapabilities
import io.github.anuragkurumaddali.shutterkit.CameraError
import io.github.anuragkurumaddali.shutterkit.CameraSession
import io.github.anuragkurumaddali.shutterkit.CameraState
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.FlashMode
import io.github.anuragkurumaddali.shutterkit.Frame
import io.github.anuragkurumaddali.shutterkit.FrameAnalyzer
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.PhotoOptions
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.Recording
import io.github.anuragkurumaddali.shutterkit.VideoOptions
import io.github.anuragkurumaddali.shutterkit.VideoResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A [CameraSession] without a camera, for testing code that uses one.
 *
 * It starts [CameraState.Ready] on the first lens in [capabilities], records every call in [calls], and answers
 * captures straight away. Drive the analyzer with [emitFrame] and simulate a failure with [fail].
 * Meant for single-threaded tests: unlike a real session, it isn't safe to call from several threads at once.
 *
 * @param capabilities What the fake camera claims it can do.
 */
public class FakeCameraSession(
    private val capabilities: CameraCapabilities = defaultCapabilities,
) : CameraSession {
    private val stateFlow = MutableStateFlow<CameraState>(CameraState.Ready(capabilities.lenses.first(), capabilities))
    private val modeFlow = MutableStateFlow(CaptureMode.AUTO)
    private val recorded = mutableListOf<String>()
    private var analyzer: FrameAnalyzer? = null
    private var photos = 0
    private var closed = false

    /** Every call made on this session, in order, written like `setZoom(2.0)` or `takePhoto`. */
    public val calls: List<String> get() = recorded.toList()

    /** Starts [CameraState.Ready]; changes with [setLens], [fail] and [close]. */
    override val state: StateFlow<CameraState> = stateFlow.asStateFlow()
    /** The last mode [setMode] accepted. */
    override val mode: StateFlow<CaptureMode> = modeFlow.asStateFlow()

    /** Hands [frame] to the current analyzer, as a real session would, unless the session is closed. */
    public fun emitFrame(frame: Frame) {
        if (!closed) analyzer?.analyze(frame)
    }

    /** Moves the session to [CameraState.Failed] with [error]. A later [setLens] makes it ready again. */
    public fun fail(error: CameraError) {
        if (!closed) stateFlow.value = CameraState.Failed(error)
    }

    /** Records the call and becomes ready on [lens], or fails with [CameraError.Unsupported] if it isn't listed. */
    override fun setLens(lens: Lens) {
        record("setLens($lens)")
        if (closed) return
        stateFlow.value = if (lens in capabilities.lenses) {
            CameraState.Ready(lens, capabilities)
        } else {
            CameraState.Failed(CameraError.Unsupported("$lens isn't on this device"))
        }
    }

    /** Records the call; accepts [mode] only if [CameraCapabilities.captureModes] lists it and the session is open. */
    override fun setMode(mode: CaptureMode): Boolean {
        record("setMode($mode)")
        if (closed || mode !in capabilities.captureModes) return false
        modeFlow.value = mode
        return true
    }

    /** Records the call. */
    override fun setZoom(ratio: Float): Unit = record("setZoom($ratio)")

    /** Records the call. */
    override fun setFlash(mode: FlashMode): Unit = record("setFlash($mode)")

    /** Records the call. */
    override fun setTorch(on: Boolean): Unit = record("setTorch($on)")

    /** Records the call. */
    override fun setExposureCompensation(ev: Float): Unit = record("setExposureCompensation($ev)")

    /** Records the call. Throws [IllegalArgumentException] for a point outside 0..1, as a real session does. */
    override fun setFocusPoint(point: NormalizedPoint?) {
        require(point == null || (point.x in 0f..1f && point.y in 0f..1f)) { "NormalizedPoint must be within 0..1" }
        record("setFocusPoint($point)")
    }

    /** Records the call. */
    override fun setExposureAndWhiteBalanceLock(locked: Boolean): Unit = record("setExposureAndWhiteBalanceLock($locked)")

    /** Records the call and keeps [analyzer] for [emitFrame]. Checks its arguments as a real session does. */
    override fun setFrameAnalyzer(analyzer: FrameAnalyzer?, maxFps: Int, longSide: Int) {
        require(maxFps in 1..60) { "maxFps must be within 1..60, was $maxFps" }
        require(longSide in 64..4096) { "longSide must be within 64..4096, was $longSide" }
        record("setFrameAnalyzer(${if (analyzer == null) "null" else "analyzer"}, $maxFps, $longSide)")
        if (!closed) this.analyzer = analyzer
    }

    /** Records the call and returns a fake saved photo, or the failure a real session would give. */
    override suspend fun takePhoto(options: PhotoOptions): PhotoResult {
        record("takePhoto")
        return photo()
    }

    /** Records the call and returns [count] results as [takePhoto] would. */
    override suspend fun takeBurst(count: Int, options: PhotoOptions): List<PhotoResult> {
        require(count in 1..10) { "Burst count must be within 1..10, was $count" }
        record("takeBurst($count)")
        return List(count) { photo() }
    }

    /** Records the call and returns a recording that stops with a fake saved video. Checks its arguments as a real session does. */
    override fun startRecording(options: VideoOptions): Recording {
        options.maxDurationMs?.let { require(it > 0) { "maxDurationMs must be more than 0, was $it" } }
        record("startRecording")
        val result = when (val error = captureError()) {
            null -> VideoResult.Saved("fake://video/1", durationMs = 0)
            else -> VideoResult.Failed(error)
        }
        return FakeRecording(result)
    }

    /** Records the call and moves to [CameraState.Closed]. Frames and captures stop working. */
    override fun close() {
        record("close")
        closed = true
        analyzer = null
        stateFlow.value = CameraState.Closed
    }

    private fun photo(): PhotoResult = when (val error = captureError()) {
        null -> PhotoResult.Saved("fake://photo/${++photos}", width = 4032, height = 3024)
        else -> PhotoResult.Failed(error)
    }

    private fun captureError(): CameraError? = when {
        closed -> CameraError.SessionClosed
        stateFlow.value !is CameraState.Ready -> CameraError.NotReady
        else -> null
    }

    private fun record(call: String) {
        recorded += call
    }

    /** Holds [defaultCapabilities]. */
    public companion object {
        /** A typical phone: a back and a front lens, 1x to 10x zoom, ±2 EV in thirds, flash and torch. */
        public val defaultCapabilities: CameraCapabilities = CameraCapabilities(
            lenses = listOf(Lens(Facing.BACK), Lens(Facing.FRONT)),
            zoomRange = 1f..10f,
            exposureRangeEv = -2f..2f,
            exposureStepEv = 1f / 3,
            flashModes = FlashMode.entries.toSet(),
            hasTorch = true,
            captureModes = setOf(CaptureMode.AUTO, CaptureMode.NATURAL),
            supportsExposureLock = true,
            supportsWhiteBalanceLock = true,
        )
    }
}

private class FakeRecording(private val result: VideoResult) : Recording {
    override val elapsedMs: StateFlow<Long> = MutableStateFlow(0L)

    override fun pause() = Unit

    override fun resume() = Unit

    override suspend fun stop(): VideoResult = result
}
