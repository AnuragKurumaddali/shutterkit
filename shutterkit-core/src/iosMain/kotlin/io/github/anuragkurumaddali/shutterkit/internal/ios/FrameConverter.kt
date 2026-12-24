// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)

package io.github.anuragkurumaddali.shutterkit.internal.ios

import io.github.anuragkurumaddali.shutterkit.Frame
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.internal.policy.uprightSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.get
import kotlinx.cinterop.reinterpret
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferGetHeight
import platform.CoreVideo.CVPixelBufferGetWidth
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferLock_ReadOnly
import kotlin.experimental.ExperimentalNativeApi

/**
 * Turns BGRA sensor buffers upright, swaps them to RGBA and scales them, nearest neighbour, into one reused [Frame].
 * Allocates nothing per frame; buffers and tables are rebuilt only when the stream or the requested size changes.
 * Used from the analysis queue only.
 */
internal class FrameConverter {
    private var frame = Frame(ByteArray(0))
    internal var columns = IntArray(0)
        private set
    internal var rows = IntArray(0)
        private set

    // What the tables were built for. They change only when the camera stream or the requested size does.
    private var key = IntArray(5) { -1 }
    private var width = 0
    private var height = 0

    /** [rotation] is how far, in degrees clockwise, [buffer] has to be turned to be upright. */
    fun convert(buffer: CVPixelBufferRef, rotation: Int, timestampNanos: Long, lens: Lens, longSide: Int): Frame {
        CVPixelBufferLockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
        try {
            val sw = CVPixelBufferGetWidth(buffer).toInt()
            val sh = CVPixelBufferGetHeight(buffer).toInt()
            // BGRA rows are always whole pixels, so the buffer can be read as one int per pixel.
            val stride = CVPixelBufferGetBytesPerRow(buffer).toInt() / 4
            val turn = rotation.mod(360)
            if (!matches(sw, sh, stride, turn, longSide)) rebuild(sw, sh, stride, turn, longSide)
            val src = CVPixelBufferGetBaseAddress(buffer)?.reinterpret<IntVar>() ?: return frame
            val out = frame.rgba
            var i = 0
            for (y in 0 until height) {
                val row = rows[y]
                for (x in 0 until width) {
                    // Little-endian BGRA reads as 0xAARRGGBB; swapping the outer bytes gives RGBA in memory.
                    val p = src[row + columns[x]]
                    out.setIntAt(i, (p and 0xFF00FF00.toInt()) or ((p shr 16) and 0xFF) or ((p and 0xFF) shl 16))
                    i += 4
                }
            }
        } finally {
            CVPixelBufferUnlockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
        }
        frame.set(width, height, timestampNanos, lens, buffer)
        return frame
    }

    private fun matches(sw: Int, sh: Int, stride: Int, rotation: Int, longSide: Int) =
        key[0] == sw && key[1] == sh && key[2] == stride && key[3] == rotation && key[4] == longSide

    private fun rebuild(sw: Int, sh: Int, stride: Int, rotation: Int, longSide: Int) {
        key = intArrayOf(sw, sh, stride, rotation, longSide)
        val size = uprightSize(sw, sh, rotation, longSide)
        width = size.first
        height = size.second
        if (frame.rgba.size != width * height * 4) frame = Frame(ByteArray(width * height * 4))
        columns = IntArray(width)
        rows = IntArray(height)
        // Each output pixel reads source pixel columns[x] + rows[y]. Turned buffers swap which output axis walks
        // the source rows; 180 and 270 walk them backwards.
        when (rotation) {
            90 -> {
                for (x in 0 until width) columns[x] = (sh - 1 - x * sh / width) * stride
                for (y in 0 until height) rows[y] = y * sw / height
            }
            180 -> {
                for (x in 0 until width) columns[x] = sw - 1 - x * sw / width
                for (y in 0 until height) rows[y] = (sh - 1 - y * sh / height) * stride
            }
            270 -> {
                for (x in 0 until width) columns[x] = (x * sh / width) * stride
                for (y in 0 until height) rows[y] = sw - 1 - y * sw / height
            }
            else -> {
                for (x in 0 until width) columns[x] = x * sw / width
                for (y in 0 until height) rows[y] = (y * sh / height) * stride
            }
        }
    }
}
