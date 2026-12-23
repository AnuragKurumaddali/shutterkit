// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalForeignApi::class)

package io.github.anuragkurumaddali.shutterkit.internal.ios

import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.Frame
import io.github.anuragkurumaddali.shutterkit.Lens
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.value
import platform.CoreVideo.CVPixelBufferCreate
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.CVPixelBufferRefVar
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.CoreVideo.kCVReturnSuccess
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class FrameConverterTest {
    /**
     * The scene in front of the phone, as a person would see it: red in the top left corner, green in the top right,
     * blue in the bottom left, grey everywhere else. Telling left from right this way catches a mirrored frame.
     */
    private fun scene(x: Int, y: Int, width: Int, height: Int): Int {
        val left = x < width / 4
        val right = x >= width * 3 / 4
        val top = y < height / 4
        val bottom = y >= height * 3 / 4
        return when {
            top && left -> 0xFF0000
            top && right -> 0x00FF00
            bottom && left -> 0x0000FF
            else -> 0x808080
        }
    }

    @Test
    fun frame_isUprightAndUnmirrored_forBothLenses() {
        // A phone held upright needs the sensor buffer turned 90 degrees; the other angles cover it held sideways
        // or upside down. Both lenses deliver unmirrored buffers in the same orientation once mirroring is off.
        for ((lens, rotation) in listOf(BACK to 90, FRONT to 90, BACK to 0, FRONT to 180, BACK to 270)) {
            val buffer = sensorBuffer(width = 40, height = 30, rotation = rotation)
            try {
                val frame = FrameConverter().convert(buffer, rotation, timestampNanos = 0, lens = lens, longSide = 40)

                val (w, h) = if (rotation % 180 == 90) 30 to 40 else 40 to 30
                assertEquals(w, frame.width, "width at $rotation")
                assertEquals(h, frame.height, "height at $rotation")
                assertEquals(lens, frame.lens)
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        assertEquals(scene(x, y, w, h), rgb(frame, x, y), "pixel ($x, $y) at $rotation for ${lens.facing}")
                        assertEquals(0xFF, frame.rgba[(y * w + x) * 4 + 3].toInt() and 0xFF, "alpha at ($x, $y)")
                    }
                }
            } finally {
                CVPixelBufferRelease(buffer)
            }
        }
    }

    @Test
    fun frame_isScaledToTheLongSide_andTheBufferIsReused() {
        val converter = FrameConverter()
        val source = sensorBuffer(width = 80, height = 60, rotation = 90)
        val flat = sensorBuffer(width = 80, height = 60, rotation = 0)
        try {
            val first = converter.convert(source, 90, timestampNanos = 0, lens = BACK, longSide = 40)
            assertEquals(30, first.width)
            assertEquals(40, first.height)
            assertEquals(30 * 40 * 4, first.rgba.size)
            assertEquals(0xFF0000, rgb(first, 0, 0))
            assertEquals(0x00FF00, rgb(first, 29, 0))
            assertEquals(0x0000FF, rgb(first, 0, 39))

            val buffer = first.rgba
            val columns = converter.columns
            val rows = converter.rows
            val second = converter.convert(source, 90, timestampNanos = 7, lens = BACK, longSide = 40)
            assertSame(buffer, second.rgba)
            assertSame(columns, converter.columns)
            assertSame(rows, converter.rows)
            assertEquals(7L, second.timestampNanos)

            // A new rotation turns the frame round, so the tables are rebuilt; the buffer holds the same pixel count.
            val turned = converter.convert(flat, 0, timestampNanos = 8, lens = BACK, longSide = 40)
            assertNotSame(columns, converter.columns)
            assertSame(buffer, turned.rgba)
            assertEquals(40, turned.width)
            assertEquals(0xFF0000, rgb(turned, 0, 0))
        } finally {
            CVPixelBufferRelease(source)
            CVPixelBufferRelease(flat)
        }
    }

    /**
     * Builds a BGRA buffer, as AVFoundation hands it over, holding [scene] the way the sensor sees it when the buffer
     * must be turned [rotation] degrees clockwise to be upright.
     */
    private fun sensorBuffer(width: Int, height: Int, rotation: Int): CVPixelBufferRef {
        val (uw, uh) = if (rotation % 180 == 90) height to width else width to height
        val buffer = memScoped {
            val out = alloc<CVPixelBufferRefVar>()
            val status = CVPixelBufferCreate(null, width.toULong(), height.toULong(), kCVPixelFormatType_32BGRA, null, out.ptr)
            assertEquals(kCVReturnSuccess, status)
            checkNotNull(out.value)
        }
        CVPixelBufferLockBaseAddress(buffer, 0u)
        val base = checkNotNull(CVPixelBufferGetBaseAddress(buffer)).reinterpret<ByteVar>()
        val rowStride = CVPixelBufferGetBytesPerRow(buffer).toInt()
        assertTrue(rowStride >= width * 4)
        for (sy in 0 until height) {
            for (sx in 0 until width) {
                // Where this sensor pixel ends up once the buffer is turned clockwise by the rotation.
                val (ux, uy) = when (rotation) {
                    90 -> (height - 1 - sy) to sx
                    180 -> (width - 1 - sx) to (height - 1 - sy)
                    270 -> sy to (width - 1 - sx)
                    else -> sx to sy
                }
                write(base, sy * rowStride + sx * 4, scene(ux, uy, uw, uh))
            }
        }
        CVPixelBufferUnlockBaseAddress(buffer, 0u)
        return buffer
    }

    private fun write(base: CPointer<ByteVar>, at: Int, color: Int) {
        base[at] = color.toByte()
        base[at + 1] = (color shr 8).toByte()
        base[at + 2] = (color shr 16).toByte()
        base[at + 3] = 0xFF.toByte()
    }

    private fun rgb(frame: Frame, x: Int, y: Int): Int {
        val i = (y * frame.width + x) * 4
        val b = frame.rgba
        return ((b[i].toInt() and 0xFF) shl 16) or ((b[i + 1].toInt() and 0xFF) shl 8) or (b[i + 2].toInt() and 0xFF)
    }

    private companion object {
        val BACK = Lens(Facing.BACK)
        val FRONT = Lens(Facing.FRONT)
    }
}
