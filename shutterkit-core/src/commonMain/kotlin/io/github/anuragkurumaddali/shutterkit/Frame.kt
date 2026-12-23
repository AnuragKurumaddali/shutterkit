// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit

/**
 * One camera frame handed to a [FrameAnalyzer].
 *
 * The pixels are upright and unmirrored for every lens, so what you find in them lines up with [NormalizedPoint].
 * A frame is only valid inside [FrameAnalyzer.analyze]: its buffer is reused for the next frame.
 */
public class Frame internal constructor(rgba: ByteArray) {
    internal var buffer: ByteArray = rgba
    internal var frameWidth: Int = 0
    internal var frameHeight: Int = 0
    internal var timestamp: Long = 0
    internal var frameLens: Lens = Lens(Facing.BACK)
    internal var image: Any? = null

    /** Width of the upright frame in pixels. */
    public val width: Int get() = frameWidth

    /** Height of the upright frame in pixels. */
    public val height: Int get() = frameHeight

    /**
     * Pixels as RGBA_8888, row by row from the top left, `width * height * 4` bytes.
     * Reused for the next frame: copy it if you need it after [FrameAnalyzer.analyze] returns.
     */
    public val rgba: ByteArray get() = buffer

    /** When the frame was captured, in nanoseconds on the platform's monotonic camera clock. */
    public val timestampNanos: Long get() = timestamp

    /** The lens that captured the frame. */
    public val lens: Lens get() = frameLens

    internal fun set(width: Int, height: Int, timestampNanos: Long, lens: Lens, image: Any?) {
        frameWidth = width
        frameHeight = height
        timestamp = timestampNanos
        frameLens = lens
        this.image = image
    }
}

/**
 * The platform's own image behind a [Frame]: `androidx.camera.core.ImageProxy` on Android, `CVPixelBufferRef` on iOS.
 *
 * Some ML libraries take this directly and skip a copy. It is only valid inside [FrameAnalyzer.analyze] and ties your
 * code to one platform, so prefer [Frame.rgba] unless the copy matters.
 */
@DelicateShutterKitApi
public expect class PlatformImage

/**
 * The platform image behind this frame. Only valid inside [FrameAnalyzer.analyze].
 *
 * @throws IllegalStateException for frames that didn't come from a camera, such as test frames.
 */
@DelicateShutterKitApi
public val Frame.platformImage: PlatformImage
    get() = platformImageOf(checkNotNull(image) { "This frame has no platform image; it didn't come from a camera." })

@OptIn(DelicateShutterKitApi::class)
internal expect fun platformImageOf(image: Any): PlatformImage

/** Receives camera frames. See [CameraSession.setFrameAnalyzer]. */
public fun interface FrameAnalyzer {
    /**
     * Called on the session's analysis thread, never the main thread, one frame at a time. Frames that arrive
     * while this is still running are dropped.
     */
    public fun analyze(frame: Frame)
}
