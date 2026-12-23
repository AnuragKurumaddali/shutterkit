// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.android

import android.graphics.Rect
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.camera.core.impl.TagBundle
import androidx.camera.core.impl.utils.ExifData
import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.Frame
import io.github.anuragkurumaddali.shutterkit.Lens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import java.nio.ByteBuffer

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
        // Back cameras usually sit at 90 degrees and front cameras at 270; 0 and 180 cover phones held other ways.
        for ((lens, rotation) in listOf(BACK to 90, FRONT to 270, BACK to 0, FRONT to 180)) {
            // A 40 x 30 sensor buffer holding the scene turned the way the sensor sees it, padded rows included.
            val image = sensorImage(width = 40, height = 30, rotation = rotation)
            val frame = FrameConverter().convert(image, lens, longSide = 40)

            val (w, h) = if (rotation % 180 == 90) 30 to 40 else 40 to 30
            assertEquals("width at $rotation", w, frame.width)
            assertEquals("height at $rotation", h, frame.height)
            assertEquals(lens, frame.lens)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    assertEquals("pixel ($x, $y) at $rotation for ${lens.facing}", scene(x, y, w, h), rgb(frame, x, y))
                }
            }
        }
    }

    @Test
    fun frame_isScaledToTheLongSide_andTheBufferIsReused() {
        val converter = FrameConverter()
        val first = converter.convert(sensorImage(width = 80, height = 60, rotation = 90), BACK, longSide = 40)
        assertEquals(30, first.width)
        assertEquals(40, first.height)
        assertEquals(30 * 40 * 4, first.rgba.size)
        assertEquals(0xFF0000, rgb(first, 0, 0))
        assertEquals(0x00FF00, rgb(first, 29, 0))
        assertEquals(0x0000FF, rgb(first, 0, 39))

        val buffer = first.rgba
        val columns = converter.columns
        val rows = converter.rows
        val second = converter.convert(sensorImage(width = 80, height = 60, rotation = 90, timestamp = 7), BACK, longSide = 40)
        assertSame(buffer, second.rgba)
        assertSame(columns, converter.columns)
        assertSame(rows, converter.rows)
        assertEquals(7L, second.timestampNanos)

        // A new rotation turns the frame round, so the tables are rebuilt; the buffer holds the same pixel count.
        val turned = converter.convert(sensorImage(width = 80, height = 60, rotation = 0), BACK, longSide = 40)
        assertNotSame(columns, converter.columns)
        assertSame(buffer, turned.rgba)
        assertEquals(40, turned.width)
        assertEquals(0xFF0000, rgb(turned, 0, 0))
    }

    /** Builds what CameraX would hand over for [scene] when the buffer must be turned [rotation] clockwise. */
    private fun sensorImage(width: Int, height: Int, rotation: Int, timestamp: Long = 0): ImageProxy {
        val (uw, uh) = if (rotation % 180 == 90) height to width else width to height
        val rowStride = width * 4 + 16
        val buffer = ByteBuffer.allocateDirect(rowStride * height)
        for (sy in 0 until height) {
            for (sx in 0 until width) {
                // Where this sensor pixel ends up once the buffer is turned clockwise by the rotation.
                val (ux, uy) = when (rotation) {
                    90 -> (height - 1 - sy) to sx
                    180 -> (width - 1 - sx) to (height - 1 - sy)
                    270 -> sy to (width - 1 - sx)
                    else -> sx to sy
                }
                val color = scene(ux, uy, uw, uh)
                val at = sy * rowStride + sx * 4
                buffer.put(at, (color shr 16).toByte())
                buffer.put(at + 1, (color shr 8).toByte())
                buffer.put(at + 2, color.toByte())
                buffer.put(at + 3, 0xFF.toByte())
            }
        }
        return FakeImage(width, height, rotation, timestamp, buffer, rowStride)
    }

    private fun rgb(frame: Frame, x: Int, y: Int): Int {
        val i = (y * frame.width + x) * 4
        val b = frame.rgba
        return ((b[i].toInt() and 0xFF) shl 16) or ((b[i + 1].toInt() and 0xFF) shl 8) or (b[i + 2].toInt() and 0xFF)
    }

    private class FakeImage(
        private val w: Int,
        private val h: Int,
        private val turn: Int,
        private val time: Long,
        private val pixels: ByteBuffer,
        private val stride: Int,
    ) : ImageProxy {
        override fun close() = Unit
        override fun getCropRect(): Rect = throw UnsupportedOperationException()
        override fun setCropRect(rect: Rect?) = Unit
        override fun getFormat(): Int = 1 // PixelFormat.RGBA_8888
        override fun getHeight(): Int = h
        override fun getWidth(): Int = w
        override fun getPlanes(): Array<ImageProxy.PlaneProxy> = arrayOf(
            object : ImageProxy.PlaneProxy {
                override fun getRowStride(): Int = stride
                override fun getPixelStride(): Int = 4
                override fun getBuffer(): ByteBuffer = pixels
            },
        )
        override fun getImageInfo(): ImageInfo = object : ImageInfo {
            override fun getTagBundle(): TagBundle = throw UnsupportedOperationException()
            override fun getTimestamp(): Long = time
            override fun getRotationDegrees(): Int = turn
            override fun populateExifData(exifBuilder: ExifData.Builder) = Unit
        }
        override fun getImage(): android.media.Image? = null
    }

    private companion object {
        val BACK = Lens(Facing.BACK)
        val FRONT = Lens(Facing.FRONT)
    }
}
