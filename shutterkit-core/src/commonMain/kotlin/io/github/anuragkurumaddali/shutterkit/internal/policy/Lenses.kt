// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.policy

import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.LensType
import io.github.anuragkurumaddali.shutterkit.internal.backend.CameraDescriptor
import kotlin.math.abs

/**
 * Names the cameras a phone exposes. For each side, the camera with zoom closest to 1x is the wide lens,
 * the widest one below it is the ultra-wide, and the longest one well above it is the telephoto.
 * Ties go to the camera listed first, which on Android is the logical camera that switches lenses by zoom.
 */
internal fun lensIds(cameras: List<CameraDescriptor>): Map<Lens, String> {
    val ids = LinkedHashMap<Lens, String>()
    for ((facing, group) in cameras.groupBy { it.facing }) {
        val wide = group.minBy { abs(it.intrinsicZoom - 1f) }
        ids[Lens(facing, LensType.WIDE)] = wide.id
        group.filter { it.intrinsicZoom < wide.intrinsicZoom * ULTRA_WIDE_BELOW }.minByOrNull { it.intrinsicZoom }
            ?.let { ids[Lens(facing, LensType.ULTRA_WIDE)] = it.id }
        group.filter { it.intrinsicZoom > wide.intrinsicZoom * TELEPHOTO_ABOVE }.maxByOrNull { it.intrinsicZoom }
            ?.let { ids[Lens(facing, LensType.TELEPHOTO)] = it.id }
    }
    return ids
}

private const val ULTRA_WIDE_BELOW = 0.9f
private const val TELEPHOTO_ABOVE = 1.5f
