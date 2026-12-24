// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

import kotlinx.coroutines.flow.StateFlow

/** Where a photo or video is saved. */
public sealed interface SaveLocation {
    /**
     * The phone's gallery: MediaStore on Android, the Photos library on iOS.
     *
     * @property album The album to put it in, or null for the default place. On iOS an album needs full photo library
     *   access; with add-only access the photo is saved to the library without it.
     */
    public data class Gallery(val album: String? = null) : SaveLocation

    /**
     * A directory the app can write to. ShutterKit picks the file name.
     *
     * @property path Absolute path of the directory.
     */
    public data class Directory(val path: String) : SaveLocation
}

/**
 * How [CameraSession.takePhoto] saves a photo.
 *
 * @property saveTo Where the photo goes.
 * @property mirrorFrontCamera Save front camera photos mirrored, the way the preview shows them. Off by default,
 *   so text in the photo reads the right way round.
 * @property keepMetadata Keep EXIF metadata such as the time and camera model. Orientation is always kept.
 */
public data class PhotoOptions(
    val saveTo: SaveLocation = SaveLocation.Gallery(),
    val mirrorFrontCamera: Boolean = false,
    val keepMetadata: Boolean = true,
)

/** The outcome of taking a photo. */
public sealed interface PhotoResult {
    /**
     * The photo was written.
     *
     * @property uri Where it was written: a `content://` or `file://` URI on Android; on iOS, `ph://` followed by the
     *   Photos asset's local identifier, or a `file://` URI.
     * @property width Width of the upright photo in pixels.
     * @property height Height of the upright photo in pixels.
     */
    public data class Saved(val uri: String, val width: Int, val height: Int) : PhotoResult

    /**
     * Nothing was saved.
     *
     * @property error Why.
     */
    public data class Failed(val error: CameraError) : PhotoResult
}

/**
 * How [CameraSession.startRecording] records a video.
 *
 * @property saveTo Where the video goes.
 * @property withAudio Record sound too. Needs the microphone permission.
 * @property maxDurationMs Stop on its own after this long, or null for no limit.
 */
public data class VideoOptions(
    val saveTo: SaveLocation = SaveLocation.Gallery(),
    val withAudio: Boolean = false,
    val maxDurationMs: Long? = null,
)

/** The outcome of a recording. */
public sealed interface VideoResult {
    /**
     * The video was written.
     *
     * @property uri Where it was written.
     * @property durationMs Length of the video.
     */
    public data class Saved(val uri: String, val durationMs: Long) : VideoResult

    /**
     * Nothing was saved.
     *
     * @property error Why.
     */
    public data class Failed(val error: CameraError) : VideoResult
}

/** A video being recorded. */
public interface Recording {
    /** Time recorded so far, not counting pauses. */
    public val elapsedMs: StateFlow<Long>

    /**
     * Pauses the recording. Does nothing if it is already paused or stopped. On iOS it needs iOS 18; before that
     * the recording carries on and a warning is logged.
     */
    public fun pause()

    /** Carries on after [pause]. Does nothing if it isn't paused. */
    public fun resume()

    /** Stops recording and returns once the video is saved. Calling it again returns the same result. */
    public suspend fun stop(): VideoResult
}
