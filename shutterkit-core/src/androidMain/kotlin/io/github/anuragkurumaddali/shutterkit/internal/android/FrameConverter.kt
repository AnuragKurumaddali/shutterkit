// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.android

import androidx.camera.core.ImageProxy
import io.github.anuragkurumaddali.shutterkit.Frame
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.internal.policy.uprightSize
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer

/**
 * Turns RGBA_8888 analysis images upright and scales them, nearest neighbour, into one reused [Frame].
 * Allocates only when the output size changes. Used from the analysis thread only.
 */
internal class FrameConverter {
    private var frame = Frame(ByteArray(0))
    private var pixels: IntBuffer = IntBuffer.allocate(0)
    private var columns = IntArray(0)
    private var rows = IntArray(0)

    fun convert(image: ImageProxy, lens: Lens, longSide: Int): Frame {
        val rotation = image.imageInfo.rotationDegrees.mod(360)
        val (width, height) = uprightSize(image.width, image.height, rotation, longSide)
        if (frame.rgba.size != width * height * 4) {
            frame = Frame(ByteArray(width * height * 4))
            // Copying whole pixels as ints in native order moves the four RGBA bytes unchanged, four times faster.
            pixels = ByteBuffer.wrap(frame.rgba).order(ByteOrder.nativeOrder()).asIntBuffer()
        }
        if (columns.size != width) columns = IntArray(width)
        if (rows.size != height) rows = IntArray(height)

        val plane = image.planes[0]
        val src = plane.buffer.order(ByteOrder.nativeOrder())
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val sw = image.width
        val sh = image.height
        // Each output pixel reads source byte offset columns[x] + rows[y]. Turned images swap which output axis
        // walks the source rows; 180 and 270 walk them backwards.
        when (rotation) {
            90 -> {
                for (x in 0 until width) columns[x] = (sh - 1 - x * sh / width) * rowStride
                for (y in 0 until height) rows[y] = (y * sw / height) * pixelStride
            }
            180 -> {
                for (x in 0 until width) columns[x] = (sw - 1 - x * sw / width) * pixelStride
                for (y in 0 until height) rows[y] = (sh - 1 - y * sh / height) * rowStride
            }
            270 -> {
                for (x in 0 until width) columns[x] = (x * sh / width) * rowStride
                for (y in 0 until height) rows[y] = (sw - 1 - y * sw / height) * pixelStride
            }
            else -> {
                for (x in 0 until width) columns[x] = (x * sw / width) * pixelStride
                for (y in 0 until height) rows[y] = (y * sh / height) * rowStride
            }
        }
        var i = 0
        for (y in 0 until height) {
            val row = rows[y]
            for (x in 0 until width) pixels.put(i++, src.getInt(row + columns[x]))
        }
        frame.set(width, height, image.imageInfo.timestamp, lens, image)
        return frame
    }
}
