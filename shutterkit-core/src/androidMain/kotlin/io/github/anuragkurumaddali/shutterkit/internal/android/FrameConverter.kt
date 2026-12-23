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
 * Allocates nothing per frame; buffers and tables are rebuilt only when the stream or the requested size changes.
 * Used from the analysis thread only.
 */
internal class FrameConverter {
    private var frame = Frame(ByteArray(0))
    private var pixels: IntBuffer = IntBuffer.allocate(0)
    internal var columns = IntArray(0)
        private set
    internal var rows = IntArray(0)
        private set

    // What the tables were built for. They change only when the camera stream or the requested size does.
    private var key = IntArray(6) { -1 }
    private var width = 0
    private var height = 0

    fun convert(image: ImageProxy, lens: Lens, longSide: Int): Frame {
        val plane = image.planes[0]
        val src = plane.buffer.order(ByteOrder.nativeOrder())
        val rotation = image.imageInfo.rotationDegrees.mod(360)
        if (!matches(image.width, image.height, plane.rowStride, plane.pixelStride, rotation, longSide)) {
            rebuild(image.width, image.height, plane.rowStride, plane.pixelStride, rotation, longSide)
        }
        var i = 0
        for (y in 0 until height) {
            val row = rows[y]
            for (x in 0 until width) pixels.put(i++, src.getInt(row + columns[x]))
        }
        frame.set(width, height, image.imageInfo.timestamp, lens, image)
        return frame
    }

    private fun matches(sw: Int, sh: Int, rowStride: Int, pixelStride: Int, rotation: Int, longSide: Int) =
        key[0] == sw && key[1] == sh && key[2] == rowStride && key[3] == pixelStride && key[4] == rotation &&
            key[5] == longSide

    private fun rebuild(sw: Int, sh: Int, rowStride: Int, pixelStride: Int, rotation: Int, longSide: Int) {
        key = intArrayOf(sw, sh, rowStride, pixelStride, rotation, longSide)
        val size = uprightSize(sw, sh, rotation, longSide)
        width = size.first
        height = size.second
        if (frame.rgba.size != width * height * 4) {
            frame = Frame(ByteArray(width * height * 4))
            // Copying whole pixels as ints in native order moves the four RGBA bytes unchanged, four times faster.
            pixels = ByteBuffer.wrap(frame.rgba).order(ByteOrder.nativeOrder()).asIntBuffer()
        }
        columns = IntArray(width)
        rows = IntArray(height)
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
    }
}
