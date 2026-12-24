// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.session

import io.github.anuragkurumaddali.shutterkit.CameraCapabilities
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.FlashMode
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.LensType
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.VideoResult
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendEvent
import io.github.anuragkurumaddali.shutterkit.internal.backend.CameraBackend
import io.github.anuragkurumaddali.shutterkit.internal.backend.CameraDescriptor
import io.github.anuragkurumaddali.shutterkit.internal.backend.FrameRequest
import io.github.anuragkurumaddali.shutterkit.internal.backend.PhotoRequest
import io.github.anuragkurumaddali.shutterkit.internal.backend.PreviewSurface
import io.github.anuragkurumaddali.shutterkit.internal.backend.RecordingEvent
import io.github.anuragkurumaddali.shutterkit.internal.backend.VideoRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

/** Records every call and lets a test decide when the camera opens, fails, or finishes a photo. */
internal class FakeBackend(
    var capabilities: CameraCapabilities = CAPABILITIES,
    var cameraList: List<CameraDescriptor> = listOf(
        CameraDescriptor("back", Facing.BACK, 1f, modes = setOf(CaptureMode.AUTO, CaptureMode.NIGHT)),
        CameraDescriptor("front", Facing.FRONT, 1f),
    ),
    /** Report the camera open as soon as it is bound; off to keep a session in Opening. */
    var openImmediately: Boolean = true,
) : CameraBackend {
    val calls = mutableListOf<String>()
    val zooms = mutableListOf<Float>()
    val exposures = mutableListOf<Float>()
    val photoRequests = mutableListOf<PhotoRequest>()
    val openModes = mutableListOf<CaptureMode?>()
    var frameRequest: FrameRequest? = null
    var openFailure: Throwable? = null
    var photoFailure: Throwable? = null
    var modeFailure: Throwable? = null
    var photoGate: CompletableDeferred<Unit>? = null
    var zoomDelayMs = 0L
    val videoRequests = mutableListOf<VideoRequest>()
    var recordingFailure: Throwable? = null

    /** Holds [stopRecording] back until completed, as a platform finishing the file would. */
    var stopGate: CompletableDeferred<Unit>? = null
    private var recordingEvents: ((RecordingEvent) -> Unit)? = null
    private var recordedMs = 0L
    private var videos = 0
    private var events: (BackendEvent) -> Unit = {}
    private var photos = 0

    override val deviceRotationDegrees: Int = 0

    fun emit(event: BackendEvent) = events(event)

    /** Reports [ms] recorded so far, as the platform does while recording. */
    fun recorded(ms: Long) {
        recordedMs = ms
        recordingEvents?.invoke(RecordingEvent.Progress(ms))
    }

    /** Ends the recording the way the platform does on its own, for example when the app goes to the background. */
    fun endRecording(event: RecordingEvent = saved()) {
        recordingEvents?.invoke(event)
        recordingEvents = null
    }

    override fun attach(events: (BackendEvent) -> Unit) {
        this.events = events
    }

    override suspend fun cameras(): List<CameraDescriptor> = cameraList

    override suspend fun open(id: String, lens: Lens, mode: CaptureMode?): CameraCapabilities {
        calls += "open($id)"
        openModes += mode
        openFailure?.let { throw it }
        if (openImmediately) events(BackendEvent.Open)
        return capabilities
    }

    override suspend fun close() {
        calls += "close"
    }

    override suspend fun setMode(mode: CaptureMode?) {
        calls += "setMode($mode)"
        modeFailure?.let { throw it }
    }

    override suspend fun setZoom(ratio: Float) {
        delay(zoomDelayMs)
        calls += "setZoom($ratio)"
        zooms += ratio
    }

    override suspend fun setFlash(mode: FlashMode) {
        calls += "setFlash($mode)"
    }

    override suspend fun setTorch(on: Boolean) {
        calls += "setTorch($on)"
    }

    override suspend fun setExposureCompensation(ev: Float) {
        calls += "setExposureCompensation($ev)"
        exposures += ev
    }

    override suspend fun setFocusPoint(point: NormalizedPoint?) {
        calls += "setFocusPoint($point)"
    }

    override suspend fun setLocks(exposure: Boolean, whiteBalance: Boolean) {
        calls += "setLocks($exposure, $whiteBalance)"
    }

    override suspend fun setFrameAnalysis(request: FrameRequest?) {
        calls += "setFrameAnalysis"
        frameRequest = request
    }

    override suspend fun setPreview(surface: PreviewSurface?) {
        calls += "setPreview"
    }

    override suspend fun takePhoto(request: PhotoRequest): PhotoResult.Saved {
        calls += "takePhoto"
        photoRequests += request
        photoGate?.await()
        photoFailure?.let { throw it }
        return PhotoResult.Saved("file:///photos/${++photos}.jpg", 4000, 3000)
    }

    override suspend fun startRecording(request: VideoRequest, events: (RecordingEvent) -> Unit) {
        calls += "startRecording"
        videoRequests += request
        recordingFailure?.let { throw it }
        recordedMs = 0
        recordingEvents = events
    }

    override suspend fun pauseRecording() {
        calls += "pauseRecording"
    }

    override suspend fun resumeRecording() {
        calls += "resumeRecording"
    }

    override suspend fun stopRecording() {
        calls += "stopRecording"
        stopGate?.await()
        endRecording()
    }

    private fun saved() = RecordingEvent.Finished(VideoResult.Saved("file:///videos/${++videos}.mp4", recordedMs))

    companion object {
        val CAPABILITIES = CameraCapabilities(
            lenses = emptyList(),
            zoomRange = 1f..8f,
            exposureRangeEv = -2f..2f,
            exposureStepEv = 1f / 3,
            flashModes = FlashMode.entries.toSet(),
            hasTorch = true,
            captureModes = emptySet(),
            supportsExposureLock = true,
            supportsWhiteBalanceLock = false,
        )

        val BACK = Lens(Facing.BACK, LensType.WIDE)
        val FRONT = Lens(Facing.FRONT, LensType.WIDE)
    }
}
