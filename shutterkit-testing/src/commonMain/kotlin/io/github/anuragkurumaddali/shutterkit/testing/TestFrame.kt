// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.testing

import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.Frame
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.internal.newFrame

/**
 * Builds a [Frame] for tests, with each pixel's colour given by [fill] as `0xRRGGBB`. Alpha is always opaque.
 * The frame is labelled as coming from the back lens at timestamp 0 and has no platform image.
 *
 * @throws IllegalArgumentException if [width] or [height] isn't positive.
 */
public fun testFrame(width: Int, height: Int, fill: (x: Int, y: Int) -> Int): Frame {
    require(width > 0 && height > 0) { "Frame size must be positive, was ${width}x$height" }
    val rgba = ByteArray(width * height * 4)
    var i = 0
    for (y in 0 until height) {
        for (x in 0 until width) {
            val color = fill(x, y)
            rgba[i++] = (color shr 16).toByte()
            rgba[i++] = (color shr 8).toByte()
            rgba[i++] = color.toByte()
            rgba[i++] = 0xFF.toByte()
        }
    }
    return newFrame(width, height, rgba, timestampNanos = 0, lens = Lens(Facing.BACK))
}
