// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.backend

import io.github.anuragkurumaddali.shutterkit.CameraCapabilities
import io.github.anuragkurumaddali.shutterkit.CameraContext
import io.github.anuragkurumaddali.shutterkit.CaptureMode
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.FlashMode
import io.github.anuragkurumaddali.shutterkit.FrameAnalyzer
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.SaveLocation
import io.github.anuragkurumaddali.shutterkit.ShutterKitLogger
import io.github.anuragkurumaddali.shutterkit.VideoResult
import io.github.anuragkurumaddali.shutterkit.internal.policy.FrameThrottle

/**
 * What the session engine needs from a platform. Values arrive already validated, clamped and rounded;
 * an implementation only translates them to CameraX or AVFoundation and reports what happened.
 *
 * Failures are thrown as [BackendException] so the engine can turn them into a CameraError.
 * Calls come from the session's serial queue, one at a time.
 */
internal interface CameraBackend {
    /** Display rotation, in degrees (0, 90, 180, 270), that frames and photos are upright for right now. */
    val deviceRotationDegrees: Int

    /** Called once, before anything else, with the sink for events the platform raises on its own. */
    fun attach(events: (BackendEvent) -> Unit)

    suspend fun cameras(): List<CameraDescriptor>

    /**
     * Opens the camera with [id] in place of any open one, applying [mode] as [setMode] would; [lens] is what
     * frames from it are labelled with. Returns its capabilities with empty lens and mode lists, since the engine
     * fills those in. [BackendEvent.Open] follows once the camera is running.
     */
    suspend fun open(id: String, lens: Lens, mode: CaptureMode?): CameraCapabilities

    /** Releases the camera for good. */
    suspend fun close()

    /**
     * Applies the platform's processing for [mode], which is one the open camera's [CameraDescriptor.modes]
     * offers or [CaptureMode.NATURAL]. Null is the plain camera with no processing. May restart the camera,
     * in which case [BackendEvent.Opening] and [BackendEvent.Open] follow.
     */
    suspend fun setMode(mode: CaptureMode?)

    suspend fun setZoom(ratio: Float)

    suspend fun setFlash(mode: FlashMode)

    suspend fun setTorch(on: Boolean)

    suspend fun setExposureCompensation(ev: Float)

    /** [point] is in the upright, unmirrored image, as frames are. */
    suspend fun setFocusPoint(point: NormalizedPoint?)

    suspend fun setLocks(exposure: Boolean, whiteBalance: Boolean)

    suspend fun setFrameAnalysis(request: FrameRequest?)

    suspend fun setPreview(surface: PreviewSurface?)

    suspend fun takePhoto(request: PhotoRequest): PhotoResult.Saved

    /**
     * Starts recording on the open camera and returns once it has started. [events] gets the time recorded so far,
     * not counting pauses, and then exactly one [RecordingEvent.Finished] or [RecordingEvent.Failed], from any
     * thread, including when the platform ends the recording on its own. Only one recording runs at a time.
     */
    suspend fun startRecording(request: VideoRequest, events: (RecordingEvent) -> Unit): Unit =
        throw BackendException(FailureReason.UNSUPPORTED, "Video recording")

    suspend fun pauseRecording() = Unit

    suspend fun resumeRecording() = Unit

    /** Stops the recording and returns once its outcome has been reported. Does nothing when none is running. */
    suspend fun stopRecording() = Unit
}

/**
 * One camera the platform exposes. [modes] are the capture modes it has its own processing for, usable together
 * with every stream ShutterKit binds; [CaptureMode.AUTO] there means the platform's automatic processing.
 */
internal data class CameraDescriptor(
    val id: String,
    val facing: Facing,
    val intrinsicZoom: Float,
    val modes: Set<CaptureMode> = emptySet(),
)

internal sealed interface BackendEvent {
    /** The camera is (re)opening, for example after the lifecycle stopped it. */
    data object Opening : BackendEvent

    data object Open : BackendEvent

    data class Failed(val failure: BackendException) : BackendEvent

    /** The app came back to the foreground; a failed session should try again. */
    data object Restarted : BackendEvent
}

internal enum class FailureReason { PERMISSION_DENIED, NO_CAMERA, CAMERA_IN_USE, UNSUPPORTED, STORAGE, PLATFORM }

internal class BackendException(
    val reason: FailureReason,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

internal class VideoRequest(val saveTo: SaveLocation, val withAudio: Boolean)

internal sealed interface RecordingEvent {
    data class Progress(val elapsedMs: Long) : RecordingEvent

    data class Finished(val video: VideoResult.Saved) : RecordingEvent

    data class Failed(val failure: BackendException) : RecordingEvent
}

internal class PhotoRequest(val saveTo: SaveLocation, val mirror: Boolean, val keepMetadata: Boolean)

/** Frames the backend should convert and hand over. It asks [throttle] before converting each one. */
internal class FrameRequest(val analyzer: FrameAnalyzer, val throttle: FrameThrottle, val longSide: Int)

internal expect fun createCameraBackend(context: CameraContext, logger: ShutterKitLogger): CameraBackend
