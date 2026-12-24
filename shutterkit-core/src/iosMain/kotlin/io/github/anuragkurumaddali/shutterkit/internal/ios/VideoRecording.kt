// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.ios

import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendException
import io.github.anuragkurumaddali.shutterkit.internal.backend.FailureReason
import platform.AVFoundation.AVErrorDiskFull

/**
 * Why a finished recording can't be kept, or null when it can. AVFoundation reports an error whenever a recording
 * ends other than by being stopped, the app going to the background included, and says separately whether the file
 * still plays; a file that plays is kept whatever the error.
 */
internal fun recordingFailure(code: Long?, playable: Boolean, message: String?): BackendException? = when {
    code == null || playable -> null
    code == AVErrorDiskFull -> BackendException(FailureReason.STORAGE, message ?: "There's no space left for the video")
    else -> BackendException(FailureReason.PLATFORM, message ?: "The video couldn't be recorded")
}

/** A camera format as far as choosing one to record with goes. */
internal data class VideoFormat(val width: Int, val height: Int, val maxFps: Double)

/**
 * Index of the format to record with: the largest 4:3 one, like photos and the preview (ADR 0010), that runs at
 * video frame rates and is no bigger than 1920x1440. Larger 4:3 formats are photo formats that record slowly, if
 * at all. Null when the camera has no such format.
 */
internal fun recordingFormat(formats: List<VideoFormat>): Int? = formats.withIndex()
    .filter { (_, f) -> f.width * 3 == f.height * 4 && f.width <= MAX_VIDEO_WIDTH && f.maxFps >= MIN_VIDEO_FPS }
    .maxByOrNull { (_, f) -> f.width * f.height }
    ?.index

private const val MAX_VIDEO_WIDTH = 1920
private const val MIN_VIDEO_FPS = 30.0
