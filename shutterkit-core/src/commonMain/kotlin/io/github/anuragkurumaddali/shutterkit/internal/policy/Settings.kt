// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.policy

import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import kotlin.math.roundToInt

internal fun clampZoom(ratio: Float, range: ClosedFloatingPointRange<Float>): Float = ratio.coerceIn(range)

/** Clamps to [range] and snaps to the nearest multiple of [step], since the camera only takes whole steps. */
internal fun roundExposure(ev: Float, range: ClosedFloatingPointRange<Float>, step: Float): Float {
    if (step <= 0f) return 0f
    // Range ends are whole steps on every platform; rounding them avoids float error turning 6 steps into 5.
    val lowest = (range.start / step).roundToInt()
    val highest = (range.endInclusive / step).roundToInt()
    return (ev / step).roundToInt().coerceIn(lowest, highest) * step
}

internal fun requireUnitPoint(point: NormalizedPoint?) {
    if (point == null) return
    require(point.x in 0f..1f && point.y in 0f..1f) { "NormalizedPoint must be within 0..1 on both axes, was $point" }
}

/**
 * Maps a point in an upright image to the same spot in the source image, where the source has to be turned
 * [rotationDegrees] clockwise to become upright. CameraX reports sensor buffers this way.
 */
internal fun uprightToSource(point: NormalizedPoint, rotationDegrees: Int): NormalizedPoint =
    when (rotationDegrees.mod(360)) {
        90 -> NormalizedPoint(point.y, 1f - point.x)
        180 -> NormalizedPoint(1f - point.x, 1f - point.y)
        270 -> NormalizedPoint(1f - point.y, point.x)
        else -> point
    }

/** Size of a source image of [width] x [height] once turned upright and scaled so its long side is [longSide]. */
internal fun uprightSize(width: Int, height: Int, rotationDegrees: Int, longSide: Int): Pair<Int, Int> {
    val turned = rotationDegrees.mod(180) == 90
    val w = if (turned) height else width
    val h = if (turned) width else height
    return if (w >= h) {
        longSide to maxOf(1, (h.toLong() * longSide / w).toInt())
    } else {
        maxOf(1, (w.toLong() * longSide / h).toInt()) to longSide
    }
}

/**
 * Snaps a physical orientation reading (degrees the phone is turned clockwise, as Android's orientation sensor
 * reports it) to a display rotation. Keeps [current] until the phone is clearly past the halfway point, so a
 * phone held near 45 degrees doesn't flip back and forth.
 */
internal fun displayRotationFor(orientationDegrees: Int, current: Int): Int {
    val turned = (360 - current).mod(360)
    val diff = (orientationDegrees - turned).mod(360).let { if (it > 180) 360 - it else it }
    if (diff < 45 + HYSTERESIS_DEGREES) return current
    val snapped = ((orientationDegrees + 45) / 90 * 90).mod(360)
    return (360 - snapped).mod(360)
}

private const val HYSTERESIS_DEGREES = 10
