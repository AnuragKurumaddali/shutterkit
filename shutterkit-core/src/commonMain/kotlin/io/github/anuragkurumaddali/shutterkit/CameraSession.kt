// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

import io.github.anuragkurumaddali.shutterkit.internal.backend.createCameraBackend
import io.github.anuragkurumaddali.shutterkit.internal.session.DefaultCameraSession
import kotlinx.coroutines.flow.StateFlow

/**
 * Opens a camera session straight away.
 *
 * On Android the session follows the `LifecycleOwner` in [context]: the camera is released when it stops and
 * opened again when it starts. Close the session with [CameraSession.close] when you are done with it.
 */
public fun CameraSession(context: CameraContext, config: CameraConfig = CameraConfig()): CameraSession =
    DefaultCameraSession(createCameraBackend(context, config.logger), config)

/**
 * A running camera.
 *
 * Every function can be called from any thread and returns without blocking. Setters are queued and applied in
 * the order they were called. Setters called before the session is [CameraState.Ready] are remembered and applied
 * once it is. After [close], setters do nothing.
 */
public interface CameraSession {
    /** Where the session is in its life. Conflated: collectors see the latest state. */
    public val state: StateFlow<CameraState>

    /**
     * The capture mode really in use, which falls back to [CaptureMode.AUTO] on a lens that lacks the one asked for.
     * A recording may run on the plain camera without the mode's processing; see [startRecording].
     */
    public val mode: StateFlow<CaptureMode>

    /**
     * Switches to [lens]. The state goes through [CameraState.Opening] to [CameraState.Ready] again.
     * A lens the phone doesn't have gives [CameraState.Failed] with [CameraError.Unsupported], so check
     * [CameraCapabilities.lenses] first. Also retries after [CameraState.Failed].
     */
    public fun setLens(lens: Lens)

    /**
     * Asks for a capture mode.
     *
     * @return false, changing nothing, if the current lens doesn't support [mode] or the session is closed.
     *   Before the session is ready the mode is remembered and true is returned; [mode] shows what was applied.
     */
    public fun setMode(mode: CaptureMode): Boolean

    /** Sets the zoom ratio, clamped to [CameraCapabilities.zoomRange]. */
    public fun setZoom(ratio: Float)

    /** Sets the flash for photos. A mode the lens doesn't list in [CameraCapabilities.flashModes] acts as off. */
    public fun setFlash(mode: FlashMode)

    /** Turns the torch on or off. Does nothing on a lens without [CameraCapabilities.hasTorch]. */
    public fun setTorch(on: Boolean)

    /**
     * Sets exposure compensation in EV, clamped to [CameraCapabilities.exposureRangeEv] and rounded to the
     * nearest [CameraCapabilities.exposureStepEv].
     */
    public fun setExposureCompensation(ev: Float)

    /**
     * Focuses and meters on [point], or goes back to the camera's own choice when it is null.
     * Cleared when the lens changes, since the point belongs to the old lens's image.
     *
     * @throws IllegalArgumentException if a coordinate is outside 0..1.
     */
    public fun setFocusPoint(point: NormalizedPoint?)

    /**
     * Locks or unlocks auto exposure and auto white balance together. Each lock only applies where
     * [CameraCapabilities.supportsExposureLock] or [CameraCapabilities.supportsWhiteBalanceLock] says so.
     */
    public fun setExposureAndWhiteBalanceLock(locked: Boolean)

    /**
     * Starts handing frames to [analyzer], or stops when it is null.
     *
     * Frames arrive upright and unmirrored, scaled so their long side is [longSide] pixels, on one analysis thread.
     * If [analyzer] is still busy when a frame is ready, that frame is dropped.
     * Changing [longSide] restarts the camera streams, so the state passes through [CameraState.Opening] again.
     * No frames arrive while a recording runs; see [startRecording].
     *
     * @param maxFps Most frames per second to deliver. A ceiling, not a promise.
     * @param longSide Length of the frame's long side in pixels.
     * @throws IllegalArgumentException if [maxFps] is outside 1..60 or [longSide] outside 64..4096.
     */
    public fun setFrameAnalyzer(analyzer: FrameAnalyzer?, maxFps: Int = 15, longSide: Int = 640)

    /**
     * Takes a photo. Main-safe and cancellable: cancelled before the photo is written, nothing is saved.
     * Returns [PhotoResult.Failed] with [CameraError.NotReady] before the session is ready and
     * [CameraError.SessionClosed] if the session closes first.
     */
    public suspend fun takePhoto(options: PhotoOptions = PhotoOptions()): PhotoResult

    /**
     * Takes [count] photos one after another as fast as the camera allows, with nothing else in between.
     *
     * @throws IllegalArgumentException if [count] is outside 1..10.
     */
    public suspend fun takeBurst(count: Int, options: PhotoOptions = PhotoOptions()): List<PhotoResult>

    /**
     * Starts recording a video and returns straight away. Stop it with [Recording.stop] to get the result.
     *
     * One recording runs at a time: another one started meanwhile stops with [CameraError.Unsupported].
     * Before the session is ready the result is [CameraError.NotReady], and [CameraError.PermissionDenied] when
     * [VideoOptions.withAudio] is set without the microphone permission. Anything that restarts the camera
     * (a lens or mode change, a new frame size, the app going to the background) stops and saves the recording
     * first, so [Recording.stop] then returns what was recorded up to that point.
     *
     * The video is 4:3 like the preview. The frame analyzer gets no frames while a recording runs, because many
     * cameras can't stream frames and video together. Starting and stopping a recording restarts the camera
     * streams, so the state passes through [CameraState.Opening]. Where a capture mode's processing can't record
     * video (CameraX extensions on Android), the recording and any photo taken during it use the plain camera,
     * while [mode] keeps showing the mode the session goes back to.
     *
     * @throws IllegalArgumentException if [VideoOptions.maxDurationMs] is 0 or less.
     */
    public fun startRecording(options: VideoOptions = VideoOptions()): Recording

    /**
     * Releases the camera and moves to [CameraState.Closed]. A photo still being taken returns
     * [PhotoResult.Failed] with [CameraError.SessionClosed]; a recording is stopped and saved first.
     * Safe to call more than once.
     */
    public fun close()
}
