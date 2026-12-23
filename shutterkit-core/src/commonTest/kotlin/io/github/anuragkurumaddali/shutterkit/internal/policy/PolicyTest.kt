// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.policy

import io.github.anuragkurumaddali.shutterkit.Facing
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.LensType
import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.internal.backend.CameraDescriptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PolicyTest {
    @Test
    fun focusPoint_mapsToSensorForAllRotations() {
        // A point near the top left of the upright image, and where it sits in a sensor buffer that has to be
        // turned clockwise by each rotation to look upright.
        val upright = NormalizedPoint(0.2f, 0.1f)
        val expected = mapOf(
            0 to NormalizedPoint(0.2f, 0.1f),
            90 to NormalizedPoint(0.1f, 0.8f),
            180 to NormalizedPoint(0.8f, 0.9f),
            270 to NormalizedPoint(0.9f, 0.2f),
            -90 to NormalizedPoint(0.9f, 0.2f),
            450 to NormalizedPoint(0.1f, 0.8f),
        )
        for ((rotation, sensor) in expected) {
            val got = uprightToSource(upright, rotation)
            assertTrue(close(sensor, got), "rotation $rotation: $got != $sensor")
            // Turning the sensor point clockwise by the same rotation must land back on the upright point.
            assertTrue(close(upright, turnClockwise(got, rotation)), "rotation $rotation doesn't round trip")
        }
    }

    @Test
    fun analyzer_isThrottledToMaxFps() {
        // Two seconds of a 30 fps camera whose timestamps wobble by up to a millisecond.
        val frames = (0 until 60).map { i -> i * 33_333_333L + listOf(0L, 900_000L, -800_000L)[i % 3] }
        for ((maxFps, expected) in listOf(15 to 30, 10 to 20, 30 to 60, 60 to 60, 1 to 2)) {
            val throttle = FrameThrottle(maxFps)
            val delivered = frames.filter(throttle::tryAcquire)
            assertEquals(expected, delivered.size, "maxFps $maxFps")
            // No two frames closer together than the interval, less the few milliseconds of jitter allowed for.
            val shortestGap = delivered.zipWithNext { a, b -> b - a }.minOrNull() ?: Long.MAX_VALUE
            assertTrue(shortestGap >= 1_000_000_000L / maxFps - 3_000_000L, "maxFps $maxFps")
        }
    }

    @Test
    fun uprightSize_turnsAndScalesToTheLongSide() {
        assertEquals(640 to 480, uprightSize(1280, 960, 0, 640))
        assertEquals(480 to 640, uprightSize(1280, 960, 90, 640))
        assertEquals(640 to 480, uprightSize(1280, 960, 180, 640))
        assertEquals(480 to 640, uprightSize(1280, 960, 270, 640))
        assertEquals(1920 to 1080, uprightSize(640, 360, 0, 1920))
    }

    @Test
    fun displayRotation_snapsWithHysteresis() {
        assertEquals(0, displayRotationFor(40, current = 0))
        assertEquals(0, displayRotationFor(54, current = 0))
        assertEquals(270, displayRotationFor(60, current = 0))
        assertEquals(270, displayRotationFor(40, current = 270))
        assertEquals(180, displayRotationFor(180, current = 270))
        assertEquals(90, displayRotationFor(270, current = 0))
        assertEquals(0, displayRotationFor(350, current = 90))
    }

    @Test
    fun lenses_areNamedByTheirZoom() {
        val cameras = listOf(
            CameraDescriptor("0", Facing.BACK, 1f),
            CameraDescriptor("1", Facing.FRONT, 1f),
            CameraDescriptor("2", Facing.BACK, 0.6f),
            CameraDescriptor("3", Facing.BACK, 3f),
            CameraDescriptor("4", Facing.BACK, 1f),
            CameraDescriptor("5", Facing.BACK, 2f),
        )
        assertEquals(
            mapOf(
                Lens(Facing.BACK, LensType.WIDE) to "0",
                Lens(Facing.BACK, LensType.ULTRA_WIDE) to "2",
                Lens(Facing.BACK, LensType.TELEPHOTO) to "3",
                Lens(Facing.FRONT, LensType.WIDE) to "1",
            ),
            lensIds(cameras),
        )
        assertEquals(emptyMap(), lensIds(emptyList()))
    }

    private fun turnClockwise(p: NormalizedPoint, rotation: Int): NormalizedPoint = when (rotation.mod(360)) {
        90 -> NormalizedPoint(1f - p.y, p.x)
        180 -> NormalizedPoint(1f - p.x, 1f - p.y)
        270 -> NormalizedPoint(p.y, 1f - p.x)
        else -> p
    }

    private fun close(a: NormalizedPoint, b: NormalizedPoint) =
        kotlin.math.abs(a.x - b.x) < 1e-5f && kotlin.math.abs(a.y - b.y) < 1e-5f
}
