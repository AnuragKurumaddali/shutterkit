// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.compose.internal

import io.github.anuragkurumaddali.shutterkit.NormalizedPoint
import io.github.anuragkurumaddali.shutterkit.compose.PreviewFill

/**
 * Converts a tap on the preview into a point in the camera image.
 *
 * @param contentAspect Width over height of the camera image as the preview draws it.
 * @param mirrored Whether the preview is drawn mirrored, as it is for front cameras.
 * @param rotationDegrees How far the image has to be turned clockwise to match the preview, which happens when the
 *   screen doesn't turn with the phone.
 * @return null for taps outside the drawn image.
 */
internal fun previewTapToImage(
    x: Float,
    y: Float,
    viewWidth: Float,
    viewHeight: Float,
    contentAspect: Float,
    fill: PreviewFill,
    mirrored: Boolean,
    rotationDegrees: Int,
): NormalizedPoint? {
    if (viewWidth <= 0f || viewHeight <= 0f) return null
    val scale = when (fill) {
        PreviewFill.CROP -> maxOf(viewWidth / contentAspect, viewHeight)
        PreviewFill.FIT -> minOf(viewWidth / contentAspect, viewHeight)
    }
    val drawnWidth = scale * contentAspect
    val drawnHeight = scale
    var u = (x - (viewWidth - drawnWidth) / 2) / drawnWidth
    val v = (y - (viewHeight - drawnHeight) / 2) / drawnHeight
    if (u !in 0f..1f || v !in 0f..1f) return null
    if (mirrored) u = 1f - u
    return when (rotationDegrees.mod(360)) {
        90 -> NormalizedPoint(v, 1f - u)
        180 -> NormalizedPoint(1f - u, 1f - v)
        270 -> NormalizedPoint(1f - v, u)
        else -> NormalizedPoint(u, v)
    }
}
